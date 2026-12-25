package com.example;

import java.time.LocalDateTime;
import java.util.List;

import com.example.model.Reservation;
import com.example.model.Salle;
import com.example.repository.SalleRepositoryImpl;
import com.example.service.SalleService;
import com.example.service.SalleServiceImpl;
import com.example.util.PaginationResult;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import jakarta.persistence.EntityTransaction;
import jakarta.persistence.Persistence;

/**
 * Java SE entry point: creates the persistence unit, seeds a few rooms and
 * reservations, then exercises the availability query, the dynamic search and
 * the pagination.
 */
public final class App {

    public static void main(String[] args) {
        EntityManagerFactory emf = Persistence.createEntityManagerFactory("SallePU");
        EntityManager em = emf.createEntityManager();

        try {
            seed(em);

            SalleService service = new SalleServiceImpl(new SalleRepositoryImpl(em));

            LocalDateTime debut = LocalDateTime.of(2024, 6, 1, 9, 0);
            LocalDateTime fin = LocalDateTime.of(2024, 6, 1, 11, 0);

            System.out.println("=== 1. Rooms available on " + debut + " -> " + fin + " ===");
            List<Salle> disponibles = service.getAvailableRooms(debut, fin);
            if (disponibles.isEmpty()) {
                System.out.println("  (none)");
            }
            disponibles.forEach(s -> System.out.println("  - " + s.getNom()
                    + " (capacity " + s.getCapacite() + ", building " + s.getBatiment() + ")"));

            System.out.println();
            System.out.println("=== 2. Dynamic search: name contains 'a', capacity >= 20 ===");
            PaginationResult<Salle> page1 = service.searchRooms("a", 20, null, debut, fin, 1, 2);
            System.out.println("  " + page1);
            page1.getItems().forEach(s -> System.out.println("  - " + s.getNom() + " (" + s.getCapacite() + ")"));

            System.out.println();
            System.out.println("=== 3. Pagination walk over all rooms, 2 per page ===");
            int page = 1;
            while (true) {
                PaginationResult<Salle> result = service.searchRooms(null, null, null, null, null, page, 2);
                System.out.println("  " + result + " -> "
                        + result.getItems().stream().map(Salle::getNom).toList());
                if (!result.hasNext()) {
                    break;
                }
                page++;
            }

            System.out.println();
            System.out.println("=== 4. Building filter (A) vs building filter (B) ===");
            System.out.println("  A: " + service.searchRooms(null, null, "A", null, null, 1, 10).getItems()
                    .stream().map(Salle::getNom).toList());
            System.out.println("  B: " + service.searchRooms(null, null, "B", null, null, 1, 10).getItems()
                    .stream().map(Salle::getNom).toList());

        } finally {
            em.close();
            emf.close();
        }
    }

    /** Idempotent seed: only runs when the database is empty. */
    static void seed(EntityManager em) {
        Long count = em.createQuery("select count(s) from Salle s", Long.class).getSingleResult();
        if (count != null && count > 0) {
            return;
        }

        EntityTransaction tx = em.getTransaction();
        tx.begin();

        Salle amphi = new Salle("Amphi A", 120, "A");
        Salle td1 = new Salle("TD 1", 30, "A");
        Salle td2 = new Salle("TD 2", 25, "B");
        Salle labo = new Salle("Labo Reseaux", 18, "B");
        Salle tp = new Salle("TP Java", 22, "A");
        em.persist(amphi);
        em.persist(td1);
        em.persist(td2);
        em.persist(labo);
        em.persist(tp);

        LocalDateTime day = LocalDateTime.of(2024, 6, 1, 0, 0);
        // Amphi A is busy 9-11, TD 1 is busy 10-12, TD 2 is busy 14-16
        em.persist(new Reservation(amphi, day.withHour(9), day.withHour(11), "Cours magistral"));
        em.persist(new Reservation(td1, day.withHour(10), day.withHour(12), "TD"));
        em.persist(new Reservation(td2, day.withHour(14), day.withHour(16), "Examen"));

        tx.commit();
    }

    private App() {
    }
}
