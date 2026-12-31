package com.bfhotel.hotel.service;

import com.bfhotel.hotel.domain.Reservation;
import com.bfhotel.hotel.domain.StayGuest;
import com.bfhotel.hotel.repository.ReservationRepository;
import com.bfhotel.hotel.repository.StayGuestRepository;
import com.bfhotel.hotel.util.Tm30Workbook;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The notice of foreign guests that a hotel gives Immigration (TM30). This lists who arrived and prepares the file.
 * Staff upload it on Immigration's website themselves, then say here that they did.
 */
@Service
public class Tm30Service {
    /** The law gives the hotel this long after the guest arrives. */
    private static final Duration TIME_TO_REPORT = Duration.ofHours(24);
    private static final int DAYS_BACK = 30;

    private final StayGuestRepository guestRepo;
    private final ReservationRepository reservationRepo;
    private final AuditLogService auditLogService;
    private final Clock clock;

    public Tm30Service(StayGuestRepository guestRepo, ReservationRepository reservationRepo,
                       AuditLogService auditLogService, Clock clock) {
        this.guestRepo = guestRepo;
        this.reservationRepo = reservationRepo;
        this.auditLogService = auditLogService;
        this.clock = clock;
    }

    public record Arrival(StayGuest guest, String confirmationCode, String roomNumber, Instant arrivedAt, Instant dueAt) {}
    /** A booking with fewer people registered than it was made for. */
    public record Incomplete(Long reservationId, String confirmationCode, String roomNumber, String bookedBy,
                             String nationality, int registered, int expected) {}
    public record Waiting(LocalDate date, long guests) {}
    public record Report(LocalDate date, List<Arrival> guests, List<Incomplete> incomplete, List<Waiting> waiting) {}
    public record File(String fileName, int guests, byte[] content) {}

    public Report report(LocalDate requested) {
        LocalDate today = LocalDate.now(clock);
        LocalDate date = requested != null ? requested : today;
        List<StayGuest> everyone = arrived(date, date);
        Map<Long, Long> registered = everyone.stream()
                .collect(Collectors.groupingBy(g -> g.getReservation().getId(), Collectors.counting()));
        List<Incomplete> incomplete = reservationRepo
                .findByActualCheckInGreaterThanEqualAndActualCheckInLessThanOrderByActualCheckIn(start(date), start(date.plusDays(1)))
                .stream()
                .map(r -> new Incomplete(r.getId(), r.getConfirmationCode(), room(r),
                        r.getGuest().getFirstName() + " " + r.getGuest().getLastName(), r.getGuest().getNationality(),
                        registered.getOrDefault(r.getId(), 0L).intValue(), r.getAdults() + r.getChildren()))
                .filter(i -> i.registered() < i.expected())
                .toList();
        List<Waiting> waiting = arrived(today.minusDays(DAYS_BACK), today).stream()
                .filter(Tm30Service::isWaiting)
                .collect(Collectors.groupingBy(g -> LocalDate.ofInstant(g.getReservation().getActualCheckIn(), clock.getZone()),
                        TreeMap::new, Collectors.counting()))
                .entrySet().stream().map(e -> new Waiting(e.getKey(), e.getValue())).toList();
        List<Arrival> foreigners = everyone.stream().filter(StayGuest::isForeigner).map(g -> {
            Reservation r = g.getReservation();
            return new Arrival(g, r.getConfirmationCode(), room(r), r.getActualCheckIn(), r.getActualCheckIn().plus(TIME_TO_REPORT));
        }).toList();
        return new Report(date, foreigners, incomplete, waiting);
    }

    /** Everyone who arrived on this day and has not been reported. The passport numbers are in full, as the notice needs them. */
    public File file(LocalDate date) {
        List<StayGuest> guests = arrived(date, date).stream().filter(Tm30Service::isWaiting).toList();
        if (guests.isEmpty()) throw new IllegalStateException("ไม่มีชาวต่างชาติที่รอแจ้งของวันที่ " + date);
        auditLogService.log("TM30_FILE", "TM30", date.toString(), "ดาวน์โหลดไฟล์แจ้งที่พัก " + guests.size() + " คน");
        return new File("tm30-" + date + ".xlsx", guests.size(), Tm30Workbook.of(guests));
    }

    @Transactional
    public Report mark(LocalDate date, List<Long> guestIds, boolean reported) {
        Map<Long, StayGuest> foreigners = arrived(date, date).stream().filter(StayGuest::isForeigner)
                .collect(Collectors.toMap(StayGuest::getId, Function.identity()));
        if (guestIds.isEmpty() || !foreigners.keySet().containsAll(guestIds)) {
            throw new IllegalStateException("รายชื่อเปลี่ยนไปแล้ว กรุณาเปิดหน้านี้ใหม่");
        }
        guestIds.forEach(id -> foreigners.get(id).setReportedAt(reported ? clock.instant() : null));
        guestRepo.saveAll(foreigners.values());
        auditLogService.log(reported ? "TM30_REPORTED" : "TM30_REOPENED", "TM30", date.toString(),
                (reported ? "แจ้ง ตม. แล้ว " : "เปลี่ยนกลับเป็นยังไม่แจ้ง ตม. ") + guestIds.size() + " คน");
        return report(date);
    }

    private List<StayGuest> arrived(LocalDate from, LocalDate to) {
        return guestRepo.findArrivedBetween(start(from), start(to.plusDays(1)));
    }

    private Instant start(LocalDate day) {
        return day.atStartOfDay(clock.getZone()).toInstant();
    }

    private static boolean isWaiting(StayGuest g) {
        return g.isForeigner() && g.getReportedAt() == null;
    }

    private static String room(Reservation r) {
        return r.getRoom() == null ? null : r.getRoom().getRoomNumber();
    }
}
