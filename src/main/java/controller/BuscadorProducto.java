package controller;

import java.text.Normalizer;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.Function;
import javafx.application.Platform;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.collections.transformation.FilteredList;
import javafx.scene.control.ListCell;
import javafx.scene.control.ListView;
import javafx.scene.control.TextField;
import javafx.scene.input.KeyEvent;
import javafx.scene.layout.Region;
import model.Producto;

/**
 * Campo de texto con sugerencias de productos que aparecen al escribir
 * (código o nombre, sin importar acentos). Flechas para recorrerlas, Enter o
 * clic para elegir, Escape para cerrar. La lista de sugerencias es un
 * ListView del FXML que flota sobre el contenido (empieza invisible).
 *
 * Al elegir un producto el campo muestra "código - nombre"; si se vuelve a
 * escribir, el producto elegido se descarta. {@code alCambiar} recibe el
 * producto elegido, o null cuando se descarta.
 */
public class BuscadorProducto {

    private static final Locale ES_AR = Locale.forLanguageTag("es-AR");
    private static final double ALTO_SUGERENCIA = 40;
    private static final int MAX_SUGERENCIAS = 7;

    private final TextField campo;
    private final ListView<Producto> lista;
    private final Consumer<Producto> alCambiar;
    private final ObservableList<Producto> productos = FXCollections.observableArrayList();
    private final FilteredList<Producto> filtrados = new FilteredList<>(productos, p -> true);

    private Producto elegido;
    /** True mientras se escribe "código - nombre" del producto elegido (no es una búsqueda). */
    private boolean escribiendoElegido;

    public BuscadorProducto(TextField campo, ListView<Producto> lista, Region anchoDe,
            Function<Producto, String> textoSugerencia, Consumer<Producto> alCambiar) {
        this.campo = campo;
        this.lista = lista;
        this.alCambiar = alCambiar;

        lista.setItems(filtrados);
        lista.setFixedCellSize(ALTO_SUGERENCIA);
        lista.setVisible(false);
        lista.setCellFactory(lv -> new ListCell<>() {
            @Override
            protected void updateItem(Producto p, boolean vacio) {
                super.updateItem(p, vacio);
                setText(vacio || p == null ? null : textoSugerencia.apply(p));
            }
        });
        // Las sugerencias tienen el mismo ancho que el campo
        lista.prefWidthProperty().bind(anchoDe.widthProperty());
        lista.maxWidthProperty().bind(anchoDe.widthProperty());

        campo.textProperty().addListener((obs, a, texto) -> {
            if (escribiendoElegido) {
                return;
            }
            if (elegido != null) {
                elegido = null;
                alCambiar.accept(null);
            }
            filtrar(texto);
            if (texto == null || texto.isBlank()) {
                ocultar();
            } else {
                mostrar();
            }
        });

        campo.addEventFilter(KeyEvent.KEY_PRESSED, e -> {
            if (!lista.isVisible() || filtrados.isEmpty()) {
                return;
            }
            var seleccion = lista.getSelectionModel();
            switch (e.getCode()) {
                case DOWN -> {
                    int i = Math.min(seleccion.getSelectedIndex() + 1, filtrados.size() - 1);
                    seleccion.select(i);
                    lista.scrollTo(Math.max(0, i - 3));
                    e.consume();
                }
                case UP -> {
                    int i = Math.max(seleccion.getSelectedIndex() - 1, 0);
                    seleccion.select(i);
                    lista.scrollTo(Math.max(0, i - 3));
                    e.consume();
                }
                case ESCAPE -> {
                    ocultar();
                    e.consume();
                }
                default -> {
                }
            }
        });

        lista.setOnMouseClicked(e -> {
            Producto p = lista.getSelectionModel().getSelectedItem();
            if (p != null) {
                elegir(p);
            }
        });

        // Al salir del campo (y no ir a la lista) se cierran las sugerencias
        campo.focusedProperty().addListener((obs, a, enfocado) -> {
            if (!enfocado) {
                Platform.runLater(() -> {
                    if (!lista.isFocused() && !campo.isFocused()) {
                        ocultar();
                    }
                });
            }
        });
        lista.focusedProperty().addListener((obs, a, enfocado) -> {
            if (!enfocado && !campo.isFocused()) {
                ocultar();
            }
        });
    }

    /** Reemplaza los productos sugeribles (ordenados por código). */
    public void setProductos(List<Producto> nuevos) {
        List<Producto> copia = new java.util.ArrayList<>(nuevos);
        copia.sort(Comparator.comparingInt(Producto::getCodigo));
        productos.setAll(copia);
    }

    public Producto getElegido() {
        return elegido;
    }

    /**
     * Enter en el campo: si el código coincide exacto lo elige; si no, toma la
     * sugerencia marcada. Devuelve el producto elegido (o null).
     */
    public Producto elegirBuscado() {
        if (elegido != null) {
            return elegido;
        }
        String texto = campo.getText() == null ? "" : campo.getText().trim();
        Producto p = null;
        if (texto.matches("\\d+")) {
            int codigo = Integer.parseInt(texto);
            p = filtrados.stream().filter(x -> x.getCodigo() == codigo).findFirst().orElse(null);
        }
        if (p == null && lista.isVisible()) {
            p = lista.getSelectionModel().getSelectedItem();
        }
        if (p != null) {
            elegir(p);
        }
        return p;
    }

    /** Elige un producto como si se hubiera tocado en las sugerencias. */
    public void elegir(Producto p) {
        elegido = p;
        escribiendoElegido = true;
        campo.setText(p.getCodigo() + " - " + p.getNombre());
        escribiendoElegido = false;
        ocultar();
        alCambiar.accept(p);
    }

    /** Vacía el campo y descarta el producto elegido. */
    public void limpiar() {
        boolean habia = elegido != null;
        elegido = null;
        escribiendoElegido = true;
        campo.clear();
        escribiendoElegido = false;
        ocultar();
        if (habia) {
            alCambiar.accept(null);
        }
    }

    private void mostrar() {
        int filas = Math.max(1, Math.min(filtrados.size(), MAX_SUGERENCIAS));
        lista.setPrefHeight(filas * ALTO_SUGERENCIA + 4);
        lista.getSelectionModel().clearSelection();
        if (!filtrados.isEmpty()) {
            lista.getSelectionModel().selectFirst();
            lista.scrollTo(0);
        }
        lista.setVisible(true);
    }

    private void ocultar() {
        lista.setVisible(false);
    }

    private void filtrar(String texto) {
        String filtro = normalizar(texto);
        if (filtro.isEmpty()) {
            filtrados.setPredicate(p -> true);
        } else if (filtro.chars().allMatch(Character::isDigit)) {
            filtrados.setPredicate(p -> String.valueOf(p.getCodigo()).startsWith(filtro));
        } else {
            filtrados.setPredicate(p -> normalizar(p.getNombre()).contains(filtro));
        }
    }

    /** Minúsculas y sin acentos, para buscar "rinon" y encontrar "Riñón". */
    public static String normalizar(String texto) {
        if (texto == null) {
            return "";
        }
        return Normalizer.normalize(texto.trim().toLowerCase(ES_AR), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "");
    }
}
