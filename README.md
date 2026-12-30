# BFhotel Management System

ระบบบริหารจัดการโรงแรมสมัยใหม่แบบ Full-Stack Monorepo ใช้ฟอนต์ **LINE Seed Sans TH** ทั้งระบบ:
- **Customer Web App (`web/`)** — Next.js 15 + React 19 + TypeScript + Tailwind CSS (รองรับ 2 ภาษา **TH/EN**, เช็คห้องว่างเรียลไทม์, ราคาฤดูกาล & โค้ดส่วนลด, **PromptPay QR + แนบสลิป**, ตรวจสอบการจอง)
- **Front Desk Desktop App (`desktop/`)** — **Rust + Tauri v2** + React 19 + Vite (11 โมดูล: ภาพรวม, ผังห้อง 20 ห้อง, เช็คอิน/เช็คเอาท์, Folio & ตัดสต็อกมินิบาร์/พิมพ์ใบเสร็จ, ตรวจสอบสลิป, รายงาน ADR/RevPAR & Night Audit + Export CSV, คลังสินค้า & มินิบาร์, จัดการห้อง/ราคา/โปรโมชัน, แจ้งซ่อม, แจ้งเตือน LINE/Email, พนักงาน & Audit Logs)
- **Backend REST API (`api/`)** — **Spring Boot 4.0.11** (Java 21, Jackson 3, Spring Security 7, Stateless JWT + RBAC `@PreAuthorize`, Pessimistic Lock กันจองซ้ำ, **Flyway 11** Migrations, OpenAPI/Swagger 3)
- **Database (`database/`)** — โครงสร้าง 3NF 16 ตาราง รองรับ PostgreSQL 16 (Production) และ H2 (Dev/Test)
- **Docs (`docs/`)** — คู่มือการใช้งาน, เอกสารทางเทคนิค และ PDF รวมหน้าจอจริงครบทุกหน้า

## เอกสารประกอบ
- [คู่มือการใช้งาน (User Manual)](docs/USER_MANUAL_TH.md)
- [เอกสารทางเทคนิค (Technical Documentation)](docs/TECHNICAL_DOCS_TH.md)
- [รวมภาพหน้าจอ UI ทั้งระบบ (BFhotel_UI_Showcase.pdf)](docs/BFhotel_UI_Showcase.pdf)
- [Database ERD (16 Tables)](database/ERD.md) · [SQL Schema](database/schema.sql)

## เริ่มต้นใช้งานอย่างรวดเร็ว (Quick Start)

### 1. รันด้วย Docker Compose (PostgreSQL 16 + Spring Boot 4 API + Next.js Web)
```bash
docker compose up --build
```

### 2. รันแยกทีละบริการ (Local Dev)
```bash
# Backend API (Spring Boot 4 + Flyway — พอร์ต 8080, Swagger: /swagger-ui.html)
cd api && mvn spring-boot:run

# Customer Website (Next.js 15 — พอร์ต 3000)
cd web && npm install && npm run dev

# Front Desk Desktop App (Rust + Tauri v2)
cd desktop && npm install && npm run tauri:dev
```

## บัญชีพนักงานทดสอบ
- `admin` / `admin123` (ผู้ดูแลระบบ)
- `manager` / `manager123` (ผู้จัดการโรงแรม)
- `frontdesk` / `front123` (พนักงานต้อนรับ)
- `housekeeping` / `house123` (แม่บ้าน/ช่าง/คลังมินิบาร์)

## โค้ดส่วนลดตัวอย่าง
- `WELCOME10` — ลด 10% (ขั้นต่ำ 1 คืน)
- `BF500` — ลด ฿500 (ขั้นต่ำ 2 คืน)
- `LONGSTAY20` — ลด 20% (ขั้นต่ำ 3 คืน)
