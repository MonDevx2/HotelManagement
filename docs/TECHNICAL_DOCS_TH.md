# เอกสารทางเทคนิค (Technical Documentation) — BFhotel Management System

## 1. สถาปัตยกรรมระบบ (System Architecture)

```mermaid
flowchart LR
    subgraph Clients["Frontend & Desktop Clients"]
        WEB["Next.js 15 Web App\n(TH/EN · PromptPay QR · Promo)\n:3000"]
        DESK["Rust + Tauri v2 Desktop App\n(Front Desk PMS · Reports · Inventory)\nreqwest IPC Bridge"]
    end

    subgraph Backend["Backend Services"]
        API["Spring Boot 4.0.11 REST API\n(Java 21 · Spring Security 7 · RBAC · Jackson 3)\nFlyway 11.14.1 · OpenAPI 3\n:8080"]
    end

    subgraph Data["Database Layer (16 Tables · 3NF)"]
        DB_DEV["H2 In-Memory\n(MODE=PostgreSQL)\nDev / Test"]
        DB_PROD["PostgreSQL 16\n(Flyway Managed)\nProduction / Docker"]
    end

    WEB -->|REST JSON + QR/Slip| API
    DESK -->|Rust reqwest + Bearer JWT| API
    API -->|Spring Data JPA / Hibernate 7| DB_DEV
    API -.->|Profile: postgres| DB_PROD
```

### โครงสร้าง Monorepo
```text
HotelManagement/
├── api/                 # Spring Boot 4.0.11 + Flyway 11 + JWT/RBAC + PromptPay EMVCo + Reports
├── web/                 # Next.js 15 + TypeScript + Tailwind + TH/EN i18n + PromptPay QR
├── desktop/             # Rust + Tauri v2 + React 19 + Vite (11 PMS modules)
│   ├── src-tauri/       # Native Rust backend (Cargo.toml, lib.rs, main.rs, tauri.conf.json)
│   └── src/             # App.tsx + components/ (Reports, Inventory, Setup, StaffAudit, Notifications)
├── database/            # Synced 16-table 3NF schema.sql, seed.sql, ERD.md
├── docs/                # USER_MANUAL_TH.md, TECHNICAL_DOCS_TH.md, BFhotel_UI_Showcase.pdf
└── docker-compose.yml   # Full-stack deployment (PostgreSQL 16 + API + Web)
```

---

## 2. การจัดการฐานข้อมูลด้วย Flyway (20 ตาราง 3NF)

- `api/src/main/resources/db/migration/V1__init_schema.sql` — ตารางหลัก 11 ตาราง (`roles`, `users`, `room_types`, `rooms`, `guests`, `reservations`, `reservation_charges`, `payments`, `maintenance_tickets`, `housekeeping_logs`, `audit_logs`)
- `api/src/main/resources/db/migration/V2__business_features.sql` — เพิ่มคอลัมน์ `reservations.promo_code`, `payments.slip_data`, `payments.verified_at` และ 5 ตารางใหม่ (`promotions`, `seasonal_rates`, `inventory_items`, `stock_movements`, `notification_logs`)
- `api/src/main/resources/db/migration/V3__user_token_version.sql` — เพิ่ม `users.token_version` สำหรับยกเลิก JWT ที่ออกไปแล้ว
- `api/src/main/resources/db/migration/V4__deposits_and_refunds.sql` — เพิ่มคอลัมน์มัดจำ เงื่อนไขยกเลิก และยอดคืนเงินใน `reservations` กับ 2 ตารางใหม่ (`booking_policy`, `refunds`)
- `api/src/main/resources/db/migration/V5__staff_permissions.sql` — เพิ่มวงเงินอนุมัติสลิปของพนักงานต้อนรับ และตาราง `stock_adjustment_requests`
- `api/src/main/resources/db/migration/V6__hrm_accounts.sql` — เพิ่ม `users.hrm_employee_id` และ `users.hrm_session_version` สำหรับพนักงานที่ล็อกอินด้วย BF-HRM
- `api/src/main/resources/db/migration/V7__partner_bookings.sql` — เพิ่ม `reservations.partner_reference` สำหรับการจองจาก BF-property
- `api/src/main/resources/db/migration/V8__online_check_in.sql` — ตาราง `stay_guests` สำหรับผู้เข้าพักทุกคน และ `reservations.online_check_in_at`, `reservations.arrival_time`
- ในโหมด **dev/test (H2)**: `ddl-auto: none` โดยให้ Flyway สร้าง Schema อัตโนมัติ
- ในโหมด **postgres**: `ddl-auto: validate` โดย Flyway รัน Migration ก่อน Hibernate ตรวจสอบ Schema

