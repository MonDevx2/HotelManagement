package com.bfhotel.hotel.service;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.NotificationLog;
import com.bfhotel.hotel.domain.Payment;
import com.bfhotel.hotel.domain.Reservation;
import com.bfhotel.hotel.repository.NotificationLogRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

@Service
public class NotificationService {
    private final NotificationLogRepository notificationRepo;
    private final String lineToken;
    private final String webhookUrl;
    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(3))
            .build();

    public NotificationService(
            NotificationLogRepository notificationRepo,
            @Value("${app.notifications.line-token:}") String lineToken,
            @Value("${app.notifications.webhook-url:}") String webhookUrl) {
        this.notificationRepo = notificationRepo;
        this.lineToken = lineToken;
        this.webhookUrl = webhookUrl;
    }

    public void notifyBookingConfirmed(Reservation res) {
        String subject = "ยืนยันการจอง BFhotel #" + res.getConfirmationCode();
        String msg = String.format(
                "เรียนคุณ %s %s — การจอง %s (%s) เข้าพัก %s ถึง %s (%d คืน) ยอดสุทธิ ฿%s ได้รับการยืนยันเรียบร้อยแล้ว",
                res.getGuest().getFirstName(), res.getGuest().getLastName(),
                res.getConfirmationCode(), res.getRoomType().getName(),
                res.getCheckInDate(), res.getCheckOutDate(), res.getNights(),
                res.getTotalAmount().toPlainString()
        );
        dispatch(Enums.NotificationChannel.LINE, res.getGuest().getPhone(), subject, msg, res.getId());
        if (res.getGuest().getEmail() != null && !res.getGuest().getEmail().isBlank()) {
            dispatch(Enums.NotificationChannel.EMAIL, res.getGuest().getEmail(), subject, msg, res.getId());
        }
    }

    public void notifyPaymentReceived(Reservation res, Payment p) {
        String subject = "ยืนยันการรับชำระเงิน #" + p.getPaymentReference();
        String msg = String.format(
                "BFhotel ได้รับชำระเงินจำนวน ฿%s สำหรับการจอง %s (%s) เรียบร้อยแล้ว ขอบคุณที่ใช้บริการ",
                p.getAmount().toPlainString(), res.getConfirmationCode(), p.getMethod().name()
        );
        dispatch(Enums.NotificationChannel.LINE, res.getGuest().getPhone(), subject, msg, res.getId());
        if (res.getGuest().getEmail() != null && !res.getGuest().getEmail().isBlank()) {
            dispatch(Enums.NotificationChannel.EMAIL, res.getGuest().getEmail(), subject, msg, res.getId());
        }
    }

    public void notifyCheckIn(Reservation res) {
        String roomLabel = res.getRoom() != null ? "ห้อง " + res.getRoom().getRoomNumber() : res.getRoomType().getName();
        String subject = "ยินดีต้อนรับสู่ BFhotel (" + res.getConfirmationCode() + ")";
        String msg = String.format(
                "เช็คอินสำเร็จสำหรับคุณ %s %s — %s ขอให้ท่านมีความสุขกับการเข้าพักที่ BFhotel",
                res.getGuest().getFirstName(), res.getGuest().getLastName(), roomLabel
        );
        dispatch(Enums.NotificationChannel.SMS, res.getGuest().getPhone(), subject, msg, res.getId());
    }

    public NotificationLog sendPreArrivalReminder(Reservation res) {
        String subject = "แจ้งเตือนก่อนวันเข้าพัก BFhotel #" + res.getConfirmationCode();
        String msg = String.format(
                "เรียนคุณ %s %s — ขอแจ้งเตือนกำหนดเช็คอินวันที่ %s เวลา 14:00 น. (%s) ณ BFhotel สุขุมวิท",
                res.getGuest().getFirstName(), res.getGuest().getLastName(),
                res.getCheckInDate(), res.getRoomType().getName()
        );
        NotificationLog primary = dispatch(Enums.NotificationChannel.LINE, res.getGuest().getPhone(), subject, msg, res.getId());
        if (res.getGuest().getEmail() != null && !res.getGuest().getEmail().isBlank()) {
            dispatch(Enums.NotificationChannel.EMAIL, res.getGuest().getEmail(), subject, msg, res.getId());
        }
        return primary;
    }

    public NotificationLog dispatch(Enums.NotificationChannel channel, String recipient, String subject,
                                    String message, Long reservationId) {
        String status = "SIMULATED";
        try {
            if (channel == Enums.NotificationChannel.LINE && lineToken != null && !lineToken.isBlank()) {
                String form = "message=" + URLEncoder.encode(subject + "\n" + message, StandardCharsets.UTF_8);
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create("https://notify-api.line.me/api/notify"))
                        .timeout(Duration.ofSeconds(4))
                        .header("Authorization", "Bearer " + lineToken)
                        .header("Content-Type", "application/x-www-form-urlencoded")
                        .POST(HttpRequest.BodyPublishers.ofString(form))
                        .build();
                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                status = (resp.statusCode() >= 200 && resp.statusCode() < 300) ? "SENT" : "FAILED";
            } else if (webhookUrl != null && !webhookUrl.isBlank()) {
                String payload = "{\"channel\":\"" + channel + "\",\"recipient\":\"" + escapeJson(recipient)
                        + "\",\"subject\":\"" + escapeJson(subject) + "\",\"message\":\"" + escapeJson(message) + "\"}";
                HttpRequest req = HttpRequest.newBuilder()
                        .uri(URI.create(webhookUrl))
                        .timeout(Duration.ofSeconds(4))
                        .header("Content-Type", "application/json")
                        .POST(HttpRequest.BodyPublishers.ofString(payload))
                        .build();
                HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
                status = (resp.statusCode() >= 200 && resp.statusCode() < 300) ? "SENT" : "FAILED";
            }
        } catch (Exception e) {
            status = "FAILED";
        }
        return notificationRepo.save(new NotificationLog(channel, recipient, subject, message, status, reservationId));
    }

    private String escapeJson(String s) {
        return s == null ? "" : s.replace("\\", "\\\\").replace("\"", "\\\"").replace("\n", " ");
    }
}
