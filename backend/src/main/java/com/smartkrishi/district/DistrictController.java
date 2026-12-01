package com.smartkrishi.district;

import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * GET http://localhost:8080/api/districts
 * Proves the full chain: React -> Spring Boot -> MySQL -> back, including Kannada text.
 */
@RestController
@RequestMapping("/api/districts")
public class DistrictController {

    private final DistrictRepository repository;

    public DistrictController(DistrictRepository repository) {
        this.repository = repository;
    }

    @GetMapping
    public List<DistrictDto> list() {
        return repository.findAllByOrderByNameEnAsc().stream().map(DistrictDto::from).toList();
    }
}
