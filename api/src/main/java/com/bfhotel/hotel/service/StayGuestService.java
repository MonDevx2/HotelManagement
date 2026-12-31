package com.bfhotel.hotel.service;

import com.bfhotel.hotel.domain.Enums;
import com.bfhotel.hotel.domain.Reservation;
import com.bfhotel.hotel.domain.StayGuest;
import com.bfhotel.hotel.repository.ReservationRepository;
import com.bfhotel.hotel.repository.StayGuestRepository;
import com.bfhotel.hotel.security.IdNumberSerializer;
import com.bfhotel.hotel.util.Nationalities;
import jakarta.validation.constraints.Size;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Who sleeps in the room: entered by the guest on the website before arrival, or by the front desk. */
@Service
public class StayGuestService {
    private static final Logger log = LoggerFactory.getLogger(StayGuestService.class);
    /** The website takes the details from this many days before arrival, so nobody's passport is kept for months. */
    static final int OPENS_DAYS_BEFORE = 14;

    private final StayGuestRepository guestRepo;
    private final ReservationRepository reservationRepo;
    private final AuditLogService auditLogService;
    private final Clock clock;
    private final int keepDays;

    public StayGuestService(StayGuestRepository guestRepo, ReservationRepository reservationRepo,
                            AuditLogService auditLogService, Clock clock,
                            @Value("${app.hotel.keep-stay-guests-days:400}") int keepDays) {
        this.guestRepo = guestRepo;
        this.reservationRepo = reservationRepo;
        this.auditLogService = auditLogService;
        this.clock = clock;
        this.keepDays = keepDays;
    }

    /** @param id an entry to change, or null for a new one */
    public record GuestInput(Long id, @Size(max = 100) String firstName, @Size(max = 100) String middleName,
                             @Size(max = 100) String lastName, String gender, String nationality,
                             @Size(max = 32) String idNumber, LocalDate birthDate, @Size(max = 32) String phone) {
        GuestInput asNew() {
            return new GuestInput(null, firstName, middleName, lastName, gender, nationality, idNumber, birthDate, phone);
        }
    }

    /** What the website may know. It never gets the details back, because a code and a phone number are easy to share. */
    public record OnlineCheckIn(boolean open, LocalDate opensOn, Instant submittedAt, String arrivalTime, int guests) {}

    public OnlineCheckIn onlineCheckIn(Reservation res) {
        LocalDate today = LocalDate.now(clock);
        LocalDate opensOn = res.getCheckInDate().minusDays(OPENS_DAYS_BEFORE);
        boolean open = res.getStatus() == Enums.ReservationStatus.CONFIRMED
                && !today.isBefore(opensOn) && today.isBefore(res.getCheckOutDate());
        return new OnlineCheckIn(open, opensOn, res.getOnlineCheckInAt(), res.getArrivalTime(),
                guestRepo.countByReservationId(res.getId()));
    }

    /** Sending again replaces everything sent before. */
    @Transactional
    public OnlineCheckIn submitOnline(String code, String phone, String arrivalTime, List<GuestInput> guests) {
        Reservation res = ReservationService.requirePhone(reservationRepo.findByCodeForUpdate(code.trim()), phone);
        if (!onlineCheckIn(res).open()) {
            throw new IllegalStateException(res.getStatus() == Enums.ReservationStatus.CHECKED_IN
                    ? "เช็คอินแล้ว ถ้าต้องการแก้ข้อมูลกรุณาติดต่อเคาน์เตอร์"
                    : "การจองนี้ยังเช็คอินล่วงหน้าไม่ได้");
        }
        if (guests.size() > res.getAdults() + res.getChildren()) {
            throw new IllegalArgumentException("จำนวนผู้เข้าพักเกินที่จองไว้ กรุณาติดต่อโรงแรม");
        }
        replace(res, guests.stream().map(GuestInput::asNew).toList());
        res.setArrivalTime(arrivalTime);
        res.setOnlineCheckInAt(clock.instant());
        reservationRepo.save(res);
        auditLogService.log("ONLINE_CHECK_IN", "RESERVATION", res.getConfirmationCode(),
                "ลูกค้ากรอกข้อมูลผู้เข้าพัก " + guests.size() + " คนผ่านเว็บไซต์");
        return onlineCheckIn(res);
    }

    public List<StayGuest> list(Long reservationId) {
        if (!reservationRepo.existsById(reservationId)) throw new NoSuchElementException("ไม่พบรายการจอง");
        return guestRepo.findByReservationIdOrderById(reservationId);
    }

    @Transactional
    public List<StayGuest> saveByStaff(Long reservationId, List<GuestInput> guests) {
        Reservation res = reservationRepo.findByIdForUpdate(reservationId)
                .orElseThrow(() -> new NoSuchElementException("ไม่พบรายการจอง"));
        if (res.isClosed()) throw new IllegalStateException("การจองนี้ถูกยกเลิกแล้ว");
        List<StayGuest> saved = replace(res, guests);
        auditLogService.log("STAY_GUESTS_SAVED", "RESERVATION", res.getConfirmationCode(),
                "บันทึกผู้เข้าพัก " + saved.size() + " คน");
        return saved;
    }

