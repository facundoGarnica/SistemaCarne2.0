/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/javafx/FXMLController.java to edit this template
 */
package controller;

import Util.ComprobanteVenta;
import Util.ConfiguracionApp;
import Util.DialogoUtil;
import dao.ExportacionArcaDAO;
import dao.VentaDAO;
import dao.DetalleVentaDAO;
import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.net.URL;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.ResourceBundle;
import javafx.application.Platform;
import javafx.beans.property.SimpleObjectProperty;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.geometry.Pos;
import javafx.scene.Node;
import javafx.scene.control.Alert;
import javafx.scene.control.Button;
import javafx.scene.control.ButtonType;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.Label;
import javafx.scene.control.TableCell;
import javafx.scene.control.TableColumn;
import javafx.scene.control.TableView;
import javafx.scene.control.TextInputDialog;
import javafx.scene.control.ToggleButton;
import javafx.scene.control.ToggleGroup;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.control.ButtonBar;
import javafx.scene.control.Dialog;
import javafx.stage.DirectoryChooser;
import javafx.stage.FileChooser;
import model.DetalleVenta;
import model.ExportacionArca;
import model.ExportarExcel;
import model.PrintTicket;
import model.Venta;

/**
 * FXML Controller class
 *
 * @author garca
 */
public class HistorialVentasController implements Initializable {

    private static final String PASSWORD_ADMIN = "2808";
    private static final Locale LOCALE_AR = new Locale("es", "AR");
    private static final DateTimeFormatter FORMATO_FECHA = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter FORMATO_HORA = DateTimeFormatter.ofPattern("HH:mm");
    private static final DateTimeFormatter FORMATO_DIA_MES = DateTimeFormatter.ofPattern("dd/MM");
    private static final DateTimeFormatter FORMATO_DIA_LARGO = DateTimeFormatter.ofPattern("EEEE d 'de' MMMM", LOCALE_AR);
    private static final DateTimeFormatter FORMATO_MES = DateTimeFormatter.ofPattern("MMMM yyyy", LOCALE_AR);

    private static final String TODOS_LOS_PAGOS = "Todos los pagos";

