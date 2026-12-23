package com.tiffinhub.controller;

import com.tiffinhub.service.AuthService;
import com.tiffinhub.service.PaymentService;
import com.tiffinhub.dto.Dtos.PaymentApprovalRequest;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.web.bind.annotation.*;
import java.util.*;

@RestController
@RequestMapping("/api/t/{slug}")
public class PaymentsController {
    private final AuthService auth;
    private final PaymentService payments;

    public PaymentsController(AuthService auth,PaymentService payments) {
        this.auth=auth;
        this.payments=payments;
    }

    @GetMapping("/payments")
    public PaymentService.Account account(@PathVariable String slug,HttpServletRequest req) {
        var tenant=auth.requireTenant(slug);
        return payments.account(auth.requireCustomer(req,tenant.getId()));
    }

    @PostMapping("/payments")
    public Map<String,Boolean> submit(@PathVariable String slug,HttpServletRequest req,
                                     @RequestBody PaymentService.Submission input) {
        Long t=auth.requireTenant(slug).getId();
        payments.submit(t,auth.requireCustomer(req,t).getId(),input);
        return Map.of("submitted",true);
    }

    private Long admin(String slug,HttpServletRequest req) {
        Long t=auth.requireTenant(slug).getId();
        auth.requireAdmin(req,t);
        return t;
    }

    @GetMapping("/admin/balances")
    public List<PaymentService.Account> dashboard(@PathVariable String slug,HttpServletRequest req) {
        return payments.dashboard(admin(slug,req));
    }

    @PatchMapping("/admin/customers/{customerId}/payments/{id}")
    public Map<String,Boolean> review(@PathVariable String slug,HttpServletRequest req,@PathVariable Long customerId,
                                     @PathVariable Long id,@RequestBody PaymentApprovalRequest body) {
        payments.review(admin(slug,req),customerId,id,body.status());
        return Map.of("reviewed",true);
    }

    @GetMapping("/admin/payments/{id}/proof")
    public Map<String,String> receipt(@PathVariable String slug,HttpServletRequest req,@PathVariable Long id) {
        return Map.of("proof",payments.proof(admin(slug,req),id));
    }
}
