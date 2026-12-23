package com.tiffinhub.repository;

import com.tiffinhub.model.PaymentReport;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.*;

public interface PaymentReportRepository extends JpaRepository<PaymentReport,Long> {
    List<PaymentReport> findByTenantIdOrderByIdDesc(Long tenantId);
    List<PaymentReport> findByTenantIdAndCustomerIdOrderByIdDesc(Long tenantId, Long customerId);
    Optional<PaymentReport> findByIdAndTenantId(Long id,Long tenantId);
}
