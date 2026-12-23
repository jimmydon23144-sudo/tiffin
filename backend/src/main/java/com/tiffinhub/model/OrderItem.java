package com.tiffinhub.model;

import jakarta.persistence.*;
import java.util.ArrayList;
import java.util.List;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(
    name = "order_items",
    indexes = @Index(name = "idx_order_items_tenant_date", columnList = "tenantId,deliveryDate")
)
public class OrderItem {
    public enum DeliveryStatus {
        pending, preparing, out_for_delivery, delivered, cancelled
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long orderId;

    @Column(nullable = false)
    private Long tenantId;

    @Column(nullable = false)
    private Long userId;

    private Long menuItemId;

    private Long specialItemId;

    @Column(nullable = false)
    private LocalDate deliveryDate;

    @Column(nullable = false)
    private int dayOfWeek;

    @Column(nullable = false, length = 16)
    private String mealSlot;

    @Column(nullable = false)
    private String itemTitle;

    @Column(nullable = false)
    private int quantity = 1;

    @Column(nullable = false)
    private double unitPrice;

    @Column(nullable = false)
    private double subtotal;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private DeliveryStatus deliveryStatus = DeliveryStatus.pending;

    private Instant deliveredAt;

    @OneToMany(mappedBy = "orderItem", cascade = CascadeType.PERSIST, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    private List<OrderAddOn> addons = new ArrayList<>();

    public List<OrderAddOn> getAddons() { return addons; }

    public void addExtra(OrderAddOn extra) {
        extra.setOrderItem(this);
        addons.add(extra);
        // The line subtotal includes its extras for prep and revenue reports.
        subtotal = Math.round((subtotal + extra.getSubtotal()) * 100.0) / 100.0;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getOrderId() { return orderId; }
    public void setOrderId(Long orderId) { this.orderId = orderId; }
    public Long getTenantId() { return tenantId; }
    public void setTenantId(Long tenantId) { this.tenantId = tenantId; }
    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }
    public Long getMenuItemId() { return menuItemId; }
    public void setMenuItemId(Long menuItemId) { this.menuItemId = menuItemId; }
    public Long getSpecialItemId() { return specialItemId; }
    public void setSpecialItemId(Long specialItemId) { this.specialItemId = specialItemId; }
    public LocalDate getDeliveryDate() { return deliveryDate; }
    public void setDeliveryDate(LocalDate deliveryDate) { this.deliveryDate = deliveryDate; }
    public int getDayOfWeek() { return dayOfWeek; }
    public void setDayOfWeek(int dayOfWeek) { this.dayOfWeek = dayOfWeek; }
    public String getMealSlot() { return mealSlot; }
    public void setMealSlot(String mealSlot) { this.mealSlot = mealSlot; }
    public String getItemTitle() { return itemTitle; }
    public void setItemTitle(String itemTitle) { this.itemTitle = itemTitle; }
    public int getQuantity() { return quantity; }
    public void setQuantity(int quantity) { this.quantity = quantity; }
    public double getUnitPrice() { return unitPrice; }
    public void setUnitPrice(double unitPrice) { this.unitPrice = unitPrice; }
    public double getSubtotal() { return subtotal; }
    public void setSubtotal(double subtotal) { this.subtotal = subtotal; }
    public DeliveryStatus getDeliveryStatus() { return deliveryStatus; }
    public void setDeliveryStatus(DeliveryStatus deliveryStatus) { this.deliveryStatus = deliveryStatus; }
    public Instant getDeliveredAt() { return deliveredAt; }
    public void setDeliveredAt(Instant deliveredAt) { this.deliveredAt = deliveredAt; }
}
