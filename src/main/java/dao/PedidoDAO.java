package dao;

import Util.HibernateUtil;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import model.DetallePedido;
import model.InventarioCarne;
import model.Pedido;
import org.hibernate.Session;
import org.hibernate.Transaction;

public class PedidoDAO {

    /** Pedidos de un día con sus productos, ordenados por hora de retiro. */
    public List<Pedido> buscarPorFecha(LocalDate fecha) {
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            return session.createQuery(
                    "SELECT DISTINCT p FROM Pedido p LEFT JOIN FETCH p.items "
                    + "WHERE p.fecha = :fecha ORDER BY p.hora, p.id", Pedido.class)
                    .setParameter("fecha", fecha)
                    .list();
        } catch (Exception e) {
            e.printStackTrace();
            return List.of();
        }
    }

    public boolean guardar(Pedido pedido) {
        Transaction tx = null;
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            tx = session.beginTransaction();
            session.persist(pedido);
            tx.commit();
            return true;
        } catch (Exception e) {
            if (tx != null) tx.rollback();
            e.printStackTrace();
            return false;
        }
    }

    /**
     * Todos los pedidos con sus productos: primero los pendientes (del más
     * próximo al más lejano) y después los entregados (los más nuevos arriba).
     */
    public List<Pedido> buscarTodos() {
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            List<Pedido> pedidos = new ArrayList<>(session.createQuery(
                    "SELECT DISTINCT p FROM Pedido p LEFT JOIN FETCH p.items", Pedido.class).list());
            Comparator<Pedido> porFechaHora = Comparator.comparing(Pedido::getFecha)
                    .thenComparing(Pedido::getHora).thenComparing(Pedido::getId);
            pedidos.sort((a, b) -> {
                if (a.isEntregado() != b.isEntregado()) {
                    return a.isEntregado() ? 1 : -1;
                }
                return a.isEntregado() ? porFechaHora.compare(b, a) : porFechaHora.compare(a, b);
            });
            return pedidos;
        } catch (Exception e) {
            e.printStackTrace();
            return List.of();
        }
    }

    /**
     * Cambia el estado del pedido. Al pasar a Entregado, sus kilos se
     * descuentan del inventario de carne; si vuelve a Pendiente, se devuelven.
     * Todo en una misma transacción.
     */
    public boolean cambiarEstado(Long id, String estado) {
        Transaction tx = null;
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            tx = session.beginTransaction();
            Pedido pedido = session.get(Pedido.class, id);
            if (pedido != null && !estado.equals(pedido.getEstado())) {
                boolean entrega = Pedido.ESTADO_ENTREGADO.equals(estado);
                for (DetallePedido d : pedido.getItems()) {
                    if (d.getProductoId() == null || d.getKilos() == null) {
                        continue;
                    }
                    InventarioCarne inv = InventarioCarneDAO.buscarPorProducto(session, d.getProductoId());
                    if (inv != null) {
                        double actual = inv.getKilos() != null ? inv.getKilos() : 0.0;
                        inv.setKilos(entrega ? actual - d.getKilos() : actual + d.getKilos());
                        inv.setActualizado(LocalDateTime.now());
                    }
                }
                pedido.setEstado(estado);
            }
            tx.commit();
            return pedido != null;
        } catch (Exception e) {
            if (tx != null) tx.rollback();
            e.printStackTrace();
            return false;
        }
    }

    public boolean eliminar(Long id) {
        Transaction tx = null;
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            tx = session.beginTransaction();
            Pedido pedido = session.get(Pedido.class, id);
            if (pedido != null) {
                session.remove(pedido);
            }
            tx.commit();
            return true;
        } catch (Exception e) {
            if (tx != null) tx.rollback();
            e.printStackTrace();
            return false;
        }
    }
}