ดูแผนภาพ ERD ฉบับเต็มได้ที่ [`database/ERD.md`](../database/ERD.md)

---

## 3. ระบบสำคัญด้าน Production & Security

### 3.1 Concurrency Lock กันจองซ้ำ (Anti-Overbooking)
ใน `ReservationService.createReservation(...)` ใช้ **`@Lock(LockModeType.PESSIMISTIC_WRITE)`** ล็อกแถว `RoomType` (`RoomTypeRepository.findByIdForUpdate`) ภายใน `@Transactional` ก่อนนับห้องว่างและจัดสรรห้อง เพื่อป้องกัน Race Condition เมื่อมีแขกจองห้องสุดท้ายพร้อมกัน (คืน HTTP `409 Conflict` เมื่อเต็ม)

### 3.2 PromptPay EMVCo QR & Slip Verification
- `PromptPayUtil.java` สร้าง Payload มาตรฐาน EMVCo Merchant-Presented QR (AID `A000000677010111`, THB `764`, CRC-16/CCITT-FALSE)
- ลูกค้าสแกนและอัปโหลดสลิปผ่าน `POST /api/v1/payments/public-slip` (สถานะ `PENDING`)
- พนักงานตรวจสอบภาพสลิปและกดอนุมัติ (`PATCH /api/v1/payments/{id}/verify`) หรือปฏิเสธ (`PATCH /api/v1/payments/{id}/reject`)

### 3.3 Dynamic Pricing & Promotions
- `PricingService.java` คำนวณราคาแบบรายคืนตาม `seasonal_rates` ที่ตรงกับช่วงเข้าพัก และนำส่วนลด `promotions` (`PERCENT` / `FIXED`) มาคำนวณก่อนบวก VAT 7%

### 3.4 Inventory ↔ Folio Atomic Deduction
- `POST /api/v1/inventory/charge-folio` ตัดสต็อกสินค้า (`inventory_items`), บันทึก `stock_movements`, และเพิ่มรายการเข้า `reservation_charges` ภายใน Transaction เดียวกัน

### 3.5 RBAC (`@PreAuthorize`) & Audit Logs
- แยกสิทธิ์ 4 บทบาทพนักงาน (`ADMIN`, `MANAGER`, `RECEPTIONIST`, `HOUSEKEEPING`) ระดับ Method
- `AuditLogService` ดึง `uid` จาก JWT Credentials เพื่อบันทึกทุกเหตุการณ์สำคัญ (Login, Change Password, Booking, Check-in/out, Cancel, Payment, Verify Slip, Room/Rate Edit, Inventory Adjust)

- `JwtAuthFilter` อ่านบัญชีจากฐานข้อมูลทุกคำขอ บทบาทที่ใช้จึงเป็นค่าปัจจุบันเสมอ และ Token เดิมใช้ไม่ได้ทันทีเมื่อเปลี่ยนรหัส รีเซ็ตรหัส หรือปิดบัญชี
- `LoginAttemptService` พักการเข้าสู่ระบบ 15 นาทีเมื่อใส่รหัสผิด 5 ครั้งจากที่อยู่เดียวกัน และ `RateLimitFilter` จำกัดจำนวนคำขอของ endpoint ที่ไม่ต้องล็อกอิน ตัวนับทั้งสองอยู่ในหน่วยความจำ ถ้ารัน API หลายเครื่องต้องย้ายไปเก็บที่ส่วนกลาง
- เมื่อตั้ง `HRM_API_URL` แอป Front Desk จะส่งรหัสผ่านไปที่ BF-HRM โดยตรง แล้วนำตั๋วที่ใช้ได้ครั้งเดียวมาแลกที่ `POST /auth/hrm` เซิร์ฟเวอร์โรงแรมจึงไม่เห็นรหัสผ่าน BF-HRM
- `HrmAccountService.sync()` ดึงรายชื่อผู้มีสิทธิ์จาก BF-HRM ทุก 30 วินาที แล้วปรับบทบาท ปิดบัญชี หรือยกเลิก Token ตามนั้น ถ้า BF-HRM ไม่ตอบ จะไม่เปลี่ยนอะไร คนที่ล็อกอินอยู่จึงทำงานต่อได้
- `PartnerKeyFilter` เปิด `/partner/**` ให้เฉพาะเซิร์ฟเวอร์ BF-property ที่ส่ง `X-Partner-Key` ถูกต้อง และเห็นเฉพาะการจองที่ BF-property สร้าง การจองที่ส่งซ้ำด้วย `partnerReference` เดิมจะได้การจองเดิมกลับไป
- Endpoint สาธารณะตอบด้วย `PublicViews` เท่านั้น ไม่ส่ง entity ออกไปโดยตรง

