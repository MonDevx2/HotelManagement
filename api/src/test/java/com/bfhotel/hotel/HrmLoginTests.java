package com.bfhotel.hotel;

import com.bfhotel.hotel.domain.AuditLog;
import com.bfhotel.hotel.repository.AuditLogRepository;
import com.bfhotel.hotel.repository.UserRepository;
import com.bfhotel.hotel.service.HrmAccountService;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.RequestDispatcher;
import org.junit.jupiter.api.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/** Staff sign-in while BF-HRM is connected. A small server stands in for BF-HRM. */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:hrm;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH")
@AutoConfigureMockMvc
class HrmLoginTests {
    private static final String KEY = "test-service-key";
    /** employee_id to the person as BF-HRM has them now */
    private static final Map<String, String> PEOPLE = new ConcurrentHashMap<>();
    private static volatile boolean down;
    private static HttpServer hrm;

    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired AuditLogRepository audits;
    @Autowired HrmAccountService accounts;
    private final ObjectMapper json = new ObjectMapper();

    @DynamicPropertySource
    static void connect(DynamicPropertyRegistry registry) throws IOException {
        hrm = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        hrm.createContext("/hrm/api/v1/apps/bfhotel/", HrmLoginTests::answer);
        hrm.start();
        registry.add("app.hrm.url", () -> "http://127.0.0.1:" + hrm.getAddress().getPort() + "/hrm/");
        registry.add("app.hrm.service-key", () -> KEY);
    }

    /** A ticket in these tests is the employee_id it was made for. */
    private static void answer(HttpExchange ex) throws IOException {
        String sent = new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
        int status = 200;
        String body;
        if (down) {
            status = 502;
            body = "{\"error\":{\"code\":\"UPSTREAM_DOWN\"}}";
        } else if (!KEY.equals(ex.getRequestHeaders().getFirst("X-Service-Key"))) {
            status = 401;
            body = "{}";
        } else if (ex.getRequestURI().getPath().endsWith("/people")) {
            body = "{\"data\":[" + String.join(",", PEOPLE.values()) + "]}";
        } else {
            String person = PEOPLE.get(sent.replaceAll(".*\"ticket\":\"([^\"]*)\".*", "$1"));
            status = person == null ? 401 : 200;
            body = "{\"data\":" + person + "}";
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.sendResponseHeaders(status, bytes.length);
        ex.getResponseBody().write(bytes);
        ex.close();
    }

    @AfterAll
    static void stop() {
        hrm.stop(0);
    }

    @BeforeEach
    void reset() {
        down = false;
        PEOPLE.clear();
    }

    private static void person(String id, String code, String email, String role, int version) {
        PEOPLE.put(id, """
                {"employee_id":"%s","code":"%s","email":"%s","full_name":"คุณ %s","phone":null,"role":"%s","session_version":%d}
                """.formatted(id, code, email, code, role, version));
    }

    private ResultActions send(MockHttpServletRequestBuilder request, String token, String body) throws Exception {
        if (token != null) request.header("Authorization", "Bearer " + token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(body);
        return mvc.perform(request);
    }

    private JsonNode body(ResultActions r) throws Exception {
        return json.readTree(r.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8));
    }

    private ResultActions signIn(String ticket) throws Exception {
        return send(post("/api/v1/auth/hrm"), null, "{\"ticket\":\"" + ticket + "\"}");
    }

    private ResultActions localLogin(String username, String password) throws Exception {
        return send(post("/api/v1/auth/login"), null,
                "{\"username\":\"%s\",\"password\":\"%s\"}".formatted(username, password));
    }

    @Test
    void aTicketOpensASessionWithTheRoleFromHrm() throws Exception {
        person("e-1", "BF101", "one@company.co", "HOUSEKEEPING", 1);
        JsonNode session = body(signIn("e-1").andExpect(status().isOk()));
        assertEquals("BF101", session.at("/user/username").asText());
        assertEquals("HOUSEKEEPING", session.at("/user/role").asText());
        assertTrue(session.at("/user/hrmLinked").asBoolean());

        String token = session.get("token").asText();
        send(get("/api/v1/rooms"), token, null).andExpect(status().isOk());
        send(get("/api/v1/guests"), token, null).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").doesNotExist());

        // signing in again uses the same account
        long id = session.at("/user/id").asLong();
        assertEquals(id, body(signIn("e-1")).at("/user/id").asLong());
        signIn("someone-else").andExpect(status().isUnauthorized());
    }

    @Test
    void changesInHrmReachOpenSessions() throws Exception {
        person("e-2", "BF102", "two@company.co", "RECEPTIONIST", 1);
        String token = body(signIn("e-2")).get("token").asText();
        send(get("/api/v1/guests"), token, null).andExpect(status().isOk());

        person("e-2", "BF102", "two@company.co", "HOUSEKEEPING", 1);
        accounts.sync();
        send(get("/api/v1/guests"), token, null).andExpect(status().isForbidden());
        send(get("/api/v1/rooms"), token, null).andExpect(status().isOk());

        // an address that does not exist is not an ended session
        mvc.perform(get("/error").with(r -> { r.setDispatcherType(DispatcherType.ERROR); return r; })
                .requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404)).andExpect(status().isNotFound());

        // a new password in BF-HRM
        person("e-2", "BF102", "two@company.co", "HOUSEKEEPING", 2);
        accounts.sync();
        send(get("/api/v1/rooms"), token, null).andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("SESSION_ENDED"));

