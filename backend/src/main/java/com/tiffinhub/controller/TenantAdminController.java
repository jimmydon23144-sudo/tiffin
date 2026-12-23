package com.tiffinhub.controller;

import com.tiffinhub.controller.GlobalExceptionHandler.ApiException;
import com.tiffinhub.dto.Dtos.*;
import com.tiffinhub.model.*;
import com.tiffinhub.repository.*;
import com.tiffinhub.service.*;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/t/{slug}/admin")
public class TenantAdminController {
    private static final String[] DAY_NAMES = {
        "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    };

    private final PaymentService payments;
    private final AuthService authService;
    private final AnalyticsService analyticsService;
    private final RouteOptimizationService routeService;
    private final TenantRepository tenantRepo;
    private final CustomerUserRepository userRepo;
    private final WeeklyMenuItemRepository menuRepo;
    private final MenuAddOnRepository addonRepo;
    private final SpecialMenuItemRepository specialRepo;
    private final TiffinOrderRepository orderRepo;
    private final OrderItemRepository itemRepo;
    private final OrderAddOnRepository orderAddonRepo;

    public TenantAdminController(
        PaymentService payments,
        AuthService authService,
        AnalyticsService analyticsService,
        RouteOptimizationService routeService,
        TenantRepository tenantRepo,
        CustomerUserRepository userRepo,
        WeeklyMenuItemRepository menuRepo,
        MenuAddOnRepository addonRepo,
        SpecialMenuItemRepository specialRepo,
        TiffinOrderRepository orderRepo,
        OrderItemRepository itemRepo,
        OrderAddOnRepository orderAddonRepo
    ) {
        this.payments = payments;
        this.authService = authService;
        this.analyticsService = analyticsService;
        this.routeService = routeService;
        this.tenantRepo = tenantRepo;
        this.userRepo = userRepo;
        this.menuRepo = menuRepo;
        this.addonRepo = addonRepo;
        this.specialRepo = specialRepo;
        this.orderRepo = orderRepo;
        this.itemRepo = itemRepo;
        this.orderAddonRepo = orderAddonRepo;
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(
        @PathVariable String slug,
        @RequestBody LoginRequest body
    ) {
        Tenant t = authService.requireTenant(slug);
        String email = body.email() == null ? "" : body.email().trim().toLowerCase();
        String pw = body.password() == null ? "" : body.password();
        if (!email.equalsIgnoreCase(t.getAdminEmail()) || !authService.verifyPassword(pw, t.getAdminPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid admin email or password");
        }
        String token = authService.createSession(t.getId(), AuthSession.Role.ADMIN, null);
        String cookie = authService.buildCookieHeader(AuthService.ADMIN_COOKIE, token, 86400 * 7);
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, cookie)
            .body(Map.of(
                "tenant", PlatformController.toPublicDto(t, userRepo.countByTenantId(t.getId()), menuRepo.countByTenantId(t.getId())),
                "token", token
            ));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(HttpServletRequest req) {
        authService.deleteSession(authService.extractToken(req, AuthService.ADMIN_COOKIE));
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, authService.buildCookieHeader(AuthService.ADMIN_COOKIE, "", 0))
            .body(Map.of("ok", true));
    }

    @GetMapping("/analytics")
    public AdminAnalyticsResponse analytics(@PathVariable String slug, HttpServletRequest req) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());
        return analyticsService.buildAnalytics(t);
    }

    @GetMapping("/weekly-tiffins")
    public Map<String, Object> weeklyTiffins(
        @PathVariable String slug,
        @RequestParam(required = false) String weekStart,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());

        LocalDate wk = AnalyticsService.getWeekStart(
            weekStart != null && !weekStart.isBlank() ? LocalDate.parse(weekStart) : LocalDate.now()
        );
        LocalDate wkEnd = wk.plusDays(6);

        List<OrderItem> items = itemRepo.findByTenantIdAndDeliveryDateBetweenOrderByDeliveryDateAsc(t.getId(), wk, wkEnd);
        Map<Long, CustomerUser> users = userRepo.findByTenantIdOrderByNameAsc(t.getId())
            .stream().collect(Collectors.toMap(CustomerUser::getId, u -> u));

        int totalTiffins = 0;
        double totalRev = 0.0;
        List<Map<String, Object>> days = new ArrayList<>();