### 3.6 Notifications (LINE / Email / SMS)
- `NotificationService` บันทึกประวัติลง `notification_logs` และส่งออกจริงทันทีเมื่อกำหนด Environment Variables:
  - `LINE_CHANNEL_ACCESS_TOKEN` และ `LINE_TARGET_ID` — ส่งเข้า LINE Messaging API (push message) ต้องตั้งทั้งคู่
  - `NOTIFICATION_WEBHOOK_URL` — ส่ง JSON Payload เข้า Webhook / LINE OA / Mail Relay

### 3.7 มัดจำ การยกเลิก และการคืนเงิน
- `booking_policy` มีแถวเดียว ค่าเริ่มต้นหลังอัปเกรดเป็น 0 ทั้งหมด ระบบจึงทำงานเหมือนเดิมจนกว่าผู้จัดการจะตั้งค่า (ข้อมูลตัวอย่างใช้มัดจำ 30%)
- การจองจากเว็บที่ต้องมัดจำเริ่มที่ `PENDING` และเปลี่ยนเป็น `CONFIRMED` เมื่อยอดที่ตรวจแล้วถึงมัดจำ การจองที่พนักงานสร้างไม่ต้องมัดจำ
- เงื่อนไขถูกคัดลอกลงการจองตอนสร้าง การแก้นโยบายภายหลังจึงไม่กระทบการจองเดิม
- `DepositExpiryJob` ทำงานทุก 5 นาที ยกเลิกการจองที่เลยกำหนด ยังไม่มีเงินเข้า และไม่มีสลิปรอตรวจ ถ้าสลิปถูกปฏิเสธ ลูกค้าจะมีเวลาส่งใหม่อย่างน้อย 2 ชั่วโมง
- `paid_amount` คือเงินที่โรงแรมยังถืออยู่ เมื่อคืนเงินสำเร็จ ยอดจะย้ายไป `refunded_amount` รายการ `refunds` ที่ยัง `PENDING` ถูกหักจากยอดที่ขอคืนได้
- ถ้าอนุมัติสลิปหลังการจองถูกยกเลิก หรือโอนเกินยอด ระบบบันทึกรับเงินแล้วตั้งรายการคืนส่วนเกินให้
- ระบบไม่ได้โอนเงินเอง ผู้จัดการโอนผ่านธนาคารแล้วบันทึกเลขอ้างอิง

### 3.8 สิทธิ์ของแต่ละบทบาท

