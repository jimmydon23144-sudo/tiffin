package com.tiffinhub.config;

import com.tiffinhub.model.*;
import com.tiffinhub.repository.*;
import com.tiffinhub.service.AnalyticsService;
import com.tiffinhub.service.AuthService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;

@Component
public class DataSeeder implements CommandLineRunner {
    private final TenantRepository tenantRepo;
    private final CustomerUserRepository userRepo;
    private final WeeklyMenuItemRepository menuRepo;
    private final MenuAddOnRepository addonRepo;
    private final SpecialMenuItemRepository specialRepo;
    private final TiffinOrderRepository orderRepo;
    private final OrderItemRepository itemRepo;
    private final AuthService authService;

    public DataSeeder(
        TenantRepository tenantRepo,
        CustomerUserRepository userRepo,
        WeeklyMenuItemRepository menuRepo,
        MenuAddOnRepository addonRepo,
        SpecialMenuItemRepository specialRepo,
        TiffinOrderRepository orderRepo,
        OrderItemRepository itemRepo,
        AuthService authService
    ) {
        this.tenantRepo = tenantRepo;
        this.userRepo = userRepo;
        this.menuRepo = menuRepo;
        this.addonRepo = addonRepo;
        this.specialRepo = specialRepo;
        this.orderRepo = orderRepo;
        this.itemRepo = itemRepo;
        this.authService = authService;
    }

    private static final String[][] SAMPLE_1 = new String[][]{
            {"Priya Sharma", "priya@example.com", "+1 (905) 555-0111", "48 Main St N, Downtown Brampton, ON L6V 1N6", "Near Gage Park", "43.6889", "-79.7618", "APPROVED", "Regular weekly subscriber"},
            {"Karan Mehta", "karan@example.com", "+1 (905) 555-0122", "180 Burnhamthorpe Rd W, Mississauga, ON L5B 3C2", "Opp Square One", "43.5912", "-79.6441", "PENDING", "Spoke on WhatsApp for cash option"},
            {"Neha Desai", "neha@example.com", "+1 (416) 555-0133", "3100 Dixie Rd, Mississauga, ON L4Y 2A6", "Near Rockwood Mall", "43.6184", "-79.6022", "NOT_REQUESTED", ""},
            {"Vikram Joshi", "vikram@example.com", "+1 (905) 555-0144", "95 Bovaird Dr E, Brampton, ON L6Z 2S8", "Near Trinity Common", "43.7155", "-79.7492", "APPROVED", ""},
            {"Aarti Shah", "aarti@example.com", "+1 (647) 555-0155", "2500 Hurontario St, Cooksville, ON L5B 1N4", "Near Trillium Hospital", "43.5754", "-79.6198", "NOT_REQUESTED", ""},
            {"Siddharth Rao", "siddharth@example.com", "+1 (905) 555-0166", "55 Peel Centre Dr, Bramalea, ON L6T 3R5", "Bramalea City Centre", "43.7152", "-79.7219", "NOT_REQUESTED", ""},
            {"Meera Nair", "meera@example.com", "+1 (416) 555-0177", "25 The West Mall, Etobicoke, ON M9C 1B8", "Sherway Gardens Area", "43.6111", "-79.5582", "NOT_REQUESTED", ""},
            {"Devansh Trivedi", "devansh@example.com", "+1 (905) 555-0188", "7800 Airport Rd, Malton, ON L4T 2H6", "Near Westwood Square", "43.7048", "-79.6495", "NOT_REQUESTED", ""}
        };

