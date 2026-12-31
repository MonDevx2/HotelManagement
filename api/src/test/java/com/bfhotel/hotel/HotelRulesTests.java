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

    // ---- changing a stay

    private String changeBody(LocalDate in, LocalDate out, Long roomId, boolean keepPrice) {
        return "{\"checkInDate\":\"%s\",\"checkOutDate\":\"%s\",\"roomId\":%s,\"keepPrice\":%s}".formatted(in, out, roomId, keepPrice);
    }

    private Reservation staffBooking(String type, LocalDate in, LocalDate out) throws Exception {
        return reservation(body(send(post("/api/v1/reservations"), token("frontdesk", "front123"),
                booking(type, in, out, 2, "Move", "0833333333")).andExpect(status().isOk())).get("confirmationCode").asText());
    }

    @Test
    void movingAndExtendingABookingRepricesOnlyTheNewNights() throws Exception {
        String front = token("frontdesk", "front123");
        LocalDate in = today().plusMonths(17);
        Reservation r = staffBooking("DLX", in, in.plusDays(2));
        r.setRoomSubtotal(new BigDecimal("2000.00")); // agreed below today's price
        reservations.save(r);
        String url = "/api/v1/reservations/" + r.getId() + "/change";

        JsonNode quote = body(send(post(url + "/quote"), front, changeBody(in, in.plusDays(3), null, false)).andExpect(status().isOk()));
        assertEquals(3, quote.get("nights").asInt());
        assertEquals(0, quote.get("newTotal").decimalValue().compareTo(new BigDecimal("5136.00"))); // (2000 + 2800) + 7%
        assertEquals(in.plusDays(2), reservation(r.getConfirmationCode()).getCheckOutDate());

        send(post(url), front, changeBody(in, in.plusDays(3), null, false)).andExpect(status().isOk())
                .andExpect(jsonPath("$.totalAmount").value(5136.00));
        send(post(url), front, changeBody(in, in.plusDays(1), null, false)).andExpect(status().isOk())
                .andExpect(jsonPath("$.roomSubtotal").value(1600.00)); // a third of 4,800
        send(post(url), front, changeBody(in, in.plusDays(1), null, false)).andExpect(status().isBadRequest());
        send(post(url), front, changeBody(today().minusDays(1), in, null, false)).andExpect(status().isBadRequest());
        send(post(url), token("housekeeping", "house123"), changeBody(in, in.plusDays(2), null, false)).andExpect(status().isForbidden());
    }

    @Test
    void aRoomTakenByAnotherBookingCannotBeChosen() throws Exception {
        String front = token("frontdesk", "front123");
        LocalDate in = today().plusMonths(18);
        Reservation a = staffBooking("DLX", in, in.plusDays(1));
        Reservation b = staffBooking("DLX", in, in.plusDays(1));
        String url = "/api/v1/reservations/" + a.getId();
        send(post(url + "/change"), front, changeBody(in, in.plusDays(1), b.getRoom().getId(), false)).andExpect(status().isConflict());
        send(get(url + "/room-options").param("checkIn", in.toString()).param("checkOut", in.plusDays(1).toString()), front, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[*].id", not(hasItem(b.getRoom().getId().intValue()))))
                .andExpect(jsonPath("$[*].id", hasItem(a.getRoom().getId().intValue())));
    }

    @Test
    void onlyAManagerMovesAGuestToAnotherTypeAtTheOldPrice() throws Exception {
        LocalDate in = today().plusMonths(19);
        Reservation r = staffBooking("STD", in, in.plusDays(1));
        Long suite = rooms.findByRoomNumber("501").orElseThrow().getId();
        String url = "/api/v1/reservations/" + r.getId() + "/change";
        send(post(url), token("frontdesk", "front123"), changeBody(in, in.plusDays(1), suite, true)).andExpect(status().isForbidden());
        send(post(url), token("admin", "admin123"), changeBody(in, in.plusDays(1), suite, true)).andExpect(status().isOk())
                .andExpect(jsonPath("$.roomType.code").value("FAM"))
                .andExpect(jsonPath("$.totalAmount").value(r.getTotalAmount().doubleValue()));
    }

    @Test
    void anInHouseGuestMovesRoomAndTheOldOneNeedsCleaning() throws Exception {
        String front = token("frontdesk", "front123");
        Reservation r = reservation("BF-202601"); // in house, STD
        Room old = r.getRoom();
        String url = "/api/v1/reservations/" + r.getId();
        send(post(url + "/change"), front, changeBody(r.getCheckInDate().plusDays(1), r.getCheckOutDate().plusDays(1), null, false))
                .andExpect(status().isConflict());
        JsonNode options = body(send(get(url + "/room-options").param("checkIn", r.getCheckInDate().toString())
                .param("checkOut", r.getCheckOutDate().toString()), front, null).andExpect(status().isOk()));
        Long target = null;
        for (JsonNode o : options) if (o.get("id").asLong() != old.getId()) target = o.get("id").asLong();
        assertNotNull(target);
        send(post(url + "/change"), front, changeBody(r.getCheckInDate(), r.getCheckOutDate(), target, false)).andExpect(status().isOk());
        Room left = rooms.findById(old.getId()).orElseThrow();
        assertEquals(Enums.RoomStatus.AVAILABLE, left.getStatus());
        assertEquals(Enums.HousekeepingStatus.DIRTY, left.getHousekeepingStatus());
        assertEquals(Enums.RoomStatus.OCCUPIED, rooms.findById(target).orElseThrow().getStatus());
    }

    @Test
    void movingALateBookingDoesNotBringBackFreeCancellation() throws Exception {
        String front = token("frontdesk", "front123");
        Reservation late = staffBooking("PRE", today().plusDays(1), today().plusDays(2));
        LocalDate until = late.getFreeCancelUntil();
        assertTrue(until.isBefore(today()));
        LocalDate in = today().plusMonths(20);
        send(post("/api/v1/reservations/" + late.getId() + "/change"), front, changeBody(in, in.plusDays(1), null, false)).andExpect(status().isOk());
        assertEquals(until, reservation(late.getConfirmationCode()).getFreeCancelUntil());
    }

    // ---- what each role may see and do

    @Test
    void theFrontDeskSeesOnlyTheEndOfAnIdNumberAndCannotOverwriteItWithTheMask() throws Exception {
        String front = token("frontdesk", "front123");
        String admin = token("admin", "admin123");
        long id = reservation("BF-202603").getGuest().getId();
        for (String url : List.of("/api/v1/guests", "/api/v1/reservations", "/api/v1/reservations/" + reservation("BF-202603").getId())) {
            assertFalse(send(get(url), front, null).andReturn().getResponse().getContentAsString().contains("AB8899123"), url);
            assertTrue(send(get(url), admin, null).andReturn().getResponse().getContentAsString().contains("AB8899123"), url);
        }
        send(put("/api/v1/guests/" + id), front, "{\"idNumber\":\"*****9123\",\"notes\":\"x\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.idNumber").value("*****9123"));
        assertEquals("AB8899123", guests.findById(id).orElseThrow().getIdNumber());
    }

    @Test
    void theFrontDeskSeesOnlyItsOwnShift() throws Exception {
        String front = token("frontdesk", "front123");
        for (String url : List.of("overview", "night-audit", "export/csv")) {
            send(get("/api/v1/reports/" + url), front, null).andExpect(status().isForbidden());
        }
        Reservation r = staffBooking("DLX", today().plusMonths(21), today().plusMonths(21).plusDays(1));
        send(post("/api/v1/payments"), front, "{\"reservationId\":%d,\"amount\":321,\"method\":\"CASH\"}".formatted(r.getId())).andExpect(status().isOk());
        send(get("/api/v1/reports/my-shift"), front, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.payments[*].confirmationCode", hasItem(r.getConfirmationCode())))
                .andExpect(jsonPath("$.byMethod.CASH", greaterThanOrEqualTo(321.0)));
        send(get("/api/v1/reports/my-shift"), token("admin", "admin123"), null)
                .andExpect(jsonPath("$.payments[*].confirmationCode", not(hasItem(r.getConfirmationCode()))));
    }

    @Test
    void aLargeSlipNeedsAManager() throws Exception {
        Reservation r = staffBooking("PRE", today().plusMonths(22), today().plusMonths(22).plusDays(1));
        String front = token("frontdesk", "front123");
        String large = "/api/v1/payments/" + payBySlip(r, new BigDecimal("10000")) + "/verify";
        String small = "/api/v1/payments/" + payBySlip(r, new BigDecimal("999.99")) + "/verify";
        send(patch(large), front, "{}").andExpect(status().isForbidden()).andExpect(jsonPath("$.message", containsString("10000")));
        send(patch(small), front, "{}").andExpect(status().isOk());
        send(patch(large), token("admin", "admin123"), "{}").andExpect(status().isOk());
        send(get("/api/v1/booking-policy"), null, null).andExpect(jsonPath("$.frontDeskSlipLimit").doesNotExist());
    }

    @Test
    void housekeepingTakesStockButCorrectionsWaitForAManager() throws Exception {
        String hk = token("housekeeping", "house123");
        String admin = token("admin", "admin123");
        JsonNode item = body(send(get("/api/v1/inventory"), hk, null)).get(0);
        long id = item.get("id").asLong();
        int stock = item.get("stockQty").asInt();
        String url = "/api/v1/inventory/";
        send(post(url + id + "/adjust"), hk, "{\"deltaQty\":5,\"reason\":\"x\"}").andExpect(status().isForbidden());
        send(post(url + id + "/withdraw"), hk, "{\"quantity\":0,\"reason\":\"x\"}").andExpect(status().isBadRequest());
        send(post(url + id + "/withdraw"), hk, "{\"quantity\":1,\"reason\":\"ห้อง 201\"}").andExpect(status().isOk())
                .andExpect(jsonPath("$.stockQty").value(stock - 1));
        long request = body(send(post(url + id + "/adjustments"), hk, "{\"deltaQty\":5,\"reason\":\"นับใหม่\"}")
                .andExpect(status().isOk())).get("id").asLong();
        send(get("/api/v1/inventory"), hk, null).andExpect(jsonPath("$[0].stockQty").value(stock - 1));
        send(patch(url + "adjustments/" + request + "/approve"), hk, null).andExpect(status().isForbidden());
        send(patch(url + "adjustments/" + request + "/approve"), admin, null).andExpect(status().isOk());
        send(patch(url + "adjustments/" + request + "/approve"), admin, null).andExpect(status().isConflict());
        send(get("/api/v1/inventory"), hk, null).andExpect(jsonPath("$[0].stockQty").value(stock + 4));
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