| งาน | ADMIN | MANAGER | RECEPTIONIST | HOUSEKEEPING |
| :--- | :--- | :--- | :--- | :--- |
| ผังห้อง ความสะอาด แจ้งซ่อม | ได้ | ได้ | ได้ | ได้ |
| จอง เช็คอิน เช็คเอาท์ เปลี่ยนวันหรือห้อง | ได้ | ได้ | ได้ | ไม่ได้ |
| ย้ายไปห้องประเภทอื่นโดยคงราคาเดิม | ได้ | ได้ | ไม่ได้ | ไม่ได้ |
| เลขบัตรหรือพาสปอร์ตแขก | เห็นเต็ม | เห็นเต็ม | เห็น 4 ตัวท้าย | ไม่เห็น |
| ไฟล์แจ้ง ตม. ซึ่งมีเลขพาสปอร์ตเต็ม | ได้ | ได้ | ได้ และบันทึกใน Audit Log | ไม่ได้ |
| อนุมัติสลิป | ได้ | ได้ | เฉพาะยอดต่ำกว่าที่ตั้งไว้ (เริ่มต้น ฿10,000) | ไม่ได้ |
| คืนเงิน | ได้ | ได้ | ส่งคำขอ | ไม่ได้ |
| รายงาน Night Audit และ CSV | ได้ | ได้ | เฉพาะยอดที่ตัวเองรับ | ไม่ได้ |
| สต็อก | ปรับและอนุมัติ | ปรับและอนุมัติ | ปรับได้ | เบิกได้ ปรับยอดต้องขออนุมัติ |
| ราคา โปรโมชัน เงื่อนไขมัดจำ | ได้ | ได้ | ดูอย่างเดียว | ไม่ได้ |
| จัดการบัญชีพนักงาน | ได้ | ดูอย่างเดียว | ไม่ได้ | ไม่ได้ |

- `IdNumberSerializer` ปิดเลขบัตรตอนแปลงเป็น JSON ทุก endpoint จึงได้ผลเหมือนกัน
- แก้วงเงินสลิปได้ที่ `PUT /booking-policy` ค่า 0 คือไม่จำกัด

### 3.9 เลื่อนวัน ขยายวันพัก และย้ายห้อง
- `StayChangeService` ล็อกประเภทห้องแบบเดียวกับการจองและเช็คอิน จึงไม่ชนกัน ดูราคาก่อนบันทึกได้ที่ `POST /reservations/{id}/change/quote`
- คืนเดิมใช้ราคาที่ตกลงไว้ตอนจอง คืนที่เพิ่มและห้องต่างประเภทคิดราคาปัจจุบัน แขกที่เข้าพักแล้วคิดราคาห้องใหม่เฉพาะคืนที่เหลือ
- ถ้าเลยช่วงยกเลิกฟรีไปแล้ว การเลื่อนวันไม่ทำให้กลับมายกเลิกฟรีได้
- ถ้ายอดใหม่ต่ำกว่าที่จ่ายไว้ ระบบแจ้งยอดเกิน แต่ไม่สร้างคำขอคืนเงินให้เอง

### 3.10 เช็คอินล่วงหน้าและการแจ้งที่พักชาวต่างชาติ (TM30)
- `stay_guests` คือคนที่นอนในห้องจริง แยกจาก `guests` ซึ่งเป็นคนจอง การกรอกผ่านเว็บจึงไม่แก้ข้อมูลลูกค้าเดิม
- `POST /reservations/online-check-in` ต้องใช้รหัสจองกับเบอร์โทรคู่กัน จำกัด 10 ครั้งต่อนาทีต่อที่อยู่ และรับเฉพาะการจองที่ `CONFIRMED` ตั้งแต่ 14 วันก่อนเข้าพัก หน้าเว็บได้กลับไปแค่จำนวนคน เวลาที่ส่ง และเวลามาถึง
- ชื่อชาวต่างชาติเก็บเป็นตัวพิมพ์ใหญ่ A ถึง Z ตัวที่มีเครื่องหมายกำกับถูกแปลงให้ (`Zoë` เป็น `ZOE`) สัญชาติเก็บเป็นรหัส 3 ตัว เลขบัตรประชาชนตรวจหลักสุดท้าย
- `Tm30Workbook` สร้างไฟล์ `.xlsx` ตามแม่แบบนำเข้าหลายคนของเว็บไซต์ตรวจคนเข้าเมือง ชื่อชีต หัวตาราง 9 คอลัมน์ และลำดับต้องตรงทุกตัวอักษร วันที่เป็นข้อความ `DD/MM/YYYY` ค.ศ. ถ้าแม่แบบเปลี่ยนให้แก้ที่ไฟล์นี้ไฟล์เดียว ยังไม่ได้ทดลองอัปโหลดกับเว็บไซต์จริง
- วันที่ในหน้านี้นับจากเวลาที่กดเช็คอินจริง (`actual_check_in`) ตามเขตเวลาของโรงแรม ระบบไม่ได้ส่งข้อมูลให้หน่วยงานใด พนักงานอัปโหลดเองแล้วบันทึกว่าแจ้งแล้ว (`reported_at`)
- งานประจำวันลบ `stay_guests` ของการจองที่ยกเลิกหรือไม่มาพัก และของการเข้าพักที่เช็คเอาท์เกิน `KEEP_STAY_GUESTS_DAYS` วัน

