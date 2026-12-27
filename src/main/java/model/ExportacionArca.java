package model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.LocalDateTime;

/**
 * Un Excel de ventas exportado para subir a ARCA. Cada venta exportada
 * apunta a la exportación en la que salió (Venta.exportacionArca); las
 * ventas sin exportación son las pendientes.
 *
 * La exportación "inicial" no es un Excel: se crea la primera vez para
 * marcar como ya subidas las ventas anteriores a la fecha que se indica, y
 * no se puede deshacer.
 */
@Entity
@Table(name = "exportacion_arca")
public class ExportacionArca {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private LocalDateTime fecha;

    private Integer cantidad;

    private Double total;

    /** Ruta completa del Excel generado (null en la exportación inicial). */
    @Column(length = 500)
    private String archivo;

    private Boolean inicial;

    public ExportacionArca() {
    }

    public boolean esInicial() {
        return Boolean.TRUE.equals(inicial);
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public LocalDateTime getFecha() {
        return fecha;
    }

    public void setFecha(LocalDateTime fecha) {
        this.fecha = fecha;
    }

    public int getCantidad() {
        return cantidad != null ? cantidad : 0;
    }

    public void setCantidad(Integer cantidad) {
        this.cantidad = cantidad;
    }

    public double getTotal() {
        return total != null ? total : 0.0;
    }

    public void setTotal(Double total) {
        this.total = total;
    }

    public String getArchivo() {
        return archivo;
    }

    public void setArchivo(String archivo) {
        this.archivo = archivo;
    }

    public Boolean getInicial() {
        return inicial;
    }

    public void setInicial(Boolean inicial) {
        this.inicial = inicial;
    }
}
