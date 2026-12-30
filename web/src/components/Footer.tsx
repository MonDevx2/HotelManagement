'use client';

import { MapPin, Phone, Mail, Clock } from 'lucide-react';
import Link from 'next/link';
import { T, useLang } from '@/lib/i18n';

export default function Footer() {
  const { lang } = useLang();
  const t = T[lang];

  return (
    <footer className="bg-navy-950 text-slate-300">
      <div className="mx-auto grid max-w-7xl gap-8 px-4 py-14 sm:px-6 md:grid-cols-3 lg:px-8">
        <div>
          <h3 className="text-lg font-bold tracking-wider text-gold-400">BFHOTEL</h3>
          <p className="mt-3 text-sm leading-relaxed text-slate-400">{t.footerDesc}</p>
        </div>

        <div>
          <h4 className="text-sm font-semibold uppercase tracking-wider text-white">{t.footerMenu}</h4>
          <ul className="mt-3 space-y-2 text-sm">
            <li><Link href="/" className="hover:text-gold-400">{t.navHome}</Link></li>
            <li><Link href="/rooms" className="hover:text-gold-400">{t.navRooms}</Link></li>
            <li><Link href="/book" className="hover:text-gold-400">{t.navBook}</Link></li>
            <li><Link href="/lookup" className="hover:text-gold-400">{t.navLookup}</Link></li>
          </ul>
        </div>

        <div>
          <h4 className="text-sm font-semibold uppercase tracking-wider text-white">{t.footerContact}</h4>
          <ul className="mt-3 space-y-2 text-sm text-slate-400">
            <li className="flex items-center gap-2"><MapPin className="h-4 w-4 text-gold-400" /> {t.footerAddress}</li>
            <li className="flex items-center gap-2"><Phone className="h-4 w-4 text-gold-400" /> 02-888-9999</li>
            <li className="flex items-center gap-2"><Mail className="h-4 w-4 text-gold-400" /> reservation@bfhotel.com</li>
            <li className="flex items-center gap-2"><Clock className="h-4 w-4 text-gold-400" /> {t.footerHours}</li>
          </ul>
        </div>
      </div>
      <div className="border-t border-white/10 py-5 text-center text-xs text-slate-500">
        © 2026 BFhotel Management System · Next.js 15 · Spring Boot 4 · Rust Tauri v2 · Flyway
      </div>
    </footer>
  );
}
