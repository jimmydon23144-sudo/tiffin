package com.tiffinhub.service;

import com.tiffinhub.dto.Dtos.*;
import com.tiffinhub.model.CustomerUser;
import com.tiffinhub.model.OrderItem;
import com.tiffinhub.model.Tenant;
import com.tiffinhub.model.TiffinOrder;
import com.tiffinhub.repository.CustomerUserRepository;
import com.tiffinhub.repository.OrderItemRepository;
import com.tiffinhub.repository.TiffinOrderRepository;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class AnalyticsService {
    private final OrderItemRepository itemRepo;
    private final TiffinOrderRepository orderRepo;
    private final CustomerUserRepository userRepo;

    public AnalyticsService(
        OrderItemRepository itemRepo,
        TiffinOrderRepository orderRepo,
        CustomerUserRepository userRepo
    ) {
        this.itemRepo = itemRepo;
        this.orderRepo = orderRepo;
        this.userRepo = userRepo;
    }

    public static LocalDate getWeekStart(LocalDate date) {
        return (date == null ? LocalDate.now() : date).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
    }

    public AdminAnalyticsResponse buildAnalytics(Tenant tenant) {
        LocalDate today = LocalDate.now();
        LocalDate start7 = today.minusDays(6);
        LocalDate weekStart = getWeekStart(today);
        LocalDate weekEnd = weekStart.plusDays(6);

        LocalDate queryStart = start7.isBefore(weekStart) ? start7 : weekStart;
        LocalDate queryEnd = today.isAfter(weekEnd) ? today : weekEnd;

        List<OrderItem> allItems = itemRepo.findByTenantIdAndDeliveryDateBetweenOrderByDeliveryDateAsc(
            tenant.getId(), queryStart, queryEnd
        ).stream().filter(i -> i.getDeliveryStatus() != OrderItem.DeliveryStatus.cancelled).toList();

        DateTimeFormatter shortFmt = DateTimeFormatter.ofPattern("EEE dd", Locale.ENGLISH);
        DateTimeFormatter dayFmt = DateTimeFormatter.ofPattern("EEE", Locale.ENGLISH);

        List<DailyAnalyticsPoint> last7Days = new ArrayList<>();
        double total7Rev = 0.0;
        long total7Orders = 0;
        long total7Tiffins = 0;

        for (int i = 0; i < 7; i++) {
            LocalDate d = start7.plusDays(i);
            List<OrderItem> dayItems = allItems.stream().filter(it -> it.getDeliveryDate().equals(d)).toList();
            long ords = dayItems.stream().map(OrderItem::getOrderId).distinct().count();
            long tiffs = dayItems.stream().mapToLong(OrderItem::getQuantity).sum();
            double rev = Math.round(dayItems.stream().mapToDouble(OrderItem::getSubtotal).sum() * 100.0) / 100.0;

            total7Rev += rev;
            total7Orders += ords;
            total7Tiffins += tiffs;
            last7Days.add(new DailyAnalyticsPoint(
                d.toString(), d.format(shortFmt), d.format(dayFmt),
                ords, tiffs, rev, d.equals(today)
            ));
        }

        DailyAnalyticsPoint todayPt = last7Days.get(last7Days.size() - 1);

        Map<String, Long> slotBreakdown = new LinkedHashMap<>();
        slotBreakdown.put("Lunch", 0L);
        slotBreakdown.put("Dinner", 0L);
        slotBreakdown.put("Tiffin", 0L);
        slotBreakdown.put("Special", 0L);

        Map<String, Long> statusBreakdown = new LinkedHashMap<>();
        statusBreakdown.put("pending", 0L);
        statusBreakdown.put("preparing", 0L);
        statusBreakdown.put("out_for_delivery", 0L);
        statusBreakdown.put("delivered", 0L);

        for (OrderItem it : allItems) {
            if (it.getDeliveryDate().equals(today)) {
                slotBreakdown.merge(it.getMealSlot(), (long) it.getQuantity(), Long::sum);
                statusBreakdown.merge(it.getDeliveryStatus().name(), (long) it.getQuantity(), Long::sum);
            }
        }

        List<OrderItem> weekItems = allItems.stream()
            .filter(it -> !it.getDeliveryDate().isBefore(weekStart) && !it.getDeliveryDate().isAfter(weekEnd))
            .toList();
        long weekTiffins = weekItems.stream().mapToLong(OrderItem::getQuantity).sum();
        double weekRev = Math.round(weekItems.stream().mapToDouble(OrderItem::getSubtotal).sum() * 100.0) / 100.0;
        long weekCustomers = weekItems.stream().map(OrderItem::getUserId).distinct().count();

        List<CustomerUser> allUsers = userRepo.findByTenantIdOrderByNameAsc(tenant.getId());
        Map<Long, CustomerUser> usersById = allUsers.stream().collect(Collectors.toMap(CustomerUser::getId, u -> u));
        long pendingCashRequests = allUsers.stream()
            .filter(u -> "PENDING".equals(u.getCashApprovalStatus()))
            .count();

        List<TiffinOrder> recentEntityOrders = orderRepo.findTop8ByTenantIdOrderByCreatedAtDescIdDesc(tenant.getId());
        long pendingPayments = recentEntityOrders.stream()
            .filter(o -> "PENDING".equals(o.getPaymentStatus()) || "PENDING_APPROVAL".equals(o.getPaymentStatus()))
            .count();

        List<RecentOrderSummary> recentOrders = new ArrayList<>();
        for (TiffinOrder o : recentEntityOrders) {
            CustomerUser u = usersById.get(o.getUserId());
            long qty = itemRepo.findByOrderId(o.getId()).stream().mapToLong(OrderItem::getQuantity).sum();
            recentOrders.add(new RecentOrderSummary(
                o.getId(), o.getTotalAmount(), o.getCreatedAt().toString(),
                o.getWeekStart().toString(),
                u != null ? u.getName() : "Customer",
                u != null ? u.getPhone() : "",
                qty,
                o.getPaymentMethod(),
                o.getPaymentStatus()
            ));
        }

        return new AdminAnalyticsResponse(
            today.toString(), todayPt.revenue(), todayPt.orders(), todayPt.tiffins(),
            Math.round(total7Rev * 100.0) / 100.0, total7Orders, total7Tiffins,
            last7Days, weekStart.toString(), weekEnd.toString(),
            weekTiffins, weekRev, weekCustomers,
            slotBreakdown, statusBreakdown,
            pendingPayments, pendingCashRequests, recentOrders
        );
    }
}
