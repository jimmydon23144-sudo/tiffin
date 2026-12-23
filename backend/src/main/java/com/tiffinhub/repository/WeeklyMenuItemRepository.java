package com.tiffinhub.repository;

import com.tiffinhub.model.WeeklyMenuItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface WeeklyMenuItemRepository extends JpaRepository<WeeklyMenuItem, Long> {
    List<WeeklyMenuItem> findByTenantIdAndWeekStartOrderByDayOfWeekAscMealSlotDesc(Long tenantId, LocalDate weekStart);
    Optional<WeeklyMenuItem> findByIdAndTenantId(Long id, Long tenantId);
    Optional<WeeklyMenuItem> findByTenantIdAndWeekStartAndDayOfWeekAndMealSlot(
        Long tenantId, LocalDate weekStart, int dayOfWeek, String mealSlot
    );
    long countByTenantId(Long tenantId);
}
