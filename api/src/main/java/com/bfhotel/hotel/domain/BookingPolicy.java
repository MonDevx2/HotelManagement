package com.bfhotel.hotel.domain;

import jakarta.persistence.*;

/** The single row of rules for online deposits and cancellations. */
@Entity
@Table(name = "booking_policy")
public class BookingPolicy {
    public static final int ID = 1;

    @com.fasterxml.jackson.annotation.JsonIgnore
    @Id
    private Integer id = ID;

    /** Share of the total that a web booking must pay to be confirmed. 0 turns deposits off. */
    @Column(name = "deposit_percent", nullable = false)
    private int depositPercent;

    /** How long an unpaid web booking keeps its room. */
    @Column(name = "hold_hours", nullable = false)
    private int holdHours = 24;

    /** Cancelling at least this many days before check-in costs nothing. */
    @Column(name = "free_cancel_days", nullable = false)
    private int freeCancelDays;

    @Column(name = "late_cancel_fee_percent", nullable = false)
    private int lateCancelFeePercent;

    @Column(name = "no_show_fee_percent", nullable = false)
    private int noShowFeePercent;

    public BookingPolicy() {}

    public int getDepositPercent() { return depositPercent; }
    public void setDepositPercent(int depositPercent) { this.depositPercent = depositPercent; }
    public int getHoldHours() { return holdHours; }
    public void setHoldHours(int holdHours) { this.holdHours = holdHours; }
    public int getFreeCancelDays() { return freeCancelDays; }
    public void setFreeCancelDays(int freeCancelDays) { this.freeCancelDays = freeCancelDays; }
    public int getLateCancelFeePercent() { return lateCancelFeePercent; }
    public void setLateCancelFeePercent(int lateCancelFeePercent) { this.lateCancelFeePercent = lateCancelFeePercent; }
    public int getNoShowFeePercent() { return noShowFeePercent; }
    public void setNoShowFeePercent(int noShowFeePercent) { this.noShowFeePercent = noShowFeePercent; }
}