    private static final String[][] SAMPLE_2 = new String[][]{
            {"Maya Lin", "maya@example.com", "+1 (604) 555-0101", "800 Robson St, Downtown Vancouver, BC V6Z 1A1", "Near Robson Square", "49.2821", "-123.1205", "APPROVED", ""},
            {"Ethan Brooks", "ethan@example.com", "+1 (604) 555-0102", "4700 Kingsway, Burnaby, BC V5H 4M1", "Metrotown Tower", "49.2276", "-123.0012", "NOT_REQUESTED", ""},
            {"Sana Kapoor", "sana@example.com", "+1 (778) 555-0103", "13450 102 Ave, Surrey Central, BC V3T 5X3", "Near SFU Surrey", "49.1879", "-122.8491", "PENDING", "Requested cash at delivery"},
            {"Liam O'Connor", "liam@example.com", "+1 (604) 555-0104", "610 Sixth St, New Westminster, BC V3L 3C2", "Uptown Plaza", "49.2145", "-122.9219", "NOT_REQUESTED", ""},
            {"Chloe Park", "chloe@example.com", "+1 (778) 555-0105", "6551 No. 3 Rd, Richmond, BC V6Y 2B6", "Richmond Centre", "49.1665", "-123.1368", "NOT_REQUESTED", ""}
        };

    @Override
    public void run(String... args) {
        if (tenantRepo.count() > 0) {
            identifySamples("maa-annapurna", SAMPLE_1);
            identifySamples("royal-dabba", SAMPLE_2);
            return;
        }

        LocalDate today = LocalDate.now();
        LocalDate currWeek = AnalyticsService.getWeekStart(today);
        LocalDate prevWeek = currWeek.minusWeeks(1);
        LocalDate nextWeek = currWeek.plusWeeks(1);

        Tenant t1 = createTenant(
            "maa-annapurna", "Maa Annapurna Tiffin",
            "Wholesome Homestyle Veg Tiffins Across Brampton & Mississauga",
            "Freshly prepared pure-veg homestyle Indian tiffins cooked every morning in our Brampton kitchen and delivered warm across the GTA.",
            "#D95D24", "$", "215 Hurontario St, Brampton, ON L6Y 1V5",
            43.6858, -79.7599, "+1 (905) 555-0142", "hello@maaannapurna.ca",
            "Ananya Patel", "admin@maa-annapurna.com", "admin123",
            "LUNCH_DINNER", "20:00", "America/Toronto",
            "payments@maaannapurna.ca", "+19055550142"
        );

        Tenant t2 = createTenant(
            "royal-dabba", "Royal Dabba Express",
            "Chef-Crafted Daily Meal Boxes Across Metro Vancouver",
            "Curated Indian & fusion tiffin boxes balanced for nutrition, spice, and office/student convenience across Surrey, Burnaby & Downtown Vancouver.",
            "#1F6E4A", "$", "10255 King George Blvd, Surrey, BC V3T 2W5",
            49.1886, -122.8455, "+1 (604) 555-0194", "care@royaldabba.ca",
            "Rohan Verma", "admin@royal-dabba.com", "admin123",
            "SINGLE", "20:00", "America/Vancouver",
            "etransfer@royaldabba.ca", "+16045550194"
        );

        Map<String, WeeklyMenuItem> t1Menus = seedMenus(t1.getId(), List.of(prevWeek, currWeek, nextWeek), true, false);
        Map<String, WeeklyMenuItem> t2Menus = seedMenus(t2.getId(), List.of(prevWeek, currWeek, nextWeek), false, true);

        seedAddOns(t1.getId(), new Object[][]{
            {"Extra Phulka Roti", 1.00, "per pc"},
            {"Extra Steamed Basmati Rice", 2.50, "per bowl"},
            {"Homemade Sweet (Gulab Jamun 2 pcs)", 3.00, "per box"},
            {"Spiced Masala Chaas (Buttermilk)", 2.00, "per bottle"}
        });
        seedAddOns(t2.getId(), new Object[][]{
            {"Garlic Naan", 1.50, "per pc"},
            {"Extra Basmati Rice", 2.50, "per bowl"},
            {"Mango Lassi Cup", 3.50, "per cup"}
        });

        seedSpecials(t1.getId(), today, new Object[][]{
            {0, "Chef's Special Paneer Tikka Combo", "Char-grilled Paneer Tikka, Dal Bukhara, 2 Butter Naan & Mint Chutney", 17.49, "Veg"},
            {1, "Weekend Gujarati Undhiyu Feast", "Authentic Surti Undhiyu, Puri (5), Jalebi (2) & Masala Chaas", 18.99, "Veg"}
        });
        seedSpecials(t2.getId(), today, new Object[][]{
            {1, "Smoked Butter Chicken Feast", "Slow-simmered Butter Chicken, Garlic Naan (2), Saffron Rice", 17.99, "Non-Veg"}
        });

        List<CustomerUser> t1Customers = seedCustomers(t1.getId(), SAMPLE_1);

        List<CustomerUser> t2Customers = seedCustomers(t2.getId(), SAMPLE_2);

        seedOrders(t1.getId(), t1Customers, t1Menus, today, false);
        seedOrders(t2.getId(), t2Customers, t2Menus, today, true);
    }

