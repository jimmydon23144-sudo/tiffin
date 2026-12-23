package com.tiffinhub.repository;

import com.tiffinhub.model.MenuAddOn;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface MenuAddOnRepository extends JpaRepository<MenuAddOn, Long> {
    List<MenuAddOn> findByTenantIdOrderByIdAsc(Long tenantId);
    List<MenuAddOn> findByTenantIdAndAvailableTrueOrderByIdAsc(Long tenantId);
    Optional<MenuAddOn> findByIdAndTenantId(Long id, Long tenantId);
}
