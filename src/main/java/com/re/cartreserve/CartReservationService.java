package com.re.cartreserve;

import org.hibernate.Session;
import org.hibernate.Transaction;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

public class CartReservationService {
    private final Duration ttl;

    public CartReservationService(Duration ttl) {
        this.ttl = ttl;
    }

    // Checkout step: reserve stock for ttl minutes (short transaction).
    public Long reserve(Long productId, int quantity) {
        Transaction tx = null;
        try (Session session = HibernateUtils.getSessionFactory().openSession()) {
            tx = session.beginTransaction();

            Product product = session.get(Product.class, productId);
            if (product == null) {
                throw new IllegalArgumentException("San pham khong ton tai: " + productId);
            }
            if (product.getStock() < quantity) {
                throw new IllegalStateException("Het hang");
            }

            product.setStock(product.getStock() - quantity);
            session.merge(product);

            Reservation r = new Reservation();
            r.setProductId(productId);
            r.setQuantity(quantity);
            r.setStatus("PENDING");
            r.setExpiresAt(Instant.now().plus(ttl));
            session.persist(r);

            tx.commit();
            return r.getId();
        } catch (Exception e) {
            if (tx != null) tx.rollback();
            throw e;
        }
    }

    // Payment success: confirm reservation; stock already deducted permanently.
    public void confirm(Long reservationId) {
        Transaction tx = null;
        try (Session session = HibernateUtils.getSessionFactory().openSession()) {
            tx = session.beginTransaction();
            Reservation r = session.get(Reservation.class, reservationId);
            if (r == null) {
                throw new IllegalArgumentException("Reservation khong ton tai: " + reservationId);
            }
            if (!"PENDING".equals(r.getStatus())) {
                throw new IllegalStateException("Reservation khong o trang thai PENDING: " + r.getStatus());
            }
            r.setStatus("CONFIRMED");
            session.merge(r);
            tx.commit();
        } catch (Exception e) {
            if (tx != null) tx.rollback();
            throw e;
        }
    }

    // Scheduled job: release expired reservations; handle deleted product gracefully.
    public int releaseExpired() {
        Transaction tx = null;
        try (Session session = HibernateUtils.getSessionFactory().openSession()) {
            tx = session.beginTransaction();

            List<Reservation> expired = session.createQuery(
                            "from Reservation r where r.status = :st and r.expiresAt < :now",
                            Reservation.class)
                    .setParameter("st", "PENDING")
                    .setParameter("now", Instant.now())
                    .getResultList();

            int released = 0;
            for (Reservation r : expired) {
                Product product = session.get(Product.class, r.getProductId());
                if (product != null) {
                    product.setStock(product.getStock() + r.getQuantity());
                    session.merge(product);
                }
                r.setStatus("EXPIRED");
                session.merge(r);
                released++;
            }

            tx.commit();
            return released;
        } catch (Exception e) {
            if (tx != null) tx.rollback();
            throw e;
        }
    }
}

