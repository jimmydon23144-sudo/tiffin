package com.tiffinhub.model;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "tenants")
public class Tenant {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String slug;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String tagline = "";

    @Column(nullable = false, length = 1000)
    private String description = "";

    @Column(nullable = false, length = 16)
    private String accentColor = "#D95D24";

    @Column(nullable = false, length = 6)
    private String currencySymbol = "$";

    @Column(nullable = false)
    private String kitchenAddress;

    @Column(nullable = false)
    private double kitchenLat = 43.6532;

    @Column(nullable = false)
    private double kitchenLng = -79.3832;

    @Column(nullable = false)
    private String phone = "";

    @Column(nullable = false)
    private String email = "";

    @Column(nullable = false)
    private String adminName = "Admin";

    @Column(nullable = false)
    private String adminEmail;

    @Column(nullable = false)
    private String adminPasswordHash;

    @Column(nullable = false, length = 20)
    private String mealMode = "LUNCH_DINNER"; // SINGLE or LUNCH_DINNER

    @Column(nullable = false, length = 10)
    private String orderCutoffTime = "20:00"; // HH:mm in kitchen timezone

    @Column(nullable = false, length = 64)
    private String timezone = "America/Toronto";

    @Column(nullable = false)
    private String interacEmail = "";

    @Column(nullable = false, length = 32)
    private String whatsappNumber = "";

    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getSlug() { return slug; }
    public void setSlug(String slug) { this.slug = slug; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getTagline() { return tagline; }
    public void setTagline(String tagline) { this.tagline = tagline; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getAccentColor() { return accentColor; }
    public void setAccentColor(String accentColor) { this.accentColor = accentColor; }
    public String getCurrencySymbol() { return currencySymbol; }
    public void setCurrencySymbol(String currencySymbol) { this.currencySymbol = currencySymbol; }
    public String getKitchenAddress() { return kitchenAddress; }
    public void setKitchenAddress(String kitchenAddress) { this.kitchenAddress = kitchenAddress; }
    public double getKitchenLat() { return kitchenLat; }
    public void setKitchenLat(double kitchenLat) { this.kitchenLat = kitchenLat; }
    public double getKitchenLng() { return kitchenLng; }
    public void setKitchenLng(double kitchenLng) { this.kitchenLng = kitchenLng; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getAdminName() { return adminName; }
    public void setAdminName(String adminName) { this.adminName = adminName; }
    public String getAdminEmail() { return adminEmail; }
    public void setAdminEmail(String adminEmail) { this.adminEmail = adminEmail; }
    public String getAdminPasswordHash() { return adminPasswordHash; }
    public void setAdminPasswordHash(String adminPasswordHash) { this.adminPasswordHash = adminPasswordHash; }
    public String getMealMode() { return mealMode; }
    public void setMealMode(String mealMode) { this.mealMode = mealMode; }
    public String getOrderCutoffTime() { return orderCutoffTime; }
    public void setOrderCutoffTime(String orderCutoffTime) { this.orderCutoffTime = orderCutoffTime; }
    public String getTimezone() { return timezone; }
    public void setTimezone(String timezone) { this.timezone = timezone; }
    public String getInteracEmail() { return interacEmail; }
    public void setInteracEmail(String interacEmail) { this.interacEmail = interacEmail; }
    public String getWhatsappNumber() { return whatsappNumber; }
    public void setWhatsappNumber(String whatsappNumber) { this.whatsappNumber = whatsappNumber; }
    public boolean isActive() { return active; }
    public void setActive(boolean active) { this.active = active; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
