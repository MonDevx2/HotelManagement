# Grand Aurora Hotel Management System

ระบบบริหารจัดการโรงแรมสมัยใหม่แบบ Full-Stack Monorepo:
- **Customer Web App (`web/`)** — Next.js 15 + TypeScript + Tailwind CSS (ค้นหาห้องว่าง จองออนไลน์ ตรวจสอบการจอง)
- **Front Desk Desktop App (`desktop/`)** — **Rust + Tauri v2** + React 19 + Vite (จัดการเช็คอิน/เช็คเอาท์ ผังห้องพัก การชำระเงิน ลูกค้า แจ้งซ่อม)
- **Backend REST API (`api/`)** — **Spring Boot 4.0.11** (Java 21, Jackson 3, Spring Security 7, Stateless JWT, OpenAPI/Swagger 3)
- **Redesigned Database (`database/`)** — โครงสร้าง 3NF ใหม่ทั้งหมด รองรับทั้ง PostgreSQL 16 และ H2 (dev mode)
- **Documentation (`docs/`)** — คู่มือการใช้งานและเอกสารทางเทคนิคภาษาไทยครบถ้วน

## เอกสารประกอบ
- [คู่มือการใช้งาน (User Manual)](docs/USER_MANUAL_TH.md)
- [เอกสารทางเทคนิค (Technical Documentation)](docs/TECHNICAL_DOCS_TH.md)
- [Database ERD Diagram](database/ERD.md) · [SQL Schema](database/schema.sql)

## เริ่มต้นใช้งานอย่างรวดเร็ว (Quick Start)

### 1. รันด้วย Docker Compose (DB + API + Web)
```bash
docker compose up --build
```

### 2. รันแยกทีละบริการ (Local Dev)
```bash
# Backend API (Spring Boot 4 — พอร์ต 8080, ใช้ H2 ในตัวพร้อมข้อมูลตัวอย่าง)
cd api && mvn spring-boot:run

# Customer Website (Next.js — พอร์ต 3000)
cd web && npm install && npm run dev

# Front Desk Desktop App (Rust + Tauri v2)
cd desktop && npm install && npm run tauri:dev
```

## บัญชีพนักงานทดสอบ
- `frontdesk` / `front123` (พนักงานต้อนรับ)
- `admin` / `admin123` (ผู้ดูแลระบบ)
- `manager` / `manager123` (ผู้จัดการ)
- `housekeeping` / `house123` (แม่บ้าน/ช่าง)
