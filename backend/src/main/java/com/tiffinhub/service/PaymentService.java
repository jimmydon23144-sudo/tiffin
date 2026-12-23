package com.tiffinhub.service;

import com.tiffinhub.model.*;
import com.tiffinhub.repository.*;
import com.tiffinhub.controller.GlobalExceptionHandler.ApiException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.*;
import static java.util.stream.Collectors.groupingBy;
import static org.springframework.http.HttpStatus.*;

@Service
@Transactional
public class PaymentService {
    private final PaymentReportRepository reports;
    private final CustomerUserRepository users;
    private final TiffinOrderRepository orders;
    private final OrderItemRepository items;

    public PaymentService(PaymentReportRepository reports, CustomerUserRepository users,
                          TiffinOrderRepository orders, OrderItemRepository items) {
        this.reports=reports;
        this.users=users;
        this.orders=orders;
        this.items=items;
    }

    public record Submission(String method, BigDecimal amount, String proof, UUID requestId) {}
    public record Bill(Long id, Instant createdAt, String method, long total, long paid, long pending,
                       long due, long credit, List<OrderItem> items) {}
    public record Account(Long id, String name, String phone, String email, String cashStatus,
                          long due, long pending, long cashOutstanding, long credit,
                          List<Bill> bills, List<PaymentReport> history) {}

    private CustomerUser lock(Long tenant, Long id) {
        return users.findForUpdateByIdAndTenantId(id,tenant).orElseThrow(()->new ApiException(NOT_FOUND,"Customer not found"));
    }

    // Checkout receipts and previously settled orders predate the payment ledger.
    // Use a virtual entry until the first review, so restarts never duplicate payments.
    private PaymentReport original(TiffinOrder o) {
        PaymentReport p=new PaymentReport();
        p.customerId=o.getUserId();
        p.tenantId=o.getTenantId();
        p.requestKey="order-"+o.getId();
        p.method=o.getPaymentMethod();
        p.status=switch(o.getPaymentStatus()) {
            case "PAID" -> "APPROVED";
            case "REJECTED" -> "REJECTED";
            case "PENDING_APPROVAL" -> "PENDING";
            default -> null;
        };
        p.submittedAt=o.getCreatedAt();
        p.cents=Math.round(o.getTotalAmount()*100);
        p.proof=o.getPaymentScreenshot();
        p.note=o.getPaymentNote();
        p.allocations.put(o.getId(),p.cents);
        return p;
    }

    private Account build(CustomerUser user,List<TiffinOrder> list,List<PaymentReport> saved,
                          Map<Long,List<OrderItem>> meals) {
        List<PaymentReport> history=new ArrayList<>(saved);
        Set<Long> recorded=new HashSet<>();
        for (var p:saved) recorded.addAll(p.allocations.keySet());
        for (var o:list) {
            if (recorded.contains(o.getId())) continue;
            var p=original(o);
            if (p.status!=null) history.add(p);
        }
        history.sort(Comparator.comparing((PaymentReport p)->p.submittedAt).reversed());
        Map<Long,Long> paid=new HashMap<>(), pending=new HashMap<>();
        for (var p:history) {
            if ("REJECTED".equals(p.status)) continue;
            var sums="APPROVED".equals(p.status) ? paid : pending;
            p.allocations.forEach((id,value)->sums.merge(id,value,Long::sum));
        }
        long due=0, held=0, cash=0, credit=0;
        List<Bill> bills=new ArrayList<>();
        for (var o:list) {
            Long id=o.getId();
            var lines=meals.getOrDefault(id,List.of());
            long cancelled=lines.stream().filter(i->i.getDeliveryStatus()==OrderItem.DeliveryStatus.cancelled)
                .mapToLong(i->Math.round(i.getSubtotal()*100)).sum();
            long total=Math.max(0, Math.round(o.getTotalAmount()*100)-cancelled);
            long received=paid.getOrDefault(id,0L), waiting=pending.getOrDefault(id,0L);
            long open=Math.max(0,total-received);
            var bill=new Bill(id,o.getCreatedAt(),o.getPaymentMethod(),total,received,waiting,
                Math.max(0,open-waiting),Math.max(0,received-total),lines);
            bills.add(bill);
            due+=bill.due();
            held+=waiting;
            credit+=bill.credit();
            if ("CASH".equals(o.getPaymentMethod())) cash+=open;
        }
        return new Account(user.getId(),user.getName(),user.getPhone(),user.getEmail(),user.getCashApprovalStatus(),
            due,held,cash,credit,bills,history);
    }

    @Transactional(readOnly=true)
    public Account account(CustomerUser u) {
        Long t=u.getTenantId(), id=u.getId();
        return build(u,orders.findByTenantIdAndUserIdOrderByCreatedAtDescIdDesc(t,id),
            reports.findByTenantIdAndCustomerIdOrderByIdDesc(t,id),
            items.findByTenantIdAndUserIdOrderByDeliveryDateDesc(t,id).stream().collect(groupingBy(OrderItem::getOrderId)));
    }

    @Transactional(readOnly=true)
    public List<Account> dashboard(Long t) {
        var byUser=orders.findByTenantIdOrderByCreatedAtDescIdDesc(t).stream().collect(groupingBy(TiffinOrder::getUserId));
        var payments=reports.findByTenantIdOrderByIdDesc(t).stream().collect(groupingBy(p->p.customerId));
        var meals=items.findByTenantId(t).stream().collect(groupingBy(OrderItem::getOrderId));
        return users.findByTenantIdOrderByNameAsc(t).stream().filter(u->byUser.containsKey(u.getId()))
            .map(u->build(u,byUser.get(u.getId()),payments.getOrDefault(u.getId(),List.of()),meals)).toList();
    }

