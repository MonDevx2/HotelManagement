package com.bfhotel.hotel.service;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.NotificationLog;
import com.bfhotel.hotel.repository.NotificationLogRepository;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class NotificationServiceTests {
    private final NotificationLogRepository repo = mock(NotificationLogRepository.class);
    private final AtomicReference<String> body = new AtomicReference<>();
    private final AtomicReference<String> auth = new AtomicReference<>();
    private volatile int responseStatus = 200;
    private HttpServer server;

    @BeforeEach
    void start() throws Exception {
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/push", ex -> {
            auth.set(ex.getRequestHeaders().getFirst("Authorization"));
            body.set(new String(ex.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            ex.sendResponseHeaders(responseStatus, -1);
            ex.close();
        });
        server.start();
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    private NotificationLog send(String token, String target) {
        String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/push";
        return new NotificationService(repo, url, token, target, "")
                .dispatch(Enums.NotificationChannel.LINE, "0800000000", "หัวข้อ", "คุณ \"เอ\"", 1L);
    }

    @Test
    void pushesTextMessageToLineTarget() {
        assertEquals("SENT", send("token", "U123").getStatus());
        assertEquals("Bearer token", auth.get());
        assertEquals("{\"to\":\"U123\",\"messages\":[{\"type\":\"text\",\"text\":\"หัวข้อ\\nคุณ \\\"เอ\\\"\"}]}", body.get());
    }

    @Test
    void recordsFailureWhenLineRejects() {
        responseStatus = 401;
        assertEquals("FAILED", send("bad", "U123").getStatus());
    }

    @Test
    void simulatesWhenTargetIsMissing() {
        assertEquals("SIMULATED", send("token", "").getStatus());
        assertNull(body.get());
    }
}
