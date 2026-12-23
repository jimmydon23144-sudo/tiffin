package com.tiffinhub.model;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
    name = "weekly_menus",
    indexes = @Index(name = "idx_menus_tenant_week", columnList = "tenantId,weekStart,dayOfWeek")
)
public class WeeklyMenuItem {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private LocalDate weekStart;

    @Column(nullable = false)
    private int dayOfWeek; // 0 = Monday .. 6 = Sunday

    @Column(nullable = false, length = 16)
    private String mealSlot; // "Lunch" or "Dinner"

    @Column(nullable = false)
    private String title;

    @Column(nullable = false, length = 1000)
    private String itemsDescription = "";

    @Column(nullable = false)
    private double price;

    @Column(nullable = false, length = 24)
    private String dietType = "Veg";

    @Column(nullable = false)
    private boolean available = true;

    @Column(nullable = false)
    private Instant updatedAt = Instant.now();

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public LocalDate getWeekStart() { return weekStart; }
    public void setWeekStart(LocalDate weekStart) { this.weekStart = weekStart; }
    public int getDayOfWeek() { return dayOfWeek; }
    public void setDayOfWeek(int dayOfWeek) { this.dayOfWeek = dayOfWeek; }
    public String getMealSlot() { return mealSlot; }
    public void setMealSlot(String mealSlot) { this.mealSlot = mealSlot; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getItemsDescription() { return itemsDescription; }
    public void setItemsDescription(String itemsDescription) { this.itemsDescription = itemsDescription; }
    public double getPrice() { return price; }
    public void setPrice(double price) { this.price = price; }
    public String getDietType() { return dietType; }
    public void setDietType(String dietType) { this.dietType = dietType; }
    public boolean isAvailable() { return available; }
    public void setAvailable(boolean available) { this.available = available; }
    public Instant getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(Instant updatedAt) { this.updatedAt = updatedAt; }
}