    public void submit(Long tenant,Long customer,Submission input) {
        var user=lock(tenant,customer);
        long amount;
        try { amount=input.amount().movePointRight(2).longValueExact(); }
        catch (ArithmeticException | NullPointerException ex) { throw new ApiException(BAD_REQUEST,"Enter a valid amount in dollars and cents"); }
        if (amount<=0 || input.requestId()==null) throw new ApiException(BAD_REQUEST,"Invalid payment request");
        boolean cash="CASH".equals(input.method());
        if (cash && !"APPROVED".equals(user.getCashApprovalStatus()))
            throw new ApiException(FORBIDDEN,"Request cash permission first");
        if (!cash && (!"INTERAC".equals(input.method()) || input.proof()==null || input.proof().length()>4500000
            || !input.proof().matches("data:image/(jpeg|png|webp);base64,[A-Za-z0-9+/]+=*")))
            throw new ApiException(BAD_REQUEST,"Attach a PNG, JPEG or WebP Interac receipt");
        var account=account(user);
        String key=input.requestId().toString();
        if (account.history().stream().anyMatch(p->key.equals(p.requestKey))) throw new ApiException(CONFLICT,"Payment already submitted");
        if (amount>account.due()) throw new ApiException(CONFLICT,"Amount exceeds the balance available to pay. Refresh and check your history.");
        var p=new PaymentReport();
        p.tenantId=tenant;
        p.customerId=customer;
        p.requestKey=key;
        p.method=input.method();
        p.status="PENDING";
        p.submittedAt=Instant.now();
        p.cents=amount;
        p.proof=cash ? null : input.proof();
        long remaining=amount;
        for (int i=account.bills().size()-1; i>=0 && remaining>0; i--) {
            Bill bill=account.bills().get(i);
            if (bill.due()==0) continue;
            long applied=Math.min(remaining,bill.due());
            p.allocations.put(bill.id(),applied);
            remaining-=applied;
        }
        // Preserve rejected legacy receipts when a customer retries.
        for (var old:account.history()) {
            if (old.id==null && "REJECTED".equals(old.status) && !Collections.disjoint(old.allocations.keySet(),p.allocations.keySet()))
                reports.save(old);
        }
        reports.save(p);
        refresh(user,p);
    }

    private void refresh(CustomerUser u,PaymentReport p) {
        var current=account(u);
        for (Bill b:current.bills()) {
            if (!p.allocations.containsKey(b.id())) continue;
            var order=orders.findByIdAndTenantId(b.id(),u.getTenantId()).orElseThrow();
            order.setPaymentStatus(b.pending()>0 ? "PENDING_APPROVAL" : b.total()==0 ? "CANCELLED" :
                b.due()==0 ? "PAID" : b.paid()>0 ? "PARTIAL" : "REJECTED");
        }
    }

    public void review(Long tenant,Long customer,Long id,String decision) {
        var user=lock(tenant,customer);
        var p=reports.findByIdAndTenantId(id,tenant).filter(x->customer.equals(x.customerId))
            .orElseThrow(()->new ApiException(NOT_FOUND,"Payment not found"));
        decide(user,p,decision);
    }

    private void decide(CustomerUser user,PaymentReport p,String decision) {
        if (!"PENDING".equals(p.status)) throw new ApiException(CONFLICT,"Already reviewed");
        if (!"APPROVED".equals(decision) && !"REJECTED".equals(decision))
            throw new ApiException(BAD_REQUEST,"Select approve or reject");
        if ("APPROVED".equals(decision)) {
            for (Bill b:account(user).bills()) {
                if (p.allocations.containsKey(b.id()) && b.paid()+p.allocations.get(b.id())>b.total())
                    throw new ApiException(CONFLICT,"Order amount changed. Check cancelled items before accepting payment.");
            }
        }
        p.status=decision;
        p.reviewedAt=Instant.now();
        reports.save(p);
        refresh(user,p);
    }

    public String reviewOrder(Long tenant,Long id,String status) {
        Long customer=orders.findByIdAndTenantId(id,tenant).orElseThrow(()->new ApiException(NOT_FOUND,"Order not found")).getUserId();
        var user=lock(tenant,customer);
        var account=account(user);
        if (account.history().stream().anyMatch(p->p.id!=null && p.allocations.containsKey(id)))
            throw new ApiException(CONFLICT,"Review the individual payment in Payments");
        var order=orders.findByIdAndTenantId(id,tenant).orElseThrow();
        var p=original(order);
        if ("CASH".equals(p.method) && p.status==null && "PAID".equals(status)) {
            p.status="PENDING";
            p.submittedAt=Instant.now();
            p.note="Cash recorded by kitchen";
        }
        if (!"PAID".equals(status) && !"REJECTED".equals(status)) throw new ApiException(BAD_REQUEST,"Invalid decision");
        decide(user,p,"PAID".equals(status)?"APPROVED":"REJECTED");
        return order.getPaymentStatus();
    }

    @Transactional(readOnly=true)
    public String proof(Long tenant,Long id) {
        return reports.findByIdAndTenantId(id,tenant).map(p->p.proof)
            .orElseThrow(()->new ApiException(NOT_FOUND,"Receipt not found"));
    }
}
