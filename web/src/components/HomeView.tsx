'use client';

import Link from 'next/link';
import { Wifi, Waves, Coffee, ShieldCheck, Car, Sparkles, ArrowRight, Star, Maximize2, Users } from 'lucide-react';
import SearchBar from '@/components/SearchBar';
import { formatTHB, parseAmenities, RoomType } from '@/lib/api';
import { T, useLang } from '@/lib/i18n';

const AMENITIES = [
  { icon: Waves, th: 'สระว่ายน้ำอินฟินิตี้', thDesc: 'วิวเมืองกรุงเทพฯ แบบ 360 องศา บนชั้นดาดฟ้า', en: 'Infinity Pool', enDesc: '360° Bangkok skyline views on our rooftop deck' },
  { icon: Coffee, th: 'ห้องอาหาร & คาเฟ่', thDesc: 'บุฟเฟ่ต์อาหารเช้าและอาหารนานาชาติตลอดวัน', en: 'All-Day Dining & Café', enDesc: 'International breakfast buffet and specialty coffee' },
  { icon: Wifi, th: 'Wi-Fi ความเร็วสูง', thDesc: 'ครอบคลุมทุกพื้นที่ในโรงแรมและห้องพัก', en: 'High-Speed Wi-Fi', enDesc: 'Fiber connectivity throughout rooms and lounges' },
  { icon: Car, th: 'รับ-ส่งสนามบิน', thDesc: 'บริการรถลีมูซีนรับส่งสุวรรณภูมิและดอนเมือง', en: 'Airport Limousine', enDesc: 'Private transfers from Suvarnabhumi & Don Mueang' },
  { icon: ShieldCheck, th: 'ระบบรักษาความปลอดภัย', thDesc: 'คีย์การ์ดอัจฉริยะและดูแลตลอด 24 ชั่วโมง', en: '24/7 Security', enDesc: 'Smart keycards and round-the-clock concierge' },
  { icon: Sparkles, th: 'สปาและฟิตเนส', thDesc: 'ผ่อนคลายด้วยการนวดแผนไทยและอุปกรณ์ทันสมัย', en: 'Spa & Fitness Studio', enDesc: 'Authentic Thai massage and modern gym equipment' },
];

