package com.bfhotel.hotel;

import com.bfhotel.hotel.domain.BookingPolicy;
import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Reservation;
import com.bfhotel.hotel.repository.BookingPolicyRepository;
import com.bfhotel.hotel.repository.ReservationRepository;
import com.bfhotel.hotel.repository.RoomRepository;
import com.bfhotel.hotel.repository.RoomTypeRepository;
import com.bfhotel.hotel.repository.StayGuestRepository;
import com.bfhotel.hotel.service.StayGuestService;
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

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.hamcrest.Matchers.*;
import static org.hamcrest.MatcherAssert.assertThat;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Online check-in, the register of who sleeps in the rooms, and the notice for Immigration. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:stays;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH")
@AutoConfigureMockMvc
class StayGuestTests {
    private static final AtomicInteger ADDRESS = new AtomicInteger();
    private static final String PHONE = "0812223344";
    private static final String ONLINE = "/api/v1/reservations/online-check-in";
    private static final String THAI_ID = "1101700230708";

    @Autowired MockMvc mvc;
    @Autowired ReservationRepository reservations;
    @Autowired RoomRepository rooms;
    @Autowired RoomTypeRepository roomTypes;
    @Autowired StayGuestRepository stayGuests;
    @Autowired StayGuestService stayGuestService;
    @Autowired BookingPolicyRepository policies;
    @Autowired Clock clock;
    private final ObjectMapper json = new ObjectMapper();
    private String address = "10.1.0." + ADDRESS.incrementAndGet();

