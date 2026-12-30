package com.bfhotel.hotel.util;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;

/**
 * Generates standard EMVCo Merchant-Presented QR payloads for Thai PromptPay.
 */
public final class PromptPayUtil {
    private PromptPayUtil() {}

    public static String generatePayload(String promptPayId, BigDecimal amount) {
        String digits = (promptPayId == null ? "" : promptPayId).replaceAll("\\D", "");
        String targetSubTag;
        String formattedId;

        if (digits.length() == 10 && digits.startsWith("0")) {
            targetSubTag = "01";
            formattedId = "0066" + digits.substring(1);
        } else if (digits.length() == 13) {
            targetSubTag = "02";
            formattedId = digits;
        } else if (digits.length() == 15) {
            targetSubTag = "03";
            formattedId = digits;
        } else {
            throw new IllegalArgumentException("หมายเลขพร้อมเพย์ไม่ถูกต้อง (ต้องเป็นเบอร์มือถือ 10 หลัก หรือเลขประจำตัว 13 หลัก)");
        }

        String merchantAccountInfo = tlv("00", "A000000677010111") + tlv(targetSubTag, formattedId);
        StringBuilder payload = new StringBuilder();
        payload.append(tlv("00", "01")); // Payload Format Indicator
        payload.append(tlv("01", (amount != null && amount.compareTo(BigDecimal.ZERO) > 0) ? "12" : "11")); // Dynamic / Static
        payload.append(tlv("29", merchantAccountInfo));
        payload.append(tlv("58", "TH"));
        payload.append(tlv("53", "764")); // THB

        if (amount != null && amount.compareTo(BigDecimal.ZERO) > 0) {
            String amtStr = amount.setScale(2, RoundingMode.HALF_UP).toPlainString();
            payload.append(tlv("54", amtStr));
        }

        payload.append("6304");
        String crc = crc16Ccitt(payload.toString());
        return payload.append(crc).toString();
    }

    private static String tlv(String tag, String value) {
        return tag + String.format("%02d", value.length()) + value;
    }

    private static String crc16Ccitt(String input) {
        int crc = 0xFFFF;
        byte[] bytes = input.getBytes(StandardCharsets.US_ASCII);
        for (byte b : bytes) {
            crc ^= ((b & 0xFF) << 8);
            for (int i = 0; i < 8; i++) {
                if ((crc & 0x8000) != 0) {
                    crc = ((crc << 1) ^ 0x1021) & 0xFFFF;
                } else {
                    crc = (crc << 1) & 0xFFFF;
                }
            }
        }
        return String.format("%04X", crc);
    }
}
