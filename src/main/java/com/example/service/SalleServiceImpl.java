package com.example.service;

import java.time.LocalDateTime;
import java.util.List;

import com.example.model.Salle;
import com.example.repository.SalleRepository;
import com.example.util.PaginationResult;

public class SalleServiceImpl implements SalleService {

    private final SalleRepository salleRepository;

    public SalleServiceImpl(SalleRepository salleRepository) {
        this.salleRepository = salleRepository;
    }

    @Override
    public List<Salle> getAvailableRooms(LocalDateTime debut, LocalDateTime fin) {
        return salleRepository.findAvailableRooms(debut, fin);
    }

    @Override
    public PaginationResult<Salle> searchRooms(String nom, Integer capaciteMin, String batiment,
                                               LocalDateTime debut, LocalDateTime fin,
                                               int page, int size) {
        // A page size above 100 would defeat the purpose of pagination
        int capped = Math.min(size, 100);
        return salleRepository.searchRooms(nom, capaciteMin, batiment, debut, fin, page, capped);
    }
}