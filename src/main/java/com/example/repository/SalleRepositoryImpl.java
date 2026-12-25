package com.example.repository;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

import com.example.model.Reservation;
import com.example.model.Salle;
import com.example.util.PaginationResult;

import jakarta.persistence.EntityManager;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;

/**
 * Plain JPA implementation, no Spring Data. Every method takes the
 * EntityManager explicitly so the class works both in Java SE and in a
 * container.
 */
public class SalleRepositoryImpl implements SalleRepository {

    private final EntityManager entityManager;

    public SalleRepositoryImpl(EntityManager entityManager) {
        this.entityManager = entityManager;
    }

    /**
     * A room is available when no reservation overlaps the requested slot.
     * Two intervals overlap when start < otherEnd AND end > otherStart; the
     * NOT IN subquery keeps only the rooms outside that set.
     */
    @Override
    public List<Salle> findAvailableRooms(LocalDateTime debut, LocalDateTime fin) {
        requireSlot(debut, fin);

        String jpql = "SELECT s FROM Salle s WHERE s.id NOT IN ("
                + "SELECT r.salle.id FROM Reservation r "
                + "WHERE :debut < r.fin AND :fin > r.debut) "
                + "ORDER BY s.nom";

        return entityManager.createQuery(jpql, Salle.class)
                .setParameter("debut", debut)
                .setParameter("fin", fin)
                .getResultList();
    }

    /**
     * Builds the predicate list once, so the data query and the count query are
     * guaranteed to filter identically.
     */
    private List<Predicate> buildPredicates(CriteriaBuilder cb, Root<Salle> salle,
                                            CriteriaQuery<?> query,
                                            String nom, Integer capaciteMin, String batiment,
                                            LocalDateTime debut, LocalDateTime fin) {
        List<Predicate> predicates = new ArrayList<>();

        if (nom != null && !nom.isBlank()) {
            predicates.add(cb.like(cb.lower(salle.get("nom")), "%" + nom.toLowerCase() + "%"));
        }
        if (capaciteMin != null) {
            predicates.add(cb.greaterThanOrEqualTo(salle.get("capacite"), capaciteMin));
        }
        if (batiment != null && !batiment.isBlank()) {
            predicates.add(cb.equal(cb.lower(salle.get("batiment")), batiment.toLowerCase()));
        }
        if (debut != null && fin != null) {
            Subquery<Long> busy = query.subquery(Long.class);
            Root<Reservation> reservation = busy.from(Reservation.class);
            busy.select(reservation.get("salle").get("id"));
            busy.where(
                    cb.lessThan(reservation.get("debut"), fin),
                    cb.greaterThan(reservation.get("fin"), debut));
            predicates.add(cb.not(salle.get("id").in(busy)));
        }
        return predicates;
    }

    @Override
    public PaginationResult<Salle> searchRooms(String nom, Integer capaciteMin, String batiment,
                                               LocalDateTime debut, LocalDateTime fin,
                                               int page, int size) {
        if (page < 1) {
            page = 1;
        }
        if (size < 1) {
            size = 10;
        }

        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Salle> cq = cb.createQuery(Salle.class);
        Root<Salle> salle = cq.from(Salle.class);
        List<Predicate> predicates = buildPredicates(cb, salle, cq, nom, capaciteMin, batiment, debut, fin);
        cq.select(salle).where(cb.and(predicates.toArray(new Predicate[0]))).orderBy(cb.asc(salle.get("nom")));

        TypedQuery<Salle> query = entityManager.createQuery(cq);
        query.setFirstResult((page - 1) * size);
        query.setMaxResults(size);
        List<Salle> items = query.getResultList();

        long total = countRooms(nom, capaciteMin, batiment, debut, fin);
        return new PaginationResult<>(items, page, size, total);
    }

    @Override
    public long countRooms(String nom, Integer capaciteMin, String batiment,
                           LocalDateTime debut, LocalDateTime fin) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();
        CriteriaQuery<Long> countQuery = cb.createQuery(Long.class);
        Root<Salle> root = countQuery.from(Salle.class);
        List<Predicate> predicates = buildPredicates(cb, root, countQuery, nom, capaciteMin, batiment, debut, fin);
        countQuery.select(cb.count(root)).where(cb.and(predicates.toArray(new Predicate[0])));

        Long total = entityManager.createQuery(countQuery).getSingleResult();
        return total == null ? 0 : total;
    }

    private void requireSlot(LocalDateTime debut, LocalDateTime fin) {
        if (debut == null || fin == null) {
            throw new IllegalArgumentException("Both slot boundaries are required");
        }
        if (!fin.isAfter(debut)) {
            throw new IllegalArgumentException("The end of the slot must be after its start");
        }
    }
}
