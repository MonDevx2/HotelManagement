package com.bfhotel.hotel.config;

import com.bfhotel.hotel.domain.*;
import com.bfhotel.hotel.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.Base64;
import java.util.Map;

@Component
public class DataInitializer implements CommandLineRunner {
    private static final Logger log = LoggerFactory.getLogger(DataInitializer.class);
    private static final int MIN_ADMIN_PASSWORD = 12;
    private static final Map<String, String> DEMO_PASSWORDS = Map.of(
            "admin", "admin123", "manager", "manager123", "frontdesk", "front123", "housekeeping", "house123");

    private final RoleRepository roleRepo;
    private final UserRepository userRepo;
    private final RoomTypeRepository roomTypeRepo;
    private final RoomRepository roomRepo;
    private final GuestRepository guestRepo;
    private final ReservationRepository reservationRepo;
    private final PaymentRepository paymentRepo;
    private final ReservationChargeRepository chargeRepo;
    private final MaintenanceTicketRepository maintenanceRepo;
    private final PromotionRepository promotionRepo;
    private final SeasonalRateRepository seasonalRateRepo;
    private final InventoryItemRepository inventoryRepo;
    private final StockMovementRepository stockMovementRepo;
    private final NotificationLogRepository notificationRepo;
    private final AuditLogRepository auditLogRepo;
    private final PasswordEncoder passwordEncoder;
    private final BookingPolicyRepository policyRepo;
    private final Clock clock;
    private final boolean seedDemo;
    private final String adminUsername;
    private final String adminPassword;

