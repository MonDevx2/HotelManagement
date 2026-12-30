# เอกสารทางเทคนิค (Technical Documentation) — Grand Aurora Hotel Management System

## 1. สถาปัตยกรรมระบบ (System Architecture)

```mermaid
flowchart LR
    subgraph Clients["Frontend & Desktop Clients"]
        WEB["Next.js 15 Web App\n(Customer Booking)\n:3000"]
        DESK["Rust + Tauri v2 Desktop App\n(Front Desk PMS)\nreqwest IPC Bridge"]
    end

    subgraph Backend["Backend Services"]
        API["Spring Boot 4 REST API\n(Java 21 · Spring Security 7 · Jackson 3)\n:8080"]
    end

    subgraph Data["Database Layer"]
        DB_DEV["H2 In-Memory\n(MODE=PostgreSQL)\nDev Mode"]
        DB_PROD["PostgreSQL 16\n(3NF Schema)\nProduction / Docker"]
    end

    WEB -->|HTTPS / REST JSON| API
    DESK -->|Rust reqwest + Bearer JWT| API
    API -->|Spring Data JPA / Hibernate 7| DB_DEV
    API -.->|Profile: postgres| DB_PROD
```

### โครงสร้าง Monorepo
```text
HotelManagement/
├── api/                 # Spring Boot 4.0.11 REST API (Java 21, Jackson 3, JWT, OpenAPI 3)
├── web/                 # Next.js 15 + TypeScript + Tailwind CSS (Customer Website)
├── desktop/             # Rust + Tauri v2 + React 19 + Vite (Front Desk Desktop App)
│   ├── src-tauri/       # Native Rust backend (Cargo.toml, lib.rs, main.rs, tauri.conf.json)
│   └── src/             # React UI + Rust IPC bridge (src/lib/bridge.ts)
├── database/            # Redesigned 3NF schema.sql, seed.sql, ERD.md
├── docs/                # USER_MANUAL_TH.md & TECHNICAL_DOCS_TH.md
└── docker-compose.yml   # Full-stack deployment (PostgreSQL + API + Web)
```

---

## 2. รายละเอียดการออกแบบฐานข้อมูลใหม่ (3NF Database Design)

ออกแบบใหม่ทั้งหมดแทนที่โครงสร้างเดิมที่เป็น MySQL Monolith ให้รองรับการทำงานของทั้งเว็บไซต์ลูกค้าและระบบ Front Desk PMS อย่างเป็นระเบียบ (ดูแผนภาพเต็มได้ที่ [`database/ERD.md`](../database/ERD.md) และสคริปต์ [`database/schema.sql`](../database/schema.sql))

| ตาราง | หน้าที่หลัก | คีย์หลัก / คีย์นอกที่สำคัญ |
| :--- | :--- | :--- |
| `roles` | บทบาทผู้ใช้งาน (ADMIN, MANAGER, RECEPTIONIST, HOUSEKEEPING, CUSTOMER) | PK `id`, UK `code` |
| `users` | บัญชีพนักงานและสมาชิก | PK `id`, FK `role_id` |
| `room_types` | ประเภทห้องพัก ราคา ขนาด สิ่งอำนวยความสะดวก (JSON) | PK `id`, UK `code` |
| `rooms` | ห้องพักจริง หมายเลขห้อง ชั้น สถานะการขาย และความสะอาด | PK `id`, UK `room_number`, FK `room_type_id` |
| `guests` | ทะเบียนประวัติลูกค้า เลขบัตร/พาสปอร์ต ระดับ VIP | PK `id`, FK `user_id` (nullable) |
| `reservations` | รายการจองห้องพัก คำนวณราคาสุทธิ ภาษี 7% และยอดชำระ | PK `id`, UK `confirmation_code`, FK `guest_id`, `room_type_id`, `room_id` |
| `reservation_charges` | รายการค่าใช้จ่ายเพิ่มเติม (Folio: มินิบาร์, ซักรีด, อาหาร ฯลฯ) | PK `id`, FK `reservation_id` |
| `payments` | ประวัติการรับชำระเงินและเลขที่ใบเสร็จ | PK `id`, UK `payment_reference`, FK `reservation_id` |
| `maintenance_tickets` | ใบแจ้งซ่อมและระดับความเร่งด่วน | PK `id`, FK `room_id` |
| `housekeeping_logs` | ประวัติการเปลี่ยนสถานะความสะอาดห้องพัก | PK `id`, FK `room_id`, `staff_id` |
| `audit_logs` | บันทึกการกระทำสำคัญในระบบ | PK `id`, FK `actor_user_id` |

---

## 3. สรุป REST API Endpoints (Spring Boot 4)

Base URL: `http://localhost:8080/api/v1`  
Swagger UI / OpenAPI: `http://localhost:8080/swagger-ui.html`

### Public Endpoints (ไม่ต้องใช้ JWT)
| Method | Endpoint | คำอธิบาย |
| :--- | :--- | :--- |
| `GET` | `/health` | ตรวจสอบสถานะ API |
| `POST` | `/auth/login` | เข้าสู่ระบบ รับ JWT Token (HS256) |
| `GET` | `/room-types` | รายการประเภทห้องพักทั้งหมด |
| `GET` | `/room-types/{id}` | รายละเอียดประเภทห้องพัก |
| `GET` | `/availability?checkIn=&checkOut=&guests=` | ตรวจสอบห้องว่างแบบเรียลไทม์ |
| `POST` | `/reservations/public` | สร้างการจองจากเว็บไซต์ลูกค้า |
| `GET` | `/reservations/lookup?code=&phone=` | ค้นหาสถานะการจอง |

