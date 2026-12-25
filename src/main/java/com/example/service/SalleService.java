package com.example.service;

import java.time.LocalDateTime;
import java.util.List;

import com.example.model.Salle;
import com.example.util.PaginationResult;

/**
 * Business contract. Kept separate from the repository so rules such as slot
 * validation or access control can be added without touching the queries.
 */
public interface SalleService {

    List<Salle> getAvailableRooms(LocalDateTime debut, LocalDateTime fin);

    PaginationResult<Salle> searchRooms(String nom, Integer capaciteMin, String batiment,
                                        LocalDateTime debut, LocalDateTime fin,
                                        int page, int size);
}