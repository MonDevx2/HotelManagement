package com.bfhotel.hotel.service;

import com.bfhotel.hotel.domain.Reservation;
import com.bfhotel.hotel.util.PromptPayUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

/** The QR code that a guest scans to pay for a booking. */
@Service
public class PromptPayService {
    private static final Logger log = LoggerFactory.getLogger(PromptPayService.class);
    /** Used with the demo data only. A real guest's money must never go to a made-up number. */
    static final String SAMPLE_ID = "0811111111";

    private final String promptPayId;

    public PromptPayService(@Value("${app.hotel.promptpay-id:}") String configured,
                            @Value("${app.seed.demo:false}") boolean demo) {
        String id = configured == null ? "" : configured.replaceAll("\\D", "");
        if (demo && id.isEmpty()) {
            id = SAMPLE_ID;
        } else if (!demo && (id.isEmpty() || id.equals(SAMPLE_ID))) {
            log.warn("PROMPTPAY_ID is not set to the hotel's own number. Guests get no payment QR until it is.");
            id = "";
        }
        if (!id.isEmpty()) {
            PromptPayUtil.generatePayload(id, BigDecimal.ONE); // a mistyped number stops the start, not a payment
        }
        this.promptPayId = id;
    }

    public record Qr(String confirmationCode, String promptPayId, String merchantName, BigDecimal amount, String payload) {}

    /** @param amount null for the whole balance. Never more than the balance. */
    public Qr forReservation(Reservation res, BigDecimal amount) {
        if (res.isClosed()) {
            throw new IllegalStateException("การจองนี้ถูกยกเลิกแล้ว รับชำระไม่ได้");
        }
        if (promptPayId.isEmpty()) {
            throw new IllegalStateException("โรงแรมยังไม่เปิดรับชำระผ่านพร้อมเพย์ กรุณาติดต่อโรงแรม");
        }
        BigDecimal balanceDue = res.getBalanceDue();
        BigDecimal qrAmount = amount != null && amount.signum() > 0 ? amount.min(balanceDue) : balanceDue;
        return new Qr(res.getConfirmationCode(), promptPayId, "BFhotel", qrAmount,
                PromptPayUtil.generatePayload(promptPayId, qrAmount));
    }
}
