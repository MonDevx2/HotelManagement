'use client';

import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { Sparkles, Menu, X, Globe } from 'lucide-react';
import { useState } from 'react';
import { T, useLang } from '@/lib/i18n';

export default function Navbar() {
  const pathname = usePathname();
  const [open, setOpen] = useState(false);
  const { lang, toggleLang } = useLang();
  const t = T[lang];

  const NAV_ITEMS = [
    { href: '/', label: t.navHome },
    { href: '/rooms', label: t.navRooms },
    { href: '/book', label: t.navBook },
    { href: '/lookup', label: t.navLookup },
  ];

  return (
    <header className="sticky top-0 z-50 border-b border-gold-400/20 bg-navy-900/95 text-white backdrop-blur">
      <div className="mx-auto flex h-16 max-w-7xl items-center justify-between px-4 sm:px-6 lg:px-8">
        <Link href="/" className="flex items-center gap-2.5">
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-gold-400 to-gold-500 text-navy-950 shadow">
            <Sparkles className="h-5 w-5" />
          </div>
          <div>
            <div className="text-sm font-bold tracking-wider text-gold-400">BFHOTEL</div>
            <div className="text-[10px] tracking-[0.2em] text-slate-300">BANGKOK</div>
          </div>
        </Link>

        <nav className="hidden items-center gap-5 md:flex">
          {NAV_ITEMS.map((item) => (
            <Link
              key={item.href}
              href={item.href}
              className={`text-sm font-medium transition ${
                pathname === item.href ? 'text-gold-400' : 'text-slate-200 hover:text-white'
              }`}
            >
              {item.label}
            </Link>
          ))}
          <button
            onClick={toggleLang}
            className="inline-flex items-center gap-1.5 rounded-full border border-white/20 bg-white/5 px-3 py-1.5 text-xs font-bold text-slate-100 transition hover:border-gold-400 hover:text-gold-400"
            aria-label="Toggle language"
          >
            <Globe className="h-3.5 w-3.5 text-gold-400" />
            <span>{lang === 'th' ? 'TH | EN' : 'EN | TH'}</span>
          </button>
          <Link
            href="/book"
            className="rounded-full bg-gradient-to-r from-gold-400 to-[#e2be52] px-5 py-2 text-sm font-bold text-navy-950 shadow transition hover:brightness-105"
          >
            {t.navBookNow}
          </Link>
        </nav>

        <div className="flex items-center gap-2 md:hidden">
          <button
            onClick={toggleLang}
            className="inline-flex items-center gap-1 rounded-full border border-white/20 px-2.5 py-1 text-[11px] font-bold text-gold-400"
          >
            <Globe className="h-3 w-3" /> {lang.toUpperCase()}
          </button>
          <button
            onClick={() => setOpen((v) => !v)}
            className="rounded-md p-2 text-slate-200"
            aria-label="Menu"
          >
            {open ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
          </button>
        </div>
      </div>

      {open && (
        <div className="border-t border-white/10 bg-navy-900 px-4 py-3 md:hidden">
          {NAV_ITEMS.map((item) => (
            <Link
              key={item.href}
              href={item.href}
              onClick={() => setOpen(false)}
              className="block py-2 text-sm font-medium text-slate-200 hover:text-gold-400"
            >
              {item.label}
            </Link>
          ))}
        </div>
      )}
    </header>
  );
}
