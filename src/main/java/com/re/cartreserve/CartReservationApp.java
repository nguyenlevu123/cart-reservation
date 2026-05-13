package com.re.cartreserve;

import org.hibernate.Session;
import org.hibernate.Transaction;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public class CartReservationApp {
    public static void main(String[] args) throws Exception {
        seed();

        CartReservationService service = new CartReservationService(Duration.ofSeconds(2));

        Long reservationId = service.reserve(1L, 2);
        printStock("after reserve");

        ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor();
        scheduler.scheduleAtFixedRate(() -> {
            try {
                int n = service.releaseExpired();
                if (n > 0) {
                    System.out.println("Released expired reservations: " + n);
                    printStock("after releaseExpired");
                }
            } catch (Exception e) {
                System.out.println("Release job error: " + e.getMessage());
            }
        }, 0, 1, TimeUnit.SECONDS);

        // Let reservation expire, then job will release it.
        Thread.sleep(4500);

        // Create a new reservation and confirm payment before expiry
        Long r2 = service.reserve(1L, 1);
        service.confirm(r2);
        printStock("after confirm (stock stays deducted)");

        scheduler.shutdownNow();
    }

    private static void seed() {
        try (Session session = HibernateUtils.getSessionFactory().openSession()) {
            Transaction tx = session.beginTransaction();
            Product p = new Product();
            p.setName("iPhone 15");
            p.setStock(5);
            session.persist(p);
            tx.commit();
        }
    }

    private static void printStock(String label) {
        try (Session session = HibernateUtils.getSessionFactory().openSession()) {
            Product p = session.get(Product.class, 1L);
            System.out.println(label + ": stock=" + (p == null ? "deleted" : p.getStock()));
        }
    }
}

