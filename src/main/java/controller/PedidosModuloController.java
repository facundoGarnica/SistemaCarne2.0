package controller;

import java.net.URL;
import java.util.ResourceBundle;
import javafx.fxml.FXML;
import javafx.fxml.Initializable;
import javafx.scene.control.Tab;
import javafx.scene.control.TabPane;

/**
 * Módulo Pedidos: pestañas Pedidos (pedidos.fxml), Inventario carne
 * (inventario_carne.fxml) y Resumen de stock (resumen_stock.fxml). Al cambiar
 * de pestaña se recarga la que se abre, porque las otras pueden haber
 * cambiado el inventario o los pedidos.
 */
public class PedidosModuloController implements Initializable {

    @FXML private TabPane pestanas;
    @FXML private Tab tabPedidos;
    @FXML private Tab tabInventario;
    @FXML private Tab tabResumen;

    /** Controladores de cada pestaña (fx:include fx:id="pedidos" / "inventario" / "resumen"). */
    @FXML private PedidosController pedidosController;
    @FXML private InventarioCarneController inventarioController;
    @FXML private ResumenStockController resumenController;

    @Override
    public void initialize(URL url, ResourceBundle rb) {
        pestanas.getSelectionModel().selectedItemProperty().addListener((obs, anterior, actual) -> {
            if (actual == tabPedidos && pedidosController != null) {
                pedidosController.refrescar();
            } else if (actual == tabInventario && inventarioController != null) {
                inventarioController.recargar();
            } else if (actual == tabResumen && resumenController != null) {
                resumenController.recargar();
            }
        });
    }
}
