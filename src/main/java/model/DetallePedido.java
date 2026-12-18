package model;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

/**
 * Renglón de un pedido. Guarda código, nombre y precio del producto tal como
 * estaban al tomar el pedido (si después cambia el precio, el estimado no se
 * modifica).
 */
@Entity
@Table(name = "detalle_pedido")
public class DetallePedido {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "pedido_id")
    private Pedido pedido;

    private Long productoId;
    private int codigoProducto;
    private String nombreProducto;
    /** Kilos pedidos; null si el renglón es por unidades. */
    private Double kilos;
    /** Unidades pedidas (ej: 3 chorizos); null si el renglón es por kilos. */
    private Integer unidades;
    /** Precio por kg al tomar el pedido; null en los renglones por unidades (no se cotizan). */
    private Double precioKilo;
    /** Estimado del renglón; 0 en los renglones por unidades. */
    private Double subtotal;

    public DetallePedido() {
    }

    /** Renglón por kilos: el estimado es kilos × precio. */
    public DetallePedido(Producto producto, double kilos) {
        this.productoId = producto.getId();
        this.codigoProducto = producto.getCodigo();
        this.nombreProducto = producto.getNombre();
        this.kilos = kilos;
        this.precioKilo = producto.getPrecio() != null ? producto.getPrecio() : 0.0;
        this.subtotal = kilos * this.precioKilo;
    }

    /** Renglón por unidades: no se calcula su costo ni descuenta kilos del inventario. */
    public static DetallePedido porUnidades(Producto producto, int unidades) {
        DetallePedido d = new DetallePedido();
        d.productoId = producto.getId();
        d.codigoProducto = producto.getCodigo();
        d.nombreProducto = producto.getNombre();
        d.unidades = unidades;
        d.subtotal = 0.0;
        return d;
    }

    public boolean isPorUnidades() {
        return unidades != null;
    }

    public Integer getUnidades() {
        return unidades;
    }

    public void setUnidades(Integer unidades) {
        this.unidades = unidades;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Pedido getPedido() {
        return pedido;
    }

    public void setPedido(Pedido pedido) {
        this.pedido = pedido;
    }

    public Long getProductoId() {
        return productoId;
    }

    public void setProductoId(Long productoId) {
        this.productoId = productoId;
    }

    public int getCodigoProducto() {
        return codigoProducto;
    }

    public void setCodigoProducto(int codigoProducto) {
        this.codigoProducto = codigoProducto;
    }

    public String getNombreProducto() {
        return nombreProducto;
    }

    public void setNombreProducto(String nombreProducto) {
        this.nombreProducto = nombreProducto;
    }

    public Double getKilos() {
        return kilos;
    }

    public void setKilos(Double kilos) {
        this.kilos = kilos;
    }

    public Double getPrecioKilo() {
        return precioKilo;
    }

    public void setPrecioKilo(Double precioKilo) {
        this.precioKilo = precioKilo;
    }

    public Double getSubtotal() {
        return subtotal;
    }

    public void setSubtotal(Double subtotal) {
        this.subtotal = subtotal;
    }
}
