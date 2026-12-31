package com.bfhotel.hotel.security;

import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.core.JsonGenerator;
import tools.jackson.databind.SerializationContext;
import tools.jackson.databind.ValueSerializer;

/** Writes a guest's ID or passport number in full for managers, and only its last 4 characters for anyone else. */
public class IdNumberSerializer extends ValueSerializer<String> {
    private static final int VISIBLE = 4;

    public static String mask(String idNumber) {
        int hidden = idNumber.length() <= VISIBLE ? idNumber.length() : idNumber.length() - VISIBLE;
        return "*".repeat(hidden) + idNumber.substring(hidden);
    }

    @Override
    public void serialize(String value, JsonGenerator gen, SerializationContext ctx) {
        boolean manager = StaffRoles.isManager(SecurityContextHolder.getContext().getAuthentication());
        gen.writeString(manager ? value : mask(value));
    }
}
