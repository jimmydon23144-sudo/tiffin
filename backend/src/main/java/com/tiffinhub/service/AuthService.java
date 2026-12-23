package com.tiffinhub.service;

import com.tiffinhub.controller.GlobalExceptionHandler.ApiException;
import com.tiffinhub.model.AuthSession;
import com.tiffinhub.model.CustomerUser;
import com.tiffinhub.model.Tenant;
import com.tiffinhub.repository.AuthSessionRepository;
import com.tiffinhub.repository.CustomerUserRepository;
import com.tiffinhub.repository.TenantRepository;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseCookie;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.*;
import java.util.Base64;
import java.util.Optional;

@Service
public class AuthService {
    public static final String CUST_COOKIE = "th_cust_session";
    public static final String ADMIN_COOKIE = "th_admin_session";
    public static final String SUPER_ADMIN_COOKIE = "th_super_admin_session";

    public static final String SUPER_ADMIN_EMAIL = "superadmin@tiffinhub.ca";
    public static final String SUPER_ADMIN_PASS = "super123";

    private final BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
    private final SecureRandom random = new SecureRandom();
    private final AuthSessionRepository sessionRepo;
    private final TenantRepository tenantRepo;
    private final CustomerUserRepository userRepo;

    public AuthService(
        AuthSessionRepository sessionRepo,
        TenantRepository tenantRepo,
        CustomerUserRepository userRepo
    ) {
        this.sessionRepo = sessionRepo;
        this.tenantRepo = tenantRepo;
        this.userRepo = userRepo;
    }

    public String hashPassword(String raw) {
        return encoder.encode(raw);
    }

    public boolean verifyPassword(String raw, String hash) {
        return encoder.matches(raw, hash);
    }

    public Tenant requireTenant(String slug) {
        Tenant t = tenantRepo.findBySlug(slug)
            .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "Tiffin service '" + slug + "' not found"));
        if (!t.isActive()) {
            throw new ApiException(HttpStatus.FORBIDDEN, "This tiffin service is currently paused by platform admin");
        }
        return t;
    }

    public ZoneId getTenantZone(Tenant t) {
        try {
            return ZoneId.of(t.getTimezone() != null && !t.getTimezone().isBlank() ? t.getTimezone() : "America/Toronto");
        } catch (Exception e) {
            return ZoneId.of("America/Toronto");
        }
    }

    public LocalDate getTenantToday(Tenant t) {
        return LocalDate.now(getTenantZone(t));
    }

    public boolean isTodayOrderOpen(Tenant t) {
        ZoneId zone = getTenantZone(t);
        LocalTime nowTime = LocalTime.now(zone);
        LocalTime cutoff;
        try {
            cutoff = LocalTime.parse(t.getOrderCutoffTime() != null ? t.getOrderCutoffTime() : "20:00");
        } catch (Exception e) {
            cutoff = LocalTime.of(20, 0);
        }
        return !nowTime.isAfter(cutoff);
    }

    public String createSession(Long tenantId, AuthSession.Role role, Long userId) {
        byte[] buf = new byte[32];
        random.nextBytes(buf);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
        AuthSession sess = new AuthSession();
        sess.setToken(token);
        sess.setTenantId(tenantId);
        sess.setRole(role);
        sess.setUserId(userId);
        sess.setExpiresAt(Instant.now().plus(Duration.ofDays(7)));
        sessionRepo.save(sess);
        return token;
    }

    public void deleteSession(String token) {
        if (token != null && !token.isBlank()) {
            sessionRepo.deleteById(token);
        }
    }

    public Optional<CustomerUser> findActiveCustomer(HttpServletRequest req, Long tenantId) {
        String token = extractToken(req, CUST_COOKIE);
        if (token == null) return Optional.empty();
        return sessionRepo.findById(token)
            .filter(s -> s.getExpiresAt().isAfter(Instant.now()))
            .filter(s -> s.getRole() == AuthSession.Role.CUSTOMER && s.getTenantId().equals(tenantId))
            .flatMap(s -> userRepo.findByIdAndTenantId(s.getUserId(), tenantId));
    }

    public CustomerUser requireCustomer(HttpServletRequest req, Long tenantId) {
        return findActiveCustomer(req, tenantId)
            .orElseThrow(() -> new ApiException(HttpStatus.UNAUTHORIZED, "Please sign in as a customer"));
    }

    public boolean isActiveAdmin(HttpServletRequest req, Long tenantId) {
        String token = extractToken(req, ADMIN_COOKIE);
        if (token == null) return false;
        return sessionRepo.findById(token)
            .filter(s -> s.getExpiresAt().isAfter(Instant.now()))
            .filter(s -> s.getRole() == AuthSession.Role.ADMIN && s.getTenantId().equals(tenantId))
            .isPresent();
    }

    public void requireAdmin(HttpServletRequest req, Long tenantId) {
        if (!isActiveAdmin(req, tenantId)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Admin authentication required");
        }
    }

    public boolean isActiveSuperAdmin(HttpServletRequest req) {
        String token = extractToken(req, SUPER_ADMIN_COOKIE);
        if (token == null) return false;
        return sessionRepo.findById(token)
            .filter(s -> s.getExpiresAt().isAfter(Instant.now()))
            .filter(s -> s.getRole() == AuthSession.Role.SUPER_ADMIN)
            .isPresent();
    }

    public void requireSuperAdmin(HttpServletRequest req) {
        if (!isActiveSuperAdmin(req)) {
            throw new ApiException(HttpStatus.UNAUTHORIZED, "Super Admin authentication required");
        }
    }

    public String extractToken(HttpServletRequest req, String cookieName) {
        String auth = req.getHeader(HttpHeaders.AUTHORIZATION);
        if (auth != null && auth.toLowerCase().startsWith("bearer ")) {
            return auth.substring(7).trim();
        }
        Cookie[] cookies = req.getCookies();
        if (cookies != null) {
            for (Cookie c : cookies) {
                if (cookieName.equals(c.getName())) {
                    return c.getValue();
                }
            }
        }
        return null;
    }

    public String buildCookieHeader(String name, String value, long maxAgeSeconds) {
        return ResponseCookie.from(name, value)
            .path("/")
            .secure(true).httpOnly(true)
            .sameSite("Lax")
            .maxAge(maxAgeSeconds)
            .build()
            .toString();
    }
}
