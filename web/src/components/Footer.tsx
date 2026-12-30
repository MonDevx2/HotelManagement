import { MapPin, Phone, Mail, Clock } from 'lucide-react';
import Link from 'next/link';

export default function Footer() {
  return (
    <footer className="bg-navy-950 text-slate-300">
      <div className="mx-auto grid max-w-7xl gap-8 px-4 py-14 sm:px-6 md:grid-cols-3 lg:px-8">
        <div>
          <h3 className="text-lg font-bold tracking-wider text-gold-400">GRAND AURORA HOTEL</h3>
          <p className="mt-3 text-sm leading-relaxed text-slate-400">
            โรงแรมบูติกหรูใจกลางกรุงเทพฯ เชื่อมต่อทุกไลฟ์สไตล์ พร้อมบริการระดับ 5 ดาว
            ระบบจองออนไลน์แบบเรียลไทม์ เชื่อมต่อกับแอปพลิเคชัน Front Desk โดยตรง
          </p>
        </div>

        <div>
          <h4 className="text-sm font-semibold uppercase tracking-wider text-white">เมนูหลัก</h4>
          <ul className="mt-3 space-y-2 text-sm">
            <li><Link href="/" className="hover:text-gold-400">หน้าแรก</Link></li>
            <li><Link href="/rooms" className="hover:text-gold-400">ห้องพักทั้งหมด</Link></li>
            <li><Link href="/book" className="hover:text-gold-400">จองห้องพักออนไลน์</Link></li>
            <li><Link href="/lookup" className="hover:text-gold-400">ตรวจสอบสถานะการจอง</Link></li>
          </ul>
        </div>

        <div>
          <h4 className="text-sm font-semibold uppercase tracking-wider text-white">ติดต่อเรา</h4>
          <ul className="mt-3 space-y-2 text-sm text-slate-400">
            <li className="flex items-center gap-2"><MapPin className="h-4 w-4 text-gold-400" /> 888 ถนนสุขุมวิท เขตวัฒนา กรุงเทพฯ 10110</li>
            <li className="flex items-center gap-2"><Phone className="h-4 w-4 text-gold-400" /> 02-888-9999</li>
            <li className="flex items-center gap-2"><Mail className="h-4 w-4 text-gold-400" /> reservation@grandaurora.com</li>
            <li className="flex items-center gap-2"><Clock className="h-4 w-4 text-gold-400" /> เช็คอิน 14:00 น. / เช็คเอาท์ 12:00 น.</li>
          </ul>
        </div>
      </div>
      <div className="border-t border-white/10 py-5 text-center text-xs text-slate-500">
        © 2026 Grand Aurora Hotel Management System · Powered by Next.js, Spring Boot 4 &amp; Rust Desktop
      </div>
    </footer>
  );
}
