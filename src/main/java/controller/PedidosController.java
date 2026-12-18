package controller;

import Util.DialogoUtil;
import Util.TicketPedido;
import dao.InventarioCarneDAO;
import dao.PedidoDAO;
import dao.ProductoDAO;
import java.net.URL;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import javafx.application.Platform;
import javafx.beans.property.SimpleStringProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DateCell;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextArea;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.control.Tooltip;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.StackPane;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.util.StringConverter;
import model.DetallePedido;
import model.InventarioCarne;
import model.Pedido;
import model.PrintTicket;
import model.Producto;

/**
 * Pestaña Pedidos: toma pedidos de clientes (nombre, teléfono opcional, día,
 * hora de retiro en turno mañana 8:30–13 o tarde 17–21, productos con kilos,
 * estimado del total y seña) y lista todos los pedidos para imprimirlos,
 * marcarlos como entregados o eliminarlos.
 */
public class PedidosController implements Initializable {

    private static final Locale ES_AR = Locale.forLanguageTag("es-AR");
    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("EEEE d/MM", ES_AR);
    private static final DateTimeFormatter FORMATO_FECHA_CORTA = DateTimeFormatter.ofPattern("EEE d/MM", ES_AR);

    /** Horarios de retiro, cada media hora. */
    private static final List<LocalTime> HORAS_MANANA = horas(LocalTime.of(8, 30), LocalTime.of(13, 0));
    private static final List<LocalTime> HORAS_TARDE = horas(LocalTime.of(17, 0), LocalTime.of(21, 0));

    private static final String FILTRO_TODOS = "Todos";
    private static final String FILTRO_PENDIENTES = "Pendientes";
    private static final String FILTRO_ENTREGADOS = "Entregados";

    private static final String SVG_IMPRESORA =
            "M19 8H5c-1.66 0-3 1.34-3 3v6h4v4h12v-4h4v-6c0-1.66-1.34-3-3-3zm-3 11H8v-5h8v5zm3-7c-.55 0-1-.45-1-1s.45-1 1-1 1 .45 1 1-.45 1-1 1zm-1-9H6v4h12V3z";

