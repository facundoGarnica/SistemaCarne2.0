package controller;

import dao.InventarioCarneDAO;
import java.net.URL;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import model.InventarioCarne;

/**
 * Pestaña Resumen de stock: para cada producto del inventario de carne (o
 * que esté en algún pedido pendiente) muestra los kilos en inventario, los
 * anotados en pedidos pendientes y lo que queda disponible para anotar.
 */
public class ResumenStockController implements Initializable {

    private static final Locale ES_AR = Locale.forLanguageTag("es-AR");
    /** Por debajo de este porcentaje del inventario se avisa "Queda poco". */
    private static final double PORCENTAJE_POCO = 0.20;

    /** Una fila del resumen. */
    public record FilaStock(int codigo, String nombre, double inventario, boolean tieneInventario,
            double comprometido, long pedidos) {

        double disponible() {
            return inventario - comprometido;
        }

        Estado estado() {
            if (!tieneInventario && comprometido > 0) {
                return Estado.SIN_INVENTARIO;
            }
            double disp = disponible();
            if (disp < 0) {
                return Estado.FALTA;
            }
            if (disp == 0) {
                return Estado.AGOTADO;
            }
            if (inventario > 0 && disp <= inventario * PORCENTAJE_POCO) {
                return Estado.POCO;
            }
            return Estado.OK;
        }
    }

    enum Estado { OK, POCO, AGOTADO, FALTA, SIN_INVENTARIO }

    private final DecimalFormat formatoKilos =
            new DecimalFormat("#,##0.###", DecimalFormatSymbols.getInstance(ES_AR));

    @FXML private Label lblTotalInventario;
    @FXML private Label lblTotalComprometido;
    @FXML private Label lblTotalDisponible;
    @FXML private Label lblFaltantes;
    @FXML private TextField txtFiltro;
    @FXML private ToggleGroup grupoFiltro;
    @FXML private ToggleButton tglTodos;
    @FXML private ToggleButton tglEnPedidos;
    @FXML private ToggleButton tglPocos;
    @FXML private Label lblContador;

    @FXML private TableView<FilaStock> tblResumen;
    @FXML private TableColumn<FilaStock, String> colCodigo;
    @FXML private TableColumn<FilaStock, String> colProducto;
    @FXML private TableColumn<FilaStock, String> colInventario;
    @FXML private TableColumn<FilaStock, String> colComprometido;
    @FXML private TableColumn<FilaStock, String> colDisponible;
    @FXML private TableColumn<FilaStock, FilaStock> colEstado;

