package com.bfhotel.hotel;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.LocalDate;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
class HotelApiApplicationTests {

    @Autowired
    private MockMvc mockMvc;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String loginAs(String username, String password) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("token").asText();
    }

    @Test
    void healthEndpointReturnsUp() throws Exception {
        mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void roomTypesCatalogIsPublic() throws Exception {
        mockMvc.perform(get("/api/v1/room-types"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].code").exists());
    }

    @Test
    void protectedEndpointsRequireAuthAndEnforceRbac() throws Exception {
        mockMvc.perform(get("/api/v1/rooms"))
                .andExpect(status().isForbidden());

        String hkToken = loginAs("housekeeping", "house123");
        mockMvc.perform(get("/api/v1/rooms").header("Authorization", "Bearer " + hkToken))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/users").header("Authorization", "Bearer " + hkToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/payments").header("Authorization", "Bearer " + hkToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void dynamicPricingAndPromoValidationWork() throws Exception {
        // Non-peak dates with WELCOME10 (10% off)
        mockMvc.perform(get("/api/v1/pricing/quote")
                        .param("roomTypeId", "1")
                        .param("checkIn", "2027-07-01")
                        .param("checkOut", "2027-07-03")
                        .param("promoCode", "WELCOME10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nights").value(2))
                .andExpect(jsonPath("$.promoCode").value("WELCOME10"))
                .andExpect(jsonPath("$.discountAmount").value(greaterThan(0.0)));

        mockMvc.perform(get("/api/v1/promotions/validate")
                        .param("code", "BF500")
                        .param("nights", "2")
                        .param("subtotal", "5000"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid").value(true));
    }

    @Test
    void antiOverbookingLockRejectsExcessBookings() throws Exception {
        // Find Presidential Suite ID (code PRE, has 2 rooms: 504 & 505)
        MvcResult rtRes = mockMvc.perform(get("/api/v1/room-types")).andReturn();
        JsonNode types = objectMapper.readTree(rtRes.getResponse().getContentAsString());
        long preId = -1;
        for (JsonNode n : types) {
            if ("PRE".equals(n.get("code").asText())) preId = n.get("id").asLong();
        }
        assertTrue(preId > 0);

        LocalDate checkIn = LocalDate.now().plusMonths(6);
        String payload = """
            {
              "roomTypeId": %d,
              "checkInDate": "%s",
              "checkOutDate": "%s",
              "adults": 2,
              "children": 0,
              "firstName": "Test",
              "lastName": "Guest",
              "email": "test@bfhotel.com",
              "phone": "089-999-0001"
            }
            """.formatted(preId, checkIn, checkIn.plusDays(2));

        mockMvc.perform(post("/api/v1/reservations/public").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.confirmationCode", startsWith("BF-")));

        mockMvc.perform(post("/api/v1/reservations/public").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk());

        // 3rd booking for only 2 rooms must return 409 Conflict
        mockMvc.perform(post("/api/v1/reservations/public").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isConflict());
    }

    @Test
    void promptPayQrSlipUploadAndVerifyFlowWorks() throws Exception {
        MvcResult qrRes = mockMvc.perform(get("/api/v1/payments/promptpay-qr")
                        .param("code", "BF-202604"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.payload", startsWith("000201")))
                .andExpect(jsonPath("$.payload", containsString("A000000677010111")))
                .andReturn();
        assertNotNull(qrRes);

        String slipJson = """
            {
              "confirmationCode": "BF-202605",
              "amount": 1000.00,
              "method": "PROMPTPAY",
              "slipData": "data:image/png;base64,iVBORw0KGgo=",
              "note": "Test slip upload"
            }
            """;
        MvcResult slipRes = mockMvc.perform(post("/api/v1/payments/public-slip")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(slipJson))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andReturn();
        long paymentId = objectMapper.readTree(slipRes.getResponse().getContentAsString()).get("id").asLong();

        String frontToken = loginAs("frontdesk", "front123");
        mockMvc.perform(patch("/api/v1/payments/" + paymentId + "/verify")
                        .header("Authorization", "Bearer " + frontToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\"Checked bank statement\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));
    }

    @Test
    void minibarInventoryChargeUpdatesStockAndFolio() throws Exception {
        String token = loginAs("frontdesk", "front123");

        MvcResult invRes = mockMvc.perform(get("/api/v1/inventory")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        JsonNode items = objectMapper.readTree(invRes.getResponse().getContentAsString());
        long evianId = -1;
        int initialStock = 0;
        for (JsonNode it : items) {
            if ("MB-001".equals(it.get("sku").asText())) {
                evianId = it.get("id").asLong();
                initialStock = it.get("stockQty").asInt();
            }
        }
        assertTrue(evianId > 0);

        mockMvc.perform(post("/api/v1/inventory/charge-folio")
                        .header("Authorization", "Bearer " + token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reservationId\":1,\"itemId\":" + evianId + ",\"quantity\":2}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.item.stockQty").value(initialStock - 2))
                .andExpect(jsonPath("$.charge.amount").value(180.0));
    }

    @Test
    void reportsNightAuditCsvNotificationsAndAuditLogsWork() throws Exception {
        String adminToken = loginAs("admin", "admin123");

        mockMvc.perform(get("/api/v1/reports/overview").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.adr").exists())
                .andExpect(jsonPath("$.revPar").exists());

        mockMvc.perform(get("/api/v1/reports/night-audit").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.auditDate").exists());

        mockMvc.perform(get("/api/v1/reports/export/csv").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith("text/csv"));

        mockMvc.perform(get("/api/v1/notifications").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(1))));

        mockMvc.perform(get("/api/v1/audit-logs").header("Authorization", "Bearer " + adminToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(greaterThanOrEqualTo(1))));
    }
}
