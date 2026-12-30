'use client';

import Link from 'next/link';
import { usePathname } from 'next/navigation';
import { Sparkles, Menu, X } from 'lucide-react';
import { useState } from 'react';

const NAV_ITEMS = [
  { href: '/', label: 'หน้าแรก' },
  { href: '/rooms', label: 'ห้องพัก' },
  { href: '/book', label: 'จองห้องพัก' },
  { href: '/lookup', label: 'ตรวจสอบการจอง' },
];

export default function Navbar() {
  const pathname = usePathname();
  const [open, setOpen] = useState(false);

  return (
    <header className="sticky top-0 z-50 border-b border-gold-400/20 bg-navy-900/95 text-white backdrop-blur">
      <div className="mx-auto flex h-16 max-w-7xl items-center justify-between px-4 sm:px-6 lg:px-8">
        <Link href="/" className="flex items-center gap-2.5">
          <div className="flex h-9 w-9 items-center justify-center rounded-lg bg-gold-400 text-navy-950">
            <Sparkles className="h-5 w-5" />
          </div>
          <div>
            <div className="text-sm font-bold tracking-wider text-gold-400">GRAND AURORA</div>
            <div className="text-[10px] tracking-[0.2em] text-slate-300">HOTEL BANGKOK</div>
          </div>
        </Link>

        <nav className="hidden items-center gap-6 md:flex">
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
          <Link
            href="/book"
            className="rounded-full bg-gold-400 px-5 py-2 text-sm font-semibold text-navy-950 transition hover:bg-gold-500"
          >
            จองเลย
          </Link>
        </nav>

        <button
          onClick={() => setOpen((v) => !v)}
          className="rounded-md p-2 text-slate-200 md:hidden"
          aria-label="เปิดเมนู"
        >
          {open ? <X className="h-5 w-5" /> : <Menu className="h-5 w-5" />}
        </button>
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
