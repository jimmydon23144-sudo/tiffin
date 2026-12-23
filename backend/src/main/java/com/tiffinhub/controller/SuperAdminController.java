package com.tiffinhub.controller;

import com.tiffinhub.controller.GlobalExceptionHandler.ApiException;
import com.tiffinhub.dto.Dtos.*;
import com.tiffinhub.model.AuthSession;
import com.tiffinhub.model.Tenant;
import com.tiffinhub.model.TiffinOrder;
import com.tiffinhub.model.WeeklyMenuItem;
import com.tiffinhub.repository.*;
import com.tiffinhub.service.AnalyticsService;
import com.tiffinhub.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.*;
import java.util.regex.Pattern;

@RestController
@RequestMapping("/api/super-admin")
public class SuperAdminController {
    private static final Set<String> RESERVED_SLUGS = Set.of(
        "api", "static", "assets", "admin", "login", "register", "health", "h2-console"
    );
    private static final Pattern SLUG_PATTERN = Pattern.compile("^[a-z0-9][a-z0-9-]{1,48}[a-z0-9]$");

    private final AuthService authService;
    private final TenantRepository tenantRepo;
    private final CustomerUserRepository userRepo;
    private final WeeklyMenuItemRepository menuRepo;
    private final TiffinOrderRepository orderRepo;

    public SuperAdminController(
        AuthService authService,
        TenantRepository tenantRepo,
        CustomerUserRepository userRepo,
        WeeklyMenuItemRepository menuRepo,
        TiffinOrderRepository orderRepo
    ) {
        this.authService = authService;
        this.tenantRepo = tenantRepo;
        this.userRepo = userRepo;
        this.menuRepo = menuRepo;
        this.orderRepo = orderRepo;
    }

    @GetMapping("/session")
    public Map<String, Object> session(HttpServletRequest req) {
        return Map.of("authenticated", authService.isActiveSuperAdmin(req));
    }

