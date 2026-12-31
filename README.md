# BFhotel Management System

ระบบบริหารจัดการโรงแรมแบบ Full-Stack: เว็บจองห้องพักสำหรับลูกค้า แอป Front Desk บนเดสก์ท็อป และ REST API

[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.0.11-6DB33F?logo=springboot&logoColor=white)](api/pom.xml)
[![Next.js](https://img.shields.io/badge/Next.js-15-000000?logo=next.js&logoColor=white)](web/package.json)
[![Tauri](https://img.shields.io/badge/Rust%20%2B%20Tauri-v2-24C8DB?logo=tauri&logoColor=white)](desktop/src-tauri/Cargo.toml)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-16-336791?logo=postgresql&logoColor=white)](docker-compose.yml)
[![CodeQL](https://img.shields.io/badge/CodeQL-GitHub%20Actions-2088FF?logo=githubactions&logoColor=white)](.github/workflows/codeql-analysis.yml)
[![License](https://img.shields.io/badge/License-ยังไม่กำหนด-lightgrey)](#สัญญาอนุญาต)

[ภาพรวม](#ภาพรวม) · [ฟีเจอร์](#ฟีเจอร์หลัก) · [เริ่มต้นใช้งาน](#เริ่มต้นใช้งาน) · [การตั้งค่า](#การตั้งค่า) · [API](#api-โดยสรุป) · [ทดสอบ](#การทดสอบและ-build) · [เอกสาร](#เอกสารประกอบ)

---

## ภาพรวม

BFhotel เป็นระบบจัดการโรงแรมที่แยกเป็น 3 ส่วน ลูกค้าจองห้องและจ่ายเงินผ่านเว็บ พนักงานใช้แอปเดสก์ท็อปทำงานหน้าเคาน์เตอร์ตั้งแต่เช็คอินจนปิดยอดประจำวัน และทั้งสองฝั่งเรียกใช้ REST API ตัวเดียวกัน

ตอนพัฒนา API ใช้ฐานข้อมูล H2 ในหน่วยความจำ จึงรันได้ทันทีโดยไม่ต้องติดตั้งฐานข้อมูล ส่วน production ใช้ PostgreSQL 16 และจัดการ schema ด้วย Flyway ทั้งระบบใช้ฟอนต์ LINE Seed Sans TH

## ภาพตัวอย่าง

| เว็บลูกค้า (English) | Front Desk: ภาพรวม | Front Desk: ผังห้องพัก |
| :---: | :---: | :---: |
| ![Web Home](docs/screenshots/web_home_en.png) | ![Desktop Dashboard](docs/screenshots/desktop_dashboard.png) | ![Room Grid](docs/screenshots/desktop_room_grid.png) |

ภาพหน้าจอครบทุกหน้า (20 หน้าจอ) อยู่ใน [docs/BFhotel_UI_Showcase.pdf](docs/BFhotel_UI_Showcase.pdf)

## ฟีเจอร์หลัก

**เว็บลูกค้า (`web/`)**
- หน้าแรก, รายการห้องพัก, จองห้องออนไลน์ และตรวจสอบการจอง ใช้ได้ 2 ภาษา (TH/EN)
- เช็คห้องว่างแบบเรียลไทม์ตามช่วงวันเข้าพักและจำนวนผู้เข้าพัก
- ราคาคำนวณรายคืนตามราคาฤดูกาล หักโค้ดส่วนลด แล้วบวก VAT 7%
- ชำระเงินด้วย PromptPay QR (มาตรฐาน EMVCo) แล้วแนบสลิปให้พนักงานตรวจสอบ
- เก็บมัดจำตามเปอร์เซ็นต์ที่โรงแรมตั้ง กันห้องไว้ตามเวลาที่กำหนด และแสดงเงื่อนไขการยกเลิกก่อนจอง
- ค้นหาการจองย้อนหลังด้วยรหัสการจอง และชำระเงินภายหลังได้
- เช็คอินล่วงหน้า แขกกรอกข้อมูลผู้เข้าพักทุกคนได้ตั้งแต่ 14 วันก่อนวันเข้าพัก

**แอป Front Desk บนเดสก์ท็อป (`desktop/`, Rust + Tauri v2)** มี 13 โมดูล


| โมดูล | รายละเอียด |
| :--- | :--- |
| ภาพรวม | Occupancy, ห้องว่าง, เช็คอิน/เช็คเอาท์วันนี้, รายรับ, การจองล่าสุด |
| ผังห้องพัก | ผัง 20 ห้อง แสดงสถานะห้องและสถานะแม่บ้าน |
| การจอง / เช็คอิน | จอง Walk-in, เช็คอิน, เช็คเอาท์, เลื่อนหรือขยายวันพัก, ย้ายห้อง, ยกเลิก, บันทึกลูกค้าไม่มาพัก |
| แจ้ง ตม. (TM30) | รายชื่อชาวต่างชาติที่เข้าพักแต่ละวัน ไฟล์ Excel สำหรับอัปโหลดที่เว็บไซต์ตรวจคนเข้าเมือง และรายการที่ยังไม่ได้แจ้ง |
| Folio และมินิบาร์ | ลงค่าใช้จ่ายเพิ่ม ตัดสต็อกมินิบาร์ และพิมพ์ใบเสร็จ |
| การชำระเงิน | รับชำระ ตรวจสลิป PromptPay แล้วอนุมัติหรือปฏิเสธ |
| คืนเงิน | ส่งคำขอคืนเงิน ผู้จัดการบันทึกการโอนคืนหรือไม่อนุมัติ |
| รายงาน และ Night Audit | ADR, RevPAR, Occupancy, ปิดยอดประจำวัน, Export CSV |
| คลังสินค้า และมินิบาร์ | สต็อก ปรับยอด และประวัติการเคลื่อนไหว |
| ห้อง / ราคา / โปรโมชัน | จัดการประเภทห้อง ห้อง ราคาฤดูกาล และโค้ดส่วนลด |
| แจ้งซ่อม | เปิดและติดตามใบแจ้งซ่อม |
| แจ้งเตือน LINE/Email | ส่งข้อความเตือนแขก และดูประวัติการส่ง |
| พนักงาน และ Audit | จัดการบัญชีพนักงาน รีเซ็ตรหัสผ่าน และดู Audit Log |

**Backend API (`api/`, Spring Boot 4)**
- Stateless JWT ร่วมกับ RBAC ระดับเมธอด (`@PreAuthorize`) แยก 4 บทบาท: `ADMIN`, `MANAGER`, `RECEPTIONIST`, `HOUSEKEEPING`
- กันจองซ้ำ (anti-overbooking) โดยล็อกแถว `RoomType` ด้วย `PESSIMISTIC_WRITE` ภายใน Transaction ก่อนจัดสรรห้อง ถ้าห้องเต็มจะตอบ `409 Conflict`
- ตัดสต็อกและลง Folio แบบ atomic ใน Transaction เดียว (`POST /inventory/charge-folio`)
- บันทึก Audit Log ทุกเหตุการณ์สำคัญ เช่น Login, การจอง, เช็คอิน/เอาท์, การชำระเงิน, ตรวจสลิป, แก้ราคา, ปรับสต็อก
- ส่งแจ้งเตือนผ่าน LINE Messaging API หรือ Webhook (LINE OA / Mail Relay) และเก็บประวัติลง `notification_logs`
- จัดการ Schema ด้วย Flyway 11 และมีเอกสาร OpenAPI 3 / Swagger UI

## เทคโนโลยีที่ใช้

| ส่วน | เทคโนโลยี |
| :--- | :--- |
| Backend API | Spring Boot 4.0.11, Java 21, Spring Security 7, Spring Data JPA (Hibernate 7), Jackson 3, Flyway 11, springdoc OpenAPI 3 |
| ฐานข้อมูล | PostgreSQL 16 (Production), H2 `MODE=PostgreSQL` (Dev/Test), 20 ตาราง 3NF |
| เว็บลูกค้า | Next.js 15, React 19, TypeScript 5.7, Tailwind CSS |
| Desktop App | Rust, Tauri v2, React 19, Vite, Tailwind CSS |
| ฟอนต์ | LINE Seed Sans TH (โฮสต์เอง, SIL OFL 1.1) |
| Infrastructure | Docker Compose (`postgres`, `api`, `web`), GitHub Actions CodeQL |

## โครงสร้างโปรเจค

```mermaid
flowchart LR
  Guest["ลูกค้า (Browser)"] --> Web["Next.js 15 Web<br/>TH/EN · PromptPay QR<br/>:3000"]
  Staff["พนักงาน Front Desk"] --> Desk["Rust + Tauri v2 Desktop<br/>React 19 + Vite<br/>reqwest IPC Bridge"]
  Web -->|REST JSON| Api["Spring Boot 4.0.11 API<br/>Java 21 · Security 7 · JWT/RBAC<br/>:8080"]
  Desk -->|Bearer JWT| Api
  Api -->|JPA / Hibernate 7| H2[("H2 In-Memory<br/>Dev / Test")]
  Api -.->|profile: postgres| Pg[("PostgreSQL 16<br/>Flyway")]
  Api -.-> Notify["LINE Messaging API / Webhook"]
```

```text
HotelManagement/
├── api/                    # Spring Boot 4 REST API
│   └── src/main/
│       ├── java/com/bfhotel/hotel/  # config, controller, domain, repository, security, service, util
│       └── resources/
│           ├── application.yml
│           └── db/migration/   # V1__init_schema.sql, V2__business_features.sql
├── web/                    # Next.js 15 เว็บลูกค้า
│   └── src/
│       ├── app/            # / , /rooms , /book , /lookup
│       ├── components/     # Navbar, SearchBar, RoomsView, PromptPayBox, Footer
│       └── lib/            # api.ts, i18n.tsx (TH/EN)
├── desktop/                # Rust + Tauri v2 Front Desk
│   ├── src/                # App.tsx + components (Reports, Inventory, RoomRateSetup, StaffAudit, Notifications)
│   └── src-tauri/          # Cargo.toml, lib.rs, main.rs, tauri.conf.json
├── database/               # schema.sql, seed.sql, ERD.md
├── docs/                   # คู่มือผู้ใช้, เอกสารเทคนิค, PDF และ screenshots
├── src/ , pom.xml          # เวอร์ชันเดิม (Kotlin + Spring Boot 2.2 + Thymeleaf) เก็บไว้อ้างอิง
└── docker-compose.yml
```

**ฐานข้อมูล (20 ตาราง)**

`roles`, `users`, `room_types`, `rooms`, `guests`, `reservations`, `reservation_charges`, `payments`, `maintenance_tickets`, `housekeeping_logs`, `audit_logs`, `promotions`, `seasonal_rates`, `inventory_items`, `stock_movements`, `notification_logs`, `booking_policy`, `refunds`, `stock_adjustment_requests`, `stay_guests`

## เริ่มต้นใช้งาน

### สิ่งที่ต้องมี
- Docker และ Docker Compose v2
- JDK 21, Maven, Node.js 20 ขึ้นไป และ Rust (stable) ถ้าจะรันแบบแยกบริการ

### ติดตั้งและรัน

**วิธีที่ 1: รันทั้งระบบด้วย Docker Compose**
```bash
cp .env.example .env    # แล้วใส่ POSTGRES_PASSWORD, JWT_SECRET, ADMIN_PASSWORD และ PROMPTPAY_ID
docker compose up --build
```
ได้ PostgreSQL 16, API และเว็บลูกค้า พร้อมกัน ครั้งแรกระบบจะสร้างบัญชี `admin` ด้วยรหัสจาก `ADMIN_PASSWORD` และยังไม่มีข้อมูลห้อง ถ้าต้องการลองกับข้อมูลตัวอย่าง ให้ตั้ง `SEED_DEMO_DATA=true` ก่อนรันครั้งแรก

**วิธีที่ 2: รันแยกทีละบริการ**
```bash
# Backend API (H2 in-memory + Flyway) → http://localhost:8080
cd api && mvn spring-boot:run

# เว็บลูกค้า → http://localhost:3000
cd web && npm install && npm run dev

# แอป Front Desk บนเดสก์ท็อป
cd desktop && npm install && npm run tauri:dev
```

| บริการ | URL |
| :--- | :--- |
| เว็บลูกค้า | `http://localhost:3000` |
| REST API | `http://localhost:8080/api/v1` |
| Swagger UI (โหมด Dev) | `http://localhost:8080/swagger-ui.html` |

### บัญชีทดสอบ

| Username | Password | บทบาท |
| :--- | :--- | :--- |
| `admin` | `admin123` | ผู้ดูแลระบบ (`ADMIN`) |
| `manager` | `manager123` | ผู้จัดการโรงแรม (`MANAGER`) |
| `frontdesk` | `front123` | พนักงานต้อนรับ (`RECEPTIONIST`) |
| `housekeeping` | `house123` | แม่บ้าน/ช่าง/คลังมินิบาร์ (`HOUSEKEEPING`) |

**โค้ดส่วนลดตัวอย่าง**

| โค้ด | ส่วนลด | เงื่อนไข |
| :--- | :--- | :--- |
| `WELCOME10` | ลด 10% | ขั้นต่ำ 1 คืน |
| `BF500` | ลด ฿500 | ขั้นต่ำ 2 คืน |
| `LONGSTAY20` | ลด 20% | ขั้นต่ำ 3 คืน |

> บัญชีและโค้ดเหล่านี้มาจากข้อมูลตัวอย่าง ใช้สำหรับทดสอบเท่านั้น โหมด `postgres` จะไม่สร้างให้ เว้นแต่ตั้ง `SEED_DEMO_DATA=true`

## การตั้งค่า

| ตัวแปร | ค่าเริ่มต้น | คำอธิบาย |
| :--- | :--- | :--- |
| `SPRING_PROFILES_ACTIVE` | *(ว่าง = H2)* | ใช้ `postgres` เมื่อเชื่อม PostgreSQL |
| `DB_URL` | `jdbc:h2:mem:hoteldb;MODE=PostgreSQL;...` | JDBC URL ของฐานข้อมูล |
| `DB_USERNAME` / `DB_PASSWORD` | `sa` / *(ว่าง)* | บัญชีฐานข้อมูล |
| `JWT_SECRET` | *(Dev สุ่มให้ใหม่ทุกครั้งที่เปิด)* | คีย์เซ็น JWT อย่างน้อย 32 ไบต์ โหมด `postgres` ไม่ตั้งแล้วจะเปิดไม่ได้ |
| `JWT_EXPIRATION_MS` | `86400000` | อายุ Token (24 ชั่วโมง) |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000,...,app://.` | Origin ที่อนุญาต (รวม Tauri) |
| `ADMIN_USERNAME` / `ADMIN_PASSWORD` | `admin` / *(ว่าง)* | บัญชีผู้ดูแลคนแรก ใช้เมื่อฐานข้อมูลยังว่างและไม่ได้ลงข้อมูลตัวอย่าง รหัสอย่างน้อย 12 ตัว |
| `SEED_DEMO_DATA` | `true` (โหมด `postgres` เป็น `false`) | ลงข้อมูลและบัญชีตัวอย่างในฐานข้อมูลที่ยังว่าง |
| `SWAGGER_ENABLED` | `false` | เปิด Swagger UI ในโหมด `postgres` |
| `HOTEL_TIME_ZONE` | `Asia/Bangkok` | เขตเวลาที่ใช้ตัดวันของโรงแรม |
| `FORWARD_HEADERS_STRATEGY` | `none` | ตั้งเป็น `native` เมื่ออยู่หลัง reverse proxy เพื่อให้จำกัดคำขอแยกตามผู้ใช้จริง |
| `HRM_API_URL` / `HRM_SERVICE_KEY` | *(ว่าง)* | ให้พนักงานเข้าแอป Front Desk ด้วยบัญชี BF-HRM ค่าที่สองต้องตรงกับ `BFHOTEL_SERVICE_KEY` ของ BF-HRM |
| `PARTNER_API_KEY` | *(ว่าง)* | เปิดให้ BF-property ค้นหาและจองห้อง ต้องตรงกับ `BFHOTEL_API_KEY` ของ BF-property และยาวอย่างน้อย 32 ตัว |
| `HOTEL_NAME`, `HOTEL_ADDRESS`, `HOTEL_PROVINCE`, `HOTEL_PHONE`, `HOTEL_LATITUDE`, `HOTEL_LONGITUDE`, `HOTEL_CHECK_IN_TIME`, `HOTEL_CHECK_OUT_TIME` | ข้อมูลโรงแรมตัวอย่าง | ข้อมูลโรงแรมที่แสดงใน BF-property |
| `KEEP_STAY_GUESTS_DAYS` | `400` | จำนวนวันหลังเช็คเอาท์ที่เก็บข้อมูลผู้เข้าพัก แล้วลบอัตโนมัติ กฎหมายโรงแรมให้เก็บทะเบียนผู้พักอย่างน้อย 1 ปี |
| `PROMPTPAY_ID` | *(ต้องตั้งเอง)* | เบอร์หรือเลขบัตร PromptPay ของโรงแรม ลูกค้าจะโอนเงินเข้าเลขนี้ Docker Compose จะไม่เปิดถ้ายังไม่ได้ตั้ง ส่วนโหมดข้อมูลตัวอย่างใช้เลขสมมติ |
| `LINE_CHANNEL_ACCESS_TOKEN` | *(ว่าง)* | Channel access token ของ LINE Official Account ต้องตั้งคู่กับ `LINE_TARGET_ID` ระบบจึงจะส่งแจ้งเตือนเข้า LINE |
| `LINE_TARGET_ID` | *(ว่าง)* | user ID หรือ group ID ของพนักงานที่จะรับแจ้งเตือน |
| `NOTIFICATION_WEBHOOK_URL` | *(ว่าง)* | ถ้าตั้งค่าไว้ ระบบจะส่ง JSON เข้า Webhook |
| `H2_CONSOLE` | `false` | เปิดหรือปิด H2 Console |
| `NEXT_PUBLIC_API_URL` | `http://localhost:8080` | ที่อยู่ API สำหรับเว็บลูกค้า |

## เชื่อมกับ BF-HRM และ BF-property

ระบบนี้ใช้งานลำพังได้ ถ้าไม่ตั้งค่าในหัวข้อนี้ทุกอย่างทำงานเหมือนเดิม การเรียกข้ามระบบทั้งหมดผ่าน BF-API-GATEWAY

- **พนักงานเข้าแอป Front Desk ด้วยบัญชี BF-HRM** ตั้ง `HRM_API_URL` เป็นที่อยู่ gateway ที่ลงท้ายด้วย `/hrm` และตั้งที่อยู่เซิร์ฟเวอร์ในแอปเป็นที่อยู่ gateway ที่ลงท้ายด้วย `/hotel` หลังจากนั้นบัญชีในระบบนี้จะเข้าไม่ได้ ยกเว้นบัญชีฉุกเฉินชื่อเดียวกับ `ADMIN_USERNAME`
- **ผู้ใช้ BF-property ค้นหาและจองห้อง** ตั้ง `PARTNER_API_KEY` การจองจะเข้ามาในแอป Front Desk พร้อมป้าย BF-property และใช้เงื่อนไขมัดจำกับการยกเลิกเดียวกับเว็บของโรงแรม

ถ้าเปิดหลายระบบบนเครื่องเดียว ให้ตั้ง `API_PORT=8081` `WEB_PORT=3001` `POSTGRES_PORT=5433` `NEXT_PUBLIC_API_URL=http://localhost:8081` และ `CORS_ALLOWED_ORIGINS=http://localhost:3001` เพื่อไม่ให้ port ชนกัน

## API โดยสรุป

Base URL: `http://localhost:8080/api/v1`

| กลุ่ม | Endpoints หลัก | สิทธิ์ |
| :--- | :--- | :--- |
| Public และ Auth | `GET /health`, `POST /auth/login`, `POST /auth/hrm`, `GET /auth/me`, `POST /auth/change-password` | Public / Authenticated |
| Partner | `GET /partner/hotel`, `GET /partner/availability`, `GET/POST /partner/reservations` และเส้นทางย่อยสำหรับ QR สลิป และยกเลิก | เซิร์ฟเวอร์ BF-property ที่มี `X-Partner-Key` |
| ห้องและราคา | `GET /room-types`, `GET /availability`, `GET /pricing/quote`, `GET /promotions/validate` | Public |
| จองและชำระเงิน (ลูกค้า) | `POST /reservations/public`, `GET /reservations/lookup`, `POST /reservations/online-check-in`, `GET /nationalities`, `GET /payments/promptpay-qr`, `POST /payments/public-slip` | Public |
| ตั้งค่าห้องและราคา | `POST/PUT/DELETE /room-types`, `POST/PUT /rooms`, `GET/POST/PUT/DELETE /promotions`, `GET/POST/DELETE /seasonal-rates` | ADMIN / MANAGER |
| งาน Front Desk | `GET/POST /reservations`, `POST /reservations/{id}/check-in`, `check-out`, `change`, `cancel`, `no-show`, `charges`, `GET/POST/PUT /guests` | ADMIN / MANAGER / RECEPTIONIST |
| ผู้เข้าพักและแจ้ง ตม. | `GET/PUT /reservations/{id}/guests`, `GET /tm30`, `GET /tm30/file`, `POST /tm30/reported` | ADMIN / MANAGER / RECEPTIONIST |
| การชำระเงินและสลิป | `GET/POST /payments`, `PATCH /payments/{id}/verify`, `PATCH /payments/{id}/reject` | ADMIN / MANAGER / RECEPTIONIST |
| มัดจำและคืนเงิน | `GET /booking-policy` (Public), `PUT /booking-policy` (ADMIN / MANAGER), `GET /reservations/{id}/cancellation-quote`, `GET/POST /refunds`, `PATCH /refunds/{id}/complete`, `reject` (ADMIN / MANAGER) | ADMIN / MANAGER / RECEPTIONIST |
| รายงาน | `GET /reports/overview`, `GET /reports/night-audit`, `GET /reports/export/csv` | ADMIN / MANAGER |
| ยอดกะของตัวเอง | `GET /reports/my-shift` | ADMIN / MANAGER / RECEPTIONIST |
| คลังและมินิบาร์ | `GET /inventory`, `GET /inventory/movements`, `POST /inventory`, `POST /inventory/{id}/withdraw`, `adjust`, `adjustments`, `PATCH /inventory/adjustments/{id}/approve`, `POST /inventory/charge-folio` | พนักงาน ตามตารางสิทธิ์ |
| แจ้งซ่อมและแม่บ้าน | `/maintenance`, `PATCH /rooms/{id}/housekeeping` | พนักงาน |
| แจ้งเตือน | `GET /notifications`, `POST /notifications/reminder/{reservationId}` | ADMIN / MANAGER / RECEPTIONIST |
| พนักงานและ Audit | `GET /users`, `GET /users/roles`, `POST/PATCH /users`, `POST /users/{id}/reset-password`, `GET /audit-logs` | ADMIN / MANAGER |

รายละเอียดเต็มดูได้ที่ Swagger UI และ [docs/TECHNICAL_DOCS_TH.md](docs/TECHNICAL_DOCS_TH.md)

## การทดสอบและ Build

```bash
# Spring Boot API: รันเทสต์แล้วแพ็กเป็น JAR
cd api && mvn test -B && mvn package -DskipTests -B

# เว็บลูกค้า: Production build
cd web && npm install && npm run build

# Desktop App: build หน้าบ้าน และตรวจโค้ด Rust
cd desktop && npm install && npm run build
cd src-tauri && cargo check
```

ก่อนขึ้น production ให้ตั้ง `CORS_ALLOWED_ORIGINS` เป็นโดเมนที่ใช้จริง และถ้าฐานข้อมูลเคยลงข้อมูลตัวอย่างไว้ ให้เปลี่ยนรหัสผ่านหรือปิดบัญชีตัวอย่างทั้ง 4 บัญชี ระบบจะเตือนใน log ตอนเปิดถ้ายังไม่ได้เปลี่ยน

## Release อัตโนมัติ

ทุกครั้งที่ merge เข้า `master` GitHub Actions จะรันเทสต์ build แล้วออก Release ใหม่ให้เอง โดยเริ่มที่ v1.0.0 ถ้ามีขั้นตอนไหนไม่ผ่านจะไม่ออก Release ส่วน Pull Request จะรันแค่เทสต์กับ build

| ข้อความ commit | เลขเวอร์ชันที่เพิ่ม |
| :--- | :--- |
| `feat!:` หรือมี `BREAKING CHANGE:` | major เช่น v1.2.3 เป็น v2.0.0 |
| `feat:` | minor เช่น v1.2.3 เป็น v1.3.0 |
| อื่น ๆ | patch เช่น v1.2.3 เป็น v1.2.4 |

ไฟล์ใน Release: API แบบ JAR (Java 21), เว็บลูกค้า (รันด้วย `npm ci --omit=dev && npm start`), ตัวติดตั้งแอป Front Desk สำหรับ Windows และเอกสาร PDF

ถ้ามีเซิร์ฟเวอร์จริง ให้ตั้ง repository variable ชื่อ `API_URL` เว็บใน Release จะใช้ค่านี้แทน `http://localhost:8080`

## เอกสารประกอบ

| เอกสาร | Markdown | PDF |
| :--- | :--- | :--- |
| ภาพรวมโปรเจค | [README.md](README.md) | [BFhotel-README-TH.pdf](docs/BFhotel-README-TH.pdf) |
| คู่มือผู้ใช้ | [USER_MANUAL_TH.md](docs/USER_MANUAL_TH.md) | — |
| เอกสารเทคนิค | [TECHNICAL_DOCS_TH.md](docs/TECHNICAL_DOCS_TH.md) | — |
| ภาพหน้าจอทั้งระบบ (20 หน้าจอ) | — | [BFhotel_UI_Showcase.pdf](docs/BFhotel_UI_Showcase.pdf) |
| ฐานข้อมูล | [ERD.md](database/ERD.md) · [schema.sql](database/schema.sql) | — |
| ความปลอดภัย | [SECURITY.md](SECURITY.md) | — |
| API แบบโต้ตอบ | Swagger UI | `http://localhost:8080/swagger-ui.html` |

## ประวัติเวอร์ชัน

| เวอร์ชัน | การเปลี่ยนแปลงหลัก |
| :--- | :--- |
| ปัจจุบัน | Flyway, กันจองซ้ำด้วย Pessimistic Lock, PromptPay QR และสลิป, ราคาตามฤดูกาลและโปรโมชัน, รายงานและ Night Audit, คลังมินิบาร์, เว็บ TH/EN, RBAC, Audit Log, แจ้งเตือน |
| ก่อนหน้า | RBAC, เช็คห้องว่างแบบสด, Folio และใบเสร็จ, หน้าแจ้งซ่อม, ฟอนต์ LINE Seed Sans TH |
| เดิม | Kotlin + Spring Boot 2.2 + Thymeleaf (โค้ดอยู่ที่ `src/` และ `pom.xml` ชั้นนอก) |

## สัญญาอนุญาต

โปรเจคนี้ยังไม่ได้ระบุสัญญาอนุญาตของโค้ด หากต้องการนำไปใช้ต่อ กรุณาติดต่อเจ้าของ repository ก่อน ฟอนต์ LINE Seed Sans TH เป็นลิขสิทธิ์ของ LINE Corporation ภายใต้ SIL Open Font License 1.1