        token = body(signIn("e-2")).get("token").asText();
        PEOPLE.clear();
        accounts.sync();
        send(get("/api/v1/rooms"), token, null).andExpect(status().isForbidden());
        assertFalse(users.findByUsername("BF102").orElseThrow().isActive());

        person("e-2", "BF102", "two@company.co", "HOUSEKEEPING", 2);
        accounts.sync();
        send(get("/api/v1/rooms"), token, null).andExpect(status().isForbidden()); // the old session stays closed
        signIn("e-2").andExpect(status().isOk());
    }

    @Test
    void whenHrmIsDownOpenSessionsGoOnAndOnlyTheEmergencyAccountSignsIn() throws Exception {
        person("e-3", "BF103", "three@company.co", "RECEPTIONIST", 1);
        String token = body(signIn("e-3")).get("token").asText();
        down = true;
        accounts.sync();
        send(get("/api/v1/rooms"), token, null).andExpect(status().isOk());
        signIn("e-3").andExpect(status().isServiceUnavailable()).andExpect(jsonPath("$.message", containsString("BF-HRM")));

        localLogin("frontdesk", "front123").andExpect(status().isForbidden());
        localLogin("admin", "admin123").andExpect(status().isOk());
        assertTrue(audits.findAll().stream().map(AuditLog::getAction).anyMatch("EMERGENCY_LOGIN"::equals));
    }

    @Test
    void accountsFromHrmAreNotChangedHere() throws Exception {
        person("e-4", "BF104", "four@company.co", "RECEPTIONIST", 1);
        JsonNode session = body(signIn("e-4"));
        String url = "/api/v1/users/" + session.at("/user/id").asLong();
        String admin = body(localLogin("admin", "admin123")).get("token").asText();
        send(patch(url), admin, "{\"roleCode\":\"ADMIN\"}").andExpect(status().isConflict());
        send(patch(url), admin, "{\"active\":false}").andExpect(status().isConflict());
        send(post(url + "/reset-password"), admin, "{\"newPassword\":\"new-password\"}").andExpect(status().isConflict());
        send(post("/api/v1/auth/change-password"), session.get("token").asText(),
                "{\"currentPassword\":\"x\",\"newPassword\":\"new-password\"}").andExpect(status().isConflict());
        send(post("/api/v1/users"), admin, """
                {"username":"extra","email":"extra@bfhotel.com","password":"extra-pass","fullName":"Extra","roleCode":"ADMIN"}
                """).andExpect(status().isConflict());
    }

    @Test
    void anAdminLinksAnAccountFromBeforeHrm() throws Exception {
        long id = users.findByUsername("housekeeping").orElseThrow().getId();
        person("e-5", "BF105", "HK@bfhotel.com", "RECEPTIONIST", 1);
        signIn("e-5").andExpect(status().isConflict());

        String admin = body(localLogin("admin", "admin123")).get("token").asText();
        send(post("/api/v1/users/" + users.findByUsername("manager").orElseThrow().getId() + "/link-hrm"), admin, null)
                .andExpect(status().isNotFound());
        send(post("/api/v1/users/" + users.findByUsername("admin").orElseThrow().getId() + "/link-hrm"), admin, null)
                .andExpect(status().isConflict());
        send(post("/api/v1/users/" + id + "/link-hrm"), admin, null).andExpect(status().isOk())
                .andExpect(jsonPath("$.hrmLinked").value(true)).andExpect(jsonPath("$.hrmEmployeeId").doesNotExist());

        JsonNode session = body(signIn("e-5").andExpect(status().isOk()));
        assertEquals(id, session.at("/user/id").asLong());
        assertEquals("RECEPTIONIST", session.at("/user/role").asText());
    }
}
