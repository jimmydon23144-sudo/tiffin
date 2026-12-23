package com.tiffinhub;

import com.tiffinhub.model.*;
import com.tiffinhub.repository.*;
import com.tiffinhub.service.PaymentService;
import com.tiffinhub.service.PaymentService.Submission;
import com.tiffinhub.controller.GlobalExceptionHandler.ApiException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Autowired;
import java.math.BigDecimal;
import java.util.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties="spring.datasource.url=jdbc:h2:mem:balances;DB_CLOSE_DELAY=-1")
class BalanceTest {
    @Autowired PaymentService service;
    @Autowired CustomerUserRepository users;
    @Autowired TenantRepository tenants;
    @Autowired TiffinOrderRepository orders;
    @Autowired PaymentReportRepository reports;

    private Submission cash(String amount) {
        return new Submission("CASH",new BigDecimal(amount),null,UUID.randomUUID());
    }

    @Test
    void reviewAndRetry() {
        Long t=tenants.findBySlug("maa-annapurna").orElseThrow().getId();
        var u=users.findByTenantIdAndEmailIgnoreCase(t,"priya@example.com").orElseThrow();
        var other=users.findByTenantIdAndEmailIgnoreCase(t,"karan@example.com").orElseThrow();
        Long id=u.getId();
        var start=service.account(u);
        long due=start.due();
        assertTrue(due>500);
        assertEquals(due,start.cashOutstanding());
        assertThrows(ApiException.class,()->service.submit(t,other.getId(),cash("1")));
        for (var amount:List.of("0","-1","1.001","99999")) {
            assertThrows(ApiException.class,()->service.submit(t,id,cash(amount)));
        }
        var first=cash("5.00");
        service.submit(t,id,first);
        assertThrows(ApiException.class,()->service.submit(t,id,first));
        var pending=service.account(u);
        assertEquals(due-500,pending.due());
        assertEquals(500,pending.pending());
        assertEquals(due,pending.cashOutstanding());
        Long report=reports.findByTenantIdAndCustomerIdOrderByIdDesc(t,id).get(0).id;
        assertThrows(ApiException.class,()->service.review(t,other.getId(),report,"APPROVED"));
        assertThrows(ApiException.class,()->service.review(t+999,id,report,"APPROVED"));
        service.review(t,id,report,"REJECTED");
        assertEquals(due,service.account(u).due());
        assertThrows(ApiException.class,()->service.review(t,id,report,"APPROVED"));
        service.submit(t,id,cash("5.00"));
        service.review(t,id,reports.findByTenantIdAndCustomerIdOrderByIdDesc(t,id).get(0).id,"APPROVED");
        assertEquals(due-500,service.account(u).cashOutstanding());
        var bill=service.account(u).bills().stream().filter(b->b.due()>0).findFirst().orElseThrow();
        assertEquals("PARTIAL",orders.findById(bill.id()).orElseThrow().getPaymentStatus());
        assertThrows(ApiException.class,()->service.reviewOrder(t,bill.id(),"PAID"));
        TiffinOrder second=new TiffinOrder();
        second.setTenantId(t);
        second.setUserId(id);
        second.setTotalAmount(2.25);
        second.setPaymentMethod("CASH");
        second.setPaymentStatus("PENDING");
        second.setWeekStart(java.time.LocalDate.now());
        orders.save(second);
        var full=BigDecimal.valueOf(due-500+225,2);
        assertThrows(ApiException.class,()->service.submit(t,id,new Submission("INTERAC",full,null,UUID.randomUUID())));
        service.submit(t,id,new Submission("INTERAC",full,"data:image/png;base64,YWJj",UUID.randomUUID()));
        var bank=reports.findByTenantIdAndCustomerIdOrderByIdDesc(t,id).get(0);
        assertEquals(2,bank.allocations.size());
        assertEquals(due-500,bank.allocations.get(bill.id()));
        assertEquals(225L,bank.allocations.get(second.getId()));
        service.review(t,id,bank.id,"APPROVED");
        assertEquals(0,service.account(u).cashOutstanding());
        assertEquals("PAID",orders.findById(bill.id()).orElseThrow().getPaymentStatus());
        assertEquals(0,service.account(u).due());
    }
}
