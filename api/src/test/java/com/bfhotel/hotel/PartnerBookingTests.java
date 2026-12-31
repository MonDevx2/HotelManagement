package com.bfhotel.hotel;

import com.bfhotel.hotel.domain.BookingPolicy;
import com.bfhotel.hotel.repository.BookingPolicyRepository;
import com.bfhotel.hotel.repository.ReservationRepository;
import com.bfhotel.hotel.repository.RoomRepository;
import com.bfhotel.hotel.repository.RoomTypeRepository;
import org.junit.jupiter.api.BeforeEach;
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
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Bookings that arrive from the BF-property server. */
@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:partner;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH",
        "app.partner.key=" + PartnerBookingTests.KEY})
@AutoConfigureMockMvc
class PartnerBookingTests {
    static final String KEY = "test-partner-key-of-32-characters!";
    private static final String API = "/api/v1/partner";
    private static final String SLIP = "data:image/png;base64,iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==";

    @Autowired MockMvc mvc;
    @Autowired ReservationRepository reservations;
    @Autowired RoomTypeRepository roomTypes;
    @Autowired RoomRepository rooms;
    @Autowired BookingPolicyRepository policies;
    @Autowired Clock clock;
    private final ObjectMapper json = new ObjectMapper();

    @BeforeEach
    void terms() {
        BookingPolicy p = policies.current();
        p.setDepositPercent(30);
        p.setFreeCancelDays(3);
        p.setLateCancelFeePercent(30);
        policies.save(p);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String body) throws Exception {
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(request.header("X-Partner-Key", KEY));
    }

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private JsonNode offer(String code, LocalDate in, LocalDate out) throws Exception {
        long id = roomTypes.findByCode(code).orElseThrow().getId();
        for (JsonNode o : body(send(get(API + "/availability").param("checkIn", in.toString())
                .param("checkOut", out.toString()).param("guests", "2"), null).andExpect(status().isOk()))) {
            if (o.at("/roomType/id").asLong() == id) return o;
        }
        throw new AssertionError("no offer for " + code);
    }

    private String booking(String reference, JsonNode offer, LocalDate in, LocalDate out, BigDecimal total) {
        return """
                {"partnerReference":"%s","roomTypeId":%d,"checkInDate":"%s","checkOutDate":"%s","adults":2,"children":0,
                 "firstName":"สมหญิง","lastName":"ใจดี","email":"guest@example.com","phone":"0812345678","expectedTotal":%s}
                """.formatted(reference, offer.at("/roomType/id").asLong(), in, out, total);
    }

    private JsonNode book(String type, int daysAhead) throws Exception {
        LocalDate in = LocalDate.now(clock).plusDays(daysAhead), out = in.plusDays(2);
        JsonNode offer = offer(type, in, out);
        return body(send(post(API + "/reservations"), booking(UUID.randomUUID().toString(), offer, in, out,
                offer.get("totalAmount").decimalValue())).andExpect(status().isOk()));
    }

    private String staff(String username, String password) throws Exception {
        return "Bearer " + body(mvc.perform(post("/api/v1/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content("{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)))).get("token").asText();
    }