    public DataInitializer(RoleRepository roleRepo, UserRepository userRepo,
                           RoomTypeRepository roomTypeRepo, RoomRepository roomRepo,
                           GuestRepository guestRepo, ReservationRepository reservationRepo,
                           PaymentRepository paymentRepo, ReservationChargeRepository chargeRepo,
                           MaintenanceTicketRepository maintenanceRepo,
                           PromotionRepository promotionRepo,
                           SeasonalRateRepository seasonalRateRepo,
                           InventoryItemRepository inventoryRepo,
                           StockMovementRepository stockMovementRepo,
                           NotificationLogRepository notificationRepo,
                           AuditLogRepository auditLogRepo,
                           PasswordEncoder passwordEncoder,
                           BookingPolicyRepository policyRepo,
                           Clock clock,
                           @Value("${app.seed.demo:false}") boolean seedDemo,
                           @Value("${app.seed.admin-username:admin}") String adminUsername,
                           @Value("${app.seed.admin-password:}") String adminPassword) {
        this.roleRepo = roleRepo;
        this.userRepo = userRepo;
        this.roomTypeRepo = roomTypeRepo;
        this.roomRepo = roomRepo;
        this.guestRepo = guestRepo;
        this.reservationRepo = reservationRepo;
        this.paymentRepo = paymentRepo;
        this.chargeRepo = chargeRepo;
        this.maintenanceRepo = maintenanceRepo;
        this.promotionRepo = promotionRepo;
        this.seasonalRateRepo = seasonalRateRepo;
        this.inventoryRepo = inventoryRepo;
        this.stockMovementRepo = stockMovementRepo;
        this.notificationRepo = notificationRepo;
        this.auditLogRepo = auditLogRepo;
        this.passwordEncoder = passwordEncoder;
        this.policyRepo = policyRepo;
        this.clock = clock;
        this.seedDemo = seedDemo;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    @Override
    public void run(String... args) {
        if (roleRepo.count() > 0) {
            if (!seedDemo) warnAboutDemoPasswords();
            return;
        }
        if (!seedDemo && adminPassword.length() < MIN_ADMIN_PASSWORD) {
            throw new IllegalStateException("The database is empty. Set ADMIN_PASSWORD (at least "
                    + MIN_ADMIN_PASSWORD + " characters) to create the first admin account.");
        }

        Role adminRole = roleRepo.save(new Role("ADMIN", "ผู้ดูแลระบบ", "สิทธิ์สูงสุดในการจัดการระบบ"));
        Role managerRole = roleRepo.save(new Role("MANAGER", "ผู้จัดการโรงแรม", "จัดการรายงาน ราคาห้อง และการจอง"));
        Role receptionRole = roleRepo.save(new Role("RECEPTIONIST", "พนักงานต้อนรับ", "จัดการเช็คอิน เช็คเอาท์ และการชำระเงิน"));
        Role hkRole = roleRepo.save(new Role("HOUSEKEEPING", "แม่บ้านและช่างซ่อมบำรุง", "อัปเดตสถานะความสะอาด ซ่อมบำรุง และคลังมินิบาร์"));
        roleRepo.save(new Role("CUSTOMER", "ลูกค้า", "สมาชิกจองห้องพักออนไลน์"));

        if (!seedDemo) {
            saveUser(adminUsername, adminUsername + "@bfhotel.local", adminPassword, "ผู้ดูแลระบบ", null, adminRole);
            log.info("Created the first admin account '{}'", adminUsername);
            return;
        }

        User admin = saveUser("admin", "admin@bfhotel.com", "admin123", "สมชาย พัฒนากูล", "081-111-1111", adminRole);
        saveUser("manager", "manager@bfhotel.com", "manager123", "นลินี วงศ์สุวรรณ", "081-222-2222", managerRole);
        User front = saveUser("frontdesk", "frontdesk@bfhotel.com", "front123", "ปิยะพร จันทร์สว่าง", "081-333-3333", receptionRole);
        saveUser("housekeeping", "hk@bfhotel.com", "house123", "สมศรี ใจดี", "081-444-4444", hkRole);

        RoomType std = saveRoomType("STD", "ห้องสแตนดาร์ด ซิตี้วิว", "Standard City View",
                "ห้องพักดีไซน์ร่วมสมัย พร้อมวิวเมืองกรุงเทพฯ เตียงนุ่มสบาย เหมาะสำหรับนักเดินทางธุรกิจและคู่รัก",
                "1800.00", 2, 1, 28, "1 เตียงคิงไซส์ หรือ 2 เตียงเดี่ยว",
                "https://images.unsplash.com/photo-1611892440504-42a792e24d32?auto=format&fit=crop&w=1200&q=80",
                "[\"Wi-Fi ความเร็วสูง\",\"Smart TV 55 นิ้ว\",\"มินิบาร์\",\"เครื่องชงกาแฟ\",\"ฝักบัวเรนชาวเวอร์\"]");

        RoomType dlx = saveRoomType("DLX", "ห้องดีลักซ์ พูลวิว", "Deluxe Pool View",
                "ห้องพักกว้างขวางพร้อมระเบียงส่วนตัวมองเห็นสระว่ายน้ำแบบอินฟินิตี้ ตกแต่งโทนอบอุ่นหรูหรา",
                "2800.00", 2, 2, 38, "1 เตียงคิงไซส์",
                "https://images.unsplash.com/photo-1590490360182-c33d57733427?auto=format&fit=crop&w=1200&q=80",
                "[\"Wi-Fi ความเร็วสูง\",\"ระเบียงวิวสระ\",\"อ่างอาบน้ำ\",\"ชุดคลุมอาบน้ำ\",\"อาหารเช้า 2 ท่าน\"]");

        RoomType exe = saveRoomType("EXE", "ห้องเอ็กเซ็กคูทีฟ คลับ", "Executive Club Room",
                "สิทธิ์เข้าใช้บริการคลับเลานจ์พร้อมเครื่องดื่มและของว่างยามเย็น เหมาะสำหรับการพักผ่อนระดับพรีเมียม",
                "4200.00", 2, 2, 46, "1 เตียงซูเปอร์คิงไซส์",
                "https://images.unsplash.com/photo-1582719478250-c89cae4dc85b?auto=format&fit=crop&w=1200&q=80",
                "[\"สิทธิ์เข้าคลับเลานจ์\",\"เช็คอินส่วนตัว\",\"อ่างอาบน้ำซีทรู\",\"อาหารเช้า 2 ท่าน\",\"ซักรีด 2 ชิ้น/วัน\"]");

        RoomType fam = saveRoomType("FAM", "ห้องแฟมิลี สวีท", "Family Suite",
                "พื้นที่ใช้สอยกว้างขวางแยกห้องนั่งเล่นและห้องนอน 2 โซน รองรับครอบครัวได้อย่างลงตัว",
                "5500.00", 4, 2, 65, "1 เตียงคิงไซส์ + 2 เตียงเดี่ยว",
                "https://images.unsplash.com/photo-1566665797739-1674de7a421a?auto=format&fit=crop&w=1200&q=80",
                "[\"2 ห้องนอน\",\"ห้องนั่งเล่นส่วนตัว\",\"Smart TV 2 เครื่อง\",\"เครื่องชงกาแฟแคปซูล\",\"อาหารเช้า 4 ท่าน\"]");

        RoomType pre = saveRoomType("PRE", "เพรสซิเดนเชียล สวีท", "Presidential Suite",
                "ที่สุดแห่งความหรูหราบนชั้นสูงสุด พร้อมวิวพาโนรามา 270 องศา ห้องรับประทานอาหาร และบัตเลอร์ส่วนตัว",
                "12000.00", 4, 2, 110, "2 เตียงคิงไซส์",
                "https://images.unsplash.com/photo-1631049307264-da0ec9d70304?auto=format&fit=crop&w=1200&q=80",
                "[\"บัตเลอร์ส่วนตัว 24 ชม.\",\"วิวพาโนรามา 270°\",\"จากุซซี่ส่วนตัว\",\"รถรับ-ส่งสนามบิน\",\"คลับเลานจ์\"]");

        // Rooms (20 rooms)
        saveRoom("201", 2, std, Enums.RoomStatus.AVAILABLE, Enums.HousekeepingStatus.CLEAN, "ห้องมุมเงียบสงบ");
        Room r202 = saveRoom("202", 2, std, Enums.RoomStatus.OCCUPIED, Enums.HousekeepingStatus.CLEAN, "");
        saveRoom("203", 2, std, Enums.RoomStatus.AVAILABLE, Enums.HousekeepingStatus.DIRTY, "รอแม่บ้านทำความสะอาด");
        Room r204 = saveRoom("204", 2, std, Enums.RoomStatus.RESERVED, Enums.HousekeepingStatus.CLEAN, "เช็คอินวันนี้");
        saveRoom("205", 2, std, Enums.RoomStatus.AVAILABLE, Enums.HousekeepingStatus.CLEAN, "");

        saveRoom("301", 3, dlx, Enums.RoomStatus.AVAILABLE, Enums.HousekeepingStatus.CLEAN, "ใกล้สระว่ายน้ำ");
        Room r302 = saveRoom("302", 3, dlx, Enums.RoomStatus.OCCUPIED, Enums.HousekeepingStatus.CLEAN, "");
        saveRoom("303", 3, dlx, Enums.RoomStatus.AVAILABLE, Enums.HousekeepingStatus.INSPECTING, "กำลังตรวจห้อง");
        Room r304 = saveRoom("304", 3, dlx, Enums.RoomStatus.RESERVED, Enums.HousekeepingStatus.CLEAN, "");
        Room r305 = saveRoom("305", 3, dlx, Enums.RoomStatus.OUT_OF_ORDER, Enums.HousekeepingStatus.DIRTY, "แอร์ไม่เย็น รอช่าง");

        saveRoom("401", 4, exe, Enums.RoomStatus.AVAILABLE, Enums.HousekeepingStatus.CLEAN, "วิวเมืองสวย");
        Room r402 = saveRoom("402", 4, exe, Enums.RoomStatus.OCCUPIED, Enums.HousekeepingStatus.CLEAN, "");
        saveRoom("403", 4, exe, Enums.RoomStatus.AVAILABLE, Enums.HousekeepingStatus.CLEAN, "");
        Room r404 = saveRoom("404", 4, exe, Enums.RoomStatus.RESERVED, Enums.HousekeepingStatus.CLEAN, "");
        saveRoom("405", 4, exe, Enums.RoomStatus.AVAILABLE, Enums.HousekeepingStatus.CLEANING, "");

        saveRoom("501", 5, fam, Enums.RoomStatus.AVAILABLE, Enums.HousekeepingStatus.CLEAN, "ห้องครอบครัว");
        Room r502 = saveRoom("502", 5, fam, Enums.RoomStatus.RESERVED, Enums.HousekeepingStatus.CLEAN, "");
        saveRoom("503", 5, fam, Enums.RoomStatus.AVAILABLE, Enums.HousekeepingStatus.CLEAN, "");
        saveRoom("504", 5, pre, Enums.RoomStatus.AVAILABLE, Enums.HousekeepingStatus.CLEAN, "ห้องพรีเมียม");
        Room r505 = saveRoom("505", 5, pre, Enums.RoomStatus.OCCUPIED, Enums.HousekeepingStatus.CLEAN, "แขก VIP");

        // Guests
        Guest g1 = saveGuest("ธนพล", "ศิริวัฒน์", "thanapol@example.com", "089-123-4567", "1100400123456", Enums.VipLevel.GOLD);
        Guest g2 = saveGuest("พิมพ์ชนก", "อัศวเหม", "pimchanok@example.com", "086-234-5678", "1100400234567", Enums.VipLevel.SILVER);
        Guest g3 = saveGuest("Michael", "Carter", "michael.carter@example.com", "091-345-6789", "AB8899123", Enums.VipLevel.PLATINUM);
        Guest g4 = saveGuest("กมลวรรณ", "เจริญสุข", "kamonwan@example.com", "084-456-7890", "1100400456789", Enums.VipLevel.STANDARD);
        Guest g5 = saveGuest("ณัฐวุฒิ", "พรหมมา", "nattawut@example.com", "082-567-8901", "1100400567890", Enums.VipLevel.STANDARD);
        Guest g6 = saveGuest("Sakura", "Tanaka", "sakura.t@example.com", "095-678-9012", "TK991122", Enums.VipLevel.GOLD);

        LocalDate today = LocalDate.now(clock);

        Reservation res1 = saveReservation("BF-202601", g1, std, r202, today.minusDays(1), today.plusDays(1), 2, 0,
                Enums.ReservationStatus.CHECKED_IN, Enums.ReservationSource.WEBSITE, "ขอหมอนเพิ่ม 2 ใบ", front.getId(), true);
        Reservation res2 = saveReservation("BF-202602", g2, dlx, r302, today.minusDays(2), today, 2, 1,
                Enums.ReservationStatus.CHECKED_IN, Enums.ReservationSource.WALK_IN, "เช็คเอาท์ช่วงบ่าย", front.getId(), true);
        Reservation res3 = saveReservation("BF-202603", g3, pre, r505, today.minusDays(1), today.plusDays(3), 2, 0,
                Enums.ReservationStatus.CHECKED_IN, Enums.ReservationSource.OTA, "Airport pickup required", admin.getId(), true);
        Reservation res4 = saveReservation("BF-202604", g4, std, r204, today, today.plusDays(2), 2, 0,
                Enums.ReservationStatus.CONFIRMED, Enums.ReservationSource.WEBSITE, "ขอชั้นสูง วิวเมือง", front.getId(), false);
        saveReservation("BF-202605", g5, dlx, r304, today, today.plusDays(3), 2, 1,
                Enums.ReservationStatus.CONFIRMED, Enums.ReservationSource.PHONE, "เตียงเสริมสำหรับเด็ก", front.getId(), false);
        saveReservation("BF-202606", g6, exe, r404, today.plusDays(1), today.plusDays(4), 2, 0,
                Enums.ReservationStatus.CONFIRMED, Enums.ReservationSource.WEBSITE, "Non-smoking room", null, false);
        saveReservation("BF-202607", g1, fam, r502, today.plusDays(2), today.plusDays(5), 4, 1,
                Enums.ReservationStatus.PENDING, Enums.ReservationSource.WEBSITE, "มาเป็นครอบครัว", null, false);
        Reservation res8 = saveReservation("BF-202608", g4, exe, r402, today.minusDays(3), today, 2, 0,
                Enums.ReservationStatus.CHECKED_IN, Enums.ReservationSource.WALK_IN, "", front.getId(), true);

        // Extra charge on res3
        ReservationCharge charge = new ReservationCharge();
        charge.setReservationId(res3.getId());
        charge.setCategory(Enums.ChargeCategory.ROOM_SERVICE);
        charge.setDescription("ชุดอาหารค่ำสำหรับ 2 ท่าน");
        charge.setQuantity(1);
        charge.setUnitPrice(new BigDecimal("1850.00"));
        charge.setAmount(new BigDecimal("1850.00"));
        charge.setCreatedBy(front.getId());
        chargeRepo.save(charge);
        res3.setExtraCharges(new BigDecimal("1850.00"));
        BigDecimal baseWithExtra = res3.getRoomSubtotal().add(res3.getExtraCharges());
        res3.setTaxAmount(baseWithExtra.multiply(new BigDecimal("0.07")).setScale(2, RoundingMode.HALF_UP));
        res3.setTotalAmount(baseWithExtra.add(res3.getTaxAmount()));
        reservationRepo.save(res3);

        // Completed payments
        savePayment(res1, "PAY-202601-01", res1.getTotalAmount(), Enums.PaymentMethod.PROMPTPAY, "ชำระเต็มจำนวน", front.getId());
        savePayment(res2, "PAY-202602-01", res2.getTotalAmount(), Enums.PaymentMethod.CREDIT_CARD, "Visa **** 4242", front.getId());
        savePayment(res8, "PAY-202608-01", res8.getTotalAmount(), Enums.PaymentMethod.BANK_TRANSFER, "โอนผ่านกสิกรไทย", front.getId());

        // Pending PromptPay slip payment on res4 so Front Desk can preview & verify immediately
        String svgSlip = "<svg xmlns='http://www.w3.org/2000/svg' width='320' height='220'>"
                + "<rect width='320' height='220' rx='14' fill='#0b1324'/>"
                + "<rect x='14' y='14' width='292' height='192' rx='10' fill='#ffffff'/>"
                + "<text x='160' y='52' font-family='sans-serif' font-size='16' font-weight='bold' text-anchor='middle' fill='#0b1324'>PROMPTPAY E-SLIP</text>"
                + "<text x='160' y='80' font-family='sans-serif' font-size='12' text-anchor='middle' fill='#059669'>TRANSFER SUCCESSFUL</text>"
                + "<text x='160' y='118' font-family='sans-serif' font-size='22' font-weight='bold' text-anchor='middle' fill='#14213d'>THB " + res4.getTotalAmount().toPlainString() + "</text>"
                + "<text x='160' y='148' font-family='sans-serif' font-size='11' text-anchor='middle' fill='#475569'>To: BFhotel (081-111-1111)</text>"
                + "<text x='160' y='170' font-family='sans-serif' font-size='10' text-anchor='middle' fill='#94a3b8'>Ref: BF-202604 · Demo Slip</text>"
                + "</svg>";
        String slipDataUrl = "data:image/svg+xml;base64," + Base64.getEncoder().encodeToString(svgSlip.getBytes(StandardCharsets.UTF_8));
        Payment pendingSlip = new Payment();
        pendingSlip.setReservationId(res4.getId());
        pendingSlip.setPaymentReference("PAY-202604-SLIP");
        pendingSlip.setAmount(res4.getTotalAmount());
        pendingSlip.setMethod(Enums.PaymentMethod.PROMPTPAY);
        pendingSlip.setStatus(Enums.PaymentStatus.PENDING);
        pendingSlip.setNote("แนบสลิปออนไลน์ (รอพนักงานตรวจสอบ)");
        pendingSlip.setSlipData(slipDataUrl);
        paymentRepo.save(pendingSlip);

        // Maintenance tickets
        MaintenanceTicket m1 = new MaintenanceTicket();
        m1.setRoom(r305);
        m1.setTitle("เครื่องปรับอากาศไม่เย็น");
        m1.setDescription("แขกแจ้งว่าปรับอุณหภูมิ 18 องศาแล้วลมไม่เย็น ต้องตรวจสอบน้ำยาแอร์");
        m1.setPriority(Enums.MaintenancePriority.HIGH);
        m1.setStatus(Enums.MaintenanceStatus.IN_PROGRESS);
        m1.setAssignedTo("ช่างเอกชัย");
        m1.setReportedBy(front.getId());
        maintenanceRepo.save(m1);

        MaintenanceTicket m2 = new MaintenanceTicket();
        m2.setRoom(r202);
        m2.setTitle("หลอดไฟห้องน้ำกะพริบ");
        m2.setDescription("หลอดไฟดาวน์ไลท์เหนืออ่างล้างหน้ากะพริบบางครั้ง");
        m2.setPriority(Enums.MaintenancePriority.LOW);
        m2.setStatus(Enums.MaintenanceStatus.OPEN);
        m2.setAssignedTo("ทีมช่างประจำกะ");
        m2.setReportedBy(front.getId());
        maintenanceRepo.save(m2);

        // Deposit and cancellation terms
        BookingPolicy policy = policyRepo.current();
        policy.setDepositPercent(30);
        policy.setHoldHours(24);
        policy.setFreeCancelDays(3);
        policy.setLateCancelFeePercent(30);
        policy.setNoShowFeePercent(100);
        policyRepo.save(policy);

        // Promotions
        savePromo("WELCOME10", "ส่วนลดต้อนรับสมาชิกใหม่ 10%", Enums.DiscountType.PERCENT, "10.00", 1,
                today.minusMonths(1), today.plusYears(1), 500);
        savePromo("BF500", "ส่วนลดเงินสด ฿500 (พัก 2 คืนขึ้นไป)", Enums.DiscountType.FIXED, "500.00", 2,
                today.minusMonths(1), today.plusYears(1), 200);
        savePromo("LONGSTAY20", "Long Stay พัก 3 คืนขึ้นไป ลด 20%", Enums.DiscountType.PERCENT, "20.00", 3,
                today.minusMonths(1), today.plusYears(1), 100);

        // Seasonal rates
        saveSeason("เทศกาลปีใหม่ (New Year Peak)", null, LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 5), "1.250");
        saveSeason("Songkran Festival", null, LocalDate.of(2027, 4, 10), LocalDate.of(2027, 4, 17), "1.200");

        // Inventory / Minibar / Housekeeping items
        InventoryItem evian = saveItem("MB-001", "น้ำแร่ Evian 500ml", Enums.InventoryCategory.MINIBAR, "90.00", 48, 12);
        saveItem("MB-002", "โค้กกระป๋อง 325ml", Enums.InventoryCategory.MINIBAR, "60.00", 36, 10);
        saveItem("MB-003", "เบียร์คราฟต์เย็น 330ml", Enums.InventoryCategory.MINIBAR, "180.00", 24, 6);
        saveItem("MB-004", "เซ็ตขนมพรีเมียม", Enums.InventoryCategory.MINIBAR, "220.00", 18, 5);
        saveItem("MB-005", "กาแฟแคปซูล Nespresso", Enums.InventoryCategory.MINIBAR, "85.00", 4, 10);
        saveItem("HK-001", "ชุดแปรงสีฟันพรีเมียม", Enums.InventoryCategory.AMENITY, "0.00", 80, 20);
        saveItem("HK-002", "ผ้าเช็ดตัวคอตตอน 100%", Enums.InventoryCategory.HOUSEKEEPING, "0.00", 45, 15);
        saveItem("HK-003", "ชุดอาบน้ำออร์แกนิก (Set)", Enums.InventoryCategory.AMENITY, "0.00", 3, 12);
        stockMovementRepo.save(new StockMovement(evian, 48, "ยอดรับเข้าคลังตั้งต้น", null, admin.getId()));

        // Initial Notification & Audit logs
        notificationRepo.save(new NotificationLog(
                Enums.NotificationChannel.LINE, "089-123-4567",
                "ยืนยันการจอง BFhotel #BF-202601",
                "เรียนคุณ ธนพล ศิริวัฒน์ — การจอง BF-202601 ได้รับการยืนยันเรียบร้อยแล้ว",
                "SIMULATED", res1.getId()));
        notificationRepo.save(new NotificationLog(
                Enums.NotificationChannel.EMAIL, "kamonwan@example.com",
                "ได้รับสลิปการโอนเงิน #BF-202604",
                "ระบบได้รับสลิปการโอนเงินจำนวน ฿" + res4.getTotalAmount() + " อยู่ระหว่างเจ้าหน้าที่ตรวจสอบ",
                "SIMULATED", res4.getId()));

        auditLogRepo.save(new AuditLog(admin.getId(), "SYSTEM_INIT", "DATABASE", "V2", "เริ่มต้นข้อมูลตัวอย่างระบบ BFhotel สำเร็จ (Flyway V1+V2)"));
        auditLogRepo.save(new AuditLog(front.getId(), "CHECK_IN", "RESERVATION", "BF-202601", "เช็คอินคุณธนพล เข้าห้อง 202"));
        auditLogRepo.save(new AuditLog(front.getId(), "RECORD_PAYMENT", "PAYMENT", "PAY-202601-01", "รับชำระ PromptPay ฿" + res1.getTotalAmount()));
    }

