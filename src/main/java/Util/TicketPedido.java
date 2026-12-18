package Util;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import model.DetallePedido;
import model.Pedido;

/**
 * Arma el ticket de un pedido para la impresora térmica (32 columnas), con
 * los mismos comandos ESC/POS que el comprobante de venta. Las Ñ y acentos
 * los resuelve PrintTicket al imprimir.
 */
public final class TicketPedido {

    private static final int ANCHO = 32;
    private static final String ESC_INICIALIZAR = "\u001B@";
    private static final String NEGRITA_ON = "\u001BE\u0001";
    private static final String NEGRITA_OFF = "\u001BE\u0000";
    private static final String TAMANIO_DOBLE = "\u001D!\u0011";
    private static final String TAMANIO_NORMAL = "\u001D!\u0000";

    private static final Locale ES_AR = Locale.forLanguageTag("es-AR");
    private static final DateTimeFormatter FECHA = DateTimeFormatter.ofPattern("EEE dd/MM/yyyy", ES_AR);
    private static final DateTimeFormatter HORA = DateTimeFormatter.ofPattern("HH:mm");

    private TicketPedido() {
    }

    /** Un ticket con varios pedidos, uno detrás del otro. */
    public static String construir(List<Pedido> pedidos) {
        StringBuilder t = new StringBuilder();
        for (Pedido p : pedidos) {
            t.append(construir(p));
        }
        return t.toString();
    }

    public static String construir(Pedido p) {
        DecimalFormat moneda = new DecimalFormat("#,##0", DecimalFormatSymbols.getInstance(ES_AR));
        DecimalFormat kilos = new DecimalFormat("0.000", DecimalFormatSymbols.getInstance(ES_AR));
        StringBuilder t = new StringBuilder();

        t.append(ESC_INICIALIZAR);
        t.append(NEGRITA_ON).append(TAMANIO_DOBLE).append(centrar("PEDIDO", ANCHO / 2))
                .append(TAMANIO_NORMAL).append(NEGRITA_OFF).append("\n");
        t.append(centrar("Nro " + p.getId(), ANCHO)).append("\n");
        t.append(linea()).append("\n");

        t.append(NEGRITA_ON).append(TAMANIO_DOBLE);
        envolver(t, p.getCliente() != null ? p.getCliente() : "", ANCHO / 2);
        t.append(TAMANIO_NORMAL).append(NEGRITA_OFF);
        if (p.getTelefono() != null && !p.getTelefono().isBlank()) {
            t.append("Tel: ").append(p.getTelefono()).append("\n");
        }
        t.append("\n");
        t.append("Retira:\n");
        t.append(NEGRITA_ON);
        if (p.getFecha() != null) {
            t.append(capitalizar(p.getFecha().format(FECHA)));
        }
        if (p.getHora() != null) {
            t.append(" ").append(p.getHora().format(HORA)).append(" hs");
        }
        t.append(NEGRITA_OFF).append("\n");
        if (p.getTurno() != null) {
            t.append("Turno: ").append(p.getTurno()).append("\n");
        }
        t.append(linea()).append("\n");

        for (DetallePedido d : p.getItems()) {
            envolver(t, String.format("[%3d] %s", d.getCodigoProducto(), d.getNombreProducto()), ANCHO);
            if (d.isPorUnidades()) {
                // Por unidades: sin precio
                t.append(NEGRITA_ON).append("  ").append(d.getUnidades())
                        .append(d.getUnidades() == 1 ? " unidad" : " unidades").append(NEGRITA_OFF).append("\n");
                continue;
            }
            double kg = d.getKilos() != null ? d.getKilos() : 0.0;
            double precio = d.getPrecioKilo() != null ? d.getPrecioKilo() : 0.0;
            double sub = d.getSubtotal() != null ? d.getSubtotal() : 0.0;
            String izquierda = "  " + kilos.format(kg) + " kg x $" + moneda.format(precio);
            String derecha = "$" + moneda.format(sub);
            t.append(izquierdaDerecha(izquierda, derecha)).append("\n");
        }
        t.append(linea()).append("\n");

        double total = p.getTotalEstimado() != null ? p.getTotalEstimado() : 0.0;
        t.append(NEGRITA_ON).append(izquierdaDerecha("TOTAL ESTIMADO", "$" + moneda.format(total)))
                .append(NEGRITA_OFF).append("\n");
        if (p.getItems().stream().anyMatch(DetallePedido::isPorUnidades)) {
            t.append("(sin contar lo pedido por unidad)\n");
        }
        if (p.getSena() != null && p.getSena() > 0) {
            t.append(izquierdaDerecha("Sena", "$" + moneda.format(p.getSena()))).append("\n");
            t.append(izquierdaDerecha("Resta aprox.", "$" + moneda.format(Math.max(0, total - p.getSena()))))
                    .append("\n");
        }
        if (p.getDescripcion() != null && !p.getDescripcion().isBlank()) {
            t.append("\n").append(NEGRITA_ON).append("Descripcion:").append(NEGRITA_OFF).append("\n");
            envolver(t, p.getDescripcion().replace('\n', ' '), ANCHO);
        }
        if (p.isEntregado()) {
            t.append("\n").append(centrar("** ENTREGADO **", ANCHO)).append("\n");
        }
        t.append("\n\n\n\n\n");
        return t.toString();
    }

    /** Corta el texto en renglones del ancho dado, sin partir palabras cuando se puede. */
    private static void envolver(StringBuilder t, String texto, int ancho) {
        String resto = texto.trim();
        while (resto.length() > ancho) {
            int corte = resto.lastIndexOf(' ', ancho);
            if (corte <= 0) {
                corte = ancho;
            }
            t.append(resto, 0, corte).append("\n");
            resto = resto.substring(corte).trim();
        }
        t.append(resto).append("\n");
    }

    private static String izquierdaDerecha(String izquierda, String derecha) {
        int espacios = ANCHO - izquierda.length() - derecha.length();
        if (espacios < 1) {
            return izquierda + "\n" + " ".repeat(Math.max(0, ANCHO - derecha.length())) + derecha;
        }
        return izquierda + " ".repeat(espacios) + derecha;
    }

    private static String centrar(String texto, int ancho) {
        return " ".repeat(Math.max(0, (ancho - texto.length()) / 2)) + texto;
    }

    private static String linea() {
        return "-".repeat(ANCHO);
    }

    private static String capitalizar(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }
}
