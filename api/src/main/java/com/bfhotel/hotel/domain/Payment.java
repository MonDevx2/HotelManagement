package com.bfhotel.hotel.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "payments")
public class Payment {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reservation_id", nullable = false)
    private Long reservationId;

    @Column(name = "payment_reference", nullable = false, unique = true, length = 40)
    private String paymentReference;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Enums.PaymentMethod method;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Enums.PaymentStatus status = Enums.PaymentStatus.COMPLETED;

    @Column(name = "paid_at", nullable = false)
    private Instant paidAt = Instant.now();

    @Column(length = 255)
    private String note;

    @Column(name = "slip_data", columnDefinition = "TEXT")
    private String slipData;

    @Column(name = "verified_at")
    private Instant verifiedAt;

    @Column(name = "received_by")
    private Long receivedBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    public Payment() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getReservationId() { return reservationId; }
    public void setReservationId(Long reservationId) { this.reservationId = reservationId; }
    public String getPaymentReference() { return paymentReference; }
    public void setPaymentReference(String paymentReference) { this.paymentReference = paymentReference; }
    public BigDecimal getAmount() { return amount; }
    public void setAmount(BigDecimal amount) { this.amount = amount; }
    public Enums.PaymentMethod getMethod() { return method; }
    public void setMethod(Enums.PaymentMethod method) { this.method = method; }
    public Enums.PaymentStatus getStatus() { return status; }
    public void setStatus(Enums.PaymentStatus status) { this.status = status; }
    public Instant getPaidAt() { return paidAt; }
    public void setPaidAt(Instant paidAt) { this.paidAt = paidAt; }
    public String getNote() { return note; }
    public void setNote(String note) { this.note = note; }
    public String getSlipData() { return slipData; }
    public void setSlipData(String slipData) { this.slipData = slipData; }
    public Instant getVerifiedAt() { return verifiedAt; }
    public void setVerifiedAt(Instant verifiedAt) { this.verifiedAt = verifiedAt; }
    public Long getReceivedBy() { return receivedBy; }
    public void setReceivedBy(Long receivedBy) { this.receivedBy = receivedBy; }
    public Instant getCreatedAt() { return createdAt; }
}