    private void identifySamples(String slug,String[][] rows) {
        tenantRepo.findBySlug(slug).ifPresent(t -> {
            for (String[] r:rows) {
                userRepo.findByTenantIdAndEmailIgnoreCase(t.getId(),r[1])
                    .filter(u -> u.getAddressSource()==null && r[3].equals(u.getAddress())
                        && u.getLat()==Double.parseDouble(r[5]) && u.getLng()==Double.parseDouble(r[6]))
                    .ifPresent(u -> { u.setAddressSource("DEMO"); userRepo.save(u); });
            }
        });
    }

    private Tenant createTenant(
        String slug, String name, String tagline, String desc,
        String accent, String curr, String addr, double lat, double lng,
        String phone, String email, String adminName, String adminEmail, String adminPass,
        String mealMode, String cutoff, String tz, String interacEmail, String whatsapp
    ) {
        Tenant t = new Tenant();
        t.setSlug(slug);
        t.setName(name);
        t.setTagline(tagline);
        t.setDescription(desc);
        t.setAccentColor(accent);
        t.setCurrencySymbol(curr);
        t.setKitchenAddress(addr);
        t.setKitchenLat(lat);
        t.setKitchenLng(lng);
        t.setPhone(phone);
        t.setEmail(email);
        t.setAdminName(adminName);
        t.setAdminEmail(adminEmail);
        t.setAdminPasswordHash(authService.hashPassword(adminPass));
        t.setMealMode(mealMode);
        t.setOrderCutoffTime(cutoff);
        t.setTimezone(tz);
        t.setInteracEmail(interacEmail);
        t.setWhatsappNumber(whatsapp);
        t.setActive(true);
        return tenantRepo.save(t);
    }

    private void seedAddOns(Long tenantId, Object[][] rows) {
        for (Object[] r : rows) {
            MenuAddOn a = new MenuAddOn();
            a.setTenantId(tenantId);
            a.setName((String) r[0]);
            a.setPrice((double) r[1]);
            a.setUnitLabel((String) r[2]);
            a.setAvailable(true);
            addonRepo.save(a);
        }
    }

    private void seedSpecials(Long tenantId, LocalDate today, Object[][] rows) {
        for (Object[] r : rows) {
            SpecialMenuItem s = new SpecialMenuItem();
            s.setTenantId(tenantId);
            s.setSpecialDate(today.plusDays((int) r[0]));
            s.setTitle((String) r[1]);
            s.setDescription((String) r[2]);
            s.setPrice((double) r[3]);
            s.setDietType((String) r[4]);
            s.setAvailable(true);
            specialRepo.save(s);
        }
    }

