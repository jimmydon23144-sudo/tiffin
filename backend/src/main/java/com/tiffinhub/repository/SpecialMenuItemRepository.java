package com.tiffinhub.repository;

import com.tiffinhub.model.SpecialMenuItem;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface SpecialMenuItemRepository extends JpaRepository<SpecialMenuItem, Long> {
    List<SpecialMenuItem> findByTenantIdAndSpecialDateGreaterThanEqualOrderBySpecialDateAscIdAsc(Long tenantId, LocalDate fromDate);
    List<SpecialMenuItem> findByTenantIdOrderBySpecialDateDescIdDesc(Long tenantId);
    Optional<SpecialMenuItem> findByIdAndTenantId(Long id, Long tenantId);
}
