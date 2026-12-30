import Link from 'next/link';
import { Wifi, Waves, Coffee, ShieldCheck, Car, Sparkles, ArrowRight, Star, Maximize2, Users } from 'lucide-react';
import SearchBar from '@/components/SearchBar';
import { fetchRoomTypes, formatTHB, parseAmenities } from '@/lib/api';

const AMENITIES = [
  { icon: Waves, title: 'สระว่ายน้ำอินฟินิตี้', desc: 'วิวเมืองกรุงเทพฯ แบบ 360 องศา บนชั้นดาดฟ้า' },
  { icon: Coffee, title: 'ห้องอาหาร & คาเฟ่', desc: 'บุฟเฟ่ต์อาหารเช้าและอาหารนานาชาติตลอดวัน' },
  { icon: Wifi, title: 'Wi-Fi ความเร็วสูง', desc: 'ครอบคลุมทุกพื้นที่ในโรงแรมและห้องพัก' },
  { icon: Car, title: 'รับ-ส่งสนามบิน', desc: 'บริการรถลีมูซีนรับส่งสุวรรณภูมิและดอนเมือง' },
  { icon: ShieldCheck, title: 'ระบบรักษาความปลอดภัย', desc: 'คีย์การ์ดอัจฉริยะและดูแลตลอด 24 ชั่วโมง' },
  { icon: Sparkles, title: 'สปาและฟิตเนส', desc: 'ผ่อนคลายด้วยการนวดแผนไทยและอุปกรณ์ทันสมัย' },
];

