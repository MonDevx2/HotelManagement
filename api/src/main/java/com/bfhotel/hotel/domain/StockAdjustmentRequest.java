package com.bfhotel.hotel.domain;

import jakarta.persistence.*;
import java.time.Instant;

/** A stock correction that waits for a manager. */
@Entity
@Table(name = "stock_adjustment_requests")
public class StockAdjustmentRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "item_id", nullable = false)
    private InventoryItem item;

    @Column(name = "delta_qty", nullable = false)
    private int deltaQty;

    @Column(nullable = false, length = 200)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Enums.StockRequestStatus status = Enums.StockRequestStatus.PENDING;

    @Column(name = "requested_by")
    private Long requestedBy;

    @Column(name = "decided_by")
    private Long decidedBy;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt = Instant.now();

    @Column(name = "decided_at")
    private Instant decidedAt;

    public StockAdjustmentRequest() {}

    public StockAdjustmentRequest(InventoryItem item, int deltaQty, String reason, Long requestedBy) {
        this.item = item;
        this.deltaQty = deltaQty;
        this.reason = reason;
        this.requestedBy = requestedBy;
    }

    public void decide(Enums.StockRequestStatus status, Long decidedBy) {
        this.status = status;
        this.decidedBy = decidedBy;
        this.decidedAt = Instant.now();
    }

    public Long getId() { return id; }
    public InventoryItem getItem() { return item; }
    public int getDeltaQty() { return deltaQty; }
    public String getReason() { return reason; }
    public Enums.StockRequestStatus getStatus() { return status; }
    public Long getRequestedBy() { return requestedBy; }
    public Long getDecidedBy() { return decidedBy; }
    public Instant getRequestedAt() { return requestedAt; }
    public Instant getDecidedAt() { return decidedAt; }
}
