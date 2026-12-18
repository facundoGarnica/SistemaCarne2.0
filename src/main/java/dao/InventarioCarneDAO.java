package dao;

import Util.HibernateUtil;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import model.InventarioCarne;
import model.Pedido;
import model.Producto;
import org.hibernate.Session;
import org.hibernate.Transaction;

public class InventarioCarneDAO {

    public List<InventarioCarne> buscarTodos() {
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            return session.createQuery("FROM InventarioCarne i ORDER BY i.codigoProducto", InventarioCarne.class).list();
        } catch (Exception e) {
            e.printStackTrace();
            return List.of();
        }
    }

    /**
     * Registra kilos de un producto. Con {@code sumar} se agregan a lo que ya
     * había (ingreso de mercadería); si no, quedan exactamente esos kilos
     * (conteo / corrección). Devuelve los kilos resultantes, o null si falló.
     */
    public Double registrar(Producto producto, double kilos, boolean sumar) {
        Transaction tx = null;
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            tx = session.beginTransaction();
            InventarioCarne inv = buscarPorProducto(session, producto.getId());
            if (inv == null) {
                inv = new InventarioCarne();
                inv.setProductoId(producto.getId());
                inv.setKilos(0.0);
            }
            // Siempre con el nombre y código actuales del producto
            inv.setCodigoProducto(producto.getCodigo());
            inv.setNombreProducto(producto.getNombre());
            double actual = inv.getKilos() != null ? inv.getKilos() : 0.0;
            inv.setKilos(sumar ? actual + kilos : kilos);
            inv.setActualizado(LocalDateTime.now());
            session.merge(inv);
            tx.commit();
            return inv.getKilos();
        } catch (Exception e) {
            if (tx != null) tx.rollback();
            e.printStackTrace();
            return null;
        }
    }

    public boolean eliminar(Long id) {
        Transaction tx = null;
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            tx = session.beginTransaction();
            InventarioCarne inv = session.get(InventarioCarne.class, id);
            if (inv != null) {
                session.remove(inv);
            }
            tx.commit();
            return true;
        } catch (Exception e) {
            if (tx != null) tx.rollback();
            e.printStackTrace();
            return false;
        }
    }

    /** Kilos anotados en pedidos pendientes, por id de producto. */
    public Map<Long, Double> kilosComprometidos() {
        Map<Long, Double> resultado = new HashMap<>();
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            List<Object[]> filas = session.createQuery(
                    "SELECT d.productoId, SUM(d.kilos) FROM DetallePedido d "
                    + "WHERE d.pedido.estado = :pendiente AND d.productoId IS NOT NULL AND d.kilos IS NOT NULL "
                    + "GROUP BY d.productoId", Object[].class)
                    .setParameter("pendiente", Pedido.ESTADO_PENDIENTE)
                    .list();
            for (Object[] f : filas) {
                resultado.put((Long) f[0], ((Number) f[1]).doubleValue());
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return resultado;
    }

    /** Cantidad de pedidos pendientes que incluyen cada producto. */
    public Map<Long, Long> pedidosPendientesPorProducto() {
        Map<Long, Long> resultado = new HashMap<>();
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            List<Object[]> filas = session.createQuery(
                    "SELECT d.productoId, COUNT(DISTINCT d.pedido.id) FROM DetallePedido d "
                    + "WHERE d.pedido.estado = :pendiente AND d.productoId IS NOT NULL AND d.kilos IS NOT NULL "
                    + "GROUP BY d.productoId", Object[].class)
                    .setParameter("pendiente", Pedido.ESTADO_PENDIENTE)
                    .list();
            for (Object[] f : filas) {
                resultado.put((Long) f[0], ((Number) f[1]).longValue());
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
        return resultado;
    }

    /** [productoId, código, nombre] de cada producto que está en algún pedido pendiente. */
    public List<Object[]> productosEnPedidosPendientes() {
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            return session.createQuery(
                    "SELECT d.productoId, MAX(d.codigoProducto), MAX(d.nombreProducto) FROM DetallePedido d "
                    + "WHERE d.pedido.estado = :pendiente AND d.productoId IS NOT NULL AND d.kilos IS NOT NULL "
                    + "GROUP BY d.productoId", Object[].class)
                    .setParameter("pendiente", Pedido.ESTADO_PENDIENTE)
                    .list();
        } catch (Exception e) {
            e.printStackTrace();
            return List.of();
        }
    }

    static InventarioCarne buscarPorProducto(Session session, Long productoId) {
        return session.createQuery("FROM InventarioCarne i WHERE i.productoId = :id", InventarioCarne.class)
                .setParameter("id", productoId)
                .uniqueResult();
    }
}