export default async function HomePage() {
  const roomTypes = await fetchRoomTypes();

  return (
    <div>
      {/* Hero */}
      <section className="relative flex min-h-[540px] items-center bg-navy-900 text-white">
        <img
          src="https://images.unsplash.com/photo-1542314831-068cd1dbfeeb?auto=format&fit=crop&w=1800&q=80"
          alt="Grand Aurora Hotel"
          className="absolute inset-0 h-full w-full object-cover opacity-40"
        />
        <div className="absolute inset-0 bg-gradient-to-t from-navy-950/90 via-navy-900/50 to-transparent" />
        <div className="relative mx-auto max-w-7xl px-4 py-24 text-center sm:px-6 lg:px-8">
          <div className="mx-auto mb-5 inline-flex items-center gap-1.5 rounded-full border border-gold-400/40 bg-navy-950/60 px-4 py-1.5 text-xs font-medium text-gold-400">
            <Star className="h-3.5 w-3.5 fill-gold-400" /> โรงแรมบูติกหรูระดับ 5 ดาว · กรุงเทพมหานคร
          </div>
          <h1 className="mx-auto max-w-3xl text-4xl font-bold leading-tight sm:text-5xl lg:text-6xl">
            สัมผัสประสบการณ์การพักผ่อน<br />
            <span className="text-gold-400">เหนือระดับที่ Grand Aurora</span>
          </h1>
          <p className="mx-auto mt-5 max-w-2xl text-base text-slate-200 sm:text-lg">
            ห้องพักดีไซน์หรูใจกลางสุขุมวิท จองตรงผ่านเว็บไซต์รับราคาพิเศษ
            พร้อมยืนยันรหัสการจองทันทีผ่านระบบออนไลน์แบบเรียลไทม์
          </p>
          <div className="mt-8 flex flex-wrap justify-center gap-4">
            <Link
              href="/book"
              className="inline-flex items-center gap-2 rounded-full bg-gold-400 px-7 py-3 text-sm font-semibold text-navy-950 transition hover:bg-gold-500"
            >
              จองห้องพักตอนนี้ <ArrowRight className="h-4 w-4" />
            </Link>
            <Link
              href="/lookup"
              className="inline-flex items-center gap-2 rounded-full border border-white/30 bg-white/10 px-7 py-3 text-sm font-semibold text-white backdrop-blur transition hover:bg-white/20"
            >
              ตรวจสอบการจอง
            </Link>
          </div>
        </div>
      </section>

      {/* Search Bar */}
      <div className="relative z-10 px-4 sm:px-6">
        <SearchBar />
      </div>

      {/* Room Types */}
      <section className="mx-auto max-w-7xl px-4 py-20 sm:px-6 lg:px-8">
        <div className="flex flex-col items-start justify-between gap-4 sm:flex-row sm:items-end">
          <div>
            <p className="text-xs font-bold uppercase tracking-[0.2em] text-gold-500">ACCOMMODATIONS</p>
            <h2 className="mt-1 text-3xl font-bold text-navy-900">ห้องพักและห้องสวีท</h2>
          </div>
          <Link href="/rooms" className="inline-flex items-center gap-1 text-sm font-semibold text-navy-900 hover:text-gold-600">
            ดูห้องพักทั้งหมด <ArrowRight className="h-4 w-4" />
          </Link>
        </div>

        <div className="mt-10 grid gap-7 md:grid-cols-2 lg:grid-cols-3">
          {roomTypes.slice(0, 3).map((rt) => (
            <div key={rt.id} className="luxury-card group overflow-hidden">
              <div className="relative h-60 overflow-hidden">
                <img
                  src={rt.imageUrl}
                  alt={rt.name}
                  className="h-full w-full object-cover transition duration-700 group-hover:scale-105"
                />
                <div className="absolute inset-0 bg-gradient-to-t from-navy-950/40 via-transparent to-transparent" />
                <span className="absolute right-3.5 top-3.5 rounded-full border border-gold-400/40 bg-navy-900/85 px-3 py-1 text-xs font-bold tracking-wider text-gold-400 backdrop-blur">
                  {rt.code}
                </span>
              </div>
              <div className="p-6">
                <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">{rt.nameEn}</div>
                <h3 className="mt-0.5 text-lg font-bold text-navy-900">{rt.name}</h3>
                <p className="mt-2 line-clamp-2 text-sm leading-relaxed text-slate-600">{rt.description}</p>
                <div className="mt-4 flex items-center gap-4 text-xs text-slate-500">
                  <span className="flex items-center gap-1"><Maximize2 className="h-3.5 w-3.5 text-gold-500" /> {rt.sizeSqm} ตร.ม.</span>
                  <span className="flex items-center gap-1"><Users className="h-3.5 w-3.5 text-gold-500" /> ผู้ใหญ่ {rt.maxAdults} ท่าน</span>
                </div>
                <div className="mt-3 flex flex-wrap gap-1.5">
                  {parseAmenities(rt.amenitiesJson).slice(0, 3).map((a) => (
                    <span key={a} className="rounded-full border border-gold-400/20 bg-gold-50 px-2.5 py-0.5 text-[11px] font-medium text-gold-600">
                      {a}
                    </span>
                  ))}
                </div>
                <div className="mt-5 flex items-center justify-between border-t border-slate-100 pt-4">
                  <div>
                    <div className="text-[11px] text-slate-400">เริ่มต้นต่อคืน</div>
                    <div className="text-xl font-bold text-navy-900">{formatTHB(rt.basePrice)}</div>
                  </div>
                  <Link
                    href={`/book?roomTypeId=${rt.id}`}
                    className="rounded-full bg-navy-900 px-5 py-2 text-xs font-bold text-gold-400 shadow-sm transition hover:bg-navy-800 hover:shadow-md"
                  >
                    จองห้องนี้
                  </Link>
                </div>
              </div>
            </div>
          ))}
        </div>
      </section>

      {/* Amenities */}
      <section className="bg-navy-900 py-20 text-white">
        <div className="mx-auto max-w-7xl px-4 sm:px-6 lg:px-8">
          <div className="text-center">
            <p className="text-xs font-bold uppercase tracking-[0.2em] text-gold-400">FACILITIES</p>
            <h2 className="mt-1 text-3xl font-bold">สิ่งอำนวยความสะดวกครบครัน</h2>
          </div>
          <div className="mt-12 grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
            {AMENITIES.map((item) => (
              <div key={item.title} className="rounded-2xl border border-white/10 bg-white/5 p-6">
                <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-gold-400/15 text-gold-400">
                  <item.icon className="h-5 w-5" />
                </div>
                <h3 className="mt-4 text-base font-semibold">{item.title}</h3>
                <p className="mt-1 text-sm text-slate-400">{item.desc}</p>
              </div>
            ))}
          </div>
        </div>
      </section>
    </div>
  );
}
