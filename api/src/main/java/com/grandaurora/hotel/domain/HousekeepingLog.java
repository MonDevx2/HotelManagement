package com.grandaurora.hotel.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "housekeeping_logs")
public class HousekeepingLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "room_id", nullable = false)
    private Long roomId;

    @Column(name = "staff_id")
    private Long staffId;

    @Column(name = "previous_status", nullable = false, length = 24)
    private String previousStatus;

    @Column(name = "new_status", nullable = false, length = 24)
    private String newStatus;

    @Column(length = 255)
    private String note;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public HousekeepingLog() {}

    public HousekeepingLog(Long roomId, Long staffId, String previousStatus, String newStatus, String note) {
        this.roomId = roomId;
        this.staffId = staffId;
        this.previousStatus = previousStatus;
        this.newStatus = newStatus;
        this.note = note;
    }

    public Long getId() { return id; }
    public Long getRoomId() { return roomId; }
    public Long getStaffId() { return staffId; }
    public String getPreviousStatus() { return previousStatus; }
    public String getNewStatus() { return newStatus; }
    public String getNote() { return note; }
    public Instant getCreatedAt() { return createdAt; }
}
