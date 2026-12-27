package dao;

import Util.HibernateUtil;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import model.ExportacionArca;
import model.Venta;
import org.hibernate.Session;
import org.hibernate.Transaction;

/**
 * Lleva la cuenta de qué ventas ya se exportaron para subir a ARCA.
 * Una venta está pendiente mientras no tenga exportación asignada.
 */
public class ExportacionArcaDAO {

    /** True si todavía no se configuró nunca (no hay ninguna exportación, ni la inicial). */
    public boolean esPrimeraVez() {
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            Long n = session.createQuery("SELECT COUNT(e) FROM ExportacionArca e", Long.class).uniqueResult();
            return n == null || n == 0;
        }
    }

    /** La última exportación real (no la inicial), o null si no hubo ninguna. */
    public ExportacionArca ultimaExportacion() {
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            return session.createQuery(
                    "FROM ExportacionArca e WHERE e.inicial IS NULL OR e.inicial = false ORDER BY e.id DESC",
                    ExportacionArca.class)
                    .setMaxResults(1)
                    .uniqueResult();
        }
    }

    public long contarPendientes() {
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            Long n = session.createQuery(
                    "SELECT COUNT(v) FROM Venta v WHERE v.exportacionArca IS NULL", Long.class)
                    .uniqueResult();
            return n != null ? n : 0;
        }
    }

    /** Ventas todavía no exportadas, de la más vieja a la más nueva. */
    public List<Venta> buscarPendientes() {
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            return session.createQuery(
                    "FROM Venta v WHERE v.exportacionArca IS NULL ORDER BY v.fecha ASC", Venta.class)
                    .list();
        }
    }

    /**
     * Primera vez: marca como ya subidas todas las ventas anteriores a
     * {@code desde}, así no salen en la primera exportación. Devuelve
     * cuántas se marcaron.
     */
    public int registrarInicio(LocalDate desde) {
        Transaction tx = null;
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            tx = session.beginTransaction();
            ExportacionArca inicial = new ExportacionArca();
            inicial.setFecha(LocalDateTime.now());
            inicial.setInicial(true);
            inicial.setCantidad(0);
            inicial.setTotal(0.0);
            session.persist(inicial);
            session.flush();

            int marcadas = session.createMutationQuery(
                    "UPDATE Venta v SET v.exportacionArca = :e "
                    + "WHERE v.exportacionArca IS NULL AND v.fecha < :desde")
                    .setParameter("e", inicial)
                    .setParameter("desde", desde.atStartOfDay())
                    .executeUpdate();
            inicial.setCantidad(marcadas);
            tx.commit();
            return marcadas;
        } catch (RuntimeException e) {
            if (tx != null && tx.isActive()) {
                tx.rollback();
            }
            throw e;
        }
    }

    /**
     * Registra una exportación y marca sus ventas, todo en una transacción.
     * Solo marca las que siguen pendientes (por si otra PC las marcó antes).
     */
    public ExportacionArca registrarExportacion(List<Long> idsVentas, String archivo, double total) {
        Transaction tx = null;
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            tx = session.beginTransaction();
            ExportacionArca exp = new ExportacionArca();
            exp.setFecha(LocalDateTime.now());
            exp.setInicial(false);
            exp.setCantidad(idsVentas.size());
            exp.setTotal(total);
            exp.setArchivo(archivo);
            session.persist(exp);
            session.flush();

            session.createMutationQuery(
                    "UPDATE Venta v SET v.exportacionArca = :e "
                    + "WHERE v.exportacionArca IS NULL AND v.id IN (:ids)")
                    .setParameter("e", exp)
                    .setParameterList("ids", idsVentas)
                    .executeUpdate();
            tx.commit();
            return exp;
        } catch (RuntimeException e) {
            if (tx != null && tx.isActive()) {
                tx.rollback();
            }
            throw e;
        }
    }

    /**
     * Deshace la última exportación: sus ventas vuelven a quedar pendientes.
     * Devuelve la exportación deshecha, o null si no había ninguna.
     */
    public ExportacionArca deshacerUltima() {
        Transaction tx = null;
        try (Session session = HibernateUtil.getSessionFactory().openSession()) {
            tx = session.beginTransaction();
            ExportacionArca ultima = session.createQuery(
                    "FROM ExportacionArca e WHERE e.inicial IS NULL OR e.inicial = false ORDER BY e.id DESC",
                    ExportacionArca.class)
                    .setMaxResults(1)
                    .uniqueResult();
            if (ultima == null) {
                tx.rollback();
                return null;
            }
            session.createMutationQuery(
                    "UPDATE Venta v SET v.exportacionArca = NULL WHERE v.exportacionArca = :e")
                    .setParameter("e", ultima)
                    .executeUpdate();
            session.remove(ultima);
            tx.commit();
            return ultima;
        } catch (RuntimeException e) {
            if (tx != null && tx.isActive()) {
                tx.rollback();
            }
            throw e;
        }
    }
}
