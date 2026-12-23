package com.tiffinhub.repository;

import com.tiffinhub.model.OrderAddOn;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface OrderAddOnRepository extends JpaRepository<OrderAddOn, Long> {
    List<OrderAddOn> findByOrderId(Long orderId);
    List<OrderAddOn> findByTenantIdOrderByIdDesc(Long tenantId);
}
