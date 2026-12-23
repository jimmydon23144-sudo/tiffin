package com.tiffinhub.repository;

import com.tiffinhub.model.OrderItem;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface OrderItemRepository extends JpaRepository<OrderItem, Long> {
    List<OrderItem> findByTenantIdAndUserIdOrderByDeliveryDateDesc(Long tenantId, Long userId);
    List<OrderItem> findByTenantIdAndDeliveryDateBetweenOrderByDeliveryDateAsc(
        Long tenantId, LocalDate startDate, LocalDate endDate
    );
    List<OrderItem> findByTenantIdAndDeliveryDateOrderByIdAsc(Long tenantId, LocalDate deliveryDate);
    List<OrderItem> findByTenantId(Long tenantId);
    List<OrderItem> findByOrderId(Long orderId);
    List<OrderItem> findByTenantIdAndIdIn(Long tenantId, List<Long> ids);
}
