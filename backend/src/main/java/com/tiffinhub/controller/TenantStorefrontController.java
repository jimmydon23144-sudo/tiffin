package com.tiffinhub.controller;

import com.tiffinhub.controller.GlobalExceptionHandler.ApiException;
import com.tiffinhub.dto.Dtos.*;
import com.tiffinhub.model.*;
import com.tiffinhub.repository.*;
import com.tiffinhub.service.AnalyticsService;
import com.tiffinhub.service.AuthService;
import com.tiffinhub.service.GeocodingService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.Instant;
import java.time.LocalDate;
import java.util.*;

@RestController
@RequestMapping("/api/t/{slug}")
public class TenantStorefrontController {
    private static final String[] DAY_NAMES = {
        "Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday"
    };

    private final AuthService authService;
    private final GeocodingService geocodingService;
    private final CustomerUserRepository userRepo;
    private final WeeklyMenuItemRepository menuRepo;
    private final MenuAddOnRepository addonRepo;
    private final SpecialMenuItemRepository specialRepo;
    private final TiffinOrderRepository orderRepo;
    private final OrderItemRepository itemRepo;
    private final OrderAddOnRepository orderAddonRepo;

    public TenantStorefrontController(
        AuthService authService,
        GeocodingService geocodingService,
        CustomerUserRepository userRepo,
        WeeklyMenuItemRepository menuRepo,
        MenuAddOnRepository addonRepo,
        SpecialMenuItemRepository specialRepo,
        TiffinOrderRepository orderRepo,
        OrderItemRepository itemRepo,
        OrderAddOnRepository orderAddonRepo
    ) {
        this.authService = authService;
        this.geocodingService = geocodingService;
        this.userRepo = userRepo;
        this.menuRepo = menuRepo;
        this.addonRepo = addonRepo;
        this.specialRepo = specialRepo;
        this.orderRepo = orderRepo;
        this.itemRepo = itemRepo;
        this.orderAddonRepo = orderAddonRepo;
    }

    @PostMapping("/addresses")
    public List<GeocodingService.Suggestion> addresses(@PathVariable String slug,@RequestBody AddressSearch search) {
        return geocodingService.search(authService.requireTenant(slug).getId(),search.query());
    }

    @GetMapping("/info")
    public Map<String, Object> info(@PathVariable String slug, HttpServletRequest req) {
        Tenant t = authService.requireTenant(slug);
        CustomerUser cust = authService.findActiveCustomer(req, t.getId()).orElse(null);
        boolean isAdmin = authService.isActiveAdmin(req, t.getId());
        LocalDate tenantToday = authService.getTenantToday(t);
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("tenant", PlatformController.toPublicDto(t, userRepo.countByTenantId(t.getId()), menuRepo.countByTenantId(t.getId())));
        resp.put("customer", cust != null ? toCustomerDto(cust, 0) : null);
        resp.put("isAdmin", isAdmin);
        resp.put("currentWeekStart", AnalyticsService.getWeekStart(tenantToday).toString());
        resp.put("today", tenantToday.toString());
        resp.put("todayOrderOpen", authService.isTodayOrderOpen(t));
        return resp;
    }

    @PostMapping("/auth/register")
    public ResponseEntity<Map<String, Object>> register(
        @PathVariable String slug,
        @RequestBody RegisterCustomerRequest body
    ) {
        Tenant t = authService.requireTenant(slug);
        String name = body.name() == null ? "" : body.name().trim();
        String email = body.email() == null ? "" : body.email().trim().toLowerCase();
        String phone = body.phone() == null ? "" : body.phone().trim();
        String address = body.address() == null ? "" : body.address().trim();
        String pw = body.password() == null ? "" : body.password();

        if (name.isEmpty() || email.isEmpty() || phone.isEmpty() || address.isEmpty() || pw.length() < 4) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Name, email, phone, address, and password (min 4 chars) are required");
        }
        if (userRepo.findByTenantIdAndEmailIgnoreCase(t.getId(), email).isPresent()) {
            throw new ApiException(HttpStatus.CONFLICT, "An account with this email already exists");
        }

