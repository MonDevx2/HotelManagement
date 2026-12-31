package com.bfhotel.hotel.service;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Refund;
import com.bfhotel.hotel.domain.Reservation;
import com.bfhotel.hotel.repository.RefundRepository;
import com.bfhotel.hotel.repository.ReservationRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.NoSuchElementException;

@Service
public class RefundService {
    private final SecureRandom random = new SecureRandom();
    private final RefundRepository refundRepo;
    private final ReservationRepository reservationRepo;
    private final AuditLogService auditLogService;
    private final NotificationService notificationService;

    public RefundService(RefundRepository refundRepo, ReservationRepository reservationRepo,
                         AuditLogService auditLogService, NotificationService notificationService) {
        this.refundRepo = refundRepo;
        this.reservationRepo = reservationRepo;
        this.auditLogService = auditLogService;
        this.notificationService = notificationService;
    }

    /** What can still be sent back. After check-out only an overpayment can, or the bill would look unpaid again. */
    public BigDecimal refundable(Reservation res) {
        BigDecimal held = res.getStatus() == Enums.ReservationStatus.CHECKED_OUT
                ? res.getPaidAmount().subtract(res.getTotalAmount())
                : res.getPaidAmount();
        return held.subtract(pending(res)).max(BigDecimal.ZERO);
    }

    BigDecimal pending(Reservation res) {
        return refundRepo.sumPending(res.getId());
    }

    @Transactional
    public Refund request(Long reservationId, BigDecimal amount, String reason, String payoutDetails) {
        Reservation res = reservationRepo.findByIdForUpdate(reservationId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง"));
        return request(res, amount, reason, payoutDetails);
    }

    /** For callers that already hold the lock on the booking. */
    Refund request(Reservation res, BigDecimal amount, String reason, String payoutDetails) {
        BigDecimal rounded = amount.setScale(2, RoundingMode.HALF_UP);
        if (rounded.signum() <= 0) {
            throw new IllegalArgumentException("ยอดคืนเงินต้องมากกว่า 0");
        }
        BigDecimal limit = refundable(res);
        if (rounded.compareTo(limit) > 0) {
            throw new IllegalStateException("คืนเงินได้ไม่เกิน ฿" + limit);
        }
        Refund refund = new Refund();
        refund.setReservationId(res.getId());
        refund.setRefundReference("REF-" + (System.currentTimeMillis() % 100000000L) + "-" + (100 + random.nextInt(900)));
        refund.setAmount(rounded);
        refund.setReason(reason);
        refund.setPayoutDetails(payoutDetails == null || payoutDetails.isBlank() ? null : payoutDetails.trim());
        refund.setRequestedBy(auditLogService.currentUserId());
        refund = refundRepo.save(refund);
        res.touch();
        reservationRepo.save(res);
        auditLogService.log("REQUEST_REFUND", "REFUND", refund.getRefundReference(),
                "ขอคืนเงิน ฿" + rounded + " สำหรับ " + res.getConfirmationCode() + " เหตุผล: " + reason);
        return refund;
    }

    @Transactional
    public Refund complete(Long refundId, Enums.PaymentMethod method, String payoutReference, String note) {
        if (method != Enums.PaymentMethod.CASH && (payoutReference == null || payoutReference.isBlank())) {
            throw new IllegalArgumentException("กรุณาใส่เลขอ้างอิงการโอนหรือการคืนเข้าบัตร");
        }
        Refund refund = lockPending(refundId);
        Reservation res = reservationRepo.findByIdForUpdate(refund.getReservationId())
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง"));
        if (refund.getAmount().compareTo(res.getPaidAmount()) > 0) {
            throw new IllegalStateException("ยอดคืนเงินเกินยอดที่รับไว้ ฿" + res.getPaidAmount());
        }
        res.setPaidAmount(res.getPaidAmount().subtract(refund.getAmount()));
        res.setRefundedAmount(res.getRefundedAmount().add(refund.getAmount()));
        reservationRepo.save(res);

        refund.setMethod(method);
        refund.setPayoutReference(payoutReference == null || payoutReference.isBlank() ? null : payoutReference.trim());
        refund = decide(refund, Enums.RefundStatus.COMPLETED, note);
        auditLogService.log("COMPLETE_REFUND", "REFUND", refund.getRefundReference(),
                "คืนเงินแล้ว ฿" + refund.getAmount() + " (" + method + ") สำหรับ " + res.getConfirmationCode());
        notificationService.notifyRefundCompleted(res, refund);
        return refund;
    }

    @Transactional
    public Refund reject(Long refundId, String note) {
        Refund refund = decide(lockPending(refundId), Enums.RefundStatus.REJECTED, note);
        reservationRepo.findByIdForUpdate(refund.getReservationId()).ifPresent(res -> {
            res.touch();
            reservationRepo.save(res);
        });
        auditLogService.log("REJECT_REFUND", "REFUND", refund.getRefundReference(),
                "ไม่อนุมัติคืนเงิน ฿" + refund.getAmount() + " เหตุผล: " + note);
        return refund;
    }

    private Refund lockPending(Long refundId) {
        Refund refund = refundRepo.findByIdForUpdate(refundId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการคืนเงิน"));
        if (refund.getStatus() != Enums.RefundStatus.PENDING) {
            throw new IllegalStateException("รายการคืนเงินนี้ดำเนินการไปแล้ว");
        }
        return refund;
    }

    private Refund decide(Refund refund, Enums.RefundStatus status, String note) {
        refund.setStatus(status);
        refund.setDecisionNote(note);
        refund.setDecidedBy(auditLogService.currentUserId());
        refund.setDecidedAt(Instant.now());
        return refundRepo.save(refund);
    }
}