    @BeforeEach
    void noDeposit() {
        BookingPolicy p = policies.current();
        p.setDepositPercent(0);
        policies.save(p);
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String token, String body) throws Exception {
        request.with(r -> { r.setRemoteAddr(address); return r; });
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(request);
    }

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private String token(String username, String password) throws Exception {
        return body(send(post("/api/v1/auth/login"), null,
                "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password)).andExpect(status().isOk())).get("token").asText();
    }

    private LocalDate today() { return LocalDate.now(clock); }

    private Reservation book(String type, LocalDate in, int nights, int adults) throws Exception {
        String code = body(send(post("/api/v1/reservations/public"), null, """
                {"roomTypeId":%d,"checkInDate":"%s","checkOutDate":"%s","adults":%d,"children":0,
                 "firstName":"Anna","lastName":"Booker","phone":"%s","nationality":"German"}
                """.formatted(roomTypes.findByCode(type).orElseThrow().getId(), in, in.plusDays(nights), adults, PHONE))
                .andExpect(status().isOk())).get("confirmationCode").asText();
        return reservations.findByConfirmationCodeIgnoreCase(code).orElseThrow();
    }

    private static String guest(String first, String last, String nationality, String number) {
        return """
                {"firstName":"%s","lastName":"%s","gender":"F","nationality":"%s","idNumber":"%s","birthDate":"1985-06-17","phone":"+66 81 222 3344"}
                """.formatted(first, last, nationality, number);
    }

    private static String online(Reservation r, String phone, String... guests) {
        return "{\"code\":\"%s\",\"phone\":\"%s\",\"arrivalTime\":\"15:30\",\"guests\":[%s]}"
                .formatted(r.getConfirmationCode().toLowerCase(), phone, String.join(",", guests));
    }

    private void checkIn(Reservation r, String staff) throws Exception {
        rooms.findAll().stream().filter(x -> x.getRoomType().getId().equals(r.getRoomType().getId())
                && x.getStatus() == Enums.RoomStatus.AVAILABLE).forEach(x -> {
            x.setHousekeepingStatus(Enums.HousekeepingStatus.CLEAN);
            rooms.save(x);
        });
        send(post("/api/v1/reservations/" + r.getId() + "/check-in"), staff, "{}").andExpect(status().isOk());
    }

    @Test
    void aGuestChecksInOnlineAndTheWebsiteNeverShowsTheDetailsAgain() throws Exception {
        Reservation r = book("DLX", today().plusDays(5), 2, 2);
        send(get("/api/v1/reservations/lookup").param("code", r.getConfirmationCode()).param("phone", PHONE), null, null)
                .andExpect(jsonPath("$.onlineCheckIn.open").value(true)).andExpect(jsonPath("$.onlineCheckIn.guests").value(0));

        send(post(ONLINE), null, online(r, "0899999999", guest("Anna", "Bauer", "DEU", "C01X00T47"))).andExpect(status().isNotFound());
        send(post(ONLINE), null, online(r, "", guest("Anna", "Bauer", "DEU", "C01X00T47"))).andExpect(status().isBadRequest());
        String answer = send(post(ONLINE), null, online(r, PHONE, guest("Zoë", "O’Neil-Müller", "DEU", "c01x 00t47"),
                guest("สมหญิง", "ใจดี", "THA", "1-1017-00230-70-8"))).andExpect(status().isOk())
                .andExpect(jsonPath("$.guests").value(2)).andReturn().getResponse().getContentAsString();
        assertFalse(answer.contains("T47"));

        var saved = stayGuests.findByReservationIdOrderById(r.getId());
        assertEquals("ZOE", saved.get(0).getFirstName());
        assertEquals("O'NEIL-MULLER", saved.get(0).getLastName());
        assertEquals("C01X00T47", saved.get(0).getIdNumber());
        assertEquals("สมหญิง", saved.get(1).getFirstName());
        assertEquals(THAI_ID, saved.get(1).getIdNumber());

        String lookup = send(get("/api/v1/reservations/lookup").param("code", r.getConfirmationCode()).param("phone", PHONE), null, null)
                .andExpect(jsonPath("$.onlineCheckIn.guests").value(2)).andExpect(jsonPath("$.onlineCheckIn.arrivalTime").value("15:30"))
                .andExpect(jsonPath("$.onlineCheckIn.submittedAt").exists())
                .andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        for (String secret : List.of("C01X00T47", "ZOE", "สมหญิง", THAI_ID, "1985")) assertFalse(lookup.contains(secret), secret);

        send(post(ONLINE), null, online(r, PHONE, guest("Zoe", "", "DEU", "C01X00T48"))).andExpect(jsonPath("$.guests").value(1));
        assertNull(stayGuests.findByReservationIdOrderById(r.getId()).getFirst().getLastName());
    }

    @Test
    void onlineCheckInRefusesWhatImmigrationWouldRefuse() throws Exception {
        Reservation r = book("DLX", today().plusDays(6), 1, 2);
        String ok = guest("Anna", "Bauer", "DEU", "C01X00T47");
        for (String bad : List.of(
                online(r, PHONE),
                online(r, PHONE, ok, ok),
                online(r, PHONE, ok, guest("B", "B", "DEU", "P111111"), guest("C", "C", "DEU", "P222222")),
                online(r, PHONE, guest("", "Bauer", "DEU", "C01X00T47")),
                online(r, PHONE, guest("แอนนา", "Bauer", "DEU", "C01X00T47")),
                online(r, PHONE, guest("Anna", "Bauer", "German", "C01X00T47")),
                online(r, PHONE, guest("Anna", "Bauer", "DEU", "?")),
                online(r, PHONE, guest("สมหญิง", "ใจดี", "THA", "1101700230709")),
                online(r, PHONE, guest("สมหญิง", "", "THA", THAI_ID)),
                online(r, PHONE, ok.replace("\"F\"", "\"X\"")),
                online(r, PHONE, ok.replace("1985-06-17", "2999-01-01")),
                online(r, PHONE, ok).replace("15:30", "25:00"),
                online(r, PHONE, "null"))) {
            address = "10.2.0." + ADDRESS.incrementAndGet(); // away from the limit of requests per address
            send(post(ONLINE), null, bad).andExpect(status().isBadRequest());
        }
        assertEquals(0, stayGuests.countByReservationId(r.getId()));

        Reservation later = book("DLX", today().plusDays(40), 1, 1);
        send(get("/api/v1/reservations/lookup").param("code", later.getConfirmationCode()).param("phone", PHONE), null, null)
                .andExpect(jsonPath("$.onlineCheckIn.open").value(false))
                .andExpect(jsonPath("$.onlineCheckIn.opensOn").value(today().plusDays(26).toString()));
        send(post(ONLINE), null, online(later, PHONE, ok)).andExpect(status().isConflict());
    }

    @Test
    void guessingABookingCodeIsLimited() throws Exception {
        Reservation r = book("STD", today().plusDays(7), 1, 1);
        String wrong = online(r, "0800000000", guest("Anna", "Bauer", "DEU", "C01X00T47"));
        for (int i = 0; i < 10; i++) send(post(ONLINE), null, wrong).andExpect(status().isNotFound());
        send(post(ONLINE), null, wrong).andExpect(status().isTooManyRequests());
    }

    @Test
    void theFrontDeskRegistersPeopleAndSeesOnlyTheEndOfTheirNumbers() throws Exception {
        String front = token("frontdesk", "front123"), manager = token("manager", "manager123"), maid = token("housekeeping", "house123");
        Reservation r = book("STD", today().plusDays(8), 1, 2);
        String url = "/api/v1/reservations/" + r.getId() + "/guests";
        send(get(url), null, null).andExpect(status().isForbidden());
        send(get(url), maid, null).andExpect(status().isForbidden());

        JsonNode saved = body(send(put(url), front, "{\"guests\":[%s,%s]}".formatted(
                guest("Anna", "Bauer", "DEU", "C01X00T47"), guest("สมหญิง", "ใจดี", "THA", THAI_ID))).andExpect(status().isOk()));
        assertEquals("*****0T47", saved.get(0).get("idNumber").asText());
        assertNull(saved.get(0).get("reservation"));
        send(get(url), manager, null).andExpect(jsonPath("$[0].idNumber").value("C01X00T47"));

        // The masked number comes back with a corrected name, and the second person leaves the list
        String edit = "{\"guests\":[{\"id\":%d,\"firstName\":\"Anne\",\"lastName\":\"Bauer\",\"gender\":\"F\",\"nationality\":\"DEU\",\"idNumber\":\"*****0T47\"}]}"
                .formatted(saved.get(0).get("id").asLong());
        send(put(url), front, edit).andExpect(status().isOk()).andExpect(jsonPath("$", hasSize(1)));
        send(get(url), manager, null).andExpect(jsonPath("$[0].firstName").value("ANNE")).andExpect(jsonPath("$[0].idNumber").value("C01X00T47"));

        Reservation other = book("STD", today().plusDays(9), 1, 1);
        send(put("/api/v1/reservations/" + other.getId() + "/guests"), front, edit).andExpect(status().isConflict());
    }

    @Test
    void theFileForImmigrationHoldsTheForeignersWhoArrivedThatDay() throws Exception {
        String front = token("frontdesk", "front123"), maid = token("housekeeping", "house123");
        String day = today().toString();
        Reservation r = book("EXE", today(), 3, 2);
        send(put("/api/v1/reservations/" + r.getId() + "/guests"), front, "{\"guests\":[%s,%s]}".formatted(
                guest("Anna", "Bauer", "DEU", "C01X00T47"), guest("สมหญิง", "ใจดี", "THA", THAI_ID))).andExpect(status().isOk());
        send(get("/api/v1/tm30").param("date", day), front, null)
                .andExpect(jsonPath("$.guests[*].confirmationCode", not(hasItem(r.getConfirmationCode()))));
        checkIn(r, front);
        Reservation half = book("FAM", today(), 1, 2);
        checkIn(half, front);

        send(get("/api/v1/tm30"), maid, null).andExpect(status().isForbidden());
        JsonNode report = body(send(get("/api/v1/tm30"), front, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.guests", hasSize(1)))
                .andExpect(jsonPath("$.guests[0].guest.idNumber").value("*****0T47"))
                .andExpect(jsonPath("$.waiting[0].guests").value(1))
                .andExpect(jsonPath("$.incomplete[?(@.confirmationCode=='%s')].expected".formatted(half.getConfirmationCode())).value(2))
                .andExpect(jsonPath("$.incomplete[*].confirmationCode", not(hasItem(r.getConfirmationCode())))));

        JsonNode file = body(send(get("/api/v1/tm30/file").param("date", day), front, null).andExpect(status().isOk()));
        assertEquals("tm30-" + day + ".xlsx", file.get("fileName").asText());
        Map<String, String> parts = unzip(file.get("content").binaryValue());
        assertTrue(parts.get("xl/workbook.xml").contains("แบบแจ้งที่พัก Inform Accom"));
        String out = today().plusDays(3).format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
        assertThat(parts.get("xl/sharedStrings.xml"), stringContainsInOrder("ชื่อ\nFirst Name *", "เบอร์โทรศัพท์\nPhone No.",
                ">ANNA<", ">BAUER<", ">F<", ">C01X00T47<", ">DEU<", ">17/06/1985<", ">" + out + "<", ">0812223344<"));
        assertFalse(parts.get("xl/sharedStrings.xml").contains(THAI_ID));

        String mark = "{\"date\":\"%s\",\"guestIds\":[%d],\"reported\":%s}";
        long id = report.at("/guests/0/guest/id").asLong();
        send(post("/api/v1/tm30/reported"), front, mark.formatted(day, 999999, true)).andExpect(status().isConflict());
        send(post("/api/v1/tm30/reported"), front, mark.formatted(day, id, true)).andExpect(status().isOk())
                .andExpect(jsonPath("$.guests[0].guest.reportedAt").exists()).andExpect(jsonPath("$.waiting", empty()));
        send(get("/api/v1/tm30/file").param("date", day), front, null).andExpect(status().isConflict());
        send(post("/api/v1/tm30/reported"), front, mark.formatted(day, id, false)).andExpect(jsonPath("$.waiting", hasSize(1)));
        send(post(ONLINE), null, online(r, PHONE, guest("Someone", "Else", "DEU", "P9999999"))).andExpect(status().isConflict());
    }

    private static Map<String, String> unzip(byte[] file) throws Exception {
        Map<String, String> parts = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(file))) {
            for (ZipEntry e; (e = zip.getNextEntry()) != null; ) parts.put(e.getName(), new String(zip.readAllBytes(), StandardCharsets.UTF_8));
        }
        return parts;
    }

    @Test
    void detailsThatNobodyNeedsAreDeleted() throws Exception {
        String front = token("frontdesk", "front123");
        Reservation cancelled = book("STD", today().plusDays(10), 1, 1), old = book("STD", today().plusDays(11), 1, 1),
                coming = book("STD", today().plusDays(12), 1, 1);
        for (Reservation r : List.of(cancelled, old, coming)) {
            send(post(ONLINE), null, online(r, PHONE, guest("Anna", "Bauer", "DEU", "C01X00T47"))).andExpect(status().isOk());
        }
        send(post("/api/v1/reservations/" + cancelled.getId() + "/cancel"), front, "{}").andExpect(status().isOk());
        send(put("/api/v1/reservations/" + cancelled.getId() + "/guests"), front, "{\"guests\":[]}").andExpect(status().isConflict());
        old = reservations.findById(old.getId()).orElseThrow();
        old.setStatus(Enums.ReservationStatus.CHECKED_OUT);
        old.setCheckInDate(today().minusDays(402));
        old.setCheckOutDate(today().minusDays(401));
        reservations.save(old);

        stayGuestService.deleteNoLongerNeeded();
        assertEquals(0, stayGuests.countByReservationId(cancelled.getId()));
        assertEquals(0, stayGuests.countByReservationId(old.getId()));
        assertEquals(1, stayGuests.countByReservationId(coming.getId()));
    }

    @Test
    void theCountriesAreThoseOfImmigrationsList() throws Exception {
        send(get("/api/v1/nationalities"), null, null).andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(214)))
                .andExpect(jsonPath("$[?(@.code=='DEU')].nameTh").value("เยอรมนี"))
                .andExpect(jsonPath("$[?(@.code=='DEU')].nameEn").value("Germany"));
    }
}
