'use client';

import { useEffect, useState } from 'react';
import { Search, AlertCircle, CheckCircle2, Clock } from 'lucide-react';
import { lookupReservation, formatTHB } from '@/lib/api';
import { T, useLang } from '@/lib/i18n';
import CancellationTerms from '@/components/CancellationTerms';
import OnlineCheckIn from '@/components/OnlineCheckIn';
import PaymentOptions from '@/components/PaymentOptions';

const STATUS_LABEL_TH: Record<string, string> = {
  PENDING: 'รอการยืนยัน',
  CONFIRMED: 'ยืนยันแล้ว',
  CHECKED_IN: 'กำลังเข้าพัก',
  CHECKED_OUT: 'เช็คเอาท์แล้ว',
  CANCELLED: 'ยกเลิกแล้ว',
  NO_SHOW: 'ไม่ได้เข้าพัก',
};

const REFUND_LABEL: Record<string, { th: string; en: string }> = {
  PENDING: { th: 'กำลังดำเนินการคืนเงิน', en: 'Refund in progress' },
  COMPLETED: { th: 'คืนเงินแล้ว', en: 'Refunded' },
};

export default function LookupPage() {
  const { lang } = useLang();
  const t = T[lang];

  const [code, setCode] = useState('');
  const [phone, setPhone] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [data, setData] = useState<any>(null);

  // Links from the booking page and from the hotel carry the code
  useEffect(() => {
    setCode(new URLSearchParams(window.location.search).get('code') || '');
  }, []);

  async function doLookup() {
    setError('');
    setLoading(true);
    try {
      const res = await lookupReservation(code.trim(), phone.trim());
      setData(res);
    } catch (err: any) {
      setData(null);
      setError(err.message || (lang === 'en' ? 'Reservation not found' : 'ไม่พบรหัสการจอง'));
    } finally {
      setLoading(false);
    }
  }

  async function handleSearch(e: React.FormEvent) {
    e.preventDefault();
    await doLookup();
  }

  return (
    <div className="mx-auto max-w-3xl px-4 py-14 sm:px-6">
      <div className="mb-8 text-center">
        <p className="text-xs font-bold uppercase tracking-[0.2em] text-gold-500">{t.lookupTag}</p>
        <h1 className="mt-1 text-3xl font-bold text-navy-900">{t.lookupTitle}</h1>
        <p className="mt-2 text-sm text-slate-600">{t.lookupDesc}</p>
      </div>

      <form onSubmit={handleSearch} className="grid gap-4 rounded-3xl border border-slate-200 bg-white p-6 shadow-sm sm:grid-cols-3 sm:items-end">
        <div>
          <label className="mb-1 block text-xs font-semibold text-slate-600">{t.lookupCode}</label>
          <input required value={code} onChange={(e) => setCode(e.target.value)} placeholder="BF-XXXXXX"
            className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm uppercase" />
        </div>
        <div>
          <label className="mb-1 block text-xs font-semibold text-slate-600">{t.lookupPhone}</label>
          <input required type="tel" value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="084-456-7890"
            className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
        </div>
        <button type="submit" disabled={loading}
          className="flex h-[42px] items-center justify-center gap-2 rounded-xl bg-navy-900 px-5 text-sm font-bold text-gold-400 hover:bg-navy-800">
          <Search className="h-4 w-4" /> {loading ? t.searching : t.searchBtn}
        </button>
      </form>

      {error && (
        <div className="mt-6 flex items-center gap-2 rounded-xl bg-rose-50 px-4 py-3 text-sm text-rose-700">
          <AlertCircle className="h-4 w-4" /> {error}
        </div>
      )}

      {data && (
        <div className="mt-8 rounded-3xl border border-slate-200 bg-white p-7 shadow-sm">
          <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 pb-4">
            <div>
              <div className="text-xs text-slate-400">{lang === 'en' ? 'Confirmation Code' : 'รหัสการจอง'}</div>
              <div className="text-2xl font-extrabold text-navy-900">{data.reservation.confirmationCode}</div>
            </div>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-3.5 py-1.5 text-xs font-semibold text-emerald-700">
              {data.reservation.status === 'PENDING' ? <Clock className="h-3.5 w-3.5" /> : <CheckCircle2 className="h-3.5 w-3.5" />}
              {lang === 'en' ? data.reservation.status : (Number(data.reservation.depositDue) > 0 ? 'รอชำระมัดจำ' : STATUS_LABEL_TH[data.reservation.status] || data.reservation.status)}
            </span>
          </div>

          <div className="mt-5 grid gap-3 text-sm sm:grid-cols-2">
            <div><span className="text-slate-400">{lang === 'en' ? 'Guest' : 'ผู้เข้าพัก'}:</span> <span className="font-semibold">{data.reservation.guest.firstName} {data.reservation.guest.lastName}</span></div>
            <div><span className="text-slate-400">{lang === 'en' ? 'Phone' : 'เบอร์โทร'}:</span> <span className="font-semibold">{data.reservation.guest.phone}</span></div>
            <div><span className="text-slate-400">{t.roomType}:</span> <span className="font-semibold">{lang === 'en' ? data.reservation.roomType.nameEn : data.reservation.roomType.name}</span></div>
            <div><span className="text-slate-400">{t.roomNo}:</span> <span className="font-semibold">{data.reservation.room ? data.reservation.room.roomNumber : t.pendingAssign}</span></div>
            <div><span className="text-slate-400">{t.checkIn}:</span> <span className="font-semibold">{data.reservation.checkInDate}</span></div>
            <div><span className="text-slate-400">{t.checkOut}:</span> <span className="font-semibold">{data.reservation.checkOutDate} ({data.reservation.nights} {t.nightUnit})</span></div>
          </div>

          <OnlineCheckIn
            key={data.reservation.confirmationCode}
            code={data.reservation.confirmationCode}
            phone={phone.trim()}
            people={data.reservation.adults + data.reservation.children}
            checkInDate={data.reservation.checkInDate}
            state={data.onlineCheckIn}
            onDone={(onlineCheckIn) => setData({ ...data, onlineCheckIn })}
          />

          <div className="mt-6 space-y-2 rounded-2xl bg-slate-50 p-4 text-sm">
            <div className="flex justify-between"><span>{t.totalAmt}</span><span className="font-bold">{formatTHB(data.reservation.totalAmount)}</span></div>
            <div className="flex justify-between text-emerald-700"><span>{t.paidAmt}</span><span className="font-semibold">{formatTHB(data.reservation.paidAmount)}</span></div>
            <div className="flex justify-between border-t pt-2 text-rose-600"><span>{t.balanceDue}</span><span className="font-bold">{formatTHB(data.balanceDue)}</span></div>
          </div>

          {(data.refunds || []).filter((f: any) => REFUND_LABEL[f.status]).map((f: any, i: number) => (
            <div key={i} className="mt-2 flex justify-between rounded-xl bg-sky-50 px-4 py-2.5 text-sm text-sky-800">
              <span>{REFUND_LABEL[f.status][lang === 'en' ? 'en' : 'th']}</span>
              <span className="font-semibold">{formatTHB(f.amount)}</span>
            </div>
          ))}

          {['PENDING', 'CONFIRMED'].includes(data.reservation.status) && (
            <div className="mt-4">
              <CancellationTerms
                freeCancelUntil={data.reservation.freeCancelUntil}
                lateCancelFeePercent={data.reservation.lateCancelFeePercent}
                noShowFeePercent={data.reservation.noShowFeePercent}
              />
            </div>
          )}

          <PaymentOptions
            confirmationCode={data.reservation.confirmationCode}
            balanceDue={Number(data.balanceDue)}
            depositDue={Number(data.reservation.depositDue)}
            depositDueAt={data.reservation.depositDueAt}
            onUploaded={() => doLookup()}
          />
        </div>
      )}
    </div>
  );
}