    private Map<String, WeeklyMenuItem> seedMenus(Long tenantId, List<LocalDate> weeks, boolean indian, boolean singleMode) {
        Object[][] tpl = indian ? new Object[][]{
            {0, "Lunch", "Kathiyawadi Comfort Thali", "Sev Tameta, Bharela Bhinda, 4 Phulka Roti, Dal-Rice, Buttermilk", 13.99, "Veg"},
            {0, "Dinner", "Punjabi Homestyle Combo", "Dal Makhani, Jeera Aloo, 3 Butter Roti, Pulao, Pickle", 14.99, "Veg"},
            {1, "Lunch", "Gujarati Festive Tiffin", "Undhiyu, Chana Masala, 4 Ghee Roti, Khichdi-Kadhi, Papad", 15.49, "Veg"},
            {1, "Dinner", "Light Moong & Bhakri", "Moong Dal Tadka, Tindora Fry, 2 Masala Bhakri, Rice, Chaas", 12.99, "Jain"},
            {2, "Lunch", "Paneer Butter Meal Box", "Paneer Butter Masala, Mix Veg, 4 Phulka Roti, Jeera Rice, Sweet", 15.99, "Veg"},
            {2, "Dinner", "Saurashtra Special Tiffin", "Ringan Olo, Bajra Rotlo (2), Dal Fry, Masala Khichdi, Curd", 13.99, "Veg"},
            {3, "Lunch", "Rajma Chawal & Sabzi", "Home-style Rajma, Cabbage Peas Sabzi, 3 Roti, Steamed Rice, Raita", 13.49, "Veg"},
            {3, "Dinner", "Palak Paneer Mini Thali", "Palak Paneer, Aloo Methi, 4 Phulka Roti, Dal-Rice", 14.99, "Veg"},
            {4, "Lunch", "Chole & Roti Box", "Amritsari Chole, Jeera Aloo, 4 Roti, Boondi Raita", 14.49, "Veg"},
            {4, "Dinner", "Kadai Veg & Dal Tadka", "Kadai Sabzi, Yellow Dal Tadka, 4 Roti, Veg Pulao", 13.99, "Veg"},
            {5, "Lunch", "Weekend Shahi Thali", "Shahi Paneer, Kashmiri Dum Aloo, 4 Butter Roti, Saffron Pulao", 16.99, "Veg"},
            {5, "Dinner", "Pav Bhaji & Pulao Box", "Butter Pav Bhaji (3 Pav), Tawa Pulao, Onion Salad, Chaas", 14.99, "Veg"},
            {6, "Lunch", "Sunday Special Feast", "Malai Kofta, Chana Dal, 4 Poori/Roti, Jeera Rice, Shrikhand", 17.99, "Veg"},
            {6, "Dinner", "Comfort Khichdi & Kadhi", "Dry-Fruit Masala Khichdi, Gujarati Kadhi, Papad, Pickle", 12.49, "Jain"}
        } : new Object[][]{
            {0, "Tiffin", "Executive Chicken Tikka Box", "Chicken Tikka Masala, Garlic Naan, Basmati Rice, Raita", 14.50, "Non-Veg"},
            {1, "Tiffin", "Paneer Tikka Protein Box", "Grilled Paneer Tikka, Makhani Gravy, 2 Roti, Saffron Rice", 13.50, "Veg"},
            {2, "Tiffin", "Herb Butter Chicken Tiffin", "Classic Butter Chicken, Jeera Aloo, 2 Paratha, Rice", 14.50, "Non-Veg"},
            {3, "Tiffin", "Chana Masala & Turmeric Rice", "Spiced Chickpea Curry, Roasted Zucchini, 2 Roti, Salad", 12.50, "Veg"},
            {4, "Tiffin", "Friday Royal Feast Box", "Malai Kofta, Dal Bukhara, 2 Naan, Pulao", 15.00, "Veg"},
            {5, "Tiffin", "Weekend Masala Dosa Combo", "2 Crispy Masala Dosa, Sambar, Coconut Chutney, Idli", 13.00, "Veg"},
            {6, "Tiffin", "Sunday Family Dabba", "Chicken Curry + Veg Korma + 4 Roti + Large Biryani Rice", 18.00, "Non-Veg"}
        };

        Map<String, WeeklyMenuItem> map = new HashMap<>();
        for (LocalDate wk : weeks) {
            for (Object[] row : tpl) {
                WeeklyMenuItem m = new WeeklyMenuItem();
                m.setTenantId(tenantId);
                m.setWeekStart(wk);
                m.setDayOfWeek((int) row[0]);
                m.setMealSlot((String) row[1]);
                m.setTitle((String) row[2]);
                m.setItemsDescription((String) row[3]);
                m.setPrice((double) row[4]);
                m.setDietType((String) row[5]);
                m.setAvailable(true);
                m = menuRepo.save(m);
                map.put(wk + "|" + row[0] + "|" + row[1], m);
            }
        }
        return map;
    }

