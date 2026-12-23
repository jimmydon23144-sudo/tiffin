package com.tiffinhub.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(
    name = "customer_users",
    uniqueConstraints = @UniqueConstraint(columnNames = {"tenant_id", "email"})
)
public class CustomerUser {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tenant_id", nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String email;

    @Column(nullable = false)
    private String phone = "";

    @Column(nullable = false, length = 500)
    private String address = "";

    private String addressSource;
    public String getAddressSource() { return addressSource; }
    public void setAddressSource(String source) { addressSource=source; }

    @Column(nullable = false)
    private String landmark = "";

    @Column(nullable = false)
    private double lat = 0.0;

    @Column(nullable = false)
    private double lng = 0.0;

    @Column(nullable = false)
    private String passwordHash;

    @Column(nullable = false, length = 24)
    private String cashApprovalStatus = "NOT_REQUESTED"; // NOT_REQUESTED, PENDING, APPROVED, REJECTED

    @Column(nullable = false, length = 400)
    private String cashRequestNote = "";

    private Instant cashRequestedAt;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }
    public String getLandmark() { return landmark; }
    public void setLandmark(String landmark) { this.landmark = landmark; }
    public double getLat() { return lat; }
    public void setLat(double lat) { this.lat = lat; }
    public double getLng() { return lng; }
    public void setLng(double lng) { this.lng = lng; }
    public String getPasswordHash() { return passwordHash; }
    public void setPasswordHash(String passwordHash) { this.passwordHash = passwordHash; }
    public String getCashApprovalStatus() { return cashApprovalStatus; }
    public void setCashApprovalStatus(String cashApprovalStatus) { this.cashApprovalStatus = cashApprovalStatus; }
    public String getCashRequestNote() { return cashRequestNote; }
    public void setCashRequestNote(String cashRequestNote) { this.cashRequestNote = cashRequestNote; }
    public Instant getCashRequestedAt() { return cashRequestedAt; }
    public void setCashRequestedAt(Instant cashRequestedAt) { this.cashRequestedAt = cashRequestedAt; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
