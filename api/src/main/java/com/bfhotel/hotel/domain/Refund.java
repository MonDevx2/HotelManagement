package com.bfhotel.hotel.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

/** Money owed back to a guest. It counts as returned only once a manager marks it COMPLETED. */
@Entity
@Table(name = "refunds")
public class Refund {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reservation_id", nullable = false)
    private Long reservationId;

    @Column(name = "refund_reference", nullable = false, unique = true, length = 40)
    private String refundReference;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Enums.RefundStatus status = Enums.RefundStatus.PENDING;

    @Column(nullable = false, length = 500)
    private String reason;

    /** Where to send the money, such as a PromptPay number. Staff only. */
    @Column(name = "payout_details", length = 200)
    private String payoutDetails;

    @Enumerated(EnumType.STRING)
    @Column(length = 24)
    private Enums.PaymentMethod method;

    @Column(name = "payout_reference", length = 100)
    private String payoutReference;

    @Column(name = "decision_note", length = 500)
    private String decisionNote;

    @Column(name = "requested_by")
    private Long requestedBy;

    @Column(name = "decided_by")
    private Long decidedBy;

    @Column(name = "requested_at", nullable = false)
    private Instant requestedAt = Instant.now();

    @Column(name = "decided_at")
    private Instant decidedAt;

    public Refund() {}

    public Long getId() { return id; }
    public Instant getRequestedAt() { return requestedAt; }
    public Long getReservationId() { return reservationId; }
    public void setReservationId(Long reservationId) { this.reservationId = reservationId; }
    public String getRefundReference() { return refundReference; }
    public void setRefundReference(String refundReference) { this.refundReference = refundReference; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public Enums.RefundStatus getStatus() { return status; }
    public void setStatus(Enums.RefundStatus status) { this.status = status; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public String getPayoutDetails() { return payoutDetails; }
    public void setPayoutDetails(String payoutDetails) { this.payoutDetails = payoutDetails; }
    public Enums.PaymentMethod getMethod() { return method; }
    public void setMethod(Enums.PaymentMethod method) { this.method = method; }
    public String getPayoutReference() { return payoutReference; }
    public void setPayoutReference(String payoutReference) { this.payoutReference = payoutReference; }
    public String getDecisionNote() { return decisionNote; }
    public void setDecisionNote(String decisionNote) { this.decisionNote = decisionNote; }
    public Long getRequestedBy() { return requestedBy; }
    public void setRequestedBy(Long requestedBy) { this.requestedBy = requestedBy; }
    public Long getDecidedBy() { return decidedBy; }
    public void setDecidedBy(Long decidedBy) { this.decidedBy = decidedBy; }
    public Instant getDecidedAt() { return decidedAt; }
    public void setDecidedAt(Instant decidedAt) { this.decidedAt = decidedAt; }
}
