package com.bfhotel.hotel.service;

import com.bfhotel.hotel.domain.Reservation;
import com.bfhotel.hotel.util.PromptPayUtil;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/** The QR code that a guest scans to pay for a booking. */
@Service
public class PromptPayService {
    private final String promptPayId;

    public PromptPayService(@Value("${app.hotel.promptpay-id:0811111111}") String promptPayId) {
        this.promptPayId = promptPayId;
    }

    public record Qr(String confirmationCode, String promptPayId, String merchantName, BigDecimal amount, String payload) {}

    /** @param amount null for the whole balance. Never more than the balance. */
    public Qr forReservation(Reservation res, BigDecimal amount) {
        if (res.isClosed()) {
            throw new IllegalStateException("การจองนี้ถูกยกเลิกแล้ว รับชำระไม่ได้");
        }
        BigDecimal balanceDue = res.getBalanceDue();
        BigDecimal qrAmount = amount != null && amount.signum() > 0 ? amount.min(balanceDue) : balanceDue;
        return new Qr(res.getConfirmationCode(), promptPayId, "BFhotel", qrAmount,
                PromptPayUtil.generatePayload(promptPayId, qrAmount));
    }
}
