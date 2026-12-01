package com.smartkrishi.district;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

/** Spring Data generates the SQL for these methods automatically. */
public interface DistrictRepository extends JpaRepository<District, Long> {

    List<District> findAllByOrderByNameEnAsc();
}
