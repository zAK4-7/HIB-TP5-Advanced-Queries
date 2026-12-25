package com.example;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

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
 * Integration tests running against a real H2 database through Hibernate, so
 * the JPQL and the Criteria queries are actually executed and translated.
 */
class SalleQueriesTest {

    private static EntityManagerFactory emf;
    private EntityManager em;
    private SalleService service;

    private static final LocalDateTime DAY = LocalDateTime.of(2024, 6, 1, 0, 0);

    @BeforeAll
    static void bootFactory() {
        emf = Persistence.createEntityManagerFactory("SallePU");
    }

    @AfterAll
    static void closeFactory() {
        if (emf != null) {
            emf.close();
        }
    }

    @BeforeEach
    void freshData() {
        em = emf.createEntityManager();
        EntityTransaction tx = em.getTransaction();
        tx.begin();
        em.createQuery("delete from Reservation").executeUpdate();
        em.createQuery("delete from Salle").executeUpdate();
        tx.commit();

        tx = em.getTransaction();
        tx.begin();
        em.persist(new Salle("Amphi A", 120, "A"));
        em.persist(new Salle("TD 1", 30, "A"));
        em.persist(new Salle("TD 2", 25, "B"));
        em.persist(new Salle("Labo Reseaux", 18, "B"));
        tx.commit();

        service = new SalleServiceImpl(new SalleRepositoryImpl(em));
    }

    private void book(String roomName, int fromHour, int toHour) {
        EntityTransaction tx = em.getTransaction();
        tx.begin();
        Salle salle = em.createQuery("select s from Salle s where s.nom = :n", Salle.class)
                .setParameter("n", roomName)
                .getSingleResult();
        em.persist(new Reservation(salle, DAY.withHour(fromHour), DAY.withHour(toHour), "test"));
        tx.commit();
        em.clear();
    }

    private List<String> names(List<Salle> salles) {
        return salles.stream().map(Salle::getNom).sorted().toList();
    }

    // ---------------------------------------------------------------- JPQL

    @Test
    void allRoomsAreAvailableWhenNothingIsBooked() {
        List<Salle> available = service.getAvailableRooms(DAY.withHour(9), DAY.withHour(11));
        assertEquals(4, available.size());
    }

    @Test
    void bookedRoomIsExcludedFromTheSlot() {
        book("Amphi A", 9, 11);

        List<String> available = names(service.getAvailableRooms(DAY.withHour(9), DAY.withHour(11)));

        assertFalse(available.contains("Amphi A"));
        assertEquals(List.of("Labo Reseaux", "TD 1", "TD 2"), available);
    }

    @Test
    void overlappingSlotIsDetected() {
        book("TD 1", 10, 12);

        // 9-11 overlaps 10-12, so TD 1 must be excluded
        assertFalse(names(service.getAvailableRooms(DAY.withHour(9), DAY.withHour(11)))
                .contains("TD 1"));
    }

    @Test
    void adjacentSlotIsNotAnOverlap() {
        book("TD 1", 10, 12);

        // 12-14 starts exactly when the booking ends: the room is free
        assertTrue(names(service.getAvailableRooms(DAY.withHour(12), DAY.withHour(14)))
                .contains("TD 1"));
    }

    @Test
    void slotStartingBeforeTheBookingStillOverlaps() {
        book("TD 2", 14, 16);

        // 13-15 straddles the start of the booking
        assertFalse(names(service.getAvailableRooms(DAY.withHour(13), DAY.withHour(15)))
                .contains("TD 2"));
    }

    @Test
    void invalidSlotIsRejected() {
        assertThrows(IllegalArgumentException.class,
                () -> service.getAvailableRooms(DAY.withHour(11), DAY.withHour(9)));
        assertThrows(IllegalArgumentException.class,
                () -> service.getAvailableRooms(null, DAY.withHour(9)));
    }

    // ------------------------------------------------------------ Criteria

