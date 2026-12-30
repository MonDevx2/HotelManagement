import Link from 'next/link';
import { Maximize2, Users, BedDouble, Check } from 'lucide-react';
import { fetchRoomTypes, formatTHB, parseAmenities } from '@/lib/api';

export default async function RoomsPage() {
  const roomTypes = await fetchRoomTypes();

  return (
    <div className="mx-auto max-w-7xl px-4 py-14 sm:px-6 lg:px-8">
      <div className="mb-10">
        <p className="text-xs font-bold uppercase tracking-[0.2em] text-gold-500">OUR ROOMS</p>
        <h1 className="mt-1 text-3xl font-bold text-navy-900">ห้องพักและห้องสวีททั้งหมด</h1>
        <p className="mt-2 text-sm text-slate-600">เลือกห้องพักที่เหมาะกับสไตล์การพักผ่อนของคุณ ราคาไม่รวมภาษีมูลค่าเพิ่ม 7%</p>
      </div>

      <div className="space-y-8">
        {roomTypes.map((rt) => (
          <div key={rt.id} className="grid overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm md:grid-cols-12">
            <div className="md:col-span-5">
              <img src={rt.imageUrl} alt={rt.name} className="h-64 w-full object-cover md:h-full" />
            </div>
            <div className="flex flex-col justify-between p-7 md:col-span-7">
              <div>
                <div className="flex items-center justify-between gap-2">
                  <span className="text-xs font-semibold uppercase tracking-wider text-gold-600">{rt.nameEn}</span>
                  <span className="rounded-full bg-slate-100 px-3 py-0.5 text-xs font-semibold text-slate-600">{rt.code}</span>
                </div>
                <h2 className="mt-1 text-2xl font-bold text-navy-900">{rt.name}</h2>
                <p className="mt-2 text-sm leading-relaxed text-slate-600">{rt.description}</p>

                <div className="mt-4 flex flex-wrap gap-4 text-sm text-slate-600">
                  <span className="flex items-center gap-1.5"><Maximize2 className="h-4 w-4 text-gold-500" /> {rt.sizeSqm} ตร.ม.</span>
                  <span className="flex items-center gap-1.5"><Users className="h-4 w-4 text-gold-500" /> ผู้ใหญ่ {rt.maxAdults} · เด็ก {rt.maxChildren}</span>
                  <span className="flex items-center gap-1.5"><BedDouble className="h-4 w-4 text-gold-500" /> {rt.bedType}</span>
                </div>

                <div className="mt-4 grid grid-cols-2 gap-2 sm:grid-cols-3">
                  {parseAmenities(rt.amenitiesJson).map((a) => (
                    <div key={a} className="flex items-center gap-1.5 text-xs text-slate-600">
                      <Check className="h-3.5 w-3.5 text-emerald-500" /> {a}
                    </div>
                  ))}
                </div>
              </div>

              <div className="mt-6 flex items-center justify-between border-t border-slate-100 pt-5">
                <div>
                  <div className="text-xs text-slate-400">ราคาเริ่มต้นต่อคืน</div>
                  <div className="text-2xl font-bold text-navy-900">{formatTHB(rt.basePrice)}</div>
                </div>
                <Link
                  href={`/book?roomTypeId=${rt.id}`}
                  className="rounded-full bg-navy-900 px-6 py-2.5 text-sm font-semibold text-gold-400 transition hover:bg-navy-800"
                >
                  เลือกห้องนี้
                </Link>
              </div>
            </div>
          </div>
        ))}
      </div>
    </div>
  );
}
