package com.bfhotel.hotel.util;

import java.util.Base64;

/** Accepts only a data URL that holds a real PNG, JPEG or WebP image. */
public final class SlipImageValidator {
    private static final int MAX_LENGTH = 4_000_000;

    private SlipImageValidator() {}

    public static void validate(String slipData) {
        if (slipData == null || slipData.isBlank()) {
            throw new IllegalArgumentException("กรุณาแนบรูปสลิปการโอนเงิน");
        }
        if (slipData.length() > MAX_LENGTH) {
            throw new IllegalArgumentException("ไฟล์สลิปมีขนาดใหญ่เกินไป (สูงสุด ~3 MB)");
        }
        int comma = slipData.indexOf(',');
        String header = comma < 0 ? "" : slipData.substring(0, comma);
        boolean ok;
        try {
            byte[] bytes = Base64.getDecoder().decode(slipData.substring(comma + 1));
            ok = switch (header) {
                case "data:image/png;base64" -> startsWith(bytes, 0, 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A);
                case "data:image/jpeg;base64" -> startsWith(bytes, 0, 0xFF, 0xD8, 0xFF);
                case "data:image/webp;base64" -> startsWith(bytes, 0, 'R', 'I', 'F', 'F')
                        && startsWith(bytes, 8, 'W', 'E', 'B', 'P');
                default -> false;
            };
        } catch (IllegalArgumentException e) {
            ok = false;
        }
        if (!ok) {
            throw new IllegalArgumentException("สลิปต้องเป็นรูป PNG, JPEG หรือ WebP");
        }
    }

    private static boolean startsWith(byte[] bytes, int offset, int... expected) {
        if (bytes.length < offset + expected.length) return false;
        for (int i = 0; i < expected.length; i++) {
            if ((bytes[offset + i] & 0xFF) != expected[i]) return false;
        }
        return true;
    }
}
