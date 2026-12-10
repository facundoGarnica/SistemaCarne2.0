package controller;

import Util.DialogoUtil;
import dao.InventarioCarneDAO;
import dao.ProductoDAO;
import java.net.URL;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.ResourceBundle;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.Label;
import javafx.scene.control.ListView;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableRow;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;
import model.InventarioCarne;
import model.Producto;

/**
 * Pestaña Inventario carne: registra los kilos que hay de cada producto.
 * "Sumar ingreso" agrega a lo que ya había; "Fijar total" deja exactamente
 * los kilos indicados. Doble clic en la tabla carga ese producto arriba.
 */
public class InventarioCarneController implements Initializable {

    private static final Locale ES_AR = Locale.forLanguageTag("es-AR");
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final DecimalFormat formatoKilos =
            new DecimalFormat("#,##0.###", DecimalFormatSymbols.getInstance(ES_AR));

    @FXML private TextField txtBuscarProducto;
    @FXML private StackPane boxBuscarProducto;
    @FXML private ListView<Producto> lvProductos;
    @FXML private Label lblKilosActuales;
    @FXML private ToggleGroup grupoModo;
    @FXML private ToggleButton tglSumar;
    @FXML private ToggleButton tglFijar;
    @FXML private TextField txtKilos;
    @FXML private Button btnRegistrar;
    @FXML private Label lblVistaPrevia;

    @FXML private TextField txtFiltro;
    @FXML private Label lblTotales;
    @FXML private TableView<InventarioCarne> tblInventario;
    @FXML private TableColumn<InventarioCarne, String> colCodigo;
    @FXML private TableColumn<InventarioCarne, String> colProducto;
    @FXML private TableColumn<InventarioCarne, String> colKilos;
    @FXML private TableColumn<InventarioCarne, String> colActualizado;
    @FXML private TableColumn<InventarioCarne, Void> colAcciones;

    private final InventarioCarneDAO inventarioDAO = new InventarioCarneDAO();
    private final ProductoDAO productoDAO = new ProductoDAO();

    private final ObservableList<InventarioCarne> inventario = FXCollections.observableArrayList();
    private final FilteredList<InventarioCarne> inventarioFiltrado = new FilteredList<>(inventario, i -> true);
    private List<Producto> productos = List.of();
    private BuscadorProducto buscador;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        buscador = new BuscadorProducto(txtBuscarProducto, lvProductos, boxBuscarProducto,
                p -> p.getCodigo() + " - " + p.getNombre() + kilosEnTexto(p),
                p -> {
                    actualizarKilosActuales();
                    actualizarVistaPrevia();
                    if (p != null) {
                        txtKilos.requestFocus();
                    }
                });