export default function HomeView({ roomTypes }: { roomTypes: RoomType[] }) {
  const { lang } = useLang();
  const t = T[lang];

  return (
    <div>
      {/* Hero */}
      <section className="relative flex min-h-[540px] items-center bg-navy-900 text-white">
        <img
          src="https://images.unsplash.com/photo-1542314831-068cd1dbfeeb?auto=format&fit=crop&w=1800&q=80"
          alt="BFhotel"
          className="absolute inset-0 h-full w-full object-cover opacity-40"
        />
        <div className="absolute inset-0 bg-gradient-to-t from-navy-950/90 via-navy-900/50 to-transparent" />
        <div className="relative mx-auto max-w-7xl px-4 py-24 text-center sm:px-6 lg:px-8">
          <div className="mx-auto mb-5 inline-flex items-center gap-1.5 rounded-full border border-gold-400/40 bg-navy-950/60 px-4 py-1.5 text-xs font-medium text-gold-400">
            <Star className="h-3.5 w-3.5 fill-gold-400" /> {t.heroBadge}
          </div>
          <h1 className="mx-auto max-w-3xl text-4xl font-bold leading-tight sm:text-5xl lg:text-6xl">
            {t.heroTitle1}<br />
            <span className="text-gold-400">{t.heroTitle2}</span>
          </h1>
          <p className="mx-auto mt-5 max-w-2xl text-base text-slate-200 sm:text-lg">{t.heroDesc}</p>
          <div className="mt-8 flex flex-wrap justify-center gap-4">
            <Link
              href="/book"
              className="gold-btn px-7 py-3 text-sm"
            >
              {t.heroCta} <ArrowRight className="h-4 w-4" />
            </Link>
            <Link
              href="/lookup"
              className="inline-flex items-center gap-2 rounded-full border border-white/30 bg-white/10 px-7 py-3 text-sm font-semibold text-white backdrop-blur transition hover:bg-white/20"
            >
              {t.heroLookup}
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
            <p className="text-xs font-bold uppercase tracking-[0.2em] text-gold-500">{t.roomsTag}</p>
            <h2 className="mt-1 text-3xl font-bold text-navy-900">{t.roomsTitle}</h2>
          </div>
          <Link href="/rooms" className="inline-flex items-center gap-1 text-sm font-semibold text-navy-900 hover:text-gold-600">
            {t.viewAllRooms} <ArrowRight className="h-4 w-4" />
          </Link>
        </div>

        <div className="mt-10 grid gap-7 md:grid-cols-2 lg:grid-cols-3">
          {roomTypes.slice(0, 3).map((rt) => (
            <div key={rt.id} className="luxury-card group overflow-hidden">
              <div className="relative h-60 overflow-hidden">
                <img
                  src={rt.imageUrl}
                  alt={lang === 'en' ? rt.nameEn : rt.name}
                  className="h-full w-full object-cover transition duration-700 group-hover:scale-105"
                />
                <div className="absolute inset-0 bg-gradient-to-t from-navy-950/40 via-transparent to-transparent" />
                <span className="absolute right-3.5 top-3.5 rounded-full border border-gold-400/40 bg-navy-900/85 px-3 py-1 text-xs font-bold tracking-wider text-gold-400 backdrop-blur">
                  {rt.code}
                </span>
              </div>
              <div className="p-6">
                <div className="text-[11px] font-semibold uppercase tracking-wider text-slate-400">
                  {lang === 'en' ? rt.name : rt.nameEn}
                </div>
                <h3 className="mt-0.5 text-lg font-bold text-navy-900">{lang === 'en' ? rt.nameEn : rt.name}</h3>
                <p className="mt-2 line-clamp-2 text-sm leading-relaxed text-slate-600">{rt.description}</p>
                <div className="mt-4 flex items-center gap-4 text-xs text-slate-500">
                  <span className="flex items-center gap-1"><Maximize2 className="h-3.5 w-3.5 text-gold-500" /> {rt.sizeSqm} {t.sqm}</span>
                  <span className="flex items-center gap-1"><Users className="h-3.5 w-3.5 text-gold-500" /> {t.adults} {rt.maxAdults}</span>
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
                    <div className="text-[11px] text-slate-400">{t.startingNight}</div>
                    <div className="text-xl font-bold text-navy-900">{formatTHB(rt.basePrice)}</div>
                  </div>
                  <Link
                    href={`/book?roomTypeId=${rt.id}`}
                    className="rounded-full bg-navy-900 px-5 py-2 text-xs font-bold text-gold-400 shadow-sm transition hover:bg-navy-800 hover:shadow-md"
                  >
                    {t.bookThisRoom}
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
            <p className="text-xs font-bold uppercase tracking-[0.2em] text-gold-400">{t.facilitiesTag}</p>
            <h2 className="mt-1 text-3xl font-bold">{t.facilitiesTitle}</h2>
          </div>
          <div className="mt-12 grid gap-6 sm:grid-cols-2 lg:grid-cols-3">
            {AMENITIES.map((item) => (
              <div key={item.en} className="rounded-2xl border border-white/10 bg-white/5 p-6">
                <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-gold-400/15 text-gold-400">
                  <item.icon className="h-5 w-5" />
                </div>
                <h3 className="mt-4 text-base font-semibold">{lang === 'en' ? item.en : item.th}</h3>
                <p className="mt-1 text-sm text-slate-400">{lang === 'en' ? item.enDesc : item.thDesc}</p>
              </div>
            ))}
          </div>
        </div>
      </section>
    </div>
  );
}
