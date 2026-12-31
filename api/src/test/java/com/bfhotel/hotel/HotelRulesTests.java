package com.bfhotel.hotel;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Reservation;
import com.bfhotel.hotel.domain.Room;
import com.bfhotel.hotel.repository.GuestRepository;
import com.bfhotel.hotel.repository.ReservationRepository;
import com.bfhotel.hotel.repository.RoomRepository;
import com.bfhotel.hotel.repository.RoomTypeRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Access rules and front desk rules. Uses its own database, because the tests change demo bookings. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:rules;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH")
@AutoConfigureMockMvc
class HotelRulesTests {
    private static final AtomicInteger ADDRESS = new AtomicInteger();

    @Autowired MockMvc mvc;
    @Autowired ReservationRepository reservations;
    @Autowired RoomRepository rooms;
    @Autowired RoomTypeRepository roomTypes;
    @Autowired GuestRepository guests;
    @Autowired Clock clock;
    private final ObjectMapper json = new ObjectMapper();
    // A new address per test keeps the per-address limits of one test away from the others.
    private final String address = "10.0.0." + ADDRESS.incrementAndGet();

    private ResultActions send(MockHttpServletRequestBuilder request, String token, String body) throws Exception {
        request.with(r -> { r.setRemoteAddr(address); return r; });
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(request);
    }

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString());
    }

    private ResultActions login(String username, String password) throws Exception {
        return send(post("/api/v1/auth/login"), null,
                "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password));
    }

    private String token(String username, String password) throws Exception {
        return body(login(username, password).andExpect(status().isOk())).get("token").asText();
    }

    private String booking(String type, LocalDate in, LocalDate out, int adults, String name, String phone) {
        return """
            {"roomTypeId":%d,"checkInDate":"%s","checkOutDate":"%s","adults":%d,"children":0,
             "firstName":"%s","lastName":"Test","phone":"%s"}
            """.formatted(roomTypes.findByCode(type).orElseThrow().getId(), in, out, adults, name, phone);
    }

    private ResultActions bookOnline(String body) throws Exception {
        return send(post("/api/v1/reservations/public"), null, body);
    }

    private Reservation reservation(String code) {
        return reservations.findByConfirmationCodeIgnoreCase(code).orElseThrow();
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    // ---- what the public can see

    @Test
    void lookupNeedsTheFullPhoneAndHidesPersonalData() throws Exception {
        send(get("/api/v1/reservations/lookup").param("code", "BF-202603"), null, null).andExpect(status().isBadRequest());
        send(get("/api/v1/reservations/lookup").param("code", "BF-202603").param("phone", "9"), null, null)
                .andExpect(status().isNotFound());
        String text = send(get("/api/v1/reservations/lookup").param("code", "bf-202603").param("phone", "+66 91 345 6789"), null, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reservation.guest.firstName").value("Michael"))
                .andExpect(jsonPath("$.reservation.guest.phone").value("xxx-xxx-6789"))
                .andReturn().getResponse().getContentAsString();
        assertFalse(text.contains("AB8899123"), "ID number leaked");
        assertFalse(text.contains("michael.carter"), "email leaked");
    }

    @Test
    void onlineBookingNeitherReadsNorChangesAnExistingGuest() throws Exception {
        LocalDate in = today().plusMonths(3);
        String text = bookOnline(booking("EXE", in, in.plusDays(1), 2, "Stranger", "095-678-9012"))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
        assertFalse(text.contains("TK991122"));
        assertTrue(guests.findAll().stream().anyMatch(g -> "Sakura".equals(g.getFirstName()) && "TK991122".equals(g.getIdNumber())));
        assertEquals("Sakura", reservation("BF-202606").getGuest().getFirstName());
    }

    @Test
    void slipMustBeARealImageAndNotExceedTheBalance() throws Exception {
        String slip = "{\"confirmationCode\":\"BF-202606\",\"amount\":%s,\"slipData\":\"%s\"}";
        String png = "data:image/png;base64,iVBORw0KGgo=";
        for (String bad : List.of("junk", "data:image/svg+xml;base64,PHN2Zz4=", "data:image/png;base64,PHN2Zz4=")) {
            send(post("/api/v1/payments/public-slip"), null, slip.formatted("100", bad)).andExpect(status().isBadRequest());
        }
        send(post("/api/v1/payments/public-slip"), null, slip.formatted("9999999", png)).andExpect(status().isConflict());
        for (int i = 0; i < 3; i++) {
            send(post("/api/v1/payments/public-slip"), null, slip.formatted("100", png))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.slipData").doesNotExist());
        }
        send(post("/api/v1/payments/public-slip"), null, slip.formatted("100", png)).andExpect(status().isConflict());
    }

    @Test
    void corsAllowsOnlyConfiguredOrigins() throws Exception {
        send(get("/api/v1/health").header("Origin", "https://evil.example"), null, null).andExpect(status().isForbidden());
        send(get("/api/v1/health").header("Origin", "http://localhost:3000"), null, null)
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:3000"));
    }

    @Test
    void publicEndpointsAreRateLimited() throws Exception {
        for (int i = 0; i < 30; i++) {
            send(get("/api/v1/reservations/lookup").param("code", "BF-X").param("phone", "0810000000"), null, null)
                    .andExpect(status().isNotFound());
        }
        send(get("/api/v1/reservations/lookup").param("code", "BF-X").param("phone", "0810000000"), null, null)
                .andExpect(status().isTooManyRequests());
        send(get("/api/v1/room-types"), null, null).andExpect(status().isOk());
    }

    // ---- staff accounts

    @Test
    void repeatedWrongPasswordsBlockTheLogin() throws Exception {
        for (int i = 0; i < 5; i++) login("manager", "wrong-password").andExpect(status().isUnauthorized());
        login("manager", "manager123").andExpect(status().isTooManyRequests());
    }

    @Test
    void passwordAndAccountChangesTakeEffectOnIssuedTokens() throws Exception {
        String admin = token("admin", "admin123");
        long id = body(send(post("/api/v1/users"), admin, """
                {"username":"temp","email":"temp@bfhotel.com","password":"first-pass","fullName":"Temp","roleCode":"MANAGER"}
                """).andExpect(status().isOk())).get("id").asLong();

        String first = token("temp", "first-pass");
        send(get("/api/v1/users"), first, null).andExpect(status().isOk());

        // the role in effect is the one in the database, not the one in the token
        send(patch("/api/v1/users/" + id), admin, "{\"roleCode\":\"HOUSEKEEPING\"}").andExpect(status().isOk());
        send(get("/api/v1/users"), first, null).andExpect(status().isForbidden());
        send(get("/api/v1/rooms"), first, null).andExpect(status().isOk());

        String second = body(send(post("/api/v1/auth/change-password"), first,
                "{\"currentPassword\":\"first-pass\",\"newPassword\":\"second-pass\"}").andExpect(status().isOk())).get("token").asText();
        send(get("/api/v1/rooms"), first, null).andExpect(status().isForbidden());
        send(get("/api/v1/rooms"), second, null).andExpect(status().isOk());

        send(patch("/api/v1/users/" + id), admin, "{\"active\":false}").andExpect(status().isOk());
        send(get("/api/v1/rooms"), second, null).andExpect(status().isForbidden());
        // re-enabling the account does not bring old tokens back
        send(patch("/api/v1/users/" + id), admin, "{\"active\":true}").andExpect(status().isOk());
        send(get("/api/v1/rooms"), second, null).andExpect(status().isForbidden());
    }

    @Test
    void adminCannotDisableThemselves() throws Exception {
        String admin = token("admin", "admin123");
        long id = body(send(get("/api/v1/auth/me"), admin, null)).get("id").asLong();
        send(patch("/api/v1/users/" + id), admin, "{\"active\":false}").andExpect(status().isConflict());
        send(patch("/api/v1/users/" + id), admin, "{\"roleCode\":\"MANAGER\"}").andExpect(status().isConflict());
    }

    @Test
    void housekeepingDoesNotSeeRevenue() throws Exception {
        send(get("/api/v1/dashboard/summary"), token("housekeeping", "house123"), null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.totalRevenue").doesNotExist());
        send(get("/api/v1/dashboard/summary"), token("frontdesk", "front123"), null)
                .andExpect(jsonPath("$.totalRevenue").exists());
    }

    // ---- booking, check-in, check-out, payments

    @Test
    void bookingChecksDatesAndCapacity() throws Exception {
        LocalDate in = today().plusMonths(4);
        bookOnline(booking("STD", today().minusDays(1), today().plusDays(1), 2, "A", "0811111111")).andExpect(status().isBadRequest());
        bookOnline(booking("STD", in, in.plusDays(1), 50, "A", "0811111111")).andExpect(status().isBadRequest());
        bookOnline(booking("STD", in, in.plusDays(200), 2, "A", "0811111111")).andExpect(status().isBadRequest());
        bookOnline(booking("STD", in, in.plusDays(1), 2, "A", "123")).andExpect(status().isBadRequest());
        bookOnline(booking("STD", in, in.plusDays(1), 3, "A", "0811111111")).andExpect(status().isBadRequest());
    }

    @Test
    void staffCannotBookARoomOfAnotherType() throws Exception {
        LocalDate in = today().plusMonths(4);
        Long familyRoom = rooms.findByRoomNumber("501").orElseThrow().getId();
        String body = booking("STD", in, in.plusDays(1), 2, "A", "0811111111").replaceFirst("\\{", "{\"roomId\":" + familyRoom + ",");
        send(post("/api/v1/reservations"), token("frontdesk", "front123"), body).andExpect(status().isBadRequest());
    }

    @Test
    void checkInNeedsAReadyRoomAndTheRightDay() throws Exception {
        String front = token("frontdesk", "front123");
        long tomorrow = reservation("BF-202607").getId();
        send(post("/api/v1/reservations/" + tomorrow + "/check-in"), front, null).andExpect(status().isConflict());

        long id = reservation("BF-202604").getId(); // booked into 204
        Long occupied = rooms.findByRoomNumber("202").orElseThrow().getId();
        Long dirty = rooms.findByRoomNumber("203").orElseThrow().getId();
        Long outOfOrder = rooms.findByRoomNumber("305").orElseThrow().getId();
        for (Long roomId : List.of(occupied, dirty, outOfOrder)) {
            send(post("/api/v1/reservations/" + id + "/check-in"), front, "{\"roomId\":" + roomId + "}").andExpect(status().isConflict());
        }

        Room booked = rooms.findByRoomNumber("204").orElseThrow();
        booked.setHousekeepingStatus(Enums.HousekeepingStatus.DIRTY);
        rooms.save(booked);
        send(post("/api/v1/reservations/" + id + "/check-in"), front, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.room.roomNumber").value("201"));
        assertEquals(Enums.RoomStatus.AVAILABLE, rooms.findByRoomNumber("204").orElseThrow().getStatus());
        send(post("/api/v1/reservations/" + id + "/check-in"), front, null).andExpect(status().isConflict());
    }

    @Test
    void unpaidGuestCannotCheckOutWithoutAManager() throws Exception {
        String front = token("frontdesk", "front123");
        String admin = token("admin", "admin123");
        String url = "/api/v1/reservations/" + reservation("BF-202603").getId() + "/check-out";
        send(post(url), front, null).andExpect(status().isConflict()).andExpect(jsonPath("$.message", containsString("ค้างชำระ")));
        send(post(url), front, "{\"allowUnpaid\":true,\"reason\":\"x\"}").andExpect(status().isForbidden());
        send(post(url), admin, "{\"allowUnpaid\":true}").andExpect(status().isBadRequest());
        send(post(url), admin, "{\"allowUnpaid\":true,\"reason\":\"บริษัทวางบิล\"}").andExpect(status().isOk());
        send(get("/api/v1/audit-logs"), admin, null).andExpect(jsonPath("$[*].action", hasItem("CHECK_OUT_UNPAID")));

        // a settled bill needs no approval
        send(post("/api/v1/reservations/" + reservation("BF-202602").getId() + "/check-out"), front, null).andExpect(status().isOk());
    }

    @Test
    void paymentCannotExceedTheBalanceOrGoToACancelledBooking() throws Exception {
        String front = token("frontdesk", "front123");
        Reservation r = reservation("BF-202605");
        String pay = "{\"reservationId\":" + r.getId() + ",\"amount\":%s,\"method\":\"CASH\"}";
        send(post("/api/v1/payments"), front, pay.formatted(r.getBalanceDue().add(BigDecimal.ONE))).andExpect(status().isConflict());
        send(post("/api/v1/payments"), front, pay.formatted("0.001")).andExpect(status().isBadRequest());
        send(post("/api/v1/payments"), front, pay.formatted("500")).andExpect(status().isOk());
        send(post("/api/v1/reservations/" + r.getId() + "/cancel"), front, null).andExpect(status().isOk());
        send(post("/api/v1/payments"), front, pay.formatted("500")).andExpect(status().isConflict());
        send(post("/api/v1/reservations/" + r.getId() + "/charges"), front,
                "{\"category\":\"OTHER\",\"description\":\"x\",\"quantity\":1,\"unitPrice\":10}").andExpect(status().isConflict());
    }

    // ---- reports

    @Test
    void reportCountsOnlyThePeriod() throws Exception {
        String admin = token("admin", "admin123");
        send(get("/api/v1/reports/overview").param("from", "2020-01-01").param("to", "2020-01-31"), admin, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.collectedRevenue").value(0))
                .andExpect(jsonPath("$.totalRoomNights").value(0));

        LocalDate in = today().plusYears(1);
        bookOnline(booking("PRE", in, in.plusDays(10), 2, "=1+1", "0819999999")).andExpect(status().isOk());
        send(get("/api/v1/reports/overview").param("from", in.minusDays(5).toString()).param("to", in.plusDays(1).toString()), admin, null)
                .andExpect(jsonPath("$.totalRoomNights").value(2));
        send(get("/api/v1/reports/export/csv").param("from", in.toString()).param("to", in.plusDays(1).toString()), admin, null)
                .andExpect(content().string(containsString("\"'=1+1 Test\"")));
    }
}
