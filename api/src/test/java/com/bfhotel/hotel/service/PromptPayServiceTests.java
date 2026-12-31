package com.bfhotel.hotel.service;

import com.bfhotel.hotel.domain.Reservation;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PromptPayServiceTests {
    private final Reservation booking = Mockito.mock(Reservation.class);

    private PromptPayService.Qr qr(String id, boolean demo) {
        Mockito.when(booking.getBalanceDue()).thenReturn(new BigDecimal("1500"));
        return new PromptPayService(id, demo).forReservation(booking, null);
    }

    @Test
    void theSampleNumberTakesNoRealMoney() {
        assertThrows(IllegalStateException.class, () -> qr("", false));
        assertThrows(IllegalStateException.class, () -> qr("081-111-1111", false));
        assertEquals(PromptPayService.SAMPLE_ID, qr("", true).promptPayId());
    }

    @Test
    void theHotelsOwnNumberIsInTheQr() {
        PromptPayService.Qr qr = qr("089-999-9999", false);
        assertEquals("0899999999", qr.promptPayId());
        assertEquals(new BigDecimal("1500"), qr.amount());
    }

    @Test
    void aMistypedNumberStopsTheStart() {
        assertThrows(IllegalArgumentException.class, () -> new PromptPayService("12345", false));
    }
}
