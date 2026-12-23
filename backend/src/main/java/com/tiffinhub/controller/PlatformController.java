package com.tiffinhub.controller;

import com.tiffinhub.dto.Dtos.*;
import com.tiffinhub.model.Tenant;
import com.tiffinhub.repository.CustomerUserRepository;
import com.tiffinhub.repository.TenantRepository;
import com.tiffinhub.repository.WeeklyMenuItemRepository;
import com.tiffinhub.service.AuthService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/tenants")
public class PlatformController {
    private final TenantRepository tenantRepo;
    private final CustomerUserRepository userRepo;
    private final WeeklyMenuItemRepository menuRepo;
    private final AuthService authService;
    private final SuperAdminController superAdminController;

    public PlatformController(
        TenantRepository tenantRepo,
        CustomerUserRepository userRepo,
        WeeklyMenuItemRepository menuRepo,
        AuthService authService,
        SuperAdminController superAdminController
    ) {
        this.tenantRepo = tenantRepo;
        this.userRepo = userRepo;
        this.menuRepo = menuRepo;
        this.authService = authService;
        this.superAdminController = superAdminController;
    }

    @GetMapping
    public Map<String, Object> listTenants() {
        List<TenantPublicDto> list = tenantRepo.findAll().stream()
            .filter(Tenant::isActive)
            .sorted(Comparator.comparing(Tenant::getId))
            .map(t -> toPublicDto(t, userRepo.countByTenantId(t.getId()), menuRepo.countByTenantId(t.getId())))
            .toList();
        return Map.of("tenants", list);
    }

    @PostMapping
    public ResponseEntity<Map<String, Object>> createTenant(
        @RequestBody CreateTenantRequest req,
        HttpServletRequest httpReq
    ) {
        authService.requireSuperAdmin(httpReq);
        return superAdminController.createTenantEntity(req);
    }

    public static TenantPublicDto toPublicDto(Tenant t, long customerCount, long menuCount) {
        return new TenantPublicDto(
            t.getId(), t.getSlug(), t.getName(), t.getTagline(), t.getDescription(),
            t.getAccentColor(), t.getCurrencySymbol(), t.getKitchenAddress(),
            t.getKitchenLat(), t.getKitchenLng(), t.getPhone(), t.getEmail(),
            t.getAdminName(), t.getMealMode(), t.getOrderCutoffTime(), t.getTimezone(),
            t.getInteracEmail(), t.getWhatsappNumber(), t.isActive(),
            customerCount, menuCount
        );
    }
}
