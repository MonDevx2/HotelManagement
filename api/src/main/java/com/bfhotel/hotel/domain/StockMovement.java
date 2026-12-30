package com.bfhotel.hotel.domain;

import jakarta.persistence.*;
import java.time.Instant;

@Entity
@Table(name = "stock_movements")
public class StockMovement {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "item_id", nullable = false)
    private InventoryItem item;

    @Column(name = "delta_qty", nullable = false)
    private int deltaQty;

    @Column(nullable = false, length = 255)
    private String reason;

    @Column(name = "reservation_id")
    private Long reservationId;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public StockMovement() {}

    public StockMovement(InventoryItem item, int deltaQty, String reason, Long reservationId, Long createdBy) {
        this.item = item;
        this.deltaQty = deltaQty;
        this.reason = reason;
        this.reservationId = reservationId;
        this.createdBy = createdBy;
    }

    public Long getId() { return id; }
    public InventoryItem getItem() { return item; }
    public int getDeltaQty() { return deltaQty; }
    public String getReason() { return reason; }
    public Long getReservationId() { return reservationId; }
    public Long getCreatedBy() { return createdBy; }
    public Instant getCreatedAt() { return createdAt; }
}
