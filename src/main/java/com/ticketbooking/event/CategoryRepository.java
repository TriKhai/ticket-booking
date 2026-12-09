package com.ticketbooking.event;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

interface CategoryRepository extends JpaRepository<Category, Short> {

    boolean existsByCodeIgnoreCase(String code);

    List<Category> findByActiveTrueOrderByIdAsc();
}
