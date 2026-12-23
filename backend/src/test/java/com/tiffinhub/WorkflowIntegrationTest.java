package com.tiffinhub;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.tiffinhub.model.Tenant;
import com.tiffinhub.model.WeeklyMenuItem;
import com.tiffinhub.repository.TenantRepository;
import com.tiffinhub.repository.WeeklyMenuItemRepository;
import com.tiffinhub.service.AnalyticsService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "spring.datasource.url=jdbc:h2:mem:testdb;DB_CLOSE_DELAY=-1")
class WorkflowIntegrationTest {
    @Autowired private MockMvc mvc;
    @Autowired private ObjectMapper mapper;
    @Autowired private TenantRepository tenantRepo;
    @Autowired private WeeklyMenuItemRepository menuRepo;

    @Test
    void fullWorkflowSuperAdminCutoffPaymentsAddonsSpecials() throws Exception {
        // 1. Super Admin login & create store
        MvcResult saLogin = mvc.perform(post("/api/super-admin/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"superadmin@tiffinhub.ca\",\"password\":\"super123\"}"))
            .andExpect(status().isOk())
            .andReturn();
        String saToken = mapper.readTree(saLogin.getResponse().getContentAsString()).get("token").asText();

        mvc.perform(post("/api/super-admin/tenants")
            .header("Authorization", "Bearer " + saToken)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"Ottawa Home Tiffin\",\"slug\":\"ottawa-home\",\"kitchenAddress\":\"100 Bank St, Ottawa, ON\",\"adminEmail\":\"owner@ottawa.ca\",\"adminPassword\":\"pass123\",\"mealMode\":\"SINGLE\",\"orderCutoffTime\":\"23:59\",\"timezone\":\"America/Toronto\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.storefrontUrl").value("/ottawa-home"));