    private final DecimalFormat formatoMoneda = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(LOCALE_AR));
    private final DecimalFormat formatoPeso = new DecimalFormat("#,##0.###", DecimalFormatSymbols.getInstance(LOCALE_AR));

    private VentaDAO ventaDao;
    private DetalleVentaDAO detalleVentaDao;
    private ExportacionArcaDAO exportacionArcaDao;

    /** Clave de config.properties con la carpeta (de Google Drive) donde se guardan los Excel para ARCA. */
    private static final String CLAVE_CARPETA_ARCA = "arca.carpeta";

    /** Ventas del período cargado (sin filtrar por medio de pago). */
    private ObservableList<Venta> observableVentas = FXCollections.observableArrayList();
    /** Ventas visibles en la tabla (filtradas por medio de pago). */
    private FilteredList<Venta> ventasFiltradas;

    /** Período actualmente mostrado en pantalla. */
    private LocalDate periodoDesde = LocalDate.now();
    private LocalDate periodoHasta = LocalDate.now();

    @FXML
    private Label lblPeriodo;
    @FXML
    private ToggleGroup grupoPeriodo;
    @FXML
    private ToggleButton tglHoy;
    @FXML
    private ToggleButton tglRango;
    @FXML
    private HBox boxRango;
    @FXML
    private DatePicker datePickerDesde;
    @FXML
    private DatePicker datePickerHasta;
    @FXML
    private ComboBox<String> cbxMedioPago;

    @FXML
    private Label lblArcaPendientes;
    @FXML
    private Label lblArcaUltima;
    @FXML
    private Button btnExportarArca;

    @FXML
    private Label lblTotalVendido;
    @FXML
    private Label lblCantidadVentas;
    @FXML
    private Label lblEfectivo;
    @FXML
    private Label lblVirtual;

    // Tabla de Ventas
    @FXML
    private TableView<Venta> tlbVerVentas;
    @FXML
    private TableColumn<Venta, LocalDateTime> colHora;
    @FXML
    private TableColumn<Venta, Venta> colMedioPago;
    @FXML
    private TableColumn<Venta, Double> colTotal;

    // Panel de detalle
    @FXML
    private Label lblSinSeleccion;
    @FXML
    private VBox panelDetalle;
    @FXML
    private Label lblVentaNumero;
    @FXML
    private Label lblVentaPago;
    @FXML
    private Label lblVentaFecha;
    @FXML
    private VBox boxItems;
    @FXML
    private Label lblVentaTotal;
    @FXML
    private Button btnEliminar;
    @FXML
    private Button btnImprimir;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        ventaDao = new VentaDAO();
        detalleVentaDao = new DetalleVentaDAO();
        exportacionArcaDao = new ExportacionArcaDAO();

        ventasFiltradas = new FilteredList<>(observableVentas, v -> true);
        tlbVerVentas.setItems(ventasFiltradas);

        configurarFiltros();
        configurarColumnasVentas();
        configurarSeleccionVenta();

        // Por defecto se muestran las ventas del día
        buscarVentasDeHoy();
        actualizarEstadoArca();
    }

    private void configurarFiltros() {
        // Siempre tiene que quedar un período elegido: no se permite "des-seleccionar" la pill activa
        grupoPeriodo.selectedToggleProperty().addListener((obs, anterior, nuevo) -> {
            if (nuevo == null && anterior != null) {
                anterior.setSelected(true);
            }
            boolean esRango = grupoPeriodo.getSelectedToggle() == tglRango;
            boxRango.setVisible(esRango);
            boxRango.setManaged(esRango);
        });

        cbxMedioPago.setItems(FXCollections.observableArrayList(TODOS_LOS_PAGOS, "Efectivo", "Virtual"));
        cbxMedioPago.getSelectionModel().select(TODOS_LOS_PAGOS);
        cbxMedioPago.valueProperty().addListener((obs, anterior, nuevo) -> aplicarFiltroMedioPago());
    }

    private void configurarColumnasVentas() {
        colHora.setCellValueFactory(cellData -> new SimpleObjectProperty<>(cellData.getValue().getFecha()));
        colMedioPago.setCellValueFactory(cellData -> new SimpleObjectProperty<>(cellData.getValue()));
        colTotal.setCellValueFactory(cellData -> new SimpleObjectProperty<>(cellData.getValue().getTotal()));

        colHora.setCellFactory(column -> new TableCell<Venta, LocalDateTime>() {
            @Override
            protected void updateItem(LocalDateTime item, boolean empty) {
                super.updateItem(item, empty);
                if (empty || item == null) {
                    setText(null);
                } else if (esPeriodoDeUnDia()) {
                    setText(item.format(FORMATO_HORA));
                } else {
                    setText(item.format(FORMATO_DIA_MES) + "  " + item.format(FORMATO_HORA));
                }
            }
        });

        // Pago: chip con el medio + cantidad de productos
        colMedioPago.setCellFactory(column -> new TableCell<Venta, Venta>() {
            private final Label chip = new Label();
            private final Label productos = new Label();
            private final Label arca = new Label("✓ ARCA");
            private final HBox contenido = new HBox(10, chip, productos, arca);

            {
                chip.getStyleClass().add("hv-chip");
                productos.getStyleClass().add("hv-muted");
                arca.getStyleClass().add("hv-arca-ok");
                arca.managedProperty().bind(arca.visibleProperty());
                contenido.setAlignment(Pos.CENTER_LEFT);
            }

            @Override
            protected void updateItem(Venta venta, boolean empty) {
                super.updateItem(venta, empty);
                setText(null);
                if (empty || venta == null) {
                    setGraphic(null);
                    return;
                }
                String medio = venta.getMedioPago() == null || venta.getMedioPago().isBlank() ? "---" : venta.getMedioPago();
                chip.setText(medio);
                int cantidad = venta.getDetalleVentas() == null ? 0 : venta.getDetalleVentas().size();
                productos.setText(cantidad + " prod.");
                // Marca las ventas ya exportadas para ARCA (las de la marca inicial también)
                arca.setVisible(venta.getExportacionArca() != null);
                setGraphic(contenido);
            }
        });

        colTotal.setCellFactory(column -> new TableCell<Venta, Double>() {
            @Override
            protected void updateItem(Double item, boolean empty) {
                super.updateItem(item, empty);
                setText(empty || item == null ? null : moneda(item));
            }
        });
    }

    private void configurarSeleccionVenta() {
        tlbVerVentas.getSelectionModel().selectedItemProperty().addListener((obs, anterior, nueva) -> {
            if (nueva != null) {
                mostrarDetalleVenta(nueva);
            } else {
                limpiarDetalle();
            }
        });
    }

    private void mostrarDetalleVenta(Venta venta) {
        List<DetalleVenta> detalles;
        try {
            detalles = detalleVentaDao.buscarPorVenta(venta);
        } catch (Exception e) {
            e.printStackTrace();
            mostrarError("Error", "No se pudieron cargar los productos de la venta seleccionada.");
            limpiarDetalle();
            return;
        }

        lblVentaNumero.setText("Venta #" + String.format("%04d", venta.getId()));
        lblVentaPago.setText(venta.getMedioPago() == null ? "---"
                : venta.esMixto()
                        ? "Mixto · Efectivo " + moneda(venta.montoEnEfectivo()) + " + QR " + moneda(venta.montoEnVirtual())
                        : venta.getMedioPago());
        lblVentaFecha.setText(venta.getFecha() == null ? ""
                : venta.getFecha().format(FORMATO_DIA_MES) + " · " + venta.getFecha().format(FORMATO_HORA));
        lblVentaTotal.setText(moneda(venta.getTotal()));

        boxItems.getChildren().clear();
        for (DetalleVenta detalle : detalles) {
            boxItems.getChildren().add(crearFilaItem(detalle));
        }

        lblSinSeleccion.setVisible(false);
        panelDetalle.setVisible(true);
    }

    private Node crearFilaItem(DetalleVenta detalle) {
        double peso = detalle.getPeso() == null ? 0.0 : detalle.getPeso();
        double precio = detalle.getPrecio() == null ? 0.0 : detalle.getPrecio();

        Label nombre = new Label(detalle.getProducto() != null ? detalle.getProducto().getNombre() : "Producto");
        nombre.getStyleClass().add("hv-item-name");
        nombre.setWrapText(true);

        Label calculo = new Label(formatoPeso.format(peso) + " kg × " + moneda(precio));
        calculo.getStyleClass().add("hv-item-sub");

        VBox textos = new VBox(1, nombre, calculo);
        HBox.setHgrow(textos, Priority.ALWAYS);

        Label total = new Label(moneda(Math.round(precio * peso)));
        total.getStyleClass().add("hv-item-total");
        total.setMinWidth(Region.USE_PREF_SIZE);

        HBox fila = new HBox(12, textos, total);
        fila.setAlignment(Pos.TOP_LEFT);
        return fila;
    }

    private void limpiarDetalle() {
        boxItems.getChildren().clear();
        panelDetalle.setVisible(false);
        lblSinSeleccion.setVisible(true);
    }

    /**
     * Punto único por el que pasan todas las búsquedas: carga las ventas del
     * período, limpia la selección/detalle y recalcula estadísticas.
     */
    private void mostrarVentas(List<Venta> ventas, LocalDate desde, LocalDate hasta) {
        periodoDesde = desde;
        periodoHasta = hasta;
        actualizarSubtitulo();

        colHora.setText(esPeriodoDeUnDia() ? "Hora" : "Fecha");
        observableVentas.setAll(ventas);
        tlbVerVentas.getSelectionModel().clearSelection();
        tlbVerVentas.refresh();
        limpiarDetalle();
        actualizarEstadisticas();
    }

    private void aplicarFiltroMedioPago() {
        String medio = cbxMedioPago.getValue();
        tlbVerVentas.getSelectionModel().clearSelection();
        if (medio == null || TODOS_LOS_PAGOS.equals(medio)) {
            ventasFiltradas.setPredicate(v -> true);
        } else if ("Efectivo".equals(medio)) {
            // Los pagos mixtos aparecen en los dos filtros (tienen una parte de cada uno)
            ventasFiltradas.setPredicate(v -> esEfectivo(v) || v.esMixto());
        } else {
            ventasFiltradas.setPredicate(v -> !esEfectivo(v));
        }
        actualizarEstadisticas();
    }

    private boolean esEfectivo(Venta venta) {
        return venta.getMedioPago() != null && venta.getMedioPago().equalsIgnoreCase("Efectivo");
    }

    private boolean esPeriodoDeUnDia() {
        return periodoDesde != null && periodoDesde.equals(periodoHasta);
    }

    private void actualizarSubtitulo() {
        LocalDate hoy = LocalDate.now();
        String texto;
        if (esPeriodoDeUnDia()) {
            texto = capitalizar(periodoDesde.format(FORMATO_DIA_LARGO));
            if (periodoDesde.getYear() != hoy.getYear()) {
                texto += " de " + periodoDesde.getYear();
            }
        } else if (periodoDesde.getDayOfMonth() == 1
                && periodoDesde.getMonth() == periodoHasta.getMonth()
                && periodoDesde.getYear() == periodoHasta.getYear()
                && (periodoHasta.equals(hoy) || periodoHasta.equals(periodoDesde.withDayOfMonth(periodoDesde.lengthOfMonth())))) {
            texto = capitalizar(periodoDesde.format(FORMATO_MES));
        } else {
            texto = "Del " + periodoDesde.format(FORMATO_FECHA) + " al " + periodoHasta.format(FORMATO_FECHA);
        }
        lblPeriodo.setText(texto);
    }

    private String capitalizar(String texto) {
        return texto.isEmpty() ? texto : Character.toUpperCase(texto.charAt(0)) + texto.substring(1);
    }

    private String moneda(double valor) {
        return "$" + formatoMoneda.format(valor);
    }

    @FXML
    public void buscarVentasDeHoy() {
        grupoPeriodo.selectToggle(tglHoy);
        LocalDate hoy = LocalDate.now();
        mostrarVentas(ventaDao.buscarVentasDeHoy(), hoy, hoy);
    }

    @FXML
    public void buscarVentasDeAyer() {
        LocalDate ayer = LocalDate.now().minusDays(1);
        mostrarVentas(ventaDao.buscarVentasPorFecha(ayer, ayer), ayer, ayer);
    }

    @FXML
    public void buscarVentasDeLaSemana() {
        LocalDate desde = LocalDate.now().with(DayOfWeek.MONDAY);
        LocalDate hasta = LocalDate.now();
        mostrarVentas(ventaDao.buscarVentasPorFecha(desde, hasta), desde, hasta);
    }

    @FXML
    public void buscarVentasDelMes() {
        LocalDate desde = LocalDate.now().withDayOfMonth(1);
        LocalDate hasta = LocalDate.now();
        mostrarVentas(ventaDao.buscarVentasPorFecha(desde, hasta), desde, hasta);
    }

    @FXML
    public void mostrarSelectorRango() {
        // Precarga el período actual para que sea fácil ajustarlo
        if (datePickerDesde.getValue() == null) {
            datePickerDesde.setValue(periodoDesde);
        }
        if (datePickerHasta.getValue() == null) {
            datePickerHasta.setValue(periodoHasta);
        }
        datePickerDesde.requestFocus();
    }

    @FXML
    public void buscarVentasPorFiltro() {
        LocalDate fechaDesde = datePickerDesde.getValue();
        LocalDate fechaHasta = datePickerHasta.getValue();

        if (fechaDesde == null || fechaHasta == null) {
            mostrarAdvertencia("Faltan fechas", "Seleccioná las fechas 'Desde' y 'Hasta' para buscar en un rango.");
            return;
        }

        if (fechaDesde.isAfter(fechaHasta)) {
            mostrarAdvertencia("Rango inválido", "La fecha 'Desde' no puede ser posterior a la fecha 'Hasta'.");
            return;
        }

        mostrarVentas(ventaDao.buscarVentasPorFecha(fechaDesde, fechaHasta), fechaDesde, fechaHasta);
    }

    @FXML
    public void eliminarVentaSeleccionada() {
        Venta ventaSeleccionada = tlbVerVentas.getSelectionModel().getSelectedItem();
        if (ventaSeleccionada == null) {
            return;
        }

        if (!validarPasswordAdmin()) {
            mostrarError("Acceso denegado", "Contraseña incorrecta.");
            return;
        }

        Alert confirmacion = new Alert(Alert.AlertType.CONFIRMATION);
        DialogoUtil.aplicarEstilo(confirmacion);
        confirmacion.setTitle("Confirmación de eliminación");
        confirmacion.setHeaderText("¿Eliminar esta venta?");
        confirmacion.setContentText("Se eliminará la venta del " + ventaSeleccionada.getFecha().format(FORMATO_FECHA)
                + " por " + moneda(ventaSeleccionada.getTotal())
                + " y se restaurará el stock de los productos vendidos. Esta acción no se puede deshacer."
                + avisoYaExportada(ventaSeleccionada));

        Optional<ButtonType> resultado = confirmacion.showAndWait();
        if (resultado.isEmpty() || resultado.get() != ButtonType.OK) {
            return;
        }

        try {
            ventaDao.eliminarVenta(ventaSeleccionada.getId());

            // Sacamos la venta de la lista ya cargada en memoria: no hace falta
            // volver a consultar la base de datos para refrescar la tabla.
            observableVentas.remove(ventaSeleccionada);
            tlbVerVentas.getSelectionModel().clearSelection();
            limpiarDetalle();
            actualizarEstadisticas();

        } catch (Exception e) {
            e.printStackTrace();
            mostrarError("Error al eliminar", "No se pudo eliminar la venta seleccionada.\n\n" + e.getMessage());
        }
    }

    @FXML
    public void editarVentaSeleccionada() {
        Venta ventaSeleccionada = tlbVerVentas.getSelectionModel().getSelectedItem();
        if (ventaSeleccionada == null) {
            return;
        }
        if (!validarPasswordAdmin()) {
            mostrarError("Acceso denegado", "Contraseña incorrecta.");
            return;
        }
        if (!avisoYaExportada(ventaSeleccionada).isEmpty()
                && !confirmar("Venta ya exportada", "¿Editar igual?", avisoYaExportada(ventaSeleccionada).trim())) {
            return;
        }
        List<DetalleVenta> detalles;
        try {
            detalles = detalleVentaDao.buscarPorVenta(ventaSeleccionada);
        } catch (Exception e) {
            e.printStackTrace();
            mostrarError("Error", "No se pudieron cargar los productos de la venta.");
            return;
        }
        Long id = ventaSeleccionada.getId();
        if (!EditarVentaDialogo.mostrar(tlbVerVentas.getScene().getWindow(), ventaSeleccionada, detalles)) {
            return;
        }

        // Recargar el período y volver a seleccionar la venta editada
        mostrarVentas(ventaDao.buscarVentasPorFecha(periodoDesde, periodoHasta), periodoDesde, periodoHasta);
        for (Venta v : ventasFiltradas) {
            if (id.equals(v.getId())) {
                tlbVerVentas.getSelectionModel().select(v);
                tlbVerVentas.scrollTo(v);
                break;
            }
        }
    }

    @FXML
    private void btnImprimirVenta() {
        imprimirVentaSeleccionada();
    }

    public void imprimirVentaSeleccionada() {
        Venta ventaSeleccionada = tlbVerVentas.getSelectionModel().getSelectedItem();
        if (ventaSeleccionada == null) {
            return;
        }

        try {
            List<DetalleVenta> detalles = detalleVentaDao.buscarPorVenta(ventaSeleccionada);

            imprimirEnSegundoPlano(btnImprimir, ComprobanteVenta.construir(ventaSeleccionada, detalles));

        } catch (Exception e) {
            e.printStackTrace();
            mostrarError("Error al imprimir", "No se pudo imprimir el ticket de la venta seleccionada.");
        }
    }

    /**
     * Envía un ticket a la impresora en un hilo aparte y deshabilita el botón
     * que disparó la impresión mientras dura el trabajo. El envío a la
     * impresora (job.print) puede bloquear varios segundos o minutos según el
     * spooler; hacerlo en el hilo de JavaFX congela la UI y hace que los
     * clicks repetidos del usuario, al no ver respuesta, queden encolados y
     * se disparen todos juntos apenas el hilo de UI se libera, imprimiendo el
     * ticket varias veces.
     */
    private void imprimirEnSegundoPlano(Node boton, String contenido) {
        if (boton != null) {
            boton.setDisable(true);
        }
        Thread hiloImpresion = new Thread(() -> {
            try {
                PrintTicket.print(contenido);
            } finally {
                if (boton != null) {
                    Platform.runLater(() -> boton.setDisable(false));
                }
            }
        });
        hiloImpresion.setDaemon(true);
        hiloImpresion.start();
    }

    @FXML
    public void exportarVentasExcel() {
        // Exporta TODAS las ventas del período elegido en pantalla: efectivo,
        // virtuales y mixtas (sin filtrar por medio de pago, para no perder ninguna)
        LocalDate fechaDesde = periodoDesde;
        LocalDate fechaHasta = periodoHasta;

        try {
            List<Venta> ventas = ventaDao.buscarVentasPorFecha(fechaDesde, fechaHasta);

            if (ventas == null || ventas.isEmpty()) {
                mostrarAdvertencia("Sin resultados", "No existen ventas en ese rango de fechas.");
                return;
            }

            if (!confirmarSiYaExportadas(ventas)) {
                return;
            }

            FileChooser fileChooser = new FileChooser();
            fileChooser.setTitle("Guardar reporte de ventas");
            fileChooser.getExtensionFilters().add(
                    new FileChooser.ExtensionFilter("Excel (*.xlsx)", "*.xlsx")
            );
            // Nombre simple: "ventas 1-12 al 10-12" (o "ventas 22-12" si es un solo día)
            DateTimeFormatter diaMes = DateTimeFormatter.ofPattern("d-M");
            String nombre = fechaDesde.equals(fechaHasta)
                    ? "ventas " + fechaDesde.format(diaMes)
                    : "ventas " + fechaDesde.format(diaMes) + " al " + fechaHasta.format(diaMes);
            fileChooser.setInitialFileName(nombre + ".xlsx");

            File archivo = fileChooser.showSaveDialog(tlbVerVentas.getScene().getWindow());

            if (archivo != null) {
                ExportarExcel.exportarVentas(ventas, archivo.getAbsolutePath());
                mostrarInformacion("Exportado", "Se exportaron " + ventas.size() + " ventas a:\n" + archivo.getName());
            }

        } catch (Exception e) {
            e.printStackTrace();
            mostrarError("Error al exportar", "No se pudo generar el archivo Excel.\n\n" + e.getMessage());
        }
    }

    // =====================================================================
    //  EXPORTACIÓN PARA ARCA
    //  Junta las ventas que todavía no se exportaron, las guarda en un Excel
    //  dentro de una carpeta de Google Drive (sincronizada con Drive para
    //  escritorio) y las marca como exportadas.
    // =====================================================================

    private static final DateTimeFormatter FORMATO_ARCA = DateTimeFormatter.ofPattern("EEE dd/MM HH:mm", LOCALE_AR);

    /** Actualiza el aviso del encabezado: ventas pendientes y última exportación. */
    private void actualizarEstadoArca() {
        try {
            long pendientes = exportacionArcaDao.contarPendientes();
            ExportacionArca ultima = exportacionArcaDao.ultimaExportacion();

            lblArcaPendientes.getStyleClass().remove("hv-arca-al-dia");
            if (exportacionArcaDao.esPrimeraVez()) {
                lblArcaPendientes.setText("ARCA: sin exportaciones todavía");
            } else if (pendientes == 0) {
                lblArcaPendientes.setText("ARCA: todo exportado ✓");
                lblArcaPendientes.getStyleClass().add("hv-arca-al-dia");
            } else {
                lblArcaPendientes.setText("ARCA: " + pendientes + (pendientes == 1 ? " venta pendiente" : " ventas pendientes"));
            }
            lblArcaUltima.setText(ultima == null ? ""
                    : "Última exportación: " + ultima.getFecha().format(FORMATO_ARCA)
                    + " (" + ultima.getCantidad() + " ventas)");
        } catch (Exception e) {
            e.printStackTrace();
            lblArcaPendientes.setText("ARCA: no se pudo consultar");
            lblArcaUltima.setText("");
        }
    }

    @FXML
    public void exportarParaArca() {
        try {
            if (exportacionArcaDao.esPrimeraVez() && !configurarPrimeraVez()) {
                return;
            }

            List<Venta> pendientes = exportacionArcaDao.buscarPendientes();
            if (pendientes.isEmpty()) {
                mostrarInformacion("Nada para exportar", "No hay ventas nuevas desde la última exportación.\n\n"
                        + "Si necesitás volver a sacar ventas que ya se exportaron, elegí el período en pantalla "
                        + "y usá Más > Exportar el período en pantalla.");
                actualizarEstadoArca();
                return;
            }

            Path carpeta = obtenerCarpetaArca(false);
            if (carpeta == null) {
                return;
            }

            double total = 0.0;
            List<Long> ids = new ArrayList<>();
            LocalDate primera = null;
            LocalDate ultimaFecha = null;
            for (Venta v : pendientes) {
                total += v.getTotal() != null ? v.getTotal() : 0.0;
                ids.add(v.getId());
                if (v.getFecha() != null) {
                    LocalDate d = v.getFecha().toLocalDate();
                    primera = primera == null || d.isBefore(primera) ? d : primera;
                    ultimaFecha = ultimaFecha == null || d.isAfter(ultimaFecha) ? d : ultimaFecha;
                }
            }
            if (primera == null) {
                primera = ultimaFecha = LocalDate.now();
            }
            Path archivo = archivoLibre(carpeta, nombreArchivo(primera, ultimaFecha));

            // Primero el archivo; si falla, no se marca nada
            ExportarExcel.exportarVentas(pendientes, archivo.toString());
            try {
                exportacionArcaDao.registrarExportacion(ids, archivo.toString(), total);
            } catch (RuntimeException e) {
                // No quedó marcado: se borra el Excel para no subir algo que el sistema da por pendiente
                Files.deleteIfExists(archivo);
                throw e;
            }

            actualizarEstadoArca();
            tlbVerVentas.refresh();
            recargarPeriodo();

            mostrarInformacion("Exportado para ARCA",
                    "Se exportaron " + pendientes.size() + " ventas por " + moneda(total) + ".\n\n"
                    + "Archivo: " + archivo.getFileName() + "\n"
                    + "Carpeta: " + carpeta + "\n\n"
                    + "Las ventas quedaron marcadas como exportadas. Si algo salió mal, "
                    + "usá Más > Deshacer última exportación.");

        } catch (Exception e) {
            e.printStackTrace();
            mostrarError("Error al exportar", "No se pudo exportar para ARCA. No se marcó ninguna venta.\n\n" + e.getMessage());
        }
    }

    /**
     * Primera vez: pregunta desde qué día hay ventas sin subir, para que la
     * primera exportación no traiga todo el historial.
     */
    private boolean configurarPrimeraVez() {
        Dialog<ButtonType> dialogo = new Dialog<>();
        DialogoUtil.aplicarEstilo(dialogo);
        dialogo.setTitle("Primera exportación para ARCA");
        dialogo.setHeaderText("¿Desde qué día hay ventas que todavía no subiste a ARCA?");

        DatePicker desde = new DatePicker(LocalDate.now());
        Label explicacion = new Label("Las ventas anteriores a ese día se marcan como ya subidas "
                + "y no van a salir en el Excel.");
        explicacion.setWrapText(true);
        explicacion.setMaxWidth(420);
        VBox contenido = new VBox(12, explicacion, desde);
        dialogo.getDialogPane().setContent(contenido);
        ButtonType continuar = new ButtonType("Continuar", ButtonBar.ButtonData.OK_DONE);
        dialogo.getDialogPane().getButtonTypes().addAll(continuar, ButtonType.CANCEL);

        Optional<ButtonType> r = dialogo.showAndWait();
        if (r.isEmpty() || r.get() != continuar || desde.getValue() == null) {
            return false;
        }
        exportacionArcaDao.registrarInicio(desde.getValue());
        return true;
    }

    /** "ventas 1-12 al 10-12" (o "ventas 22-12" si es un solo día). */
    private String nombreArchivo(LocalDate desde, LocalDate hasta) {
        DateTimeFormatter diaMes = DateTimeFormatter.ofPattern("d-M");
        return desde.equals(hasta)
                ? "ventas " + desde.format(diaMes)
                : "ventas " + desde.format(diaMes) + " al " + hasta.format(diaMes);
    }

    /** Si ya hay un archivo con ese nombre, agrega " (2)", " (3)"... para no pisarlo. */
    private Path archivoLibre(Path carpeta, String nombre) {
        Path archivo = carpeta.resolve(nombre + ".xlsx");
        for (int i = 2; Files.exists(archivo); i++) {
            archivo = carpeta.resolve(nombre + " (" + i + ").xlsx");
        }
        return archivo;
    }

    /**
     * Carpeta donde se guardan los Excel. La primera vez (o si se pide
     * cambiarla, o si ya no existe) se elige y se guarda en config.properties.
     */
    private Path obtenerCarpetaArca(boolean forzarEleccion) {
        String guardada = ConfiguracionApp.valor(CLAVE_CARPETA_ARCA);
        if (!forzarEleccion && guardada != null) {
            Path p = Paths.get(guardada);
            if (Files.isDirectory(p)) {
                return p;
            }
            mostrarAdvertencia("Carpeta no encontrada",
                    "No se encuentra la carpeta para los Excel de ARCA:\n" + guardada + "\n\n"
                    + "Si es de Google Drive, revisá que Drive para escritorio esté abierto. "
                    + "Si no, elegí otra carpeta.");
        }

        // Propuesta automática: Google Drive para escritorio > Mi unidad > Ventas ARCA
        Path unidadDrive = buscarGoogleDrive();
        if (!forzarEleccion && guardada == null && unidadDrive != null) {
            Path propuesta = unidadDrive.resolve("Ventas ARCA");
            if (confirmar("Carpeta para los Excel", "¿Guardar los Excel en Google Drive?",
                    "Se van a guardar en:\n" + propuesta + "\n\nAsí te aparecen solos en tu otra PC.")) {
                try {
                    Files.createDirectories(propuesta);
                    guardarCarpetaArca(propuesta);
                    return propuesta;
                } catch (Exception e) {
                    e.printStackTrace();
                    mostrarError("Error", "No se pudo crear la carpeta:\n" + propuesta + "\n\n" + e.getMessage());
                }
            }
        }

        if (guardada == null && unidadDrive == null && !forzarEleccion) {
            mostrarInformacion("Elegí la carpeta",
                    "No encontré Google Drive en esta PC. Para que los Excel te lleguen solos a tu otra PC, "
                    + "instalá \"Google Drive para escritorio\" y elegí una carpeta dentro de \"Mi unidad\".\n\n"
                    + "Mientras tanto podés elegir cualquier carpeta.");
        }

        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Elegí la carpeta donde guardar los Excel para ARCA");
        File inicial = guardada != null && Files.isDirectory(Paths.get(guardada)) ? new File(guardada)
                : unidadDrive != null ? unidadDrive.toFile() : null;
        if (inicial != null) {
            chooser.setInitialDirectory(inicial);
        }
        File elegida = chooser.showDialog(tlbVerVentas.getScene().getWindow());
        if (elegida == null) {
            return null;
        }
        Path carpeta = elegida.toPath();
        guardarCarpetaArca(carpeta);
        return carpeta;
    }

    private void guardarCarpetaArca(Path carpeta) {
        try {
            ConfiguracionApp.guardarValor(CLAVE_CARPETA_ARCA, carpeta.toString(),
                    "Carpeta donde se guardan los Excel para ARCA (Historial de ventas > Exportar para ARCA)");
        } catch (Exception e) {
            e.printStackTrace();
            mostrarAdvertencia("No se pudo recordar la carpeta",
                    "Se usará por ahora, pero la próxima vez la va a volver a pedir.\n\n" + e.getMessage());
        }
    }

    /** "Mi unidad" (o "My Drive") de Google Drive para escritorio, si está instalado. */
    private Path buscarGoogleDrive() {
        for (File raiz : File.listRoots()) {
            for (String nombre : new String[]{"Mi unidad", "My Drive"}) {
                Path p = raiz.toPath().resolve(nombre);
                try {
                    if (Files.isDirectory(p)) {
                        return p;
                    }
                } catch (Exception e) {
                    // unidad no disponible (lectora vacía, red caída): se ignora
                }
            }
        }
        return null;
    }

    @FXML
    public void cambiarCarpetaArca() {
        Path carpeta = obtenerCarpetaArca(true);
        if (carpeta != null) {
            mostrarInformacion("Carpeta cambiada", "Los próximos Excel para ARCA se guardan en:\n" + carpeta);
        }
    }

    @FXML
    public void deshacerUltimaExportacion() {
        ExportacionArca ultima;
        try {
            ultima = exportacionArcaDao.ultimaExportacion();
        } catch (Exception e) {
            e.printStackTrace();
            mostrarError("Error", "No se pudo consultar la última exportación.\n\n" + e.getMessage());
            return;
        }
        if (ultima == null) {
            mostrarInformacion("Nada para deshacer", "Todavía no hay exportaciones para ARCA.");
            return;
        }
        String nombre = ultima.getArchivo() != null ? Paths.get(ultima.getArchivo()).getFileName().toString() : "—";
        if (!confirmar("Deshacer exportación", "¿Deshacer la exportación del " + ultima.getFecha().format(FORMATO_ARCA) + "?",
                ultima.getCantidad() + " ventas por " + moneda(ultima.getTotal()) + " vuelven a quedar pendientes "
                + "y se borra el archivo \"" + nombre + "\".\n\n"
                + "Hacelo solo si esas ventas NO las subiste a ARCA.")) {
            return;
        }
        try {
            exportacionArcaDao.deshacerUltima();
            boolean borrado = true;
            if (ultima.getArchivo() != null) {
                try {
                    Files.deleteIfExists(Paths.get(ultima.getArchivo()));
                } catch (Exception e) {
                    borrado = false;
                }
            }
            actualizarEstadoArca();
            recargarPeriodo();
            mostrarInformacion("Exportación deshecha", ultima.getCantidad() + " ventas volvieron a quedar pendientes."
                    + (borrado ? "" : "\n\nNo se pudo borrar el archivo, borralo a mano:\n" + ultima.getArchivo()));
        } catch (Exception e) {
            e.printStackTrace();
            mostrarError("Error", "No se pudo deshacer la exportación.\n\n" + e.getMessage());
        }
    }

    /** Vuelve a cargar el período en pantalla (para que se vean las marcas de ARCA al día). */
    private void recargarPeriodo() {
        Venta seleccionada = tlbVerVentas.getSelectionModel().getSelectedItem();
        Long id = seleccionada != null ? seleccionada.getId() : null;
        mostrarVentas(ventaDao.buscarVentasPorFecha(periodoDesde, periodoHasta), periodoDesde, periodoHasta);
        if (id != null) {
            for (Venta v : ventasFiltradas) {
                if (id.equals(v.getId())) {
                    tlbVerVentas.getSelectionModel().select(v);
                    break;
                }
            }
        }
    }

    /**
     * Si alguna de las ventas ya se exportó para ARCA, avisa y pregunta si
     * seguir (para no subirlas dos veces). Devuelve true si se puede seguir.
     */
    private boolean confirmarSiYaExportadas(List<Venta> ventas) {
        int yaExportadas = 0;
        LocalDateTime ultimaVez = null;
        for (Venta v : ventas) {
            ExportacionArca exp = v.getExportacionArca();
            if (exp != null) {
                yaExportadas++;
                if (!exp.esInicial() && exp.getFecha() != null
                        && (ultimaVez == null || exp.getFecha().isAfter(ultimaVez))) {
                    ultimaVez = exp.getFecha();
                }
            }
        }
        if (yaExportadas == 0) {
            return true;
        }
        String cuantas = yaExportadas == ventas.size()
                ? (ventas.size() == 1 ? "La venta de este período ya se exportó" : "Las " + ventas.size() + " ventas de este período ya se exportaron")
                : yaExportadas + " de las " + ventas.size() + " ventas de este período ya se exportaron";
        return confirmar("Ventas ya exportadas", "Estas ventas ya se exportaron antes",
                cuantas + " para ARCA"
                + (ultimaVez != null ? " (la última vez el " + ultimaVez.format(FORMATO_ARCA) + ")" : "") + ".\n\n"
                + "Si las volvés a subir, en ARCA quedarían duplicadas.\n\n¿Deseás continuar igual?");
    }

    /** Texto de aviso si la venta ya salió en un Excel para ARCA (vacío si no). */
    private String avisoYaExportada(Venta venta) {
        ExportacionArca exp = venta.getExportacionArca();
        if (exp == null) {
            return "";
        }
        if (exp.esInicial()) {
            return "\n\nOjo: esta venta es anterior a la primera exportación, se considera ya subida a ARCA.";
        }
        return "\n\nOjo: esta venta ya se exportó para ARCA el " + exp.getFecha().format(FORMATO_ARCA)
                + ". Si ya la subiste, el cambio no se refleja allá.";
    }

    private boolean confirmar(String titulo, String encabezado, String mensaje) {
        Alert alert = new Alert(Alert.AlertType.CONFIRMATION);
        DialogoUtil.aplicarEstilo(alert);
        alert.setTitle(titulo);
        alert.setHeaderText(encabezado);
        alert.setContentText(mensaje);
        Optional<ButtonType> r = alert.showAndWait();
        return r.isPresent() && r.get() == ButtonType.OK;
    }

    private void actualizarEstadisticas() {
        double totalVendido = 0.0;
        double totalEfectivo = 0.0;
        double totalVirtual = 0.0;

        for (Venta venta : ventasFiltradas) {
            double totalVenta = venta.getTotal() == null ? 0.0 : venta.getTotal();
            totalVendido += totalVenta;

            // Pago mixto: cada parte suma donde va. Cualquier medio que no sea
            // efectivo (virtual, transferencia, tarjeta) cuenta como virtual.
            totalEfectivo += venta.montoEnEfectivo();
            totalVirtual += venta.montoEnVirtual();
        }

        lblCantidadVentas.setText(String.valueOf(ventasFiltradas.size()));
        lblTotalVendido.setText(moneda(totalVendido));
        lblEfectivo.setText(moneda(totalEfectivo));
        lblVirtual.setText(moneda(totalVirtual));
    }

    private boolean validarPasswordAdmin() {
        TextInputDialog dialog = new TextInputDialog();
        DialogoUtil.aplicarEstilo(dialog);
        dialog.setTitle("Autorización requerida");
        dialog.setHeaderText(null);
        dialog.setContentText("Ingrese contraseña:");
        dialog.getEditor().setPromptText("Contraseña");

        Optional<String> resultado = dialog.showAndWait();
        return resultado.isPresent() && resultado.get().equals(PASSWORD_ADMIN);
    }

    private void mostrarAdvertencia(String titulo, String mensaje) {
        Alert alert = new Alert(Alert.AlertType.WARNING);
        DialogoUtil.aplicarEstilo(alert);
        alert.setTitle(titulo);
        alert.setHeaderText(null);
        alert.setContentText(mensaje);
        alert.showAndWait();
    }

    private void mostrarInformacion(String titulo, String mensaje) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION);
        DialogoUtil.aplicarEstilo(alert);
        alert.setTitle(titulo);
        alert.setHeaderText(null);
        alert.setContentText(mensaje);
        alert.showAndWait();
    }

    private void mostrarError(String titulo, String mensaje) {
        Alert alert = new Alert(Alert.AlertType.ERROR);
        DialogoUtil.aplicarEstilo(alert);
        alert.setTitle(titulo);
        alert.setHeaderText(null);
        alert.setContentText(mensaje);
        alert.showAndWait();
    }
}
