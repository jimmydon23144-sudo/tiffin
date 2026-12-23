package com.tiffinhub.dto;

import com.tiffinhub.model.OrderAddOn;
import java.util.List;
import java.util.Map;

public final class Dtos {
    private Dtos() {}

    public record TenantPublicDto(
        Long id, String slug, String name, String tagline, String description,
        String accentColor, String currencySymbol, String kitchenAddress,
        double kitchenLat, double kitchenLng, String phone, String email,
        String adminName, String mealMode, String orderCutoffTime, String timezone,
        String interacEmail, String whatsappNumber, boolean active,
        long customerCount, long menuCount
    ) {}

    public record CreateTenantRequest(
        String name, String slug, String tagline, String description,
        String accentColor, String currencySymbol, String kitchenAddress,
        Double kitchenLat, Double kitchenLng, String phone, String email,
        String adminName, String adminEmail, String adminPassword,
        String mealMode, String orderCutoffTime, String timezone,
        String interacEmail, String whatsappNumber,
        Boolean seedStarterMenu
    ) {}

    public record CustomerPublicDto(
        Long id, Long tenantId, String name, String email, String phone,
        String address, String landmark, String addressSource,
        String cashApprovalStatus, String cashRequestNote, long totalTiffins
    ) {}

    public record RegisterCustomerRequest(
        String name, String email, String phone, String address,
        String landmark, String addressToken, String password
    ) {}

    public record AddressSearch(String query) {}
    public record LoginRequest(String email, String password) {}

    public record UpdateProfileRequest(
        String name, String email, String phone, String address,
        String landmark, String addressToken
    ) {}

    public record CashRequestDto(String note) {}

    public record CashApprovalActionRequest(String status) {} // APPROVED or REJECTED

    public record OrderLineRequest(Long menuItemId, Long specialItemId, int quantity, List<OrderAddOnLineRequest> addons) {}

    public record OrderAddOnLineRequest(Long addonId, int quantity) {}

    public record CreateOrderRequest(
        List<OrderLineRequest> items,
        List<OrderAddOnLineRequest> addons,
        String paymentMethod, // INTERAC or CASH
        String paymentScreenshot, // base64 data URL for INTERAC
        String paymentNote,
        String notes
    ) {}

    public record PaymentApprovalRequest(String status) {} // PAID or REJECTED

    public record MenuItemRequest(
        Long id, String weekStart, int dayOfWeek, String mealSlot,
        String title, String itemsDescription, double price,
        String dietType, Boolean available
    ) {}

    public record AddOnRequest(Long id, String name, double price, String unitLabel, Boolean available) {}

    public record SpecialItemRequest(
        Long id, String specialDate, String title, String description,
        double price, String dietType, Boolean available
    ) {}

    public record CopyMenuRequest(String weekStart) {}

    public record UpdateOrderStatusRequest(List<Long> ids, String status) {}

    public record UpdateTenantSettingsRequest(
        String name, String tagline, String description, String accentColor,
        String currencySymbol, String kitchenAddress, Double kitchenLat,
        Double kitchenLng, String phone, String mealMode, String orderCutoffTime,
        String timezone, String interacEmail, String whatsappNumber
    ) {}

    public record DailyAnalyticsPoint(
        String date, String shortLabel, String dayName,
        long orders, long tiffins, double revenue, boolean isToday
    ) {}

    public record RecentOrderSummary(
        Long id, double totalAmount, String createdAt, String weekStart,
        String customerName, String customerPhone, long tiffins,
        String paymentMethod, String paymentStatus
    ) {}

    public record AdminAnalyticsResponse(
        String today, double todayRevenue, long todayOrders, long todayTiffins,
        double last7DaysIncome, long last7DaysOrders, long last7DaysTiffins,
        List<DailyAnalyticsPoint> last7Days,
        String thisWeekStart, String thisWeekEnd,
        long thisWeekTiffins, double thisWeekRevenue, long thisWeekCustomers,
        Map<String, Long> todaySlotBreakdown,
        Map<String, Long> todayStatusBreakdown,
        long pendingPaymentsCount,
        long pendingCashRequestsCount,
        List<RecentOrderSummary> recentOrders
    ) {}

    public record DepotDto(String name, String address, double lat, double lng) {}

    public record RouteItemSummary(
        Long id, String mealSlot, String itemTitle, int quantity, String deliveryStatus, List<OrderAddOn> addons
    ) {}

    public record RouteStopDto(
        Long userId, String customerName, String phone, String address, String landmark,
        double lat, double lng, int totalTiffins, List<RouteItemSummary> items,
        List<Long> orderItemIds, boolean allDelivered,
        int sequence, double distanceFromPrevKm, double cumulativeDistanceKm, int etaMinutes
    ) {}

    public record UnmatchedStop(Long userId,String customerName,String address,String phone,
                                String landmark,List<RouteItemSummary> items) {}

    public record DeliveryRouteResponse(
        String date, String slot, DepotDto depot, boolean returnToDepot,
        List<RouteStopDto> stops, int totalStops, int totalTiffins,
        double totalDistanceKm, double returnLegKm, double naiveDistanceKm,
        double distanceSavedKm, double distanceSavedPct, int estimatedDurationMinutes,
        String algorithm, String googleMapsUrl, List<UnmatchedStop> unmatched, boolean demoLocations,
        String routingHost, String routingSource, java.time.Instant checkedAt
    ) {}
}