        // 2. Register customer on ottawa-home
        MvcResult reg = mvc.perform(post("/api/t/ottawa-home/auth/register")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"Liam\",\"email\":\"liam@ottawa.ca\",\"phone\":\"6135550101\",\"address\":\"200 Rideau St, Ottawa, ON\",\"password\":\"cust123\"}"))
            .andExpect(status().isCreated())
            .andReturn();
        String custToken = mapper.readTree(reg.getResponse().getContentAsString()).get("token").asText();

        // 3. Past date order must be rejected (seed yesterday's menu item)
        Tenant t = tenantRepo.findBySlug("ottawa-home").orElseThrow();
        LocalDate yesterday = LocalDate.now().minusDays(1);
        WeeklyMenuItem yMenu = new WeeklyMenuItem();
        yMenu.setTenantId(t.getId());
        yMenu.setWeekStart(AnalyticsService.getWeekStart(yesterday));
        yMenu.setDayOfWeek(yesterday.getDayOfWeek().getValue() - 1);
        yMenu.setMealSlot("Tiffin");
        yMenu.setTitle("Yesterday Meal");
        yMenu.setPrice(14.00);
        yMenu = menuRepo.save(yMenu);

        mvc.perform(post("/api/t/ottawa-home/orders")
            .header("Authorization", "Bearer " + custToken)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"items\":[{\"menuItemId\":" + yMenu.getId() + ",\"quantity\":1}],\"paymentMethod\":\"INTERAC\",\"paymentScreenshot\":\"data:image/png;base64,abc\"}"))
            .andExpect(status().isBadRequest());

        // 4. Tomorrow order with Add-On + Special + Interac SS -> PENDING_APPROVAL -> Admin approves
        MvcResult admLogin = mvc.perform(post("/api/t/ottawa-home/admin/login")
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"email\":\"owner@ottawa.ca\",\"password\":\"pass123\"}"))
            .andExpect(status().isOk())
            .andReturn();
        String admToken = mapper.readTree(admLogin.getResponse().getContentAsString()).get("token").asText();

        MvcResult addonRes = mvc.perform(post("/api/t/ottawa-home/admin/addons")
            .header("Authorization", "Bearer " + admToken)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"name\":\"Extra Roti\",\"price\":1.0,\"unitLabel\":\"per pc\"}"))
            .andExpect(status().isOk())
            .andReturn();
        long addonId = mapper.readTree(addonRes.getResponse().getContentAsString()).get("addon").get("id").asLong();

        LocalDate tomorrow = LocalDate.now().plusDays(1);
        MvcResult spRes = mvc.perform(post("/api/t/ottawa-home/admin/specials")
            .header("Authorization", "Bearer " + admToken)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"specialDate\":\"" + tomorrow + "\",\"title\":\"Special Feast\",\"price\":16.0,\"dietType\":\"Veg\"}"))
            .andExpect(status().isOk())
            .andReturn();
        long spId = mapper.readTree(spRes.getResponse().getContentAsString()).get("special").get("id").asLong();

        // Unapproved Cash must fail with 403
        mvc.perform(post("/api/t/ottawa-home/orders")
            .header("Authorization", "Bearer " + custToken)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"items\":[{\"specialItemId\":" + spId + ",\"quantity\":1}],\"paymentMethod\":\"CASH\"}"))
            .andExpect(status().isForbidden());

        // Interac with screenshot succeeds as PENDING_APPROVAL with 16.0 + 2*1.0 = 18.0
        MvcResult ordRes = mvc.perform(post("/api/t/ottawa-home/orders")
            .header("Authorization", "Bearer " + custToken)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"items\":[{\"specialItemId\":" + spId + ",\"quantity\":1}],\"addons\":[{\"addonId\":" + addonId + ",\"quantity\":2}],\"paymentMethod\":\"INTERAC\",\"paymentScreenshot\":\"data:image/png;base64,iVBOR\"}"))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.totalAmount").value(18.0))
            .andExpect(jsonPath("$.paymentStatus").value("PENDING_APPROVAL"))
            .andReturn();
        long orderId = mapper.readTree(ordRes.getResponse().getContentAsString()).get("orderId").asLong();

        // Two different slots can independently request the same extra.
        long[] ids = new long[2];
        for (int slot = 0; slot < 2; slot++) {
            WeeklyMenuItem meal = new WeeklyMenuItem();
            meal.setTenantId(t.getId());
            meal.setWeekStart(AnalyticsService.getWeekStart(tomorrow));
            meal.setDayOfWeek(tomorrow.getDayOfWeek().getValue() - 1);
            meal.setMealSlot(slot == 0 ? "Lunch" : "Dinner");
            meal.setTitle("Test meal");
            meal.setPrice(10.0);
            ids[slot] = menuRepo.save(meal).getId();
        }
        String order = """
            {"items":[
              {"menuItemId":%d,"quantity":2,"addons":[{"addonId":%d,"quantity":3}]},
              {"menuItemId":%d,"quantity":1,"addons":[{"addonId":%d,"quantity":1}]}
            ],"paymentMethod":"INTERAC","paymentScreenshot":"data:image/png;base64,iVBOR"}
            """.formatted(ids[0],addonId,ids[1],addonId);
        mvc.perform(post("/api/t/ottawa-home/orders")
            .header("Authorization", "Bearer " + custToken)
            .contentType(MediaType.APPLICATION_JSON).content(order.replace(":3}", ":51}")))
            .andExpect(status().isBadRequest());
        mvc.perform(post("/api/t/ottawa-home/orders")
            .header("Authorization", "Bearer " + custToken)
            .contentType(MediaType.APPLICATION_JSON).content(order))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.totalAmount").value(34.0))
            .andExpect(jsonPath("$.items[0].subtotal").value(23.0))
            .andExpect(jsonPath("$.items[1].subtotal").value(11.0));
        mvc.perform(get("/api/t/ottawa-home/orders").header("Authorization", "Bearer " + custToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.scheduledItems[?(@.mealSlot == 'Lunch')].addons[0].quantity").value(3))
            .andExpect(jsonPath("$.scheduledItems[?(@.mealSlot == 'Dinner')].addons[0].quantity").value(1));
        mvc.perform(get("/api/t/ottawa-home/admin/weekly-tiffins").param("weekStart", tomorrow.toString())
            .header("Authorization", "Bearer " + admToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.days[*].items[?(@.mealSlot == 'Lunch')].addons[0].quantity").value(3))
            .andExpect(jsonPath("$.totalWeekRevenue").value(52.0));
        mvc.perform(get("/api/t/ottawa-home/admin/delivery-route").param("date", tomorrow.toString()).param("slot","Dinner")
            .header("Authorization", "Bearer " + admToken))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.unmatched[0].items[0].addons[0].quantity").value(1));

        // Admin approves Interac payment -> PAID
        mvc.perform(patch("/api/t/ottawa-home/admin/orders/" + orderId + "/payment")
            .header("Authorization", "Bearer " + admToken)
            .contentType(MediaType.APPLICATION_JSON)
            .content("{\"status\":\"PAID\"}"))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.paymentStatus").value("PAID"));
    }
}
