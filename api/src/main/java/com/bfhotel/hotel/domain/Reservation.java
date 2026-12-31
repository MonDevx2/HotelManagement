package com.bfhotel.hotel.domain;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

@Entity
@Table(name = "reservations")
public class Reservation {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "confirmation_code", nullable = false, unique = true, length = 24)
    private String confirmationCode;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "guest_id", nullable = false)
    private Guest guest;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "room_type_id", nullable = false)
    private RoomType roomType;

    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "room_id")
    private Room room;

    @Column(name = "check_in_date", nullable = false)
    private LocalDate checkInDate;

    @Column(name = "check_out_date", nullable = false)
    private LocalDate checkOutDate;

    @Column(name = "actual_check_in")
    private Instant actualCheckIn;

    @Column(name = "actual_check_out")
    private Instant actualCheckOut;

    @Column(nullable = false)
    private int adults = 1;

    @Column(nullable = false)
    private int children = 0;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Enums.ReservationStatus status = Enums.ReservationStatus.CONFIRMED;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private Enums.ReservationSource source = Enums.ReservationSource.WEBSITE;

    @Column(name = "nightly_rate", nullable = false, precision = 12, scale = 2)
    private BigDecimal nightlyRate = BigDecimal.ZERO;

    @Column(nullable = false)
    private int nights = 1;

    @Column(name = "room_subtotal", nullable = false, precision = 12, scale = 2)
    private BigDecimal roomSubtotal = BigDecimal.ZERO;

    @Column(name = "extra_charges", nullable = false, precision = 12, scale = 2)
    private BigDecimal extraCharges = BigDecimal.ZERO;

    @Column(name = "tax_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal taxAmount = BigDecimal.ZERO;

    @Column(name = "discount_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal discountAmount = BigDecimal.ZERO;

    @Column(name = "promo_code", length = 32)
    private String promoCode;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount = BigDecimal.ZERO;

    @Column(name = "paid_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal paidAmount = BigDecimal.ZERO;

    /** What must be paid before depositDueAt for a web booking to be confirmed. */
    @Column(name = "deposit_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal depositAmount = BigDecimal.ZERO;

    @Column(name = "deposit_due_at")
    private Instant depositDueAt;

    @Column(name = "free_cancel_until")
    private LocalDate freeCancelUntil;

    @Column(name = "late_cancel_fee_percent", nullable = false)
    private int lateCancelFeePercent;

    @Column(name = "no_show_fee_percent", nullable = false)
    private int noShowFeePercent;

    @Column(name = "refunded_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal refundedAmount = BigDecimal.ZERO;

    /** When the booking was cancelled or marked as a no-show. */
    @Column(name = "closed_at")
    private Instant closedAt;

    @Column(name = "close_reason", length = 500)
    private String closeReason;

    /** BF-property's own reference, for a booking made there. */
    @Column(name = "partner_reference", unique = true, length = 64)
    private String partnerReference;

    @Column(name = "special_requests", columnDefinition = "TEXT")
    private String specialRequests;

    /** When the guest filled in everyone's details on the website before arriving. */
    @Column(name = "online_check_in_at")
    private Instant onlineCheckInAt;

    /** The time the guest expects to arrive, as HH:mm. */
    @Column(name = "arrival_time", length = 5)
    private String arrivalTime;

    @Column(name = "created_by")
    private Long createdBy;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt = Instant.now();

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt = Instant.now();

    public Reservation() {}

    @PreUpdate
    void onUpdate() { this.updatedAt = Instant.now(); }

    /** For a change that BF-property must hear about but that is stored elsewhere, such as a rejected slip. */
    public void touch() { this.updatedAt = Instant.now(); }

    public String getPartnerReference() { return partnerReference; }
    public void setPartnerReference(String partnerReference) { this.partnerReference = partnerReference; }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getConfirmationCode() { return confirmationCode; }
    public void setConfirmationCode(String confirmationCode) { this.confirmationCode = confirmationCode; }
    public Guest getGuest() { return guest; }
    public void setGuest(Guest guest) { this.guest = guest; }
    public RoomType getRoomType() { return roomType; }
    public void setRoomType(RoomType roomType) { this.roomType = roomType; }
    public Room getRoom() { return room; }
    public void setRoom(Room room) { this.room = room; }
    public LocalDate getCheckInDate() { return checkInDate; }
    public void setCheckInDate(LocalDate checkInDate) { this.checkInDate = checkInDate; }
    public LocalDate getCheckOutDate() { return checkOutDate; }
    public void setCheckOutDate(LocalDate checkOutDate) { this.checkOutDate = checkOutDate; }
    public Instant getActualCheckIn() { return actualCheckIn; }
    public void setActualCheckIn(Instant actualCheckIn) { this.actualCheckIn = actualCheckIn; }
    public Instant getActualCheckOut() { return actualCheckOut; }
    public void setActualCheckOut(Instant actualCheckOut) { this.actualCheckOut = actualCheckOut; }
    public int getAdults() { return adults; }
    public void setAdults(int adults) { this.adults = adults; }
    public int getChildren() { return children; }
    public void setChildren(int children) { this.children = children; }
    public Enums.ReservationStatus getStatus() { return status; }
    public void setStatus(Enums.ReservationStatus status) { this.status = status; }
    public Enums.ReservationSource getSource() { return source; }
    public void setSource(Enums.ReservationSource source) { this.source = source; }
    public BigDecimal getNightlyRate() { return nightlyRate; }
    public void setNightlyRate(BigDecimal nightlyRate) { this.nightlyRate = nightlyRate; }
    public int getNights() { return nights; }
    public void setNights(int nights) { this.nights = nights; }
    public BigDecimal getRoomSubtotal() { return roomSubtotal; }
    public void setRoomSubtotal(BigDecimal roomSubtotal) { this.roomSubtotal = roomSubtotal; }
    public BigDecimal getExtraCharges() { return extraCharges; }
    public void setExtraCharges(BigDecimal extraCharges) { this.extraCharges = extraCharges; }
    public BigDecimal getTaxAmount() { return taxAmount; }
    public void setTaxAmount(BigDecimal taxAmount) { this.taxAmount = taxAmount; }
    public BigDecimal getDiscountAmount() { return discountAmount; }
    public void setDiscountAmount(BigDecimal discountAmount) { this.discountAmount = discountAmount; }
    public String getPromoCode() { return promoCode; }
    public void setPromoCode(String promoCode) { this.promoCode = promoCode; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }
    public BigDecimal getPaidAmount() { return paidAmount; }
    public void setPaidAmount(BigDecimal paidAmount) { this.paidAmount = paidAmount; }
    @com.fasterxml.jackson.annotation.JsonIgnore
    public boolean isClosed() {
        return status == Enums.ReservationStatus.CANCELLED || status == Enums.ReservationStatus.NO_SHOW;
    }
    @com.fasterxml.jackson.annotation.JsonIgnore
    public BigDecimal getBalanceDue() {
        return isClosed() ? BigDecimal.ZERO : totalAmount.subtract(paidAmount).max(BigDecimal.ZERO);
    }
    @com.fasterxml.jackson.annotation.JsonIgnore
    public BigDecimal getDepositDue() {
        return status == Enums.ReservationStatus.PENDING
                ? depositAmount.subtract(paidAmount).max(BigDecimal.ZERO) : BigDecimal.ZERO;
    }
    public BigDecimal getDepositAmount() { return depositAmount; }
    public void setDepositAmount(BigDecimal depositAmount) { this.depositAmount = depositAmount; }
    public Instant getDepositDueAt() { return depositDueAt; }
    public void setDepositDueAt(Instant depositDueAt) { this.depositDueAt = depositDueAt; }
    public LocalDate getFreeCancelUntil() { return freeCancelUntil; }
    public void setFreeCancelUntil(LocalDate freeCancelUntil) { this.freeCancelUntil = freeCancelUntil; }
    public int getLateCancelFeePercent() { return lateCancelFeePercent; }
    public void setLateCancelFeePercent(int lateCancelFeePercent) { this.lateCancelFeePercent = lateCancelFeePercent; }
    public int getNoShowFeePercent() { return noShowFeePercent; }
    public void setNoShowFeePercent(int noShowFeePercent) { this.noShowFeePercent = noShowFeePercent; }
    public BigDecimal getRefundedAmount() { return refundedAmount; }
    public void setRefundedAmount(BigDecimal refundedAmount) { this.refundedAmount = refundedAmount; }
    public Instant getClosedAt() { return closedAt; }
    public void setClosedAt(Instant closedAt) { this.closedAt = closedAt; }
    public String getCloseReason() { return closeReason; }
    public void setCloseReason(String closeReason) { this.closeReason = closeReason; }
    public String getSpecialRequests() { return specialRequests; }
    public void setSpecialRequests(String specialRequests) { this.specialRequests = specialRequests; }
    public Instant getOnlineCheckInAt() { return onlineCheckInAt; }
    public void setOnlineCheckInAt(Instant onlineCheckInAt) { this.onlineCheckInAt = onlineCheckInAt; }
    public String getArrivalTime() { return arrivalTime; }
    public void setArrivalTime(String arrivalTime) { this.arrivalTime = arrivalTime; }
    public Long getCreatedBy() { return createdBy; }
    public void setCreatedBy(Long createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getUpdatedAt() { return updatedAt; }
}
