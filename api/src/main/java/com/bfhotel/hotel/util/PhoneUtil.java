package com.bfhotel.hotel.util;

public final class PhoneUtil {
    private PhoneUtil() {}

    /** Digits only, with the Thai country code turned back into a leading 0. */
    public static String normalize(String phone) {
        String digits = phone == null ? "" : phone.replaceAll("\\D", "");
        return digits.length() == 11 && digits.startsWith("66") ? "0" + digits.substring(2) : digits;
    }

    public static String mask(String phone) {
        String digits = normalize(phone);
        return digits.length() <= 4 ? "xxxx" : "xxx-xxx-" + digits.substring(digits.length() - 4);
    }
}
