package com.example.repository;

import java.time.LocalDateTime;
import java.util.List;

import com.example.model.Salle;
import com.example.util.PaginationResult;

/**
 * Data access contract. Keeping it as an interface lets the service be tested
 * with a fake implementation.
 */
public interface SalleRepository {

    /** Rooms with no overlapping reservation on the given slot. */
    List<Salle> findAvailableRooms(LocalDateTime debut, LocalDateTime fin);

    /** Dynamic multi-criteria search, paginated (page is 1-based). */
    PaginationResult<Salle> searchRooms(String nom, Integer capaciteMin, String batiment,
                                        LocalDateTime debut, LocalDateTime fin,
                                        int page, int size);

    /** Same filters as searchRooms, used to compute the page count. */
    long countRooms(String nom, Integer capaciteMin, String batiment,
                    LocalDateTime debut, LocalDateTime fin);
}