### Protected Endpoints (ต้องแนบ Header `Authorization: Bearer <token>`)
| Method | Endpoint | คำอธิบาย |
| :--- | :--- | :--- |
| `GET` | `/auth/me` | ข้อมูลผู้ใช้ปัจจุบัน |
| `GET` | `/dashboard/summary` | สรุป KPI ภาพรวมโรงแรม |
| `GET` / `POST` | `/rooms` | ดึง/เพิ่มข้อมูลห้องพัก |
| `PATCH` | `/rooms/{id}/status` | เปลี่ยนสถานะห้องพัก |
| `PATCH` | `/rooms/{id}/housekeeping` | เปลี่ยนสถานะความสะอาด (พร้อมบันทึก Log) |
| `GET` / `POST` | `/reservations` | รายการจองทั้งหมด / จอง Walk-in |
| `GET` | `/reservations/{id}` | รายละเอียดการจองพร้อม Folio & Payments |
| `POST` | `/reservations/{id}/check-in` | เช็คอิน (เปลี่ยนห้องเป็น `OCCUPIED`) |
| `POST` | `/reservations/{id}/check-out` | เช็คเอาท์ (เปลี่ยนห้องเป็น `AVAILABLE` + `DIRTY`) |
| `POST` | `/reservations/{id}/cancel` | ยกเลิกการจอง |
| `POST` | `/reservations/{id}/charges` | เพิ่มค่าใช้จ่ายเสริม (คำนวณ VAT ใหม่) |
| `GET` / `POST` / `PUT` | `/guests` | ทะเบียนข้อมูลลูกค้า |
| `GET` / `POST` | `/payments` | บันทึก/ดูประวัติการชำระเงิน |
| `GET` / `POST` / `PATCH` | `/maintenance` | ระบบใบแจ้งซ่อม |

---

## 4. สถาปัตยกรรม Desktop App (Rust + Tauri v2)

แอป Front Desk ถูกออกแบบให้ใช้ **Rust (`src-tauri/`)** เป็น Native Core:
- ใช้ `reqwest` (rustls-tls) และ `tokio` เป็น HTTP Client ในฝั่ง Rust เพื่อส่งคำขอไปยัง Spring Boot 4 API โดยไม่ผ่านข้อจำกัด CORS ของเบราว์เซอร์
- จัดเก็บ JWT Token ไว้ในหน่วยความจำปลอดภัยฝั่ง Rust (`Mutex<Option<String>>`)
- เปิดคำสั่ง IPC ให้หน้า React ใช้งานผ่าน `@tauri-apps/api/core`:
  - `set_api_url` — กำหนด URL ของ Spring Boot 4 API
  - `set_auth_token` — ตั้งค่า/ล้าง JWT Token
  - `api_health` — ตรวจสอบการเชื่อมต่อ API
  - `api_login` — ล็อกอินและเก็บ Token ใน Rust State
  - `api_request` — Proxy คำขอ REST ทุก Method (`GET/POST/PUT/PATCH/DELETE`)

---

## 5. ความปลอดภัย (Security)
- เข้ารหัสรหัสผ่านด้วย **BCryptPasswordEncoder**
- การยืนยันตัวตนแบบ **Stateless JWT (HMAC-SHA256)** พร้อมตรวจสอบ Signature แบบ Constant-time (`MessageDigest.isEqual`)
- ตรวจสอบความถูกต้องของข้อมูลเข้า (Jakarta Bean Validation) และจัดการข้อผิดพลาดผ่าน `GlobalExceptionHandler`
- สำหรับ Production แนะนำให้ตั้งค่า Environment Variable `JWT_SECRET` เป็นค่าสุ่มความยาวอย่างน้อย 32 ตัวอักษร

---

## 6. การติดตั้งและรันระบบ (Development & Deployment)

### วิธีที่ 1: รันผ่าน Docker Compose (PostgreSQL + Spring Boot 4 API + Next.js Web)
```bash
docker compose up --build
```

### วิธีที่ 2: รันแยกแต่ละส่วน (Local Development)

**1. Spring Boot 4 API**
```bash
cd api
mvn spring-boot:run
# API: http://localhost:8080 | Swagger: http://localhost:8080/swagger-ui.html
```

**2. Next.js Web App**
```bash
cd web
npm install
npm run dev
# Web: http://localhost:3000
```

**3. Rust + Tauri v2 Desktop App**
```bash
cd desktop
npm install
# โหมดพัฒนา Desktop Native (ต้องติดตั้ง Rust + system webkit2gtk บน Linux)
npm run tauri:dev
# หรือพรีวิว UI ผ่าน Vite
npm run dev
```

### หมายเหตุสำหรับการอัปเกรดจาก Spring Boot 3 → Spring Boot 4
- ใช้ `spring-boot-starter-parent:4.0.11` (Spring Framework 7, Jakarta EE 11, Hibernate 7)
- เปลี่ยน Package ของ Jackson 3 จาก `com.fasterxml.jackson.databind.ObjectMapper` เป็น `tools.jackson.databind.ObjectMapper`
- ใช้ `springdoc-openapi-starter-webmvc-ui:3.0.2` ที่รองรับ Spring Boot 4
- ใช้ `spring-boot-starter-webmvc-test` และ `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc`