    @PostMapping("/login")
    public ResponseEntity<Map<String, Object>> login(@RequestBody LoginRequest body) {
        String email = body.email() == null ? "" : body.email().trim().toLowerCase();
        String pw = body.password() == null ? "" : body.password();
        if (!AuthService.SUPER_ADMIN_EMAIL.equals(email) || !AuthService.SUPER_ADMIN_PASS.equals(pw)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Invalid Super Admin email or password");
        }
        String token = authService.createSession(0L, AuthSession.Role.SUPER_ADMIN, null);
        String cookie = authService.buildCookieHeader(AuthService.SUPER_ADMIN_COOKIE, token, 86400 * 7);
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, cookie)
            .body(Map.of("authenticated", true, "token", token));
    }

    @PostMapping("/logout")
    public ResponseEntity<Map<String, Object>> logout(HttpServletRequest req) {
        authService.deleteSession(authService.extractToken(req, AuthService.SUPER_ADMIN_COOKIE));
        return ResponseEntity.ok()
            .header(HttpHeaders.SET_COOKIE, authService.buildCookieHeader(AuthService.SUPER_ADMIN_COOKIE, "", 0))
            .body(Map.of("ok", true));
    }

    @GetMapping("/tenants")
    public Map<String, Object> listAllTenants(HttpServletRequest req) {
        authService.requireSuperAdmin(req);
        List<Map<String, Object>> rows = tenantRepo.findAll().stream()
            .sorted(Comparator.comparing(Tenant::getId))
            .map(t -> {
                TenantPublicDto dto = PlatformController.toPublicDto(
                    t, userRepo.countByTenantId(t.getId()), menuRepo.countByTenantId(t.getId())
                );
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("tenant", dto);
                m.put("storefrontUrl", "/" + t.getSlug());
                m.put("adminUrl", "/" + t.getSlug() + "/admin");
                m.put("adminEmail", t.getAdminEmail());
                return m;
            }).toList();
        return Map.of("stores", rows);
    }

    @PostMapping("/tenants")
    public ResponseEntity<Map<String, Object>> createStore(
        @RequestBody CreateTenantRequest reqBody,
        HttpServletRequest req
    ) {
        authService.requireSuperAdmin(req);
        return createTenantEntity(reqBody);
    }

    public ResponseEntity<Map<String, Object>> createTenantEntity(CreateTenantRequest req) {
        String name = req.name() == null ? "" : req.name().trim();
        String rawSlug = (req.slug() != null && !req.slug().isBlank() ? req.slug() : name)
            .toLowerCase().replaceAll("[^a-z0-9]+", "-").replaceAll("^-+|-+$", "");
        if (rawSlug.length() > 50) rawSlug = rawSlug.substring(0, 50);

        String kitchenAddr = req.kitchenAddress() == null ? "" : req.kitchenAddress().trim();
        String adminEmail = req.adminEmail() == null ? "" : req.adminEmail().trim().toLowerCase();
        String adminPw = req.adminPassword() == null ? "" : req.adminPassword();

        if (name.isEmpty() || kitchenAddr.isEmpty() || adminEmail.isEmpty() || adminPw.length() < 4) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "Service name, kitchen address, admin email, and password (min 4 chars) are required");
        }
        if (!SLUG_PATTERN.matcher(rawSlug).matches() || RESERVED_SLUGS.contains(rawSlug)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "URL slug must be 3-50 lowercase letters/numbers/hyphens and not reserved");
        }
        if (tenantRepo.existsBySlug(rawSlug)) {
            throw new ApiException(HttpStatus.CONFLICT, "URL '/" + rawSlug + "' is already taken");
        }

        String mealMode = "SINGLE".equalsIgnoreCase(req.mealMode()) ? "SINGLE" : "LUNCH_DINNER";
        Tenant t = new Tenant();
        t.setSlug(rawSlug);
        t.setName(name);
        t.setTagline(req.tagline() != null && !req.tagline().isBlank() ? req.tagline().trim() : "Fresh Homestyle Tiffins Delivered Daily");
        t.setDescription(req.description() != null && !req.description().isBlank() ? req.description().trim() : "Welcome to " + name + "!");
        t.setAccentColor(req.accentColor() != null && !req.accentColor().isBlank() ? req.accentColor().trim() : "#D95D24");
        t.setCurrencySymbol(req.currencySymbol() != null && !req.currencySymbol().isBlank() ? req.currencySymbol().trim() : "$");
        t.setKitchenAddress(kitchenAddr);
        t.setKitchenLat(req.kitchenLat() != null ? req.kitchenLat() : 43.6532);
        t.setKitchenLng(req.kitchenLng() != null ? req.kitchenLng() : -79.3832);
        t.setPhone(req.phone() != null ? req.phone().trim() : "");
        t.setEmail(req.email() != null && !req.email().isBlank() ? req.email().trim() : adminEmail);
        t.setAdminName(req.adminName() != null && !req.adminName().isBlank() ? req.adminName().trim() : "Owner");
        t.setAdminEmail(adminEmail);
        t.setAdminPasswordHash(authService.hashPassword(adminPw));
        t.setMealMode(mealMode);
        t.setOrderCutoffTime(req.orderCutoffTime() != null && !req.orderCutoffTime().isBlank() ? req.orderCutoffTime().trim() : "20:00");
        t.setTimezone(req.timezone() != null && !req.timezone().isBlank() ? req.timezone().trim() : "America/Toronto");
        t.setInteracEmail(req.interacEmail() != null && !req.interacEmail().isBlank() ? req.interacEmail().trim() : adminEmail);
        t.setWhatsappNumber(req.whatsappNumber() != null ? req.whatsappNumber().trim() : (req.phone() != null ? req.phone().trim() : ""));
        t.setActive(true);
        t = tenantRepo.save(t);

        if (req.seedStarterMenu() == null || req.seedStarterMenu()) {
            LocalDate wk = AnalyticsService.getWeekStart(LocalDate.now());
            String slot = "SINGLE".equals(mealMode) ? "Tiffin" : "Lunch";
            String[][] starter = {
                {"0", slot, "Homestyle Veg Thali", "Seasonal Sabzi, Dal Tadka, 4 Roti, Basmati Rice, Raita", "13.99"},
                {"1", slot, "Special Paneer Tiffin", "Paneer Masala, Dal Fry, 4 Phulka Roti, Rice, Gulab Jamun", "15.49"},
                {"2", slot, "Comfort Rajma & Rice Box", "Rajma Curry, Aloo Jeera, 3 Roti, Steamed Rice, Boondi Raita", "13.99"},
                {"3", slot, "Healthy Millet & Dal Box", "Moong Dal, Green Veg, 2 Bhakri/Roti, Khichdi, Salad", "12.99"},
                {"4", slot, "Friday Feast Tiffin", "Chole Masala, Mix Veg, 4 Roti, Pulao, Mango Pickle", "14.99"}
            };
            for (String[] s : starter) {
                WeeklyMenuItem m = new WeeklyMenuItem();
                m.setTenantId(t.getId());
                m.setWeekStart(wk);
                m.setDayOfWeek(Integer.parseInt(s[0]));
                m.setMealSlot(s[1]);
                m.setTitle(s[2]);
                m.setItemsDescription(s[3]);
                m.setPrice(Double.parseDouble(s[4]));
                m.setDietType("Veg");
                m.setAvailable(true);
                menuRepo.save(m);
            }
        }

        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
            "tenant", PlatformController.toPublicDto(t, 0, menuRepo.countByTenantId(t.getId())),
            "storefrontUrl", "/" + t.getSlug(),
            "adminUrl", "/" + t.getSlug() + "/admin"
        ));
    }

    @PatchMapping("/tenants/{id}/status")
    public Map<String, Object> toggleTenantStatus(
        @PathVariable Long id,
        @RequestBody Map<String, Boolean> body,
        HttpServletRequest req
    ) {
        authService.requireSuperAdmin(req);
        Tenant t = tenantRepo.findById(id)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Store not found"));
        t.setActive(Boolean.TRUE.equals(body.get("active")));
        t = tenantRepo.save(t);
        return Map.of("tenant", PlatformController.toPublicDto(t, userRepo.countByTenantId(t.getId()), menuRepo.countByTenantId(t.getId())));
    }
}