    /** Databases first started by an older version still hold the published demo accounts. */
    private void warnAboutDemoPasswords() {
        DEMO_PASSWORDS.forEach((username, password) -> userRepo.findByUsername(username)
                .filter(User::isActive)
                .filter(u -> passwordEncoder.matches(password, u.getPasswordHash()))
                .ifPresent(u -> log.warn("Account '{}' still uses its public demo password. Change it now.", username)));
    }

    private User saveUser(String username, String email, String rawPass, String fullName, String phone, Role role) {
        User u = new User();
        u.setUsername(username);
        u.setEmail(email);
        u.setPasswordHash(passwordEncoder.encode(rawPass));
        u.setFullName(fullName);
        u.setPhone(phone);
        u.setRole(role);
        u.setActive(true);
        return userRepo.save(u);
    }

    private RoomType saveRoomType(String code, String name, String nameEn, String desc, String price,
                                  int adults, int children, int sqm, String bed, String img, String amenities) {
        RoomType rt = new RoomType();
        rt.setCode(code);
        rt.setName(name);
        rt.setNameEn(nameEn);
        rt.setDescription(desc);
        rt.setBasePrice(new BigDecimal(price));
        rt.setMaxAdults(adults);
        rt.setMaxChildren(children);
        rt.setSizeSqm(sqm);
        rt.setBedType(bed);
        rt.setImageUrl(img);
        rt.setAmenitiesJson(amenities);
        return roomTypeRepo.save(rt);
    }