        for (int idx = 0; idx < 7; idx++) {
            LocalDate d = wk.plusDays(idx);
            List<OrderItem> dayItems = items.stream().filter(it -> it.getDeliveryDate().equals(d)).toList();
            List<OrderItem> active = dayItems.stream()
                .filter(it -> it.getDeliveryStatus() != OrderItem.DeliveryStatus.cancelled).toList();

            int lunchQty = active.stream()
                .filter(it -> "Lunch".equals(it.getMealSlot()) || "Tiffin".equals(it.getMealSlot()))
                .mapToInt(OrderItem::getQuantity).sum();
            int dinnerQty = active.stream()
                .filter(it -> "Dinner".equals(it.getMealSlot()))
                .mapToInt(OrderItem::getQuantity).sum();
            int specialQty = active.stream()
                .filter(it -> "Special".equals(it.getMealSlot()))
                .mapToInt(OrderItem::getQuantity).sum();
            int dayQty = lunchQty + dinnerQty + specialQty;
            double dayRev = Math.round(active.stream().mapToDouble(OrderItem::getSubtotal).sum() * 100.0) / 100.0;

            totalTiffins += dayQty;
            totalRev += dayRev;

            List<Map<String, Object>> itemViews = dayItems.stream().map(it -> {
                CustomerUser u = users.get(it.getUserId());
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", it.getId());
                m.put("deliveryDate", it.getDeliveryDate().toString());
                m.put("mealSlot", it.getMealSlot());
                m.put("itemTitle", it.getItemTitle());
                m.put("addons", it.getAddons());
                m.put("quantity", it.getQuantity());
                m.put("subtotal", it.getSubtotal());
                m.put("deliveryStatus", it.getDeliveryStatus().name());
                m.put("customerName", u != null ? u.getName() : "Customer");
                m.put("customerAddress", u != null ? u.getAddress() : "");
                return m;
            }).toList();

            Map<String, Object> dayObj = new LinkedHashMap<>();
            dayObj.put("dayOfWeek", idx);
            dayObj.put("dayName", DAY_NAMES[idx]);
            dayObj.put("date", d.toString());
            dayObj.put("lunchTiffins", lunchQty);
            dayObj.put("dinnerTiffins", dinnerQty);
            dayObj.put("specialTiffins", specialQty);
            dayObj.put("totalTiffins", dayQty);
            dayObj.put("revenue", dayRev);
            dayObj.put("items", itemViews);
            days.add(dayObj);
        }

