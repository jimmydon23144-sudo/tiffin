package com.tiffinhub.model;

import jakarta.persistence.*;
import com.fasterxml.jackson.annotation.JsonIgnore;
import java.time.Instant;
import java.util.*;

@Entity
@Table(name="payment_reports", uniqueConstraints=@UniqueConstraint(columnNames={"tenant_id","customer_id","request_key"}))
public class PaymentReport {
    @Id @GeneratedValue(strategy=GenerationType.IDENTITY)
    public Long id;
    @Column(name="tenant_id", nullable=false)
    public Long tenantId;
    @Column(name="customer_id", nullable=false)
    public Long customerId;
    @JsonIgnore @Column(name="request_key", nullable=false)
    public String requestKey;
    public String method;
    public String status;
    public long cents;
    public Instant submittedAt;
    public Instant reviewedAt;
    @Column(length=400)
    public String note;
    @JsonIgnore @Lob
    public String proof;
    @ElementCollection(fetch=FetchType.EAGER)
    @CollectionTable(name="payment_allocations",joinColumns=@JoinColumn(name="payment_id"))
    @MapKeyColumn(name="order_id")
    @Column(name="allocated_cents",nullable=false)
    @org.hibernate.annotations.Fetch(org.hibernate.annotations.FetchMode.SUBSELECT)
    public Map<Long,Long> allocations = new LinkedHashMap<>();

    public boolean isHasProof() { return proof != null && !proof.isBlank(); }
}