    private List<CustomerUser> seedCustomers(Long tenantId, String[][] rows) {
        String pwHash = authService.hashPassword("customer123");
        List<CustomerUser> list = new ArrayList<>();
        for (String[] r : rows) {
            CustomerUser u = new CustomerUser();
            u.setTenantId(tenantId);
            u.setName(r[0]);
            u.setEmail(r[1]);
            u.setPhone(r[2]);
            u.setAddress(r[3]);
            u.setAddressSource("DEMO");
            u.setLandmark(r[4]);
            u.setLat(Double.parseDouble(r[5]));
            u.setLng(Double.parseDouble(r[6]));
            u.setCashApprovalStatus(r[7]);
            u.setCashRequestNote(r[8]);
            if ("PENDING".equals(r[7])) {
                u.setCashRequestedAt(Instant.now());
            }
            u.setPasswordHash(pwHash);
            list.add(userRepo.save(u));
        }
        return list;
    }

    private void seedOrders(Long tenantId, List<CustomerUser> customers, Map<String, WeeklyMenuItem> menus, LocalDate today, boolean singleMode) {
        int[][] counts = {
            {-7, 4}, {-6, 5}, {-5, 5}, {-4, 6}, {-3, 5}, {-2, 7}, {-1, 7}, {0, 8}, {1, 5}, {2, 4}, {3, 3}
        };
        for (int[] cfg : counts) {
            int offset = cfg[0];
            int num = cfg[1];
            LocalDate targetDay = today.plusDays(offset);
            LocalDate wk = AnalyticsService.getWeekStart(targetDay);
            int dayIdx = targetDay.getDayOfWeek().getValue() - 1;

            for (int c = 0; c < num; c++) {
                CustomerUser cust = customers.get(c % customers.size());
                String slot = singleMode ? "Tiffin" : ((c % 5 == 4) ? "Dinner" : "Lunch");
                WeeklyMenuItem menu = menus.get(wk + "|" + dayIdx + "|" + slot);
                if (menu == null) continue;
                int qty = (c % 3 == 0) ? 2 : 1;
                double sub = Math.round(menu.getPrice() * qty * 100.0) / 100.0;

                TiffinOrder ord = new TiffinOrder();
                ord.setTenantId(tenantId);
                ord.setUserId(cust.getId());
                ord.setWeekStart(wk);
                ord.setTotalAmount(sub);
                ord.setNotes("Weekly tiffin subscription");
                if (offset < 0) {
                    ord.setPaymentMethod("INTERAC");
                    ord.setPaymentStatus("PAID");
                } else if (offset == 0 && c == 0) {
                    ord.setPaymentMethod("CASH");
                    ord.setPaymentStatus("PENDING");
                } else if (offset == 0 && c == 1) {
                    ord.setPaymentMethod("INTERAC");
                    ord.setPaymentStatus("PENDING_APPROVAL");
                    ord.setPaymentNote("Ref #INT-98234");
                } else {
                    ord.setPaymentMethod("INTERAC");
                    ord.setPaymentStatus("PAID");
                }
                ord.setCreatedAt((offset <= 0 ? targetDay : today).atTime(8, 15).toInstant(ZoneOffset.UTC));
                ord = orderRepo.save(ord);

                OrderItem item = new OrderItem();
                item.setOrderId(ord.getId());
                item.setTenantId(tenantId);
                item.setUserId(cust.getId());
                item.setMenuItemId(menu.getId());
                item.setDeliveryDate(targetDay);
                item.setDayOfWeek(dayIdx);
                item.setMealSlot(slot);
                item.setItemTitle(menu.getTitle());
                item.setQuantity(qty);
                item.setUnitPrice(menu.getPrice());
                item.setSubtotal(sub);
                if (offset < 0) {
                    item.setDeliveryStatus(OrderItem.DeliveryStatus.delivered);
                    item.setDeliveredAt(Instant.now());
                } else if (offset == 0) {
                    item.setDeliveryStatus(OrderItem.DeliveryStatus.preparing);
                } else {
                    item.setDeliveryStatus(OrderItem.DeliveryStatus.pending);
                }
                itemRepo.save(item);
            }
        }
    }
}