        // Siempre queda un modo elegido
        grupoModo.selectedToggleProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo == null) {
                grupoModo.selectToggle(anterior);
            }
            actualizarVistaPrevia();
        });
        txtKilos.textProperty().addListener((obs, a, b) -> actualizarVistaPrevia());

        configurarTabla();
        txtFiltro.textProperty().addListener((obs, a, texto) -> aplicarFiltro());

        recargar();
    }

    /** Recarga productos e inventario (al volver a esta pestaña). */
    public void recargar() {
        try {
            // Los productos secos tienen su propio stock: acá solo carne
            productos = productoDAO.buscarTodos().stream()
                    .filter(p -> p.getTipo() == null || !p.getTipo().equalsIgnoreCase("Seco"))
                    .toList();
        } catch (Exception e) {
            e.printStackTrace();
        }
        inventario.setAll(inventarioDAO.buscarTodos());
        buscador.setProductos(productos);
        aplicarFiltro();
        actualizarKilosActuales();
        actualizarVistaPrevia();
    }

    private InventarioCarne registroDe(Producto p) {
        if (p == null) {
            return null;
        }
        return inventario.stream().filter(i -> p.getId().equals(i.getProductoId())).findFirst().orElse(null);
    }

    private String kilosEnTexto(Producto p) {
        InventarioCarne inv = registroDe(p);
        return inv == null ? "" : "   ·   " + formatoKilos.format(valor(inv.getKilos())) + " kg";
    }

    private static double valor(Double d) {
        return d != null ? d : 0.0;
    }

    @FXML
    private void elegirProductoBuscado() {
        if (buscador.elegirBuscado() != null) {
            txtKilos.requestFocus();
        }
    }

    private void actualizarKilosActuales() {
        Producto p = buscador.getElegido();
        if (p == null) {
            lblKilosActuales.setText("—");
            return;
        }
        InventarioCarne inv = registroDe(p);
        lblKilosActuales.setText(inv == null ? "0 kg" : formatoKilos.format(valor(inv.getKilos())) + " kg");
    }

    /** Muestra cómo va a quedar el inventario antes de registrar. */
    private void actualizarVistaPrevia() {
        Producto p = buscador.getElegido();
        Double kilos = leerKilos();
        if (p == null || kilos == null) {
            lblVistaPrevia.setText(" ");
            return;
        }
        double actual = valor(registroDe(p) != null ? registroDe(p).getKilos() : null);
        double resultado = tglSumar.isSelected() ? actual + kilos : kilos;
        lblVistaPrevia.setText(p.getNombre() + ": " + formatoKilos.format(actual) + " kg → "
                + formatoKilos.format(resultado) + " kg");
    }

    /** Lee los kilos (acepta coma o punto). Null si no es un número válido (0 o más). */
    private Double leerKilos() {
        String texto = txtKilos.getText() == null ? "" : txtKilos.getText().trim().replace(',', '.');
        if (texto.isEmpty()) {
            return null;
        }
        try {
            double kilos = Double.parseDouble(texto);
            return kilos >= 0 ? kilos : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    @FXML
    private void registrar() {
        Producto p = buscador.getElegido();
        if (p == null) {
            avisar("Elegí un producto de la lista.");
            txtBuscarProducto.requestFocus();
            return;
        }
        Double kilos = leerKilos();
        boolean sumar = tglSumar.isSelected();
        if (kilos == null || (sumar && kilos == 0)) {
            avisar("Ingresá los kilos (por ejemplo 25,5).");
            txtKilos.requestFocus();
            return;
        }
        if (inventarioDAO.registrar(p, kilos, sumar) == null) {
            mostrar(Alert.AlertType.ERROR, "Error", "No se pudo registrar. Revisá la conexión con la base de datos.");
            return;
        }
        Long productoId = p.getId();
        buscador.limpiar();
        txtKilos.clear();
        recargar();
        // Deja marcada la fila que se acaba de cambiar
        inventario.stream().filter(i -> productoId.equals(i.getProductoId())).findFirst().ifPresent(i -> {
            tblInventario.getSelectionModel().select(i);
            tblInventario.scrollTo(i);
        });
        txtBuscarProducto.requestFocus();
    }

    private void configurarTabla() {
        tblInventario.setItems(inventarioFiltrado);
        colCodigo.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getCodigoProducto())));
        colProducto.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNombreProducto()));
        colKilos.setCellValueFactory(c -> new SimpleStringProperty(formatoKilos.format(valor(c.getValue().getKilos())) + " kg"));
        colActualizado.setCellValueFactory(c -> new SimpleStringProperty(
                c.getValue().getActualizado() == null ? "-" : c.getValue().getActualizado().format(FORMATO_FECHA)));

        // Kilos en negrita; en rojo si quedó negativo (se entregó más de lo registrado)
        colKilos.setCellFactory(col -> new TableCell<>() {
            @Override
            protected void updateItem(String texto, boolean vacio) {
                super.updateItem(texto, vacio);
                getStyleClass().removeAll("pd-celda-negativa", "pd-celda-fuerte");
                setText(vacio ? null : texto);
                if (!vacio && getTableRow() != null && getTableRow().getItem() != null) {
                    getStyleClass().add(valor(getTableRow().getItem().getKilos()) < 0 ? "pd-celda-negativa" : "pd-celda-fuerte");
                }
            }
        });

        colAcciones.setCellFactory(col -> new TableCell<>() {
            private final Button editar = PedidosController.botonIcono(
                    "M3 17.25V21h3.75L17.81 9.94l-3.75-3.75L3 17.25zM20.71 7.04a1 1 0 0 0 0-1.41l-2.34-2.34a1 1 0 0 0-1.41 0l-1.83 1.83 3.75 3.75 1.83-1.83z",
                    "ps-icon-btn", "Cargar este producto arriba");
            private final Button quitar = PedidosController.botonIcono(
                    "M9 3v1H4v2h1v13a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V6h1V4h-5V3H9zM7 6h10v13H7V6zm2 2v9h2V8H9zm4 0v9h2V8h-2z",
                    "ps-icon-btn-danger", "Quitar del inventario");
            private final HBox botones = new HBox(4, editar, quitar);

            {
                botones.setAlignment(Pos.CENTER);
                editar.setOnAction(e -> cargarArriba(getTableView().getItems().get(getIndex())));
                quitar.setOnAction(e -> quitar(getTableView().getItems().get(getIndex())));
            }

            @Override
            protected void updateItem(Void v, boolean vacio) {
                super.updateItem(v, vacio);
                setGraphic(vacio ? null : botones);
            }
        });

        tblInventario.setRowFactory(tv -> {
            TableRow<InventarioCarne> fila = new TableRow<>();
            fila.setOnMouseClicked(e -> {
                if (e.getClickCount() == 2 && !fila.isEmpty()) {
                    cargarArriba(fila.getItem());
                }
            });
            return fila;
        });
    }

    /** Pone el producto de la fila en el formulario, en modo "Fijar total", para corregirlo. */
    private void cargarArriba(InventarioCarne inv) {
        productos.stream().filter(p -> p.getId().equals(inv.getProductoId())).findFirst().ifPresentOrElse(p -> {
            tglFijar.setSelected(true);
            buscador.elegir(p);
            txtKilos.setText(formatoKilos.format(valor(inv.getKilos())).replace(".", ""));
            txtKilos.requestFocus();
            txtKilos.selectAll();
        }, () -> avisar("Ese producto ya no está en el catálogo."));
    }

    private void quitar(InventarioCarne inv) {
        Alert confirmar = new Alert(Alert.AlertType.CONFIRMATION);
        DialogoUtil.aplicarEstilo(confirmar);
        confirmar.setTitle("Quitar del inventario");
        confirmar.setHeaderText(null);
        confirmar.setContentText("¿Quitar " + inv.getNombreProducto() + " del inventario de carne?");
        if (confirmar.showAndWait().orElse(ButtonType.CANCEL) != ButtonType.OK) {
            return;
        }
        if (inventarioDAO.eliminar(inv.getId())) {
            recargar();
        } else {
            mostrar(Alert.AlertType.ERROR, "Error", "No se pudo quitar el producto del inventario.");
        }
    }

    private void aplicarFiltro() {
        String filtro = BuscadorProducto.normalizar(txtFiltro.getText());
        inventarioFiltrado.setPredicate(i -> filtro.isEmpty()
                || String.valueOf(i.getCodigoProducto()).startsWith(filtro)
                || BuscadorProducto.normalizar(i.getNombreProducto()).contains(filtro));
        double totalKilos = inventario.stream().mapToDouble(i -> Math.max(0, valor(i.getKilos()))).sum();
        lblTotales.setText(inventario.size() + (inventario.size() == 1 ? " producto · " : " productos · ")
                + formatoKilos.format(totalKilos) + " kg en total");
    }

    private void avisar(String mensaje) {
        mostrar(Alert.AlertType.WARNING, "Inventario de carne", mensaje);
    }

    private void mostrar(Alert.AlertType tipo, String titulo, String mensaje) {
        Alert alert = new Alert(tipo);
        DialogoUtil.aplicarEstilo(alert);
        alert.setTitle(titulo);
        alert.setHeaderText(null);
        alert.setContentText(mensaje);
        alert.showAndWait();
    }
}
