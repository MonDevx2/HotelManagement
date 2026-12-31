'use client';

import { useState } from 'react';
import { useRouter } from 'next/navigation';
import { Calendar, Users, Search } from 'lucide-react';
import { T, useLang } from '@/lib/i18n';

function todayPlus(days: number): string {
  const d = new Date();
  d.setDate(d.getDate() + days);
  return d.toLocaleDateString('en-CA');
}

export default function SearchBar() {
  const router = useRouter();
  const { lang } = useLang();
  const t = T[lang];
  const [checkIn, setCheckIn] = useState(todayPlus(0));
  const [checkOut, setCheckOut] = useState(todayPlus(2));
  const [guests, setGuests] = useState(2);

  function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    router.push(`/book?checkIn=${checkIn}&checkOut=${checkOut}&guests=${guests}`);
  }

  return (
    <form
      onSubmit={handleSubmit}
      className="mx-auto -mt-14 grid max-w-5xl grid-cols-1 gap-4 rounded-3xl border border-gold-400/25 bg-white/95 p-6 shadow-[0_24px_60px_-20px_rgba(11,19,36,0.28)] ring-1 ring-white backdrop-blur md:grid-cols-4 md:items-end"
    >
      <div>
        <label className="mb-1.5 flex items-center gap-1.5 text-xs font-semibold text-slate-600">
          <Calendar className="h-3.5 w-3.5 text-gold-500" /> {t.checkIn}
        </label>
        <input
          type="date"
          value={checkIn}
          onChange={(e) => setCheckIn(e.target.value)}
          required
          className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm outline-none focus:border-gold-400"
        />
      </div>

      <div>
        <label className="mb-1.5 flex items-center gap-1.5 text-xs font-semibold text-slate-600">
          <Calendar className="h-3.5 w-3.5 text-gold-500" /> {t.checkOut}
        </label>
        <input
          type="date"
          value={checkOut}
          min={checkIn}
          onChange={(e) => setCheckOut(e.target.value)}
          required
          className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm outline-none focus:border-gold-400"
        />
      </div>

      <div>
        <label className="mb-1.5 flex items-center gap-1.5 text-xs font-semibold text-slate-600">
          <Users className="h-3.5 w-3.5 text-gold-500" /> {t.guests}
        </label>
        <select
          value={guests}
          onChange={(e) => setGuests(Number(e.target.value))}
          className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm outline-none focus:border-gold-400"
        >
          {[1, 2, 3, 4, 5, 6].map((n) => (
            <option key={n} value={n}>{n} {t.guestUnit}</option>
          ))}
        </select>
      </div>

      <button
        type="submit"
        className="flex h-[42px] items-center justify-center gap-2 rounded-xl bg-navy-900 px-6 text-sm font-bold text-gold-400 transition hover:bg-navy-800"
      >
        <Search className="h-4 w-4" /> {t.searchRooms}
      </button>
    </form>
  );
}