        return Map.of(
            "weekStart", wk.toString(),
            "weekEnd", wkEnd.toString(),
            "totalWeekTiffins", totalTiffins,
            "totalWeekRevenue", Math.round(totalRev * 100.0) / 100.0,
            "days", days
        );
    }

    @GetMapping("/menu")
    public Map<String, Object> getAdminMenu(
        @PathVariable String slug,
        @RequestParam(required = false) String weekStart,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());
        LocalDate wk = AnalyticsService.getWeekStart(
            weekStart != null && !weekStart.isBlank() ? LocalDate.parse(weekStart) : LocalDate.now()
        );
        List<WeeklyMenuItem> items = menuRepo.findByTenantIdAndWeekStartOrderByDayOfWeekAscMealSlotDesc(t.getId(), wk);
        List<MenuAddOn> addons = addonRepo.findByTenantIdOrderByIdAsc(t.getId());
        List<SpecialMenuItem> specials = specialRepo.findByTenantIdOrderBySpecialDateDescIdDesc(t.getId());
        return Map.of(
            "weekStart", wk.toString(),
            "weekEnd", wk.plusDays(6).toString(),
            "mealMode", t.getMealMode(),
            "items", items,
            "addons", addons,
            "specials", specials
        );
    }

    @PostMapping("/menu")
    public Map<String, Object> saveMenuItem(
        @PathVariable String slug,
        @RequestBody MenuItemRequest body,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());

        LocalDate wk = AnalyticsService.getWeekStart(
            body.weekStart() != null && !body.weekStart().isBlank() ? LocalDate.parse(body.weekStart()) : LocalDate.now()
        );
        String slot = body.mealSlot() == null ? "Lunch" : body.mealSlot().trim();
        if (body.dayOfWeek() < 0 || body.dayOfWeek() > 6
            || (!"Lunch".equals(slot) && !"Dinner".equals(slot) && !"Tiffin".equals(slot))
            || body.title() == null || body.title().isBlank() || body.price() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Valid day (0-6), slot (Tiffin/Lunch/Dinner), title, and price > 0 required");
        }

        WeeklyMenuItem item;
        if (body.id() != null) {
            item = menuRepo.findByIdAndTenantId(body.id(), t.getId())
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Menu item not found"));
        } else {
            item = menuRepo.findByTenantIdAndWeekStartAndDayOfWeekAndMealSlot(
                t.getId(), wk, body.dayOfWeek(), slot
            ).orElseGet(WeeklyMenuItem::new);
        }

        item.setTenantId(t.getId());
        item.setWeekStart(wk);
        item.setDayOfWeek(body.dayOfWeek());
        item.setMealSlot(slot);
        item.setTitle(body.title().trim());
        item.setItemsDescription(body.itemsDescription() == null ? "" : body.itemsDescription().trim());
        item.setPrice(body.price());
        item.setDietType(body.dietType() == null ? "Veg" : body.dietType().trim());
        item.setAvailable(body.available() == null || body.available());
        item.setUpdatedAt(Instant.now());
        item = menuRepo.save(item);
        return Map.of("item", item);
    }

    @DeleteMapping("/menu/{itemId}")
    public Map<String, Object> deleteMenuItem(
        @PathVariable String slug,
        @PathVariable Long itemId,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());
        menuRepo.findByIdAndTenantId(itemId, t.getId()).ifPresent(menuRepo::delete);
        return Map.of("deleted", itemId);
    }

    @PostMapping("/menu/copy-previous")
    public Map<String, Object> copyPreviousMenu(
        @PathVariable String slug,
        @RequestBody CopyMenuRequest body,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());
        LocalDate targetWk = AnalyticsService.getWeekStart(
            body.weekStart() != null && !body.weekStart().isBlank() ? LocalDate.parse(body.weekStart()) : LocalDate.now()
        );
        LocalDate prevWk = targetWk.minusWeeks(1);
        List<WeeklyMenuItem> prevItems = menuRepo.findByTenantIdAndWeekStartOrderByDayOfWeekAscMealSlotDesc(t.getId(), prevWk);
        if (prevItems.isEmpty()) {
            throw new ApiException(HttpStatus.NOT_FOUND, "No menu found in the previous week");
        }
        int copied = 0;
        for (WeeklyMenuItem src : prevItems) {
            if (menuRepo.findByTenantIdAndWeekStartAndDayOfWeekAndMealSlot(
                t.getId(), targetWk, src.getDayOfWeek(), src.getMealSlot()
            ).isEmpty()) {
                WeeklyMenuItem copy = new WeeklyMenuItem();
                copy.setTenantId(t.getId());
                copy.setWeekStart(targetWk);
                copy.setDayOfWeek(src.getDayOfWeek());
                copy.setMealSlot(src.getMealSlot());
                copy.setTitle(src.getTitle());
                copy.setItemsDescription(src.getItemsDescription());
                copy.setPrice(src.getPrice());
                copy.setDietType(src.getDietType());
                copy.setAvailable(src.isAvailable());
                menuRepo.save(copy);
                copied++;
            }
        }
        return Map.of("copiedCount", copied, "weekStart", targetWk.toString());
    }

    // --- Sub-Items / Add-Ons Management ---
    @PostMapping("/addons")
    public Map<String, Object> saveAddOn(
        @PathVariable String slug,
        @RequestBody AddOnRequest body,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());
        if (body.name() == null || body.name().isBlank() || body.price() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Add-on name and price > 0 are required");
        }
        MenuAddOn addon = body.id() != null
            ? addonRepo.findByIdAndTenantId(body.id(), t.getId()).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Add-on not found"))
            : new MenuAddOn();
        addon.setTenantId(t.getId());
        addon.setName(body.name().trim());
        addon.setPrice(body.price());
        addon.setUnitLabel(body.unitLabel() == null || body.unitLabel().isBlank() ? "per item" : body.unitLabel().trim());
        addon.setAvailable(body.available() == null || body.available());
        addon = addonRepo.save(addon);
        return Map.of("addon", addon);
    }

    @DeleteMapping("/addons/{addonId}")
    public Map<String, Object> deleteAddOn(
        @PathVariable String slug,
        @PathVariable Long addonId,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());
        addonRepo.findByIdAndTenantId(addonId, t.getId()).ifPresent(addonRepo::delete);
        return Map.of("deleted", addonId);
    }

    // --- Any-Day Specials Management ---
    @PostMapping("/specials")
    public Map<String, Object> saveSpecial(
        @PathVariable String slug,
        @RequestBody SpecialItemRequest body,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());
        if (body.title() == null || body.title().isBlank() || body.price() <= 0 || body.specialDate() == null) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Special date, title, and price > 0 are required");
        }
        SpecialMenuItem sp = body.id() != null
            ? specialRepo.findByIdAndTenantId(body.id(), t.getId()).orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Special not found"))
            : new SpecialMenuItem();
        sp.setTenantId(t.getId());
        sp.setSpecialDate(LocalDate.parse(body.specialDate()));
        sp.setTitle(body.title().trim());
        sp.setDescription(body.description() == null ? "" : body.description().trim());
        sp.setPrice(body.price());
        sp.setDietType(body.dietType() == null ? "Veg" : body.dietType().trim());
        sp.setAvailable(body.available() == null || body.available());
        sp.setUpdatedAt(Instant.now());
        sp = specialRepo.save(sp);
        return Map.of("special", sp);
    }

    @DeleteMapping("/specials/{specialId}")
    public Map<String, Object> deleteSpecial(
        @PathVariable String slug,
        @PathVariable Long specialId,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());
        specialRepo.findByIdAndTenantId(specialId, t.getId()).ifPresent(specialRepo::delete);
        return Map.of("deleted", specialId);
    }

    // --- Payments & Cash Approvals ---
    @GetMapping("/payments")
    public Map<String, Object> listPaymentsAndCashRequests(@PathVariable String slug, HttpServletRequest req) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());
        List<CustomerUser> users = userRepo.findByTenantIdOrderByNameAsc(t.getId());
        Map<Long, CustomerUser> byId = users.stream().collect(Collectors.toMap(CustomerUser::getId, u -> u));

        List<TiffinOrder> allOrders = orderRepo.findByTenantIdOrderByCreatedAtDescIdDesc(t.getId());
        List<Map<String, Object>> orderViews = allOrders.stream().map(o -> {
            CustomerUser u = byId.get(o.getUserId());
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId());
            m.put("customerName", u != null ? u.getName() : "Customer");
            m.put("customerPhone", u != null ? u.getPhone() : "");
            m.put("customerEmail", u != null ? u.getEmail() : "");
            m.put("weekStart", o.getWeekStart().toString());
            m.put("totalAmount", o.getTotalAmount());
            m.put("paymentMethod", o.getPaymentMethod());
            m.put("paymentStatus", o.getPaymentStatus());
            m.put("paymentScreenshot", o.getPaymentScreenshot());
            m.put("paymentNote", o.getPaymentNote());
            m.put("createdAt", o.getCreatedAt().toString());
            m.put("items", itemRepo.findByOrderId(o.getId()));
            m.put("addons", orderAddonRepo.findByOrderId(o.getId()));
            return m;
        }).toList();

        List<CustomerPublicDto> cashRequests = users.stream()
            .filter(u -> !"NOT_REQUESTED".equals(u.getCashApprovalStatus()))
            .map(u -> TenantStorefrontController.toCustomerDto(u, 0))
            .toList();

        return Map.of("orders", orderViews, "cashRequests", cashRequests);
    }

    @PatchMapping("/orders/{orderId}/payment")
    public Map<String, Object> updateOrderPayment(
        @PathVariable String slug,
        @PathVariable Long orderId,
        @RequestBody PaymentApprovalRequest body,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());
        return Map.of("orderId",orderId,"paymentStatus",payments.reviewOrder(t.getId(),orderId,body.status()));
    }

    @GetMapping("/cash-requests")
    public Map<String,Object> cashRequests(@PathVariable String slug, HttpServletRequest req) {
        Long t=authService.requireTenant(slug).getId();
        authService.requireAdmin(req,t);
        return Map.of("cashRequests", userRepo.findByTenantIdOrderByNameAsc(t).stream()
            .filter(u -> !"NOT_REQUESTED".equals(u.getCashApprovalStatus()))
            .sorted(Comparator.comparing(u -> !"PENDING".equals(u.getCashApprovalStatus())))
            .map(u -> TenantStorefrontController.toCustomerDto(u,0)).toList());
    }

    @GetMapping("/orders/{id}/proof")
    public Map<String,String> orderProof(@PathVariable String slug,@PathVariable Long id,HttpServletRequest req) {
        Long t=authService.requireTenant(slug).getId();
        authService.requireAdmin(req,t);
        return Map.of("proof",orderRepo.findByIdAndTenantId(id,t).map(TiffinOrder::getPaymentScreenshot)
            .orElseThrow(()->new ApiException(HttpStatus.NOT_FOUND,"Receipt not found")));
    }

    @PatchMapping("/customers/{customerId}/cash-approval")
    public Map<String, Object> updateCashApproval(
        @PathVariable String slug,
        @PathVariable Long customerId,
        @RequestBody CashApprovalActionRequest body,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());
        CustomerUser u = userRepo.findByIdAndTenantId(customerId, t.getId())
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Customer not found"));
        String status = body.status() == null ? "" : body.status().trim().toUpperCase();
        if (!"APPROVED".equals(status) && !"REJECTED".equals(status)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Status must be APPROVED or REJECTED");
        }
        u.setCashApprovalStatus(status);
        u = userRepo.save(u);
        return Map.of("customer", TenantStorefrontController.toCustomerDto(u, 0));
    }

    @RequestMapping(value="/delivery-route", method={RequestMethod.GET, RequestMethod.POST})
    public DeliveryRouteResponse deliveryRoute(
        @PathVariable String slug,
        @RequestParam(required = false) String date,
        @RequestParam(defaultValue = "All") String slot,
        @RequestParam(defaultValue = "true") boolean returnToDepot,
        @RequestParam(defaultValue = "false") boolean includeDelivered,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());
        LocalDate targetDate = (date != null && !date.isBlank()) ? LocalDate.parse(date) : LocalDate.now();

        List<OrderItem> items = itemRepo.findByTenantIdAndDeliveryDateOrderByIdAsc(t.getId(), targetDate)
            .stream()
            .filter(i -> i.getDeliveryStatus() != OrderItem.DeliveryStatus.cancelled)
            .filter(i -> "All".equals(slot) || slot.equals(i.getMealSlot()))
            .filter(i -> includeDelivered || i.getDeliveryStatus() != OrderItem.DeliveryStatus.delivered)
            .toList();

        Map<Long, CustomerUser> users = userRepo.findByTenantIdOrderByNameAsc(t.getId())
            .stream().collect(Collectors.toMap(CustomerUser::getId, u -> u));

        Map<Long, List<OrderItem>> byUser = new LinkedHashMap<>();
        for (OrderItem it : items) {
            byUser.computeIfAbsent(it.getUserId(), k -> new ArrayList<>()).add(it);
        }

        List<UnmatchedStop> unmatched = new ArrayList<>();
        boolean demo=false;
        List<RouteStopDto> rawStops = new ArrayList<>();
        for (var entry : byUser.entrySet()) {
            CustomerUser u = users.get(entry.getKey());
            if (u == null) continue;
            List<OrderItem> uItems = entry.getValue();
            int totalTiffins = uItems.stream().mapToInt(OrderItem::getQuantity).sum();
            boolean allDelivered = uItems.stream().allMatch(i -> i.getDeliveryStatus() == OrderItem.DeliveryStatus.delivered);
            List<RouteItemSummary> summaries = uItems.stream().map(i -> new RouteItemSummary(
                i.getId(), i.getMealSlot(), i.getItemTitle(), i.getQuantity(), i.getDeliveryStatus().name(), i.getAddons()
            )).toList();
            List<Long> ids = uItems.stream().map(OrderItem::getId).toList();

            if (!"NRCAN".equals(u.getAddressSource()) && !"DEMO".equals(u.getAddressSource())) {
                unmatched.add(new UnmatchedStop(u.getId(),u.getName(),u.getAddress(),u.getPhone(),u.getLandmark(),summaries));
                continue;
            }
            demo |= "DEMO".equals(u.getAddressSource());
            rawStops.add(new RouteStopDto(
                u.getId(), u.getName(), u.getPhone(),
                u.getAddress().isBlank() ? "Address not provided" : u.getAddress(),
                u.getLandmark(), u.getLat(), u.getLng(), totalTiffins,
                summaries, ids, allDelivered, 0, 0.0, 0.0, 0
            ));
        }

        DepotDto depot = new DepotDto(t.getName(), t.getKitchenAddress(), t.getKitchenLat(), t.getKitchenLng());
        String mode = "ESTIMATE";
        if ("POST".equals(req.getMethod())) {
            mode = req.getHeader("X-Route-Mode");
            if (!"ROAD".equals(mode))
                throw new ApiException(HttpStatus.BAD_REQUEST, "Choose road routing.");
        }
        return routeService.optimize(targetDate.toString(), slot, depot, rawStops, returnToDepot, unmatched, demo, mode);
    }

    @PatchMapping("/order-items/status")
    public Map<String, Object> updateOrderItemsStatus(
        @PathVariable String slug,
        @RequestBody UpdateOrderStatusRequest body,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());
        if (body.ids() == null || body.ids().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Item IDs required");
        }
        OrderItem.DeliveryStatus status;
        try {
            status = OrderItem.DeliveryStatus.valueOf(body.status());
        } catch (Exception e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Invalid delivery status");
        }
        List<OrderItem> found = itemRepo.findByTenantIdAndIdIn(t.getId(), body.ids());
        for (OrderItem it : found) {
            it.setDeliveryStatus(status);
            if (status == OrderItem.DeliveryStatus.delivered && it.getDeliveredAt() == null) {
                it.setDeliveredAt(Instant.now());
            }
        }
        itemRepo.saveAll(found);
        return Map.of("updated", found.size(), "status", status.name());
    }

    @GetMapping("/customers")
    public Map<String, Object> customers(@PathVariable String slug, HttpServletRequest req) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());
        List<CustomerUser> users = userRepo.findByTenantIdOrderByNameAsc(t.getId());
        List<CustomerPublicDto> list = users.stream().map(u -> {
            long total = itemRepo.findByTenantIdAndUserIdOrderByDeliveryDateDesc(t.getId(), u.getId()).stream()
                .filter(i -> i.getDeliveryStatus() != OrderItem.DeliveryStatus.cancelled)
                .mapToLong(OrderItem::getQuantity).sum();
            return TenantStorefrontController.toCustomerDto(u, total);
        }).toList();
        return Map.of("customers", list);
    }

    @PutMapping("/settings")
    public Map<String, Object> updateSettings(
        @PathVariable String slug,
        @RequestBody UpdateTenantSettingsRequest body,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        authService.requireAdmin(req, t.getId());
        if (body.name() != null && !body.name().isBlank()) t.setName(body.name().trim());
        if (body.tagline() != null) t.setTagline(body.tagline().trim());
        if (body.description() != null) t.setDescription(body.description().trim());
        if (body.accentColor() != null && !body.accentColor().isBlank()) t.setAccentColor(body.accentColor().trim());
        if (body.currencySymbol() != null && !body.currencySymbol().isBlank()) t.setCurrencySymbol(body.currencySymbol().trim());
        if (body.kitchenAddress() != null && !body.kitchenAddress().isBlank()) t.setKitchenAddress(body.kitchenAddress().trim());
        if (body.kitchenLat() != null) t.setKitchenLat(body.kitchenLat());
        if (body.kitchenLng() != null) t.setKitchenLng(body.kitchenLng());
        if (body.phone() != null) t.setPhone(body.phone().trim());
        if (body.mealMode() != null && ("SINGLE".equals(body.mealMode()) || "LUNCH_DINNER".equals(body.mealMode()))) {
            t.setMealMode(body.mealMode());
        }
        if (body.orderCutoffTime() != null && !body.orderCutoffTime().isBlank()) t.setOrderCutoffTime(body.orderCutoffTime().trim());
        if (body.timezone() != null && !body.timezone().isBlank()) t.setTimezone(body.timezone().trim());
        if (body.interacEmail() != null) t.setInteracEmail(body.interacEmail().trim());
        if (body.whatsappNumber() != null) t.setWhatsappNumber(body.whatsappNumber().trim());
        t = tenantRepo.save(t);
        return Map.of("tenant", PlatformController.toPublicDto(t, userRepo.countByTenantId(t.getId()), menuRepo.countByTenantId(t.getId())));
    }
}