---

## 4. สรุป REST API Endpoints (Spring Boot 4)

Base URL: `http://localhost:8080/api/v1` · Swagger UI: `/swagger-ui.html`

| กลุ่ม | Endpoints หลัก | สิทธิ์ |
| :--- | :--- | :--- |
| Public & Auth | `GET /health`, `POST /auth/login`, `GET /auth/methods`, `POST /auth/hrm`, `GET /auth/me`, `POST /auth/change-password` | Public / Authenticated |
| Partner (BF-property) | `GET /partner/hotel`, `GET /partner/availability`, `GET/POST /partner/reservations`, `GET /partner/reservations/{code}`, `promptpay-qr`, `cancellation-quote`, `POST .../slips`, `cancel` | `X-Partner-Key` |
| Catalog & Pricing | `GET /room-types`, `GET /availability`, `GET /pricing/quote`, `GET /promotions/validate` | Public |
| Public Booking & Pay | `POST /reservations/public`, `GET /reservations/lookup`, `POST /reservations/online-check-in`, `GET /nationalities`, `GET /payments/promptpay-qr`, `POST /payments/public-slip` | Public |
| Room & Rate Setup | `POST/PUT/DELETE /room-types`, `POST/PUT /rooms`, `GET/POST/PUT/DELETE /promotions`, `GET/POST/DELETE /seasonal-rates` | ADMIN / MANAGER |
| Stay Guests & TM30 | `GET/PUT /reservations/{id}/guests`, `GET /tm30`, `GET /tm30/file`, `POST /tm30/reported` | ADMIN / MANAGER / RECEPTIONIST |
| Front Desk Ops | `GET/POST /reservations`, `POST /{id}/check-in`, `check-out`, `change`, `cancel`, `no-show`, `charges`, `GET/POST/PUT /guests` | ADMIN / MANAGER / RECEPTIONIST |
| Payments & Slips | `GET/POST /payments`, `PATCH /payments/{id}/verify`, `PATCH /payments/{id}/reject` | ADMIN / MANAGER / RECEPTIONIST |
| Deposits & Refunds | `GET /booking-policy` (Public), `PUT /booking-policy` (ADMIN / MANAGER), `GET /reservations/{id}/cancellation-quote`, `GET/POST /refunds`, `PATCH /refunds/{id}/complete`, `reject` (ADMIN / MANAGER) | ADMIN / MANAGER / RECEPTIONIST |
| Reports & Export | `GET /reports/overview`, `GET /reports/night-audit`, `GET /reports/export/csv` | ADMIN / MANAGER |
| My Shift | `GET /reports/my-shift` | ADMIN / MANAGER / RECEPTIONIST |
| Inventory & Minibar | `GET /inventory`, `GET /inventory/movements`, `POST /inventory`, `POST /inventory/{id}/withdraw`, `adjust`, `adjustments`, `PATCH /inventory/adjustments/{id}/approve`, `reject`, `POST /inventory/charge-folio` | Staff ตามตารางข้อ 3.8 |
| Notifications | `GET /notifications`, `POST /notifications/reminder/{reservationId}` | ADMIN / MANAGER / RECEPTIONIST |
| Staff & Audit | `GET /users`, `GET /users/roles`, `POST/PATCH /users`, `POST /users/{id}/reset-password`, `GET /audit-logs` | ADMIN / MANAGER |

---

## 5. การรันทดสอบและ Build

```bash
# 1. Spring Boot 4 API (Tests + Package)
cd api && mvn test -B && mvn package -DskipTests -B

# 2. Next.js 15 Customer Web
cd web && npm install && npm run build

# 3. Rust + Tauri v2 Desktop App
cd desktop && npm install && npm run build
cd src-tauri && cargo check
```