    private final DecimalFormat formatoMoneda =
            new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(ES_AR));
    private final DecimalFormat formatoKilos =
            new DecimalFormat("#,##0.###", DecimalFormatSymbols.getInstance(ES_AR));

    // ---- Nuevo pedido ----
    @FXML private TextField txtCliente;
    @FXML private TextField txtTelefono;
    @FXML private DatePicker dpFecha;
    @FXML private ToggleGroup grupoTurno;
    @FXML private ToggleButton tglManana;
    @FXML private ToggleButton tglTarde;
    @FXML private ComboBox<LocalTime> cmbHora;

    @FXML private TextField txtBuscarProducto;
    @FXML private ListView<Producto> lvProductos;
    @FXML private StackPane boxBuscarProducto;
    @FXML private Label lblPrecioElegido;
    @FXML private TextField txtKilos;
    @FXML private ToggleGroup grupoMedida;
    @FXML private ToggleButton tglKilos;
    @FXML private ToggleButton tglUnidades;
    @FXML private Label lblEstimadoItem;
    @FXML private Label lblDisponible;
    @FXML private Label lblDisponibleSub;
    @FXML private Button btnAgregar;

    @FXML private TableView<DetallePedido> tblItems;
    @FXML private TableColumn<DetallePedido, String> colItemCodigo;
    @FXML private TableColumn<DetallePedido, String> colItemProducto;
    @FXML private TableColumn<DetallePedido, String> colItemKilos;
    @FXML private TableColumn<DetallePedido, String> colItemPrecio;
    @FXML private TableColumn<DetallePedido, String> colItemSubtotal;
    @FXML private TableColumn<DetallePedido, Void> colItemQuitar;

    @FXML private TextArea txtDescripcion;
    @FXML private TextField txtSena;
    @FXML private Label lblTotal;
    @FXML private Button btnLimpiar;
    @FXML private Button btnRegistrar;

    // ---- Lista de pedidos ----
    @FXML private ComboBox<String> cmbFiltroPedidos;
    @FXML private Label lblResumenPedidos;
    @FXML private ListView<Pedido> lvPedidos;
    @FXML private Label lblDetallePedido;
    @FXML private Button btnImprimir;
    @FXML private Button btnEntregado;
    @FXML private Button btnEliminar;
    @FXML private Button btnImprimirTodos;

    private final PedidoDAO pedidoDAO = new PedidoDAO();
    private final ProductoDAO productoDAO = new ProductoDAO();
    private final InventarioCarneDAO inventarioDAO = new InventarioCarneDAO();

    private final ObservableList<DetallePedido> items = FXCollections.observableArrayList();
    private List<Pedido> todosLosPedidos = new ArrayList<>();
    private BuscadorProducto buscador;

    /** Kilos en inventario y anotados en pedidos pendientes, por id de producto. */
    private Map<Long, Double> inventarioPorProducto = new HashMap<>();
    private Map<Long, Double> comprometidoPorProducto = new HashMap<>();

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        configurarFechaYHora();
        configurarProductos();
        configurarTablaItems();
        configurarListaPedidos();

        cmbFiltroPedidos.getItems().setAll(FILTRO_TODOS, FILTRO_PENDIENTES, FILTRO_ENTREGADOS);
        cmbFiltroPedidos.setValue(FILTRO_TODOS);
        cmbFiltroPedidos.valueProperty().addListener((obs, a, b) -> aplicarFiltroPedidos(null));

        refrescar();
        Platform.runLater(() -> txtCliente.requestFocus());
    }

    /** Recarga productos, inventario y pedidos (al volver a esta pestaña). */
    public void refrescar() {
        try {
            buscador.setProductos(productoDAO.buscarTodos());
        } catch (Exception e) {
            e.printStackTrace();
        }
        cargarDisponibilidad();
        actualizarDisponibleItem();
        Pedido seleccionado = lvPedidos.getSelectionModel().getSelectedItem();
        cargarPedidos(seleccionado != null ? seleccionado.getId() : null);
    }

    private static List<LocalTime> horas(LocalTime desde, LocalTime hasta) {
        List<LocalTime> lista = new ArrayList<>();
        for (LocalTime h = desde; !h.isAfter(hasta); h = h.plusMinutes(30)) {
            lista.add(h);
        }
        return lista;
    }

    // ===================== CLIENTE, FECHA Y HORA =====================

    private void configurarFechaYHora() {
        dpFecha.setValue(LocalDate.now());
        // No se pueden tomar pedidos para días pasados
        dpFecha.setDayCellFactory(dp -> new DateCell() {
            @Override
            public void updateItem(LocalDate fecha, boolean vacio) {
                super.updateItem(fecha, vacio);
                setDisable(vacio || fecha.isBefore(LocalDate.now()));
            }
        });

        cmbHora.setConverter(new StringConverter<>() {
            @Override
            public String toString(LocalTime hora) {
                return hora == null ? "" : hora.format(FORMATO_HORA);
            }

            @Override
            public LocalTime fromString(String texto) {
                return texto == null || texto.isBlank() ? null : LocalTime.parse(texto, FORMATO_HORA);
            }
        });

        // Siempre queda un turno elegido (no se puede "deseleccionar")
        grupoTurno.selectedToggleProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo == null) {
                grupoTurno.selectToggle(anterior);
                return;
            }
            actualizarHorasDelTurno();
        });

        // Por defecto, el turno que corresponde a la hora actual
        if (LocalTime.now().isAfter(LocalTime.of(13, 0))) {
            tglTarde.setSelected(true);
        } else {
            tglManana.setSelected(true);
        }
        actualizarHorasDelTurno();
    }

    private void actualizarHorasDelTurno() {
        cmbHora.getItems().setAll(tglTarde.isSelected() ? HORAS_TARDE : HORAS_MANANA);
        cmbHora.getSelectionModel().clearSelection();
        cmbHora.setValue(null);
    }

    private String turnoElegido() {
        return tglTarde.isSelected() ? Pedido.TURNO_TARDE : Pedido.TURNO_MANANA;
    }

    // ===================== PRODUCTOS =====================

    private void configurarProductos() {
        buscador = new BuscadorProducto(txtBuscarProducto, lvProductos, boxBuscarProducto,
                p -> p.getCodigo() + " - " + p.getNombre() + "   ·   $ " + formatoMoneda.format(precioDe(p)) + " x kg",
                p -> {

                    actualizarEstimadoItem();
                    actualizarDisponibleItem();
                    if (p != null) {
                        txtKilos.requestFocus();
                    }
                });
        txtKilos.textProperty().addListener((obs, a, b) -> {
            actualizarEstimadoItem();
            actualizarDisponibleItem();
        });

        // Siempre queda una medida elegida; al cambiarla se recalcula
        grupoMedida.selectedToggleProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo == null) {
                grupoMedida.selectToggle(anterior);
                return;
            }
            txtKilos.setPromptText(porUnidades() ? "Ej: 3" : "Ej: 1,5");
            actualizarEstimadoItem();
            actualizarDisponibleItem();
        });
        // Atajo en el campo Cantidad: "u" pasa a unidades y "k" a kilos
        txtKilos.addEventFilter(KeyEvent.KEY_TYPED, e -> {
            String c = e.getCharacter() == null ? "" : e.getCharacter().toLowerCase(ES_AR);
            if (c.equals("u")) {
                tglUnidades.setSelected(true);
                e.consume();
            } else if (c.equals("k")) {
                tglKilos.setSelected(true);
                e.consume();
            }
        });
    }

    /** Enter en Producto: elige el producto buscado y pasa a Cantidad. */
    @FXML
    private void elegirProductoBuscado() {
        if (buscador.elegirBuscado() != null) {
            txtKilos.requestFocus();
        }
    }

    private boolean porUnidades() {
        return tglUnidades.isSelected();
    }

    private static double precioDe(Producto p) {
        return p.getPrecio() != null ? p.getPrecio() : 0.0;
    }

    /** Lee los kilos (acepta coma o punto). Devuelve null si no es un número positivo. */
    private Double leerKilos() {
        String texto = txtKilos.getText() == null ? "" : txtKilos.getText().trim().replace(',', '.');
        if (texto.isEmpty()) {
            return null;
        }
        try {
            double kilos = Double.parseDouble(texto);
            return kilos > 0 ? kilos : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /** Lee las unidades: un número entero mayor a 0, o null. */
    private Integer leerUnidades() {
        String texto = txtKilos.getText() == null ? "" : txtKilos.getText().trim();
        if (!texto.matches("\\d{1,4}")) {
            return null;
        }
        int unidades = Integer.parseInt(texto);
        return unidades > 0 ? unidades : null;
    }

    private void actualizarEstimadoItem() {
        Producto p = buscador.getElegido();
        if (porUnidades()) {
            // Por unidades no se cotiza
            lblEstimadoItem.setText("—");
            lblPrecioElegido.setText(p == null ? " " : "Por unidad: sin precio");
            return;
        }
        lblPrecioElegido.setText(p == null ? " " : "$ " + formatoMoneda.format(precioDe(p)) + " por kg");
        Double kilos = leerKilos();
        if (p == null || kilos == null) {
            lblEstimadoItem.setText("$ 0");
            return;
        }
        lblEstimadoItem.setText("$ " + formatoMoneda.format(kilos * precioDe(p)));
    }

    private void cargarDisponibilidad() {
        Map<Long, Double> inv = new HashMap<>();
        for (InventarioCarne i : inventarioDAO.buscarTodos()) {
            inv.put(i.getProductoId(), i.getKilos() != null ? i.getKilos() : 0.0);
        }
        inventarioPorProducto = inv;
        comprometidoPorProducto = inventarioDAO.kilosComprometidos();
    }

    /**
     * Muestra cuánto queda disponible del producto elegido: inventario menos
     * lo anotado en pedidos pendientes y lo ya cargado en este pedido (en kg;
     * lo pedido por unidades no se cuenta).
     */
    private void actualizarDisponibleItem() {
        lblDisponible.getStyleClass().remove("pd-texto-faltante");
        Producto p = buscador.getElegido();
        if (p == null) {
            lblDisponible.setText("—");
            lblDisponibleSub.setText(" ");
            return;
        }
        Double inventario = inventarioPorProducto.get(p.getId());
        if (inventario == null) {
            lblDisponible.setText("—");
            lblDisponibleSub.setText("Sin inventario cargado");
            return;
        }
        double enEstePedido = items.stream()
                .filter(i -> p.getId().equals(i.getProductoId()) && !i.isPorUnidades())
                .mapToDouble(DetallePedido::getKilos).sum();
        double disponible = inventario - comprometidoPorProducto.getOrDefault(p.getId(), 0.0) - enEstePedido;
        lblDisponible.setText(formatoKilos.format(disponible) + " kg");
        Double kilos = porUnidades() ? null : leerKilos();
        if (disponible <= 0 || (kilos != null && kilos > disponible)) {
            lblDisponible.getStyleClass().add("pd-texto-faltante");
            lblDisponibleSub.setText(kilos != null && kilos > disponible ? "No alcanza para este pedido" : "No queda disponible");
        } else {
            lblDisponibleSub.setText("de " + formatoKilos.format(inventario) + " kg en inventario");
        }
    }

    @FXML
    private void agregarProducto() {
        Producto p = buscador.getElegido();
        if (p == null) {
            avisar("Elegí un producto de la lista.");
            txtBuscarProducto.requestFocus();
            return;
        }

        if (porUnidades()) {
            Integer unidades = leerUnidades();
            if (unidades == null) {
                avisar("Ingresá la cantidad de unidades, un número entero (por ejemplo 3).");
                txtKilos.requestFocus();
                return;
            }
            // Si ya estaba por unidades, se suman
            DetallePedido existente = items.stream()
                    .filter(i -> i.isPorUnidades() && p.getId().equals(i.getProductoId()))
                    .findFirst().orElse(null);
            if (existente != null) {
                existente.setUnidades(existente.getUnidades() + unidades);
                tblItems.refresh();
            } else {
                items.add(DetallePedido.porUnidades(p, unidades));
            }
        } else {
            Double kilos = leerKilos();
            if (kilos == null) {
                avisar("Ingresá los kilos (por ejemplo 1,5).");
                txtKilos.requestFocus();
                return;
            }
            // Si ya estaba por kilos, se suman
            DetallePedido existente = items.stream()
                    .filter(i -> !i.isPorUnidades() && p.getId().equals(i.getProductoId()))
                    .findFirst().orElse(null);
            if (existente != null) {
                double total = existente.getKilos() + kilos;
                existente.setKilos(total);
                existente.setSubtotal(total * existente.getPrecioKilo());
                tblItems.refresh();
            } else {
                items.add(new DetallePedido(p, kilos));
            }
        }
        actualizarTotal();

        // Listo para el próximo producto (vuelve a kilos, lo más común)
        limpiarProductoElegido();
        txtBuscarProducto.requestFocus();
    }

    private void limpiarProductoElegido() {
        buscador.limpiar();
        txtKilos.clear();
        tglKilos.setSelected(true);
        lblPrecioElegido.setText(" ");
        lblEstimadoItem.setText("$ 0");
        actualizarDisponibleItem();
    }

    /** "1,5 kg" o "3 u." */
    private String cantidadTexto(DetallePedido d) {
        return d.isPorUnidades() ? d.getUnidades() + " u." : formatoKilos.format(d.getKilos()) + " kg";
    }

    private void configurarTablaItems() {
        tblItems.setItems(items);
        colItemCodigo.setCellValueFactory(c -> new SimpleStringProperty(String.valueOf(c.getValue().getCodigoProducto())));
        colItemProducto.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().getNombreProducto()));
        colItemKilos.setCellValueFactory(c -> new SimpleStringProperty(cantidadTexto(c.getValue())));
        colItemPrecio.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().isPorUnidades()
                ? "—" : "$ " + formatoMoneda.format(c.getValue().getPrecioKilo())));
        colItemSubtotal.setCellValueFactory(c -> new SimpleStringProperty(c.getValue().isPorUnidades()
                ? "Sin cotizar" : "$ " + formatoMoneda.format(c.getValue().getSubtotal())));

        colItemQuitar.setCellFactory(col -> new TableCell<>() {
            private final Button quitar = botonIcono(
                    "M9 3v1H4v2h1v13a2 2 0 0 0 2 2h10a2 2 0 0 0 2-2V6h1V4h-5V3H9zM7 6h10v13H7V6zm2 2v9h2V8H9zm4 0v9h2V8h-2z",
                    "ps-icon-btn-danger", "Quitar del pedido");

            {
                quitar.setOnAction(e -> {
                    DetallePedido item = getTableView().getItems().get(getIndex());
                    items.remove(item);
                    actualizarTotal();
                    actualizarDisponibleItem();
                });
                setAlignment(Pos.CENTER);
            }

            @Override
            protected void updateItem(Void v, boolean vacio) {
                super.updateItem(v, vacio);
                setGraphic(vacio ? null : quitar);
            }
        });
    }

    /**
     * Lee la seña: vacía es 0. Acepta "5000", "5.000", "5.000,50" o "$ 5000".
     * Devuelve null si no es un número válido (o es negativo).
     */
    private Double leerSena() {
        String texto = txtSena.getText() == null ? "" : txtSena.getText().replace("$", "").replace(" ", "").trim();
        if (texto.isEmpty()) {
            return 0.0;
        }
        if (texto.contains(",")) {
            texto = texto.replace(".", "").replace(',', '.');
        } else if (texto.matches("\\d{1,3}(\\.\\d{3})+")) {
            texto = texto.replace(".", "");
        }
        try {
            double valor = Double.parseDouble(texto);
            return valor >= 0 ? valor : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private double totalItems() {
        return items.stream().mapToDouble(DetallePedido::getSubtotal).sum();
    }

    private void actualizarTotal() {
        lblTotal.setText("$ " + formatoMoneda.format(totalItems()));
    }

    // ===================== REGISTRAR =====================

    @FXML
    private void registrarPedido() {
        String cliente = txtCliente.getText() == null ? "" : txtCliente.getText().trim();
        String telefono = txtTelefono.getText() == null ? "" : txtTelefono.getText().trim();
        LocalDate fecha = dpFecha.getValue();
        LocalTime hora = cmbHora.getValue();

        if (cliente.isEmpty()) {
            avisar("Ingresá el nombre del cliente.");
            txtCliente.requestFocus();
            return;
        }
        if (fecha == null) {
            avisar("Elegí la fecha del pedido.");
            dpFecha.requestFocus();
            return;
        }
        if (fecha.isBefore(LocalDate.now())) {
            avisar("La fecha del pedido no puede ser anterior a hoy.");
            dpFecha.requestFocus();
            return;
        }
        if (hora == null) {
            avisar("Elegí la hora de retiro.");
            cmbHora.requestFocus();
            return;
        }
        if (items.isEmpty()) {
            avisar("Agregá al menos un producto al pedido.");
            txtBuscarProducto.requestFocus();
            return;
        }
        Double sena = leerSena();
        if (sena == null) {
            avisar("La seña tiene que ser un número (por ejemplo 5000). Dejala vacía si no dejó seña.");
            txtSena.requestFocus();
            return;
        }

        Pedido pedido = new Pedido();
        pedido.setCliente(cliente);
        pedido.setTelefono(telefono.isEmpty() ? null : telefono);
        pedido.setSena(sena > 0 ? sena : null);
        pedido.setFecha(fecha);
        pedido.setTurno(turnoElegido());
        pedido.setHora(hora);
        String descripcion = txtDescripcion.getText() == null ? "" : txtDescripcion.getText().trim();
        pedido.setDescripcion(descripcion.isEmpty() ? null : descripcion);
        pedido.setTotalEstimado(totalItems());
        pedido.setEstado(Pedido.ESTADO_PENDIENTE);
        pedido.setFechaCreacion(LocalDateTime.now());
        for (DetallePedido item : items) {
            pedido.agregarItem(item);
        }

        if (!pedidoDAO.guardar(pedido)) {
            // Se sueltan los renglones para poder reintentar con el mismo formulario
            for (DetallePedido item : items) {
                item.setId(null);
                item.setPedido(null);
            }
            mostrar(Alert.AlertType.ERROR, "Error", "No se pudo registrar el pedido. Revisá la conexión con la base de datos.");
            return;
        }

        mostrar(Alert.AlertType.INFORMATION, "Pedido registrado",
                "Pedido de " + cliente + " para el " + fecha.format(FORMATO_FECHA) + " a las "
                + hora.format(FORMATO_HORA) + " hs.\nTotal estimado: $ " + formatoMoneda.format(pedido.getTotalEstimado())
                + (pedido.getSena() != null ? "\nSeña: $ " + formatoMoneda.format(pedido.getSena()) : ""));

        Long id = pedido.getId();
        limpiarFormulario();
        if (FILTRO_ENTREGADOS.equals(cmbFiltroPedidos.getValue())) {
            cmbFiltroPedidos.setValue(FILTRO_TODOS);
        }
        cargarDisponibilidad();
        cargarPedidos(id);
    }

    @FXML
    private void limpiarFormulario() {
        txtCliente.clear();
        txtTelefono.clear();
        dpFecha.setValue(LocalDate.now());
        cmbHora.setValue(null);
        items.clear();
        limpiarProductoElegido();
        txtDescripcion.clear();
        txtSena.clear();
        actualizarTotal();
        txtCliente.requestFocus();
    }

    // ===================== LISTA DE PEDIDOS =====================

    private void configurarListaPedidos() {
        lvPedidos.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Pedido p, boolean vacio) {
                super.updateItem(p, vacio);
                getStyleClass().remove("pd-pedido-entregado");
                if (vacio || p == null) {
                    setGraphic(null);
                    setText(null);
                    return;
                }
                Label titulo = new Label(capitalizar(p.getFecha().format(FORMATO_FECHA_CORTA)) + " · "
                        + p.getHora().format(FORMATO_HORA) + " · " + p.getCliente());
                titulo.getStyleClass().add("ps-item-name");
                StringBuilder detalle = new StringBuilder();
                if (tieneTelefono(p)) {
                    detalle.append("Tel ").append(p.getTelefono()).append(" · ");
                }
                detalle.append(p.getItems().size()).append(p.getItems().size() == 1 ? " producto" : " productos")
                        .append(" · $ ").append(formatoMoneda.format(p.getTotalEstimado() != null ? p.getTotalEstimado() : 0.0));
                if (p.getSena() != null && p.getSena() > 0) {
                    detalle.append(" · Seña $ ").append(formatoMoneda.format(p.getSena()));
                }
                Label sub = new Label(detalle.toString());
                sub.getStyleClass().add("ps-item-sub");
                VBox textos = new VBox(2, titulo, sub);
                HBox.setHgrow(textos, Priority.ALWAYS);

                Label chip = new Label(estadoVisible(p));
                chip.getStyleClass().add(p.isEntregado() ? "pd-chip-entregado"
                        : atrasado(p) ? "pd-chip-atrasado" : "pd-chip-pendiente");
                chip.setMinWidth(Region.USE_PREF_SIZE);

                Button imprimir = botonIcono(SVG_IMPRESORA, "ps-icon-btn", "Imprimir este pedido");
                imprimir.setOnAction(e -> imprimirEnSegundoPlano(imprimir, TicketPedido.construir(p)));

                HBox fila = new HBox(10, textos, chip, imprimir);
                fila.setAlignment(Pos.CENTER_LEFT);
                if (p.isEntregado()) {
                    getStyleClass().add("pd-pedido-entregado");
                }
                setText(null);
                setGraphic(fila);
            }
        });

        lvPedidos.getSelectionModel().selectedItemProperty().addListener((obs, a, p) -> mostrarDetalle(p));
    }

    /** Pendiente de un día que ya pasó. */
    private static boolean atrasado(Pedido p) {
        return !p.isEntregado() && p.getFecha() != null && p.getFecha().isBefore(LocalDate.now());
    }

    private static String estadoVisible(Pedido p) {
        if (p.isEntregado()) {
            return "Entregado";
        }
        if (p.getFecha() != null && p.getFecha().equals(LocalDate.now())) {
            return "Hoy";
        }
        return atrasado(p) ? "Atrasado" : "Pendiente";
    }

    /** Recarga todos los pedidos; si se pasa un id, lo deja seleccionado. */
    private void cargarPedidos(Long idSeleccionar) {
        todosLosPedidos = pedidoDAO.buscarTodos();
        aplicarFiltroPedidos(idSeleccionar);
    }

    private void aplicarFiltroPedidos(Long idSeleccionar) {
        String filtro = cmbFiltroPedidos.getValue();
        List<Pedido> visibles = todosLosPedidos.stream()
                .filter(p -> FILTRO_PENDIENTES.equals(filtro) ? !p.isEntregado()
                        : FILTRO_ENTREGADOS.equals(filtro) ? p.isEntregado() : true)
                .toList();
        lvPedidos.getItems().setAll(visibles);

        long pendientes = todosLosPedidos.stream().filter(p -> !p.isEntregado()).count();
        long paraHoy = todosLosPedidos.stream()
                .filter(p -> !p.isEntregado() && LocalDate.now().equals(p.getFecha())).count();
        lblResumenPedidos.setText(todosLosPedidos.size() + (todosLosPedidos.size() == 1 ? " pedido" : " pedidos")
                + " · " + pendientes + (pendientes == 1 ? " pendiente" : " pendientes")
                + " · " + paraHoy + " para hoy");
        btnImprimirTodos.setText("Imprimir todos (" + visibles.size() + ")");
        btnImprimirTodos.setDisable(visibles.isEmpty());

        seleccionarPedido(idSeleccionar);
    }

    private void seleccionarPedido(Long id) {
        if (id != null) {
            lvPedidos.getItems().stream()
                    .filter(p -> id.equals(p.getId()))
                    .findFirst()
                    .ifPresent(p -> {
                        lvPedidos.getSelectionModel().select(p);
                        lvPedidos.scrollTo(p);
                    });
        }
        mostrarDetalle(lvPedidos.getSelectionModel().getSelectedItem());
    }

    private void mostrarDetalle(Pedido p) {
        btnEntregado.setDisable(p == null);
        btnEliminar.setDisable(p == null);
        btnImprimir.setDisable(p == null);
        if (p == null) {
            lblDetallePedido.setText("Elegí un pedido para ver el detalle");
            btnEntregado.setText("Marcar entregado");
            return;
        }
        btnEntregado.setText(p.isEntregado() ? "Volver a pendiente" : "Marcar entregado");

        StringBuilder sb = new StringBuilder();
        sb.append(p.getCliente());
        if (tieneTelefono(p)) {
            sb.append(" · Tel ").append(p.getTelefono());
        }
        sb.append('\n');
        sb.append("Retira: ").append(p.getFecha().format(FORMATO_FECHA)).append(" a las ")
                .append(p.getHora().format(FORMATO_HORA)).append(" hs (turno ").append(p.getTurno()).append(")\n\n");
        for (DetallePedido d : p.getItems()) {
            sb.append("• ").append(d.getCodigoProducto()).append(" - ").append(d.getNombreProducto())
                    .append(": ").append(cantidadTexto(d));
            if (!d.isPorUnidades()) {
                sb.append("  ($ ").append(formatoMoneda.format(d.getSubtotal())).append(")");
            }
            sb.append("\n");
        }
        double total = p.getTotalEstimado() != null ? p.getTotalEstimado() : 0.0;
        sb.append("\nTotal estimado: $ ").append(formatoMoneda.format(total));
        if (p.getItems().stream().anyMatch(DetallePedido::isPorUnidades)) {
            sb.append("  (sin contar lo pedido por unidad)");
        }
        if (p.getSena() != null && p.getSena() > 0) {
            sb.append("\nSeña: $ ").append(formatoMoneda.format(p.getSena()))
                    .append("  ·  Resta aprox.: $ ").append(formatoMoneda.format(Math.max(0, total - p.getSena())));
        }
        if (p.getDescripcion() != null && !p.getDescripcion().isBlank()) {
            sb.append("\n\nDescripción: ").append(p.getDescripcion());
        }
        lblDetallePedido.setText(sb.toString());
    }

    @FXML
    private void alternarEntregado() {
        Pedido p = lvPedidos.getSelectionModel().getSelectedItem();
        if (p == null) {
            return;
        }
        String nuevo = p.isEntregado() ? Pedido.ESTADO_PENDIENTE : Pedido.ESTADO_ENTREGADO;
        if (pedidoDAO.cambiarEstado(p.getId(), nuevo)) {
            cargarDisponibilidad();
            actualizarDisponibleItem();
            cargarPedidos(p.getId());
        } else {
            mostrar(Alert.AlertType.ERROR, "Error", "No se pudo actualizar el pedido.");
        }
    }

    @FXML
    private void eliminarPedido() {
        Pedido p = lvPedidos.getSelectionModel().getSelectedItem();
        if (p == null) {
            return;
        }
        if (!confirmar("Eliminar pedido", "¿Eliminar el pedido de " + p.getCliente() + " del "
                + p.getFecha().format(FORMATO_FECHA) + " a las " + p.getHora().format(FORMATO_HORA) + " hs?")) {
            return;
        }
        if (pedidoDAO.eliminar(p.getId())) {
            cargarDisponibilidad();
            actualizarDisponibleItem();
            cargarPedidos(null);
        } else {
            mostrar(Alert.AlertType.ERROR, "Error", "No se pudo eliminar el pedido.");
        }
    }

    // ===================== IMPRESIÓN =====================

    @FXML
    private void imprimirPedido() {
        Pedido p = lvPedidos.getSelectionModel().getSelectedItem();
        if (p != null) {
            imprimirEnSegundoPlano(btnImprimir, TicketPedido.construir(p));
        }
    }

    /** Imprime los pedidos que se ven en la lista (según el filtro), uno detrás del otro. */
    @FXML
    private void imprimirTodos() {
        List<Pedido> visibles = new ArrayList<>(lvPedidos.getItems());
        if (visibles.isEmpty()) {
            return;
        }
        if (!confirmar("Imprimir pedidos", "Se van a imprimir " + visibles.size()
                + (visibles.size() == 1 ? " pedido." : " pedidos.") + " ¿Continuar?")) {
            return;
        }
        imprimirEnSegundoPlano(btnImprimirTodos, TicketPedido.construir(visibles));
    }

    /**
     * Manda el ticket a la impresora en un hilo aparte (el spooler puede
     * tardar) y deshabilita el botón mientras tanto, para no imprimir dos veces.
     */
    private void imprimirEnSegundoPlano(Node boton, String contenido) {
        if (boton != null) {
            boton.setDisable(true);
        }
        Thread hilo = new Thread(() -> {
            try {
                PrintTicket.print(contenido);
            } finally {
                if (boton != null) {
                    Platform.runLater(() -> boton.setDisable(false));
                }
            }
        }, "imprimir-pedido");
        hilo.setDaemon(true);
        hilo.start();
    }

    // ===================== UTILIDADES =====================

    private static boolean tieneTelefono(Pedido p) {
        return p.getTelefono() != null && !p.getTelefono().isBlank();
    }

    private static String capitalizar(String s) {
        return s == null || s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    static Button botonIcono(String svg, String estilo, String tooltip) {
        SVGPath icono = new SVGPath();
        icono.setContent(svg);
        icono.setScaleX(0.7);
        icono.setScaleY(0.7);
        icono.getStyleClass().add("ps-icon");
        Button b = new Button();
        b.setGraphic(icono);
        b.getStyleClass().add(estilo);
        b.setTooltip(new Tooltip(tooltip));
        return b;
    }

    private boolean confirmar(String titulo, String mensaje) {
        Alert alerta = new Alert(Alert.AlertType.CONFIRMATION);
        DialogoUtil.aplicarEstilo(alerta);
        alerta.setTitle(titulo);
        alerta.setHeaderText(null);
        alerta.setContentText(mensaje);
        return alerta.showAndWait().orElse(ButtonType.CANCEL) == ButtonType.OK;
    }

    private void avisar(String mensaje) {
        mostrar(Alert.AlertType.WARNING, "Pedidos", mensaje);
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