        CustomerUser u = new CustomerUser();
        u.setTenantId(t.getId());
        u.setName(name);
        u.setEmail(email);
        u.setPhone(phone);
        geocodingService.apply(u,address,body.addressToken());
        u.setLandmark(body.landmark() == null ? "" : body.landmark().trim());
        u.setPasswordHash(authService.hashPassword(pw));
        u = userRepo.save(u);

        String token = authService.createSession(t.getId(), AuthSession.Role.CUSTOMER, u.getId());
        String cookie = authService.buildCookieHeader(AuthService.CUST_COOKIE, token, 86400 * 7);
        return ResponseEntity.status(HttpStatus.CREATED)
            .header(HttpHeaders.SET_COOKIE, cookie)
            .body(Map.of("customer", toCustomerDto(u, 0), "token", token));
    }

    @PostMapping("/auth/login")
    public ResponseEntity<Map<String, Object>> login(
        @PathVariable String slug,
        @RequestBody LoginRequest body
    ) {
        Tenant t = authService.requireTenant(slug);
        String email = body.email() == null ? "" : body.email().trim().toLowerCase();
        CustomerUser u = userRepo.findByTenantIdAndEmailIgnoreCase(t.getId(), email)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password"));
        if (!authService.verifyPassword(body.password() == null ? "" : body.password(), u.getPasswordHash())) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid email or password");
        }
        String token = authService.createSession(t.getId(), AuthSession.Role.CUSTOMER, u.getId());
        String cookie = authService.buildCookieHeader(AuthService.CUST_COOKIE, token, 86400 * 7);
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, cookie)
            .body(Map.of("customer", toCustomerDto(u, 0), "token", token));
    }

    @PostMapping("/auth/logout")
    public ResponseEntity<Map<String, Object>> logout(HttpServletRequest req) {
        authService.deleteSession(authService.extractToken(req, AuthService.CUST_COOKIE));
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, authService.buildCookieHeader(AuthService.CUST_COOKIE, "", 0))
            .body(Map.of("ok", true));
    }

    @GetMapping("/profile")
    public Map<String, Object> getProfile(@PathVariable String slug, HttpServletRequest req) {
        Tenant t = authService.requireTenant(slug);
        CustomerUser u = authService.requireCustomer(req, t.getId());
        return Map.of("customer", toCustomerDto(u, 0));
    }

    @PutMapping("/profile")
    public Map<String, Object> updateProfile(
        @PathVariable String slug,
        @RequestBody UpdateProfileRequest body,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        CustomerUser u = authService.requireCustomer(req, t.getId());

        String name = body.name() == null ? u.getName() : body.name().trim();
        String email = body.email() == null ? u.getEmail() : body.email().trim().toLowerCase();
        String phone = body.phone() == null ? "" : body.phone().trim();
        String address = body.address() == null ? "" : body.address().trim();
        if (name.isEmpty() || email.isEmpty() || phone.isEmpty() || address.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Name, email, phone, and address are required");
        }
        if (!email.equalsIgnoreCase(u.getEmail())) {
            userRepo.findByTenantIdAndEmailIgnoreCase(t.getId(), email).ifPresent(other -> {
                if (!other.getId().equals(u.getId())) {
                    throw new ApiException(HttpStatus.CONFLICT, "Email already in use");
                }
            });
        }

        u.setName(name);
        u.setEmail(email);
        u.setPhone(phone);
        geocodingService.apply(u,address,body.addressToken());
        u.setLandmark(body.landmark() == null ? "" : body.landmark().trim());
        userRepo.save(u);
        return Map.of("customer", toCustomerDto(u, 0));
    }

    @PostMapping("/cash-request")
    public Map<String, Object> requestCashPayment(
        @PathVariable String slug,
        @RequestBody(required = false) CashRequestDto body,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        CustomerUser u = authService.requireCustomer(req, t.getId());
        if ("APPROVED".equals(u.getCashApprovalStatus())) {
            return Map.of("customer", toCustomerDto(u, 0));
        }
        u.setCashApprovalStatus("PENDING");
        u.setCashRequestNote(body != null && body.note() != null ? body.note().trim() : "Requested cash payment via storefront");
        u.setCashRequestedAt(Instant.now());
        u = userRepo.save(u);
        return Map.of("customer", toCustomerDto(u, 0));
    }

    @GetMapping("/menu")
    public Map<String, Object> getWeeklyMenu(
        @PathVariable String slug,
        @RequestParam(required = false) String weekStart
    ) {
        Tenant t = authService.requireTenant(slug);
        LocalDate today = authService.getTenantToday(t);
        boolean todayOpen = authService.isTodayOrderOpen(t);
        LocalDate wk = AnalyticsService.getWeekStart(
            weekStart != null && !weekStart.isBlank() ? LocalDate.parse(weekStart) : today
        );
        List<WeeklyMenuItem> items = menuRepo.findByTenantIdAndWeekStartOrderByDayOfWeekAscMealSlotDesc(t.getId(), wk);
        boolean singleMode = "SINGLE".equalsIgnoreCase(t.getMealMode());

        List<Map<String, Object>> days = new ArrayList<>();
        for (int i = 0; i < 7; i++) {
            final int idx = i;
            LocalDate d = wk.plusDays(i);
            boolean isPast = d.isBefore(today);
            boolean isToday = d.equals(today);
            boolean canOrder = !isPast && (!isToday || todayOpen);

            List<WeeklyMenuItem> dayMeals = items.stream()
                .filter(m -> m.getDayOfWeek() == idx && m.isAvailable())
                .filter(m -> singleMode
                    ? ("Tiffin".equalsIgnoreCase(m.getMealSlot()) || "Lunch".equalsIgnoreCase(m.getMealSlot()))
                    : ("Lunch".equalsIgnoreCase(m.getMealSlot()) || "Dinner".equalsIgnoreCase(m.getMealSlot())))
                .toList();

            Map<String, Object> dayObj = new LinkedHashMap<>();
            dayObj.put("dayOfWeek", idx);
            dayObj.put("dayName", DAY_NAMES[idx]);
            dayObj.put("date", d.toString());
            dayObj.put("isPast", isPast);
            dayObj.put("isToday", isToday);
            dayObj.put("cutoffPassed", isToday && !todayOpen);
            dayObj.put("canOrder", canOrder);
            dayObj.put("meals", dayMeals);
            days.add(dayObj);
        }

        List<MenuAddOn> addons = addonRepo.findByTenantIdAndAvailableTrueOrderByIdAsc(t.getId());
        List<Map<String, Object>> specials = specialRepo
            .findByTenantIdAndSpecialDateGreaterThanEqualOrderBySpecialDateAscIdAsc(t.getId(), today)
            .stream()
            .filter(SpecialMenuItem::isAvailable)
            .map(s -> {
                boolean isToday = s.getSpecialDate().equals(today);
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", s.getId());
                m.put("specialDate", s.getSpecialDate().toString());
                m.put("title", s.getTitle());
                m.put("description", s.getDescription());
                m.put("price", s.getPrice());
                m.put("dietType", s.getDietType());
                m.put("canOrder", !isToday || todayOpen);
                m.put("cutoffPassed", isToday && !todayOpen);
                return m;
            }).toList();

        return Map.of(
            "weekStart", wk.toString(),
            "weekEnd", wk.plusDays(6).toString(),
            "mealMode", t.getMealMode(),
            "orderCutoffTime", t.getOrderCutoffTime(),
            "todayOrderOpen", todayOpen,
            "days", days,
            "addons", addons,
            "specials", specials
        );
    }

    @org.springframework.transaction.annotation.Transactional
    @PostMapping("/orders")
    public ResponseEntity<Map<String, Object>> placeOrder(
        @PathVariable String slug,
        @RequestBody CreateOrderRequest body,
        HttpServletRequest req
    ) {
        Tenant t = authService.requireTenant(slug);
        CustomerUser u = authService.requireCustomer(req, t.getId());
        if (body.items() == null || body.items().isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Select at least one day meal or special to order");
        }

        String payMethod = body.paymentMethod() == null ? "INTERAC" : body.paymentMethod().trim().toUpperCase();
        if (!"INTERAC".equals(payMethod) && !"CASH".equals(payMethod)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Payment method must be INTERAC or CASH");
        }

        if ("CASH".equals(payMethod)) {
            if (!"APPROVED".equals(u.getCashApprovalStatus())) {
                throw new ApiException(
                    HttpStatus.FORBIDDEN,
                    "Cash payment requires kitchen admin approval first. Request cash approval and contact the kitchen on WhatsApp."
                );
            }
        } else {
            String ss = body.paymentScreenshot() == null ? "" : body.paymentScreenshot().trim();
            if (ss.isEmpty() || !ss.startsWith("data:image/")) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Please upload your Interac e-Transfer screenshot");
            }
            if (ss.length() > 4_500_000) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Screenshot file is too large (max ~3 MB)");
            }
        }

        LocalDate today = authService.getTenantToday(t);
        boolean todayOpen = authService.isTodayOrderOpen(t);

        // A previous client can safely assign order-wide extras only for a single meal.
        boolean legacyExtras = body.addons() != null && !body.addons().isEmpty();
        if (legacyExtras && body.items().size() != 1) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Choose extras separately for each meal");
        }
        LocalDate primaryWeek = null;
        List<OrderItem> toSave = new ArrayList<>();

        for (OrderLineRequest line : body.items()) {
            if (line == null || (line.menuItemId() == null) == (line.specialItemId() == null)) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Choose exactly one meal or special per line");
            }
            if (line.quantity() < 1 || line.quantity() > 50) {
                throw new ApiException(HttpStatus.BAD_REQUEST, "Quantity must be between 1 and 50");
            }

            OrderItem oi = new OrderItem();
            oi.setTenantId(t.getId());
            oi.setUserId(u.getId());
            oi.setQuantity(line.quantity());
            if (line.specialItemId() != null) {
                SpecialMenuItem sp = specialRepo.findByIdAndTenantId(line.specialItemId(), t.getId())
                    .filter(SpecialMenuItem::isAvailable)
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Special item unavailable"));
                LocalDate delivDate = sp.getSpecialDate();
                validateOrderDate(delivDate, today, todayOpen, t.getOrderCutoffTime());
                LocalDate spWk = AnalyticsService.getWeekStart(delivDate);
                if (primaryWeek == null || spWk.isBefore(primaryWeek)) primaryWeek = spWk;

                double sub = Math.round(sp.getPrice() * line.quantity() * 100.0) / 100.0;
                oi.setSpecialItemId(sp.getId());
                oi.setDeliveryDate(delivDate);
                oi.setDayOfWeek(delivDate.getDayOfWeek().getValue() - 1);
                oi.setMealSlot("Special");
                oi.setItemTitle(sp.getTitle());
                oi.setUnitPrice(sp.getPrice());
                oi.setSubtotal(sub);
                oi.setDeliveryStatus(OrderItem.DeliveryStatus.pending);
            } else {
                WeeklyMenuItem menu = menuRepo.findByIdAndTenantId(line.menuItemId(), t.getId())
                    .filter(WeeklyMenuItem::isAvailable)
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Menu item unavailable"));
                LocalDate delivDate = menu.getWeekStart().plusDays(menu.getDayOfWeek());
                validateOrderDate(delivDate, today, todayOpen, t.getOrderCutoffTime());
                if (primaryWeek == null || menu.getWeekStart().isBefore(primaryWeek)) {
                    primaryWeek = menu.getWeekStart();
                }
                double sub = Math.round(menu.getPrice() * line.quantity() * 100.0) / 100.0;
                oi.setMenuItemId(menu.getId());
                oi.setDeliveryDate(delivDate);
                oi.setDayOfWeek(menu.getDayOfWeek());
                oi.setMealSlot(menu.getMealSlot());
                oi.setItemTitle(menu.getTitle());
                oi.setUnitPrice(menu.getPrice());
                oi.setSubtotal(sub);
                oi.setDeliveryStatus(OrderItem.DeliveryStatus.pending);
            }

            List<OrderAddOnLineRequest> extras = line.addons() == null ? List.of() : line.addons();
            if (legacyExtras) {
                if (!extras.isEmpty()) throw new ApiException(HttpStatus.BAD_REQUEST, "Duplicate extras");
                extras = body.addons();
            }
            Set<Long> seen = new HashSet<>();
            for (OrderAddOnLineRequest extra : extras) {
                if (extra == null || extra.addonId() == null || !seen.add(extra.addonId())
                    || extra.quantity() < 1 || extra.quantity() > 50) {
                    throw new ApiException(HttpStatus.BAD_REQUEST, "Specify each extra once per meal with quantity 1–50");
                }
                MenuAddOn addon = addonRepo.findByIdAndTenantId(extra.addonId(), t.getId())
                    .filter(MenuAddOn::isAvailable)
                    .orElseThrow(() -> new ApiException(HttpStatus.BAD_REQUEST, "Add-on item unavailable"));
                OrderAddOn oa = new OrderAddOn();
                oa.setTenantId(t.getId());
                oa.setAddonId(addon.getId());
                oa.setName(addon.getName());
                oa.setQuantity(extra.quantity());
                oa.setUnitPrice(addon.getPrice());
                oa.setSubtotal(Math.round(addon.getPrice() * extra.quantity() * 100.0) / 100.0);
                oi.addExtra(oa);
            }
            toSave.add(oi);
        }

        double total = toSave.stream().mapToDouble(OrderItem::getSubtotal).sum();
        TiffinOrder ord = new TiffinOrder();
        ord.setTenantId(t.getId());
        ord.setUserId(u.getId());
        ord.setWeekStart(primaryWeek != null ? primaryWeek : AnalyticsService.getWeekStart(today));
        ord.setTotalAmount(Math.round(total * 100.0) / 100.0);
        ord.setPaymentMethod(payMethod);
        ord.setPaymentStatus("CASH".equals(payMethod) ? "PENDING" : "PENDING_APPROVAL");
        ord.setPaymentScreenshot("INTERAC".equals(payMethod) ? body.paymentScreenshot() : null);
        ord.setPaymentNote(body.paymentNote() == null ? "" : body.paymentNote().trim());
        ord.setNotes(body.notes() == null ? "" : body.notes().trim());
        ord = orderRepo.save(ord);

        for (OrderItem oi : toSave) {
            oi.setOrderId(ord.getId());
            for (OrderAddOn extra : oi.getAddons()) extra.setOrderId(ord.getId());
        }
        List<OrderItem> savedItems = itemRepo.saveAll(toSave);
        List<OrderAddOn> savedAddons = savedItems.stream().flatMap(i -> i.getAddons().stream()).toList();

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
            "orderId", ord.getId(),
            "totalAmount", ord.getTotalAmount(),
            "paymentMethod", ord.getPaymentMethod(),
            "paymentStatus", ord.getPaymentStatus(),
            "items", savedItems,
            "addons", savedAddons
        ));
    }

    private void validateOrderDate(LocalDate delivDate, LocalDate today, boolean todayOpen, String cutoff) {
        if (delivDate.isBefore(today)) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "Cannot order meals from a past date (" + delivDate + ")."
            );
        }
        if (delivDate.equals(today) && !todayOpen) {
            throw new ApiException(
                HttpStatus.BAD_REQUEST,
                "Ordering for today (" + today + ") closed at " + cutoff + ". Please select tomorrow or later."
            );
        }
    }

    @GetMapping("/orders")
    public Map<String, Object> myOrders(@PathVariable String slug, HttpServletRequest req) {
        Tenant t = authService.requireTenant(slug);
        CustomerUser u = authService.requireCustomer(req, t.getId());
        List<TiffinOrder> orders = orderRepo.findByTenantIdAndUserIdOrderByCreatedAtDescIdDesc(t.getId(), u.getId());
        List<OrderItem> items = itemRepo.findByTenantIdAndUserIdOrderByDeliveryDateDesc(t.getId(), u.getId());
        List<Map<String, Object>> orderViews = orders.stream().map(o -> {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("id", o.getId());
            m.put("weekStart", o.getWeekStart().toString());
            m.put("totalAmount", o.getTotalAmount());
            m.put("paymentMethod", o.getPaymentMethod());
            m.put("paymentStatus", o.getPaymentStatus());
            m.put("paymentNote", o.getPaymentNote());
            m.put("notes", o.getNotes());
            m.put("createdAt", o.getCreatedAt().toString());
            m.put("addons", orderAddonRepo.findByOrderId(o.getId()));
            return m;
        }).toList();
        return Map.of("orders", orderViews, "scheduledItems", items);
    }

    public static CustomerPublicDto toCustomerDto(CustomerUser u, long totalTiffins) {
        return new CustomerPublicDto(
            u.getId(), u.getTenantId(), u.getName(), u.getEmail(), u.getPhone(),
            u.getAddress(), u.getLandmark(), u.getAddressSource(),
            u.getCashApprovalStatus(), u.getCashRequestNote(), totalTiffins
        );
    }
}