    /** Hotels have to keep the register for a year. After that, and for stays that never happened, nobody needs it. */
    @Scheduled(initialDelay = 120_000, fixedDelay = 86_400_000)
    @Transactional
    public void deleteNoLongerNeeded() {
        int deleted = guestRepo.deleteNoLongerNeeded(LocalDate.now(clock).minusDays(keepDays));
        if (deleted > 0) log.info("Deleted the details of {} guests that are no longer needed", deleted);
    }

    private List<StayGuest> replace(Reservation res, List<GuestInput> inputs) {
        Map<Long, StayGuest> before = guestRepo.findByReservationIdOrderById(res.getId()).stream()
                .collect(Collectors.toMap(StayGuest::getId, Function.identity()));
        List<StayGuest> after = new ArrayList<>();
        Set<String> numbers = new HashSet<>();
        for (GuestInput in : inputs) {
            StayGuest g = in.id() == null ? new StayGuest() : before.remove(in.id());
            if (g == null) throw new IllegalStateException("ข้อมูลผู้เข้าพักถูกแก้จากที่อื่น กรุณาเปิดใหม่อีกครั้ง");
            fill(g, in);
            if (!numbers.add(g.getNationality() + g.getIdNumber())) {
                throw new IllegalArgumentException("เลขหนังสือเดินทางหรือเลขบัตรประชาชน " + g.getIdNumber() + " ซ้ำกัน");
            }
            g.setReservation(res);
            after.add(g);
        }
        guestRepo.deleteAll(before.values());
        return guestRepo.saveAll(after);
    }

    private void fill(StayGuest g, GuestInput in) {
        if (!Nationalities.isKnown(in.nationality())) throw new IllegalArgumentException("กรุณาเลือกสัญชาติ");
        if (!"M".equals(in.gender()) && !"F".equals(in.gender())) throw new IllegalArgumentException("กรุณาเลือกเพศ");
        if (in.birthDate() != null
                && (in.birthDate().isAfter(LocalDate.now(clock)) || in.birthDate().getYear() < 1900)) {
            throw new IllegalArgumentException("วันเกิดไม่ถูกต้อง");
        }
        g.setNationality(in.nationality());
        g.setGender(in.gender());
        g.setBirthDate(in.birthDate());
        g.setPhone(blankToNull(in.phone()));

        g.setFirstName(name(in.firstName(), g.isForeigner()));
        g.setMiddleName(name(in.middleName(), g.isForeigner()));
        g.setLastName(name(in.lastName(), g.isForeigner()));
        // Some passports hold one name only
        if (g.getFirstName() == null || (g.getLastName() == null && !g.isForeigner())) {
            throw new IllegalArgumentException("กรุณากรอกชื่อและนามสกุล");
        }

        // Staff who only see the masked number send it back unchanged
        boolean unchanged = g.getIdNumber() != null && IdNumberSerializer.mask(g.getIdNumber()).equals(in.idNumber());
        g.setIdNumber(idNumber(unchanged ? g.getIdNumber() : in.idNumber(), g.isForeigner()));
    }

    /** A foreigner's name goes to Immigration in capital letters A to Z, as at the foot of the passport page. */
    private static String name(String value, boolean foreigner) {
        String name = blankToNull(value);
        if (name == null || !foreigner) return name;
        String latin = Normalizer.normalize(name, Normalizer.Form.NFD).replaceAll("\\p{M}", "").replace('’', '\'')
                .toUpperCase(Locale.ROOT);
        if (!latin.matches("[A-Z][A-Z .'-]*")) {
            throw new IllegalArgumentException("ชื่อชาวต่างชาติต้องเป็นตัวอักษรอังกฤษตามหนังสือเดินทาง");
        }
        return latin;
    }

    private static String idNumber(String value, boolean foreigner) {
        String number = value == null ? "" : value.replaceAll("[\\s-]", "").toUpperCase(Locale.ROOT);
        if (foreigner) {
            if (!number.matches("[A-Z0-9]{4,20}")) throw new IllegalArgumentException("เลขหนังสือเดินทางไม่ถูกต้อง");
        } else if (!isThaiId(number)) {
            throw new IllegalArgumentException("เลขบัตรประชาชนไม่ถูกต้อง");
        }
        return number;
    }

    /** 13 digits, the last of which checks the others. */
    static boolean isThaiId(String number) {
        if (!number.matches("[0-9]{13}")) return false;
        int sum = 0;
        for (int i = 0; i < 12; i++) sum += (number.charAt(i) - '0') * (13 - i);
        return (11 - sum % 11) % 10 == number.charAt(12) - '0';
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.strip();
    }
}