    private Room saveRoom(String num, int floor, RoomType rt, Enums.RoomStatus status,
                          Enums.HousekeepingStatus hk, String notes) {
        Room r = new Room();
        r.setRoomNumber(num);
        r.setFloor(floor);
        r.setRoomType(rt);
        r.setStatus(status);
        r.setHousekeepingStatus(hk);
        r.setNotes(notes);
        return roomRepo.save(r);
    }

    private Guest saveGuest(String fn, String ln, String email, String phone, String idNum, Enums.VipLevel vip) {
        Guest g = new Guest();
        g.setFirstName(fn);
        g.setLastName(ln);
        g.setEmail(email);
        g.setPhone(phone);
        g.setIdNumber(idNum);
        g.setIdType(idNum.matches("\\d+") ? Enums.IdType.NATIONAL_ID : Enums.IdType.PASSPORT);
        g.setNationality(idNum.matches("\\d+") ? "Thai" : "International");
        g.setVipLevel(vip);
        return guestRepo.save(g);
    }

    private Reservation saveReservation(String code, Guest g, RoomType rt, Room room,
                                        LocalDate in, LocalDate out, int adults, int children,
                                        Enums.ReservationStatus status, Enums.ReservationSource src,
                                        String req, Long createdBy, boolean checkedIn) {
        int nights = (int) Math.max(1, ChronoUnit.DAYS.between(in, out));
        BigDecimal rate = rt.getBasePrice();
        BigDecimal sub = rate.multiply(BigDecimal.valueOf(nights));
        BigDecimal tax = sub.multiply(new BigDecimal("0.07")).setScale(2, RoundingMode.HALF_UP);
        BigDecimal total = sub.add(tax);

        Reservation r = new Reservation();
        r.setConfirmationCode(code);
        r.setGuest(g);
        r.setRoomType(rt);
        r.setRoom(room);
        r.setCheckInDate(in);
        r.setCheckOutDate(out);
        if (checkedIn) r.setActualCheckIn(Instant.now().minus(1, ChronoUnit.DAYS));
        r.setAdults(adults);
        r.setChildren(children);
        r.setStatus(status);
        r.setSource(src);
        r.setNightlyRate(rate);
        r.setNights(nights);
        r.setRoomSubtotal(sub);
        r.setTaxAmount(tax);
        r.setTotalAmount(total);
        r.setPaidAmount(BigDecimal.ZERO);
        r.setSpecialRequests(req);
        r.setCreatedBy(createdBy);
        return reservationRepo.save(r);
    }