    private final InventarioCarneDAO inventarioDAO = new InventarioCarneDAO();
    private final ObservableList<FilaStock> filas = FXCollections.observableArrayList();
    private final FilteredList<FilaStock> filasFiltradas = new FilteredList<>(filas, f -> true);

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        configurarTabla();
        txtFiltro.textProperty().addListener((obs, a, b) -> aplicarFiltro());
        grupoFiltro.selectedToggleProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo == null) {
                grupoFiltro.selectToggle(anterior);
                return;
            }
            aplicarFiltro();
        });
        recargar();
    }

    /** Vuelve a calcular todo desde la base (al entrar a la pestaña o con "Actualizar"). */
    @FXML
    public void recargar() {
        List<InventarioCarne> inventario = inventarioDAO.buscarTodos();
        Map<Long, Double> comprometidos = inventarioDAO.kilosComprometidos();
        Map<Long, Long> pedidosPorProducto = inventarioDAO.pedidosPendientesPorProducto();

        List<FilaStock> nuevas = new ArrayList<>();
        Map<Long, Boolean> vistos = new HashMap<>();
        for (InventarioCarne i : inventario) {
            vistos.put(i.getProductoId(), true);
            nuevas.add(new FilaStock(i.getCodigoProducto(), i.getNombreProducto(),
                    i.getKilos() != null ? i.getKilos() : 0.0, true,
                    comprometidos.getOrDefault(i.getProductoId(), 0.0),
                    pedidosPorProducto.getOrDefault(i.getProductoId(), 0L)));
        }
        // Productos pedidos que no están en el inventario: se muestran igual (faltan)
        if (comprometidos.keySet().stream().anyMatch(id -> !vistos.containsKey(id))) {
            for (Object[] p : inventarioDAO.productosEnPedidosPendientes()) {
                Long id = (Long) p[0];
                if (vistos.containsKey(id)) {
                    continue;
                }
                nuevas.add(new FilaStock(((Number) p[1]).intValue(), (String) p[2], 0.0, false,
                        comprometidos.getOrDefault(id, 0.0), pedidosPorProducto.getOrDefault(id, 0L)));
            }
        }
        nuevas.sort(Comparator.comparingInt(FilaStock::codigo));
        filas.setAll(nuevas);

        double totalInv = nuevas.stream().mapToDouble(f -> Math.max(0, f.inventario())).sum();
        double totalComp = nuevas.stream().mapToDouble(FilaStock::comprometido).sum();
        double totalDisp = nuevas.stream().mapToDouble(f -> Math.max(0, f.disponible())).sum();
        long faltantes = nuevas.stream()
                .filter(f -> f.estado() == Estado.FALTA || f.estado() == Estado.SIN_INVENTARIO).count();
        lblTotalInventario.setText(formatoKilos.format(totalInv) + " kg");
        lblTotalComprometido.setText(formatoKilos.format(totalComp) + " kg");
        lblTotalDisponible.setText(formatoKilos.format(totalDisp) + " kg");
        lblFaltantes.setText(String.valueOf(faltantes));
        lblFaltantes.getStyleClass().remove("ps-negativo");
        if (faltantes > 0) {
            lblFaltantes.getStyleClass().add("ps-negativo");
        }
        aplicarFiltro();
    }

    private void aplicarFiltro() {
        String filtro = BuscadorProducto.normalizar(txtFiltro.getText());
        filasFiltradas.setPredicate(f -> {
            boolean coincide = filtro.isEmpty()
                    || String.valueOf(f.codigo()).startsWith(filtro)
                    || BuscadorProducto.normalizar(f.nombre()).contains(filtro);
            if (!coincide) {
                return false;
            }
            if (tglEnPedidos.isSelected()) {
                return f.comprometido() > 0;
            }
            if (tglPocos.isSelected()) {
                return f.estado() != Estado.OK;
            }
            return true;
        });
        lblContador.setText(filasFiltradas.size() + " de " + filas.size() + " productos");
    }

    private void configurarTabla() {
        tblResumen.setItems(filasFiltradas);
        colCodigo.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().codigo())));
        colProducto.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().nombre()));
        colInventario.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().tieneInventario() ? kg(c.getValue().inventario()) : "—"));
        colComprometido.setCellValueFactory(c -> {
            FilaStock f = c.getValue();
            if (f.comprometido() <= 0) {
                return new SimpleStringProperty("—");
            }
            return new SimpleStringProperty(kg(f.comprometido()) + "  (" + f.pedidos()
                    + (f.pedidos() == 1 ? " pedido)" : " pedidos)"));
        });
        colDisponible.setCellValueFactory(c -> new SimpleStringProperty(kg(c.getValue().disponible())));
        colDisponible.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String texto, boolean vacio) {
                super.updateItem(texto, vacio);
                getStyleClass().removeAll("pd-celda-negativa", "pd-celda-fuerte");
                setText(vacio ? null : texto);
                if (!vacio && getTableRow() != null && getTableRow().getItem() != null) {
                    getStyleClass().add(getTableRow().getItem().disponible() < 0 ? "pd-celda-negativa" : "pd-celda-fuerte");
                }
            }
        });

        colEstado.setCellValueFactory(c -> new javafx.beans.property.SimpleObjectProperty<>(c.getValue()));
        colEstado.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(FilaStock f, boolean vacio) {
                super.updateItem(f, vacio);
                setText(null);
                if (vacio || f == null) {
                    setGraphic(null);
                    return;
                }
                Label chip = new Label();
                switch (f.estado()) {
                    case OK -> {
                        chip.setText("Hay disponible");
                        chip.getStyleClass().add("pd-chip-ok");
                    }
                    case POCO -> {
                        chip.setText("Queda poco");
                        chip.getStyleClass().add("pd-chip-poco");
                    }
                    case AGOTADO -> {
                        chip.setText("Todo anotado");
                        chip.getStyleClass().add("pd-chip-gris");
                    }
                    case FALTA -> {
                        chip.setText("Faltan " + kg(-f.disponible()));
                        chip.getStyleClass().add("pd-chip-falta");
                    }
                    case SIN_INVENTARIO -> {
                        chip.setText("Sin inventario cargado");
                        chip.getStyleClass().add("pd-chip-falta");
                    }
                }
                setGraphic(chip);
            }
        });
    }

    private String kg(double kilos) {
        return formatoKilos.format(kilos) + " kg";
    }
}
