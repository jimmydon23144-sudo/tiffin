package com.tiffinhub.repository;

import com.tiffinhub.model.TiffinOrder;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TiffinOrderRepository extends JpaRepository<TiffinOrder, Long> {
    List<TiffinOrder> findByTenantIdAndUserIdOrderByCreatedAtDescIdDesc(Long tenantId, Long userId);
    List<TiffinOrder> findTop8ByTenantIdOrderByCreatedAtDescIdDesc(Long tenantId);
    List<TiffinOrder> findByTenantIdOrderByCreatedAtDescIdDesc(Long tenantId);
    Optional<TiffinOrder> findByIdAndTenantId(Long id, Long tenantId);
}