    private void savePayment(Reservation res, String ref, BigDecimal amount, Enums.PaymentMethod method, String note, Long userId) {
        Payment p = new Payment();
        p.setReservationId(res.getId());
        p.setPaymentReference(ref);
        p.setAmount(amount);
        p.setMethod(method);
        p.setStatus(Enums.PaymentStatus.COMPLETED);
        p.setVerifiedAt(Instant.now());
        p.setNote(note);
        p.setReceivedBy(userId);
        paymentRepo.save(p);
        res.setPaidAmount(res.getPaidAmount().add(amount));
        reservationRepo.save(res);
    }

    private void savePromo(String code, String name, Enums.DiscountType type, String value,
                           int minNights, LocalDate from, LocalDate to, Integer maxUses) {
        Promotion p = new Promotion();
        p.setCode(code);
        p.setName(name);
        p.setDiscountType(type);
        p.setDiscountValue(new BigDecimal(value));
        p.setMinNights(minNights);
        p.setValidFrom(from);
        p.setValidTo(to);
        p.setMaxUses(maxUses);
        p.setActive(true);
        promotionRepo.save(p);
    }

    private void saveSeason(String name, RoomType rt, LocalDate from, LocalDate to, String multiplier) {
        SeasonalRate sr = new SeasonalRate();
        sr.setName(name);
        sr.setRoomType(rt);
        sr.setStartDate(from);
        sr.setEndDate(to);
        sr.setPriceMultiplier(new BigDecimal(multiplier));
        sr.setActive(true);
        seasonalRateRepo.save(sr);
    }

    private InventoryItem saveItem(String sku, String name, Enums.InventoryCategory cat,
                                   String price, int stock, int reorder) {
        InventoryItem item = new InventoryItem();
        item.setSku(sku);
        item.setName(name);
        item.setCategory(cat);
        item.setUnitPrice(new BigDecimal(price));
        item.setStockQty(stock);
        item.setReorderLevel(reorder);
        item.setActive(true);
        return inventoryRepo.save(item);
    }
}