    @Test
    void onlyTheRightKeyOpensThePartnerApiAndNothingElse() throws Exception {
        mvc.perform(get(API + "/hotel")).andExpect(status().isUnauthorized());
        mvc.perform(get(API + "/hotel").header("X-Partner-Key", KEY + "x")).andExpect(status().isUnauthorized());
        mvc.perform(get(API + "/hotel").header("Authorization", staff("admin", "admin123"))).andExpect(status().isUnauthorized());
        send(get(API + "/hotel"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.hotel.name").value("BFhotel"))
                .andExpect(jsonPath("$.terms.depositPercent").value(30))
                .andExpect(jsonPath("$.roomTypes[0].amenities", not(empty())));
        send(get("/api/v1/reservations"), null).andExpect(status().isForbidden());
    }

    @Test
    void aBookingOwesTheDepositAndIsConfirmedWhenStaffApproveTheSlip() throws Exception {
        JsonNode b = book("STD", 20);
        String url = API + "/reservations/" + b.get("confirmationCode").asText();
        assertEquals("PENDING", b.get("status").asText());
        assertTrue(b.get("depositDue").decimalValue().signum() > 0);
        send(get(url + "/promptpay-qr"), null).andExpect(status().isOk())
                .andExpect(jsonPath("$.amount").value(b.get("depositDue").asDouble()));

        Instant before = Instant.now();
        String slip = "{\"amount\":%s,\"slipData\":\"%s\"}".formatted(b.get("depositDue").asText(), SLIP);
        send(post(url + "/slips"), slip).andExpect(status().isOk()).andExpect(jsonPath("$.payments[0].status").value("PENDING"));
        send(get(API + "/reservations").param("updatedSince", before.toString()), null)
                .andExpect(jsonPath("$[0].payments[0].status").value("PENDING"));

        String front = staff("frontdesk", "front123");
        long booking = reservations.findByConfirmationCodeIgnoreCase(b.get("confirmationCode").asText()).orElseThrow().getId();
        long payment = body(mvc.perform(get("/api/v1/payments").param("reservationId", "" + booking)
                .header("Authorization", front))).get(0).get("id").asLong();
        mvc.perform(patch("/api/v1/payments/" + payment + "/reject").header("Authorization", front)).andExpect(status().isOk());
        send(get(API + "/reservations").param("updatedSince", before.toString()), null).andExpect(status().isOk())
                .andExpect(jsonPath("$[*].confirmationCode", hasItem(b.get("confirmationCode").asText())))
                .andExpect(jsonPath("$[0].payments[0].status").value("FAILED"));

        send(post(url + "/slips"), slip).andExpect(status().isOk());
        payment = body(mvc.perform(get("/api/v1/payments").param("reservationId", "" + booking)
                .header("Authorization", front))).get(0).get("id").asLong();
        mvc.perform(patch("/api/v1/payments/" + payment + "/verify").header("Authorization", front)).andExpect(status().isOk());
        send(get(url), null).andExpect(jsonPath("$.status").value("CONFIRMED")).andExpect(jsonPath("$.depositDue").value(0));
    }

    @Test
    void theSameReferenceSentTogetherMakesOneBooking() throws Exception {
        LocalDate in = LocalDate.now(clock).plusDays(30), out = in.plusDays(1);
        JsonNode offer = offer("DLX", in, out);
        String request = booking("same-reference", offer, in, out, offer.get("totalAmount").decimalValue());
        Callable<String> send = () -> body(send(post(API + "/reservations"), request).andExpect(status().isOk()))
                .get("confirmationCode").asText();
        try (ExecutorService pool = Executors.newFixedThreadPool(4)) {
            List<String> codes = pool.invokeAll(List.of(send, send, send, send)).stream().map(f -> {
                try { return f.get(); } catch (Exception e) { throw new AssertionError(e); }
            }).distinct().toList();
            assertEquals(1, codes.size());
        }
        assertEquals(offer.get("availableRooms").asLong() - 1, offer("DLX", in, out).get("availableRooms").asLong());
    }

    @Test
    void aBookingIsRefusedWhenThePriceChangedOrTheRoomsAreGone() throws Exception {
        LocalDate in = LocalDate.now(clock).plusDays(40), out = in.plusDays(1);
        JsonNode offer = offer("PRE", in, out);
        BigDecimal total = offer.get("totalAmount").decimalValue();
        send(post(API + "/reservations"), booking("cheap", offer, in, out, total.subtract(BigDecimal.ONE)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message", containsString("ราคาห้องเปลี่ยน")));
        send(post(API + "/reservations"), booking("backwards", offer, out, in, total)).andExpect(status().isBadRequest());
        for (long i = offer.get("availableRooms").asLong(); i > 0; i--) {
            send(post(API + "/reservations"), booking("pre-" + i, offer, in, out, total)).andExpect(status().isOk());
        }
        send(post(API + "/reservations"), booking("one-too-many", offer, in, out, total))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.message", containsString("เต็ม")));
    }

    @Test
    void aGuestCancelsUnderTheTermsAndTheRefundWaitsForAManager() throws Exception {
        JsonNode b = book("STD", 25);
        String url = API + "/reservations/" + b.get("confirmationCode").asText();
        long id = reservations.findByConfirmationCodeIgnoreCase(b.get("confirmationCode").asText()).orElseThrow().getId();
        mvc.perform(post("/api/v1/payments").header("Authorization", staff("frontdesk", "front123"))
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"reservationId\":%d,\"amount\":%s,\"method\":\"PROMPTPAY\"}".formatted(id, b.get("depositDue").asText())))
                .andExpect(status().isOk());

        JsonNode quote = body(send(get(url + "/cancellation-quote"), null).andExpect(jsonPath("$.cancellable").value(true)));
        assertEquals(0, quote.get("fee").decimalValue().signum());
        String refund = quote.get("refund").asText();
        send(post(url + "/cancel"), "{\"expectedRefund\":1}").andExpect(status().isConflict());
        send(post(url + "/cancel"), "{\"expectedRefund\":%s}".formatted(refund)).andExpect(status().isBadRequest());
        send(post(url + "/cancel"), "{\"expectedRefund\":%s,\"payoutDetails\":\"พร้อมเพย์ 0812345678\"}".formatted(refund))
                .andExpect(status().isOk()).andExpect(jsonPath("$.status").value("CANCELLED"))
                .andExpect(jsonPath("$.refunds[0].status").value("PENDING"));
        send(post(url + "/cancel"), "{\"expectedRefund\":0}").andExpect(status().isConflict());
    }

    @Test
    void bookingsMadeElsewhereAreNotVisible() throws Exception {
        String code = reservations.findAll().stream().filter(r -> r.getPartnerReference() == null)
                .findFirst().orElseThrow().getConfirmationCode();
        send(get(API + "/reservations/" + code), null).andExpect(status().isNotFound());
        send(post(API + "/reservations/" + code + "/cancel"), "{\"expectedRefund\":0}").andExpect(status().isNotFound());
        send(get(API + "/reservations").param("updatedSince", "2000-01-01T00:00:00Z"), null)
                .andExpect(jsonPath("$[*].confirmationCode", not(hasItem(code))));
    }
}
