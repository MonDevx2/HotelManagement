package com.bfhotel.hotel.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "notification_logs")
public class NotificationLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private Enums.NotificationChannel channel;

    @Column(nullable = false, length = 150)
    private String recipient;

    @Column(nullable = false, length = 200)
    private String subject;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String message;

    @Column(nullable = false, length = 24)
    private String status = "SIMULATED";

    @Column(name = "reservation_id")
    private Long reservationId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public NotificationLog() {}

    public NotificationLog(Enums.NotificationChannel channel, String recipient, String subject,
                           String message, String status, Long reservationId) {
        this.channel = channel;
        this.recipient = recipient;
        this.subject = subject;
        this.message = message;
        this.status = status;
        this.reservationId = reservationId;
    }

    public Long getId() { return id; }
    public Enums.NotificationChannel getChannel() { return channel; }
    public String getRecipient() { return recipient; }
    public String getSubject() { return subject; }
    public String getMessage() { return message; }
    public String getStatus() { return status; }
    public Long getReservationId() { return reservationId; }
    public Instant getCreatedAt() { return createdAt; }
}
