package com.bfhotel.hotel.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/** Calls BF-HRM, through the API gateway. Without HRM_API_URL the hotel keeps its own staff logins. */
@Service
public class HrmClient {
    private static final Logger log = LoggerFactory.getLogger(HrmClient.class);

    /** BF-HRM did not answer, or answered with something this system cannot use. */
    public static class UnavailableException extends RuntimeException {
        UnavailableException(String message, Throwable cause) {
            super(message, cause);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Person(
            @JsonProperty("employee_id") String employeeId,
            String code,
            String email,
            @JsonProperty("full_name") String fullName,
            String phone,
            String role,
            @JsonProperty("session_version") int sessionVersion
    ) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record One(Person data) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record Many(List<Person> data) {}

    private final ObjectMapper json = new ObjectMapper();
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build();
    private final String baseUrl;
    private final String serviceKey;

    public HrmClient(@Value("${app.hrm.url:}") String url, @Value("${app.hrm.service-key:}") String serviceKey) {
        this.baseUrl = url.isBlank() ? null : url.trim().replaceAll("/+$", "") + "/api/v1/apps/bfhotel";
        this.serviceKey = serviceKey.trim();
        if (baseUrl != null && this.serviceKey.isEmpty()) {
            throw new IllegalStateException("HRM_API_URL is set, so HRM_SERVICE_KEY is required. "
                    + "Use the same value as BFHOTEL_SERVICE_KEY in BF-HRM.");
        }
    }

    public boolean isEnabled() {
        return baseUrl != null;
    }

    /** Exchanges the ticket that Front Desk got from BF-HRM. Empty when it was used before or is too old. */
    public Optional<Person> redeem(String ticket) {
        HttpResponse<String> res = send(request("/redeem").header("Content-Type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(json.writeValueAsString(Map.of("ticket", ticket)))));
        if (res.statusCode() == 401) {
            log.warn("BF-HRM refused a sign-in ticket. If every sign-in fails, check HRM_SERVICE_KEY.");
            return Optional.empty();
        }
        return Optional.of(read(res, One.class).data());
    }

    /** Everyone who may use BFhotel right now. */
    public List<Person> people() {
        return read(send(request("/people").GET()), Many.class).data();
    }

    private HttpRequest.Builder request(String path) {
        return HttpRequest.newBuilder(URI.create(baseUrl + path))
                .timeout(Duration.ofSeconds(8))
                .header("X-Service-Key", serviceKey);
    }

    private HttpResponse<String> send(HttpRequest.Builder request) {
        try {
            return http.send(request.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new UnavailableException("BF-HRM did not answer", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new UnavailableException("Interrupted while calling BF-HRM", e);
        }
    }

    private <T> T read(HttpResponse<String> res, Class<T> type) {
        if (res.statusCode() != 200) {
            throw new UnavailableException("BF-HRM answered with status " + res.statusCode(), null);
        }
        try {
            T body = json.readValue(res.body(), type);
            // A missing list must never read as "nobody has access"
            if (body == null || body instanceof One one && one.data() == null
                    || body instanceof Many many && many.data() == null) {
                throw new UnavailableException("BF-HRM answered without data", null);
            }
            return body;
        } catch (JacksonException e) {
            throw new UnavailableException("BF-HRM sent an answer that cannot be read", e);
        }
    }
}
