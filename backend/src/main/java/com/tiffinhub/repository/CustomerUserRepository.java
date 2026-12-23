package com.tiffinhub.repository;

import com.tiffinhub.model.CustomerUser;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CustomerUserRepository extends JpaRepository<CustomerUser, Long> {
    Optional<CustomerUser> findByTenantIdAndEmailIgnoreCase(Long tenantId, String email);
    Optional<CustomerUser> findByIdAndTenantId(Long id, Long tenantId);
    List<CustomerUser> findByTenantIdOrderByNameAsc(Long tenantId);
    @org.springframework.data.jpa.repository.Lock(jakarta.persistence.LockModeType.PESSIMISTIC_WRITE)
    Optional<CustomerUser> findForUpdateByIdAndTenantId(Long id, Long tenantId);
    long countByTenantId(Long tenantId);
}