    @Test
    void searchByPartialNameIsCaseInsensitive() {
        PaginationResult<Salle> result = service.searchRooms("amphi", null, null, null, null, 1, 10);

        assertEquals(1, result.getTotalItems());
        assertEquals("Amphi A", result.getItems().get(0).getNom());
    }

    @Test
    void searchByMinimumCapacity() {
        PaginationResult<Salle> result = service.searchRooms(null, 25, null, null, null, 1, 10);

        assertEquals(3, result.getTotalItems());
        assertTrue(result.getItems().stream().allMatch(s -> s.getCapacite() >= 25));
    }

    @Test
    void searchByBuilding() {
        PaginationResult<Salle> result = service.searchRooms(null, null, "B", null, null, 1, 10);

        assertEquals(List.of("Labo Reseaux", "TD 2"), result.getItems().stream().map(Salle::getNom).sorted().toList());
    }

    @Test
    void combinedCriteriaAreAppliedTogether() {
        // building A and capacity >= 30 -> Amphi A (120) and TD 1 (30)
        PaginationResult<Salle> result = service.searchRooms(null, 30, "A", null, null, 1, 10);

        assertEquals(2, result.getTotalItems());
        assertEquals(List.of("Amphi A", "TD 1"),
                result.getItems().stream().map(Salle::getNom).sorted().toList());
    }

    @Test
    void combinedCriteriaCanReturnNothing() {
        // building B has no room with 30 seats or more
        PaginationResult<Salle> result = service.searchRooms(null, 30, "B", null, null, 1, 10);

        assertEquals(0, result.getTotalItems());
        assertTrue(result.getItems().isEmpty());
    }

    @Test
    void searchExcludesRoomsBookedOnTheSlot() {
        book("Amphi A", 9, 11);

        PaginationResult<Salle> result = service.searchRooms(null, null, null, DAY.withHour(9), DAY.withHour(11), 1, 10);

        assertEquals(3, result.getTotalItems());
        assertFalse(result.getItems().stream().map(Salle::getNom).toList().contains("Amphi A"));
    }

    @Test
    void noCriteriaReturnsEverything() {
        assertEquals(4, service.searchRooms(null, null, null, null, null, 1, 10).getTotalItems());
    }

    // ---------------------------------------------------------- Pagination

    @Test
    void paginationSplitsTheResultSet() {
        PaginationResult<Salle> page1 = service.searchRooms(null, null, null, null, null, 1, 2);
        PaginationResult<Salle> page2 = service.searchRooms(null, null, null, null, null, 2, 2);

        assertEquals(2, page1.getItems().size());
        assertEquals(2, page2.getItems().size());
        assertEquals(4, page1.getTotalItems());
        assertEquals(2, page1.getTotalPages());
        assertTrue(page1.hasNext());
        assertFalse(page2.hasNext());
    }

    @Test
    void paginationPagesDoNotOverlap() {
        PaginationResult<Salle> page1 = service.searchRooms(null, null, null, null, null, 1, 2);
        PaginationResult<Salle> page2 = service.searchRooms(null, null, null, null, null, 2, 2);

        List<String> first = page1.getItems().stream().map(Salle::getNom).toList();
        List<String> second = page2.getItems().stream().map(Salle::getNom).toList();

        assertTrue(first.stream().noneMatch(second::contains));
    }

    @Test
    void totalPagesMatchesTheNumberOfItems() {
        PaginationResult<Salle> result = service.searchRooms(null, null, null, null, null, 1, 3);

        // 4 items, 3 per page -> 2 pages
        assertEquals(2, result.getTotalPages());
        assertEquals(4, result.getTotalItems());
    }

    @Test
    void pageBeyondTheEndIsEmptyButKeepsMetadata() {
        PaginationResult<Salle> result = service.searchRooms(null, null, null, null, null, 99, 2);

        assertTrue(result.getItems().isEmpty());
        assertEquals(4, result.getTotalItems());
    }
}
