package com.bfhotel.hotel;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Refund;
import com.bfhotel.hotel.domain.Reservation;
import com.bfhotel.hotel.domain.Room;
import com.bfhotel.hotel.repository.GuestRepository;
import com.bfhotel.hotel.repository.RefundRepository;
import com.bfhotel.hotel.repository.ReservationRepository;
import com.bfhotel.hotel.repository.RoomRepository;
import com.bfhotel.hotel.repository.RoomTypeRepository;
import com.bfhotel.hotel.service.DepositExpiryJob;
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
    @Autowired RefundRepository refunds;
    @Autowired DepositExpiryJob depositExpiryJob;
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

    // ---- deposits, cancellations and refunds (demo terms: 30%, 24 h, free until 3 days before, then 30%, no-show 100%)

    private Reservation bookWithDeposit(LocalDate in) throws Exception {
        String code = body(bookOnline(booking("STD", in, in.plusDays(1), 2, "Dep", "0822222222")).andExpect(status().isOk()))
                .get("confirmationCode").asText();
        return reservation(code);
    }

    private long payBySlip(Reservation r, BigDecimal amount) throws Exception {
        return body(send(post("/api/v1/payments/public-slip"), null,
                "{\"confirmationCode\":\"%s\",\"amount\":%s,\"slipData\":\"data:image/png;base64,iVBORw0KGgo=\"}"
                        .formatted(r.getConfirmationCode(), amount)).andExpect(status().isOk())).get("id").asLong();
    }

    private List<Refund> refundsOf(Reservation r) {
        return refunds.findByReservationIdOrderByRequestedAtDesc(r.getId());
    }

    @Test
    void webBookingIsConfirmedOnceTheDepositIsVerified() throws Exception {
        String front = token("frontdesk", "front123");
        Reservation r = bookWithDeposit(today().plusMonths(15));
        assertEquals(Enums.ReservationStatus.PENDING, r.getStatus());
        assertTrue(r.getDepositAmount().compareTo(r.getTotalAmount().multiply(new BigDecimal("0.3"))) >= 0);
        assertTrue(r.getDepositDueAt().isAfter(clock.instant()));

        long part = payBySlip(r, BigDecimal.TEN);
        send(patch("/api/v1/payments/" + part + "/verify"), front, "{}").andExpect(status().isOk());
        assertEquals(Enums.ReservationStatus.PENDING, reservation(r.getConfirmationCode()).getStatus());

        long rest = payBySlip(r, r.getDepositAmount().subtract(BigDecimal.TEN));
        send(patch("/api/v1/payments/" + rest + "/verify"), front, "{}").andExpect(status().isOk());
        assertEquals(Enums.ReservationStatus.CONFIRMED, reservation(r.getConfirmationCode()).getStatus());
        send(get("/api/v1/reservations/lookup").param("code", r.getConfirmationCode()).param("phone", "0822222222"), null, null)
                .andExpect(jsonPath("$.reservation.depositDue").value(0));
    }

    @Test
    void unpaidDepositReleasesTheRoomUnlessASlipIsWaiting() throws Exception {
        Reservation silent = bookWithDeposit(today().plusMonths(14));
        Reservation sent = bookWithDeposit(today().plusMonths(14));
        Reservation inTime = bookWithDeposit(today().plusMonths(14));
        long slip = payBySlip(sent, sent.getDepositAmount());
        for (Reservation r : List.of(silent, sent)) {
            r = reservation(r.getConfirmationCode());
            r.setDepositDueAt(clock.instant().minusSeconds(60));
            reservations.save(r);
        }
        depositExpiryJob.run();
        assertEquals(Enums.ReservationStatus.CANCELLED, reservation(silent.getConfirmationCode()).getStatus());
        assertEquals(Enums.ReservationStatus.PENDING, reservation(sent.getConfirmationCode()).getStatus());
        assertEquals(Enums.ReservationStatus.PENDING, reservation(inTime.getConfirmationCode()).getStatus());

        // a rejected slip gives the guest time to send another one
        send(patch("/api/v1/payments/" + slip + "/reject"), token("frontdesk", "front123"), "{}").andExpect(status().isOk());
        depositExpiryJob.run();
        assertEquals(Enums.ReservationStatus.PENDING, reservation(sent.getConfirmationCode()).getStatus());
    }

    @Test
    void cancellingEarlyRefundsAllAndOnlyAManagerCanPayItOut() throws Exception {
        String front = token("frontdesk", "front123");
        String manager = token("admin", "admin123");
        Reservation r = bookWithDeposit(today().plusMonths(15));
        send(patch("/api/v1/payments/" + payBySlip(r, r.getDepositAmount()) + "/verify"), front, "{}").andExpect(status().isOk());
        String url = "/api/v1/reservations/" + r.getId();
        send(get(url + "/cancellation-quote"), front, null)
                .andExpect(jsonPath("$.fee").value(0)).andExpect(jsonPath("$.refund").value(r.getDepositAmount().doubleValue()));
        send(post(url + "/no-show"), front, null).andExpect(status().isConflict());
        send(post(url + "/cancel"), front, "{\"refundAmount\":1}").andExpect(status().isForbidden());
        send(post(url + "/cancel"), front, "{\"reason\":\"เปลี่ยนแผน\",\"payoutDetails\":\"PromptPay 082\"}").andExpect(status().isOk());

        Refund refund = refundsOf(r).getFirst();
        assertEquals(0, refund.getAmount().compareTo(r.getDepositAmount()));
        String lookup = send(get("/api/v1/reservations/lookup").param("code", r.getConfirmationCode()).param("phone", "0822222222"), null, null)
                .andExpect(jsonPath("$.refunds[0].status").value("PENDING")).andExpect(jsonPath("$.balanceDue").value(0))
                .andReturn().getResponse().getContentAsString();
        assertFalse(lookup.contains("PromptPay 082"), "payout details leaked");

        String complete = "/api/v1/refunds/" + refund.getId() + "/complete";
        send(patch(complete), front, "{\"method\":\"CASH\"}").andExpect(status().isForbidden());
        send(patch(complete), manager, "{\"method\":\"BANK_TRANSFER\"}").andExpect(status().isBadRequest());
        send(patch(complete), manager, "{\"method\":\"BANK_TRANSFER\",\"payoutReference\":\"T1\"}").andExpect(status().isOk());
        send(patch(complete), manager, "{\"method\":\"CASH\"}").andExpect(status().isConflict());
        Reservation after = reservation(r.getConfirmationCode());
        assertEquals(0, after.getPaidAmount().signum());
        assertEquals(0, after.getRefundedAmount().compareTo(r.getDepositAmount()));
        send(post("/api/v1/refunds"), front, "{\"reservationId\":" + r.getId() + ",\"amount\":1,\"reason\":\"x\"}")
                .andExpect(status().isConflict());
        send(get("/api/v1/refunds"), token("housekeeping", "house123"), null).andExpect(status().isForbidden());
    }

    @Test
    void cancellingLateKeepsTheFeeAndMoneyThatArrivesAfterwardsIsReturned() throws Exception {
        String front = token("frontdesk", "front123");
        Reservation r = bookWithDeposit(today().plusDays(2));
        send(patch("/api/v1/payments/" + payBySlip(r, r.getTotalAmount()) + "/verify"), front, "{}").andExpect(status().isOk());
        Reservation other = bookWithDeposit(today().plusMonths(15));
        long late = payBySlip(other, other.getDepositAmount());

        BigDecimal fee = r.getTotalAmount().multiply(new BigDecimal("0.3")).setScale(2, java.math.RoundingMode.HALF_UP);
        send(post("/api/v1/reservations/" + r.getId() + "/cancel"), front, null).andExpect(status().isOk());
        assertEquals(0, refundsOf(r).getFirst().getAmount().compareTo(r.getTotalAmount().subtract(fee)));

        send(post("/api/v1/reservations/" + other.getId() + "/cancel"), front, null).andExpect(status().isOk());
        assertTrue(refundsOf(other).isEmpty());
        send(patch("/api/v1/payments/" + late + "/verify"), front, "{}").andExpect(status().isOk());
        assertEquals(0, refundsOf(other).getFirst().getAmount().compareTo(other.getDepositAmount()));
        assertEquals(Enums.ReservationStatus.CANCELLED, reservation(other.getConfirmationCode()).getStatus());
    }

    @Test
    void noShowKeepsTheWholePaymentUnderTheDemoTerms() throws Exception {
        String front = token("frontdesk", "front123");
        Reservation r = bookWithDeposit(today().plusDays(1));
        send(patch("/api/v1/payments/" + payBySlip(r, r.getDepositAmount()) + "/verify"), front, "{}").andExpect(status().isOk());
        r = reservation(r.getConfirmationCode());
        r.setCheckInDate(today().minusDays(1));
        reservations.save(r);
        send(post("/api/v1/reservations/" + r.getId() + "/no-show"), front, null)
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("NO_SHOW"));
        assertTrue(refundsOf(r).isEmpty());
    }

    @Test
    void onlyManagersChangeTheTermsAndBookingsKeepTheirOwn() throws Exception {
        Reservation before = bookWithDeposit(today().plusMonths(16));
        String terms = "{\"depositPercent\":%d,\"holdHours\":24,\"freeCancelDays\":3,\"lateCancelFeePercent\":%d,\"noShowFeePercent\":100}";
        String admin = token("admin", "admin123");
        send(put("/api/v1/booking-policy"), token("frontdesk", "front123"), terms.formatted(0, 0)).andExpect(status().isForbidden());
        send(put("/api/v1/booking-policy"), admin, terms.formatted(101, 0)).andExpect(status().isBadRequest());
        send(put("/api/v1/booking-policy"), admin, terms.formatted(0, 0)).andExpect(status().isOk());
        try {
            send(get("/api/v1/booking-policy"), null, null).andExpect(jsonPath("$.depositPercent").value(0));
            assertEquals(Enums.ReservationStatus.CONFIRMED, bookWithDeposit(today().plusMonths(16)).getStatus());
            assertEquals(30, reservation(before.getConfirmationCode()).getLateCancelFeePercent());
        } finally {
            send(put("/api/v1/booking-policy"), admin, terms.formatted(30, 30)).andExpect(status().isOk());
        }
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
