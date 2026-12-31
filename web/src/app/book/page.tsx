'use client';

import Link from 'next/link';
import { Suspense, useEffect, useState } from 'react';
import { useSearchParams } from 'next/navigation';
import {
  CheckCircle2,
  Calendar,
  Users,
  Loader2,
  AlertCircle,
  Printer,
  ShieldCheck,
  Tag,
  TrendingUp,
} from 'lucide-react';
import {
  fetchBookingPolicy,
  fetchRoomTypes,
  checkAvailability,
  fetchPricingQuote,
  createPublicBooking,
  formatTHB,
  AvailabilityItem,
  BookingPolicy,
  PricingQuote,
  RoomType,
} from '@/lib/api';
import { T, useLang } from '@/lib/i18n';
import CancellationTerms from '@/components/CancellationTerms';
import PaymentOptions from '@/components/PaymentOptions';

function todayPlus(days: number): string {
  const d = new Date();
  d.setDate(d.getDate() + days);
  // Local date, not UTC: before 07:00 in Thailand the UTC date is still yesterday
  return d.toLocaleDateString('en-CA');
}

function BookingContent() {
  const params = useSearchParams();
  const { lang } = useLang();
  const t = T[lang];

  const [roomTypes, setRoomTypes] = useState<RoomType[]>([]);
  const [roomTypeId, setRoomTypeId] = useState<number>(Number(params.get('roomTypeId')) || 1);
  const [checkIn, setCheckIn] = useState(params.get('checkIn') || todayPlus(10));
  const [checkOut, setCheckOut] = useState(params.get('checkOut') || todayPlus(12));
  const [adults, setAdults] = useState(Number(params.get('guests')) || 2);
  const [children, setChildren] = useState(0);

  const [availability, setAvailability] = useState<Record<number, AvailabilityItem>>({});
  const [availLoading, setAvailLoading] = useState(false);
  const [availChecked, setAvailChecked] = useState(false);

  const [promoInput, setPromoInput] = useState('');
  const [appliedPromo, setAppliedPromo] = useState('');
  const [quote, setQuote] = useState<PricingQuote | null>(null);
  const [quoteLoading, setQuoteLoading] = useState(false);

  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [phone, setPhone] = useState('');
  const [email, setEmail] = useState('');
  const [idNumber, setIdNumber] = useState('');
  const [specialRequests, setSpecialRequests] = useState('');

  const [policy, setPolicy] = useState<BookingPolicy | null>(null);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState('');
  const [confirmation, setConfirmation] = useState<any>(null);

  useEffect(() => {
    fetchRoomTypes().then((list) => {
      setRoomTypes(list);
      if (list.length > 0 && !params.get('roomTypeId')) {
        setRoomTypeId(list[0].id);
      }
    });
  }, [params]);

  useEffect(() => { fetchBookingPolicy().then(setPolicy); }, []);

  // Live availability check whenever dates or guests change
  useEffect(() => {
    if (!checkIn || !checkOut || checkOut <= checkIn) {
      setAvailability({});
      setAvailChecked(false);
      return;
    }
    let cancelled = false;
    setAvailLoading(true);
    checkAvailability(checkIn, checkOut, Math.max(1, adults + children))
      .then((items) => {
        if (cancelled) return;
        const map: Record<number, AvailabilityItem> = {};
        items.forEach((it) => { map[it.roomType.id] = it; });
        setAvailability(map);
        setAvailChecked(true);
      })
      .catch(() => {
        if (cancelled) return;
        setAvailability({});
        setAvailChecked(false);
      })
      .finally(() => {
        if (!cancelled) setAvailLoading(false);
      });
    return () => { cancelled = true; };
  }, [checkIn, checkOut, adults, children]);

  // Dynamic pricing quote (seasonal rates + promo code)
  useEffect(() => {
    if (!roomTypeId || !checkIn || !checkOut || checkOut <= checkIn) {
      setQuote(null);
      return;
    }
    let cancelled = false;
    setQuoteLoading(true);
    fetchPricingQuote(roomTypeId, checkIn, checkOut, appliedPromo || undefined)
      .then((q) => { if (!cancelled) setQuote(q); })
      .catch(() => { if (!cancelled) setQuote(null); })
      .finally(() => { if (!cancelled) setQuoteLoading(false); });
    return () => { cancelled = true; };
  }, [roomTypeId, checkIn, checkOut, appliedPromo]);

  const selectedRoom = roomTypes.find((r) => r.id === roomTypeId) || roomTypes[0];
  const selectedAvail = selectedRoom ? availability[selectedRoom.id] : undefined;
  const isSoldOut = availChecked && (!selectedAvail || selectedAvail.availableRooms <= 0);
  const dateInvalid = !checkIn || !checkOut || checkOut <= checkIn;

  const nights = quote?.nights ?? selectedAvail?.nights ?? Math.max(
    1,
    Math.round((new Date(checkOut).getTime() - new Date(checkIn).getTime()) / (1000 * 60 * 60 * 24)) || 1
  );
  const avgNightly = quote?.averageNightlyRate ?? selectedRoom?.basePrice ?? 0;
  const baseSubtotal = quote?.baseSubtotal ?? (selectedRoom ? selectedRoom.basePrice * nights : 0);
  const seasonalAdj = quote?.seasonalAdjustment ?? 0;
  const roomSubtotal = quote?.roomSubtotal ?? baseSubtotal;
  const discount = quote?.discountAmount ?? 0;
  const tax = quote?.taxAmount ?? Math.round((roomSubtotal - discount) * 0.07 * 100) / 100;
  const total = quote?.totalAmount ?? (roomSubtotal - discount + tax);

  const deposit = policy ? Math.min(total, Math.ceil(Math.round(total * policy.depositPercent) / 100)) : 0;
  let freeCancelUntil = '';
  if (policy && checkIn) {
    const day = new Date(`${checkIn}T12:00:00Z`);
    day.setUTCDate(day.getUTCDate() - policy.freeCancelDays);
    freeCancelUntil = day.toISOString().slice(0, 10);
  }

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (dateInvalid) {
      setError(lang === 'th' ? 'วันที่เช็คเอาท์ต้องมากกว่าวันที่เช็คอิน' : 'Check-out date must be after check-in date.');
      return;
    }
    if (isSoldOut) {
      setError(t.soldOutBtn);
      return;
    }
    setError('');
    setSubmitting(true);
    try {
      const result = await createPublicBooking({
        roomTypeId: selectedRoom ? selectedRoom.id : roomTypeId,
        checkInDate: checkIn,
        checkOutDate: checkOut,
        adults,
        children,
        firstName,
        lastName,
        email,
        phone,
        idNumber,
        nationality: lang === 'en' ? 'International' : 'Thai',
        specialRequests,
        promoCode: quote?.promoCode || undefined,
      });
      setConfirmation(result);
    } catch (err: any) {
      setError(err.message || 'API error');
    } finally {
      setSubmitting(false);
    }
  }

  if (confirmation) {
    return (
      <div className="mx-auto max-w-3xl px-4 py-12">
        <div className="rounded-3xl border border-emerald-200 bg-white p-8 text-center shadow-xl">
          <CheckCircle2 className="mx-auto h-14 w-14 text-emerald-500" />
          <h1 className="mt-3 text-2xl font-bold text-navy-900">{Number(confirmation.depositDue) > 0 ? t.heldSuccess : t.bookedSuccess}</h1>
          <p className="mt-1 text-sm text-slate-600">{t.bookedHint}</p>

          <div className="my-6 rounded-2xl bg-gradient-to-r from-navy-950 via-navy-900 to-navy-800 py-5 text-white">
            <div className="text-[11px] uppercase tracking-[0.25em] text-slate-300">Confirmation Code</div>
            <div className="mt-1 text-3xl font-extrabold tracking-widest text-gold-400">
              {confirmation.confirmationCode}
            </div>
          </div>

          <div className="space-y-2 rounded-2xl bg-slate-50 p-5 text-left text-sm">
            <div className="flex justify-between"><span className="text-slate-500">{lang === 'th' ? 'ผู้เข้าพัก' : 'Guest'}:</span><span className="font-semibold">{confirmation.guest?.firstName} {confirmation.guest?.lastName}</span></div>
            <div className="flex justify-between"><span className="text-slate-500">{t.roomType}:</span><span className="font-semibold">{lang === 'en' ? confirmation.roomType?.nameEn : confirmation.roomType?.name}</span></div>
            <div className="flex justify-between"><span className="text-slate-500">{lang === 'th' ? 'วันที่เข้าพัก' : 'Stay Dates'}:</span><span className="font-semibold">{confirmation.checkInDate} → {confirmation.checkOutDate} ({confirmation.nights} {t.nightUnit})</span></div>
            <div className="flex justify-between"><span className="text-slate-500">{t.roomNo}:</span><span className="font-semibold">{confirmation.room ? confirmation.room.roomNumber : t.pendingAssign}</span></div>
            {confirmation.promoCode && Number(confirmation.discountAmount) > 0 && (
              <div className="flex justify-between text-emerald-700"><span>{t.discount} ({confirmation.promoCode}):</span><span className="font-semibold">-{formatTHB(confirmation.discountAmount)}</span></div>
            )}
            <div className="flex justify-between border-t pt-2 text-base"><span className="font-bold">{t.netTotal}:</span><span className="font-extrabold text-navy-900">{formatTHB(confirmation.totalAmount)}</span></div>
          </div>

          <div className="mt-4">
            <CancellationTerms
              freeCancelUntil={confirmation.freeCancelUntil}
              lateCancelFeePercent={confirmation.lateCancelFeePercent}
              noShowFeePercent={confirmation.noShowFeePercent}
            />
          </div>

          <PaymentOptions
            confirmationCode={confirmation.confirmationCode}
            balanceDue={Number(confirmation.totalAmount)}
            depositDue={Number(confirmation.depositDue)}
            depositDueAt={confirmation.depositDueAt}
          />

          <p className="mt-4 text-sm print:hidden">
            <Link href={`/lookup?code=${confirmation.confirmationCode}`} className="font-semibold text-navy-900 underline">{t.ociAfterBooking}</Link>
          </p>

          <button
            onClick={() => window.print()}
            className="mt-6 inline-flex items-center gap-2 rounded-full bg-navy-900 px-6 py-2.5 text-sm font-bold text-gold-400 print:hidden"
          >
            <Printer className="h-4 w-4" /> {t.printConfirm}
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-6xl px-4 py-12 sm:px-6 lg:px-8">
      <div className="mb-8">
        <p className="text-xs font-bold uppercase tracking-[0.2em] text-gold-500">{t.bookTag}</p>
        <h1 className="mt-1 text-3xl font-bold text-navy-900">{t.bookTitle}</h1>
      </div>

      <div className="grid gap-8 lg:grid-cols-12">
        <form onSubmit={handleSubmit} className="space-y-6 rounded-3xl border border-slate-200 bg-white p-7 shadow-sm lg:col-span-8">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-lg font-bold text-navy-900">{t.step1}</h2>
            {availLoading ? (
              <span className="inline-flex items-center gap-1.5 rounded-full bg-slate-100 px-3 py-1 text-xs text-slate-600">
                <Loader2 className="h-3.5 w-3.5 animate-spin" /> {lang === 'th' ? 'กำลังตรวจสอบห้องว่าง...' : 'Checking availability...'}
              </span>
            ) : availChecked ? (
              <span className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-semibold ${
                isSoldOut ? 'bg-rose-50 text-rose-700' : 'bg-emerald-50 text-emerald-700'
              }`}>
                {isSoldOut ? <AlertCircle className="h-3.5 w-3.5" /> : <ShieldCheck className="h-3.5 w-3.5" />}
                {isSoldOut
                  ? t.soldOutBtn
                  : lang === 'th'
                    ? `เช็คสดแล้ว: ว่าง ${selectedAvail?.availableRooms} ห้อง`
                    : `Live check: ${selectedAvail?.availableRooms} rooms left`}
              </span>
            ) : null}
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div className="sm:col-span-2">
              <label className="mb-1 block text-xs font-semibold text-slate-600">{t.roomType}</label>
              <select
                value={roomTypeId}
                onChange={(e) => setRoomTypeId(Number(e.target.value))}
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm outline-none focus:border-gold-400"
              >
                {roomTypes.map((rt) => {
                  const av = availability[rt.id];
                  const tag = availChecked
                    ? av && av.availableRooms > 0
                      ? lang === 'th' ? ` — ว่าง ${av.availableRooms} ห้อง` : ` — ${av.availableRooms} left`
                      : lang === 'th' ? ' — เต็มแล้ว' : ' — Sold out'
                    : '';
                  return (
                    <option key={rt.id} value={rt.id}>
                      {lang === 'en' ? rt.nameEn : rt.name} ({rt.code}) — {formatTHB(rt.basePrice)} / {lang === 'en' ? 'night' : 'คืน'}{tag}
                    </option>
                  );
                })}
              </select>
            </div>
            <div>
              <label className="mb-1 flex items-center gap-1 text-xs font-semibold text-slate-600">
                <Calendar className="h-3.5 w-3.5 text-gold-500" /> {t.checkIn}
              </label>
              <input type="date" value={checkIn} min={todayPlus(0)} onChange={(e) => setCheckIn(e.target.value)} required
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div>
              <label className="mb-1 flex items-center gap-1 text-xs font-semibold text-slate-600">
                <Calendar className="h-3.5 w-3.5 text-gold-500" /> {t.checkOut}
              </label>
              <input type="date" value={checkOut} min={checkIn} onChange={(e) => setCheckOut(e.target.value)} required
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div>
              <label className="mb-1 flex items-center gap-1 text-xs font-semibold text-slate-600">
                <Users className="h-3.5 w-3.5 text-gold-500" /> {t.adults}
              </label>
              <input type="number" min={1} max={6} value={adults} onChange={(e) => setAdults(Number(e.target.value))}
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-slate-600">{t.children}</label>
              <input type="number" min={0} max={4} value={children} onChange={(e) => setChildren(Number(e.target.value))}
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>

            {/* Promo code input */}
            <div className="sm:col-span-2">
              <label className="mb-1 flex items-center gap-1 text-xs font-semibold text-slate-600">
                <Tag className="h-3.5 w-3.5 text-gold-500" /> {t.promoLabel}
              </label>
              <div className="flex gap-2">
                <input
                  value={promoInput}
                  onChange={(e) => setPromoInput(e.target.value.toUpperCase())}
                  placeholder="WELCOME10 / BF500 / LONGSTAY20"
                  className="flex-1 rounded-xl border border-slate-200 px-3 py-2 text-sm uppercase outline-none focus:border-gold-400"
                />
                <button
                  type="button"
                  onClick={() => setAppliedPromo(promoInput.trim())}
                  className="rounded-xl bg-navy-900 px-4 py-2 text-xs font-bold text-gold-400 hover:bg-navy-800"
                >
                  {t.applyPromo}
                </button>
                {appliedPromo && (
                  <button
                    type="button"
                    onClick={() => { setPromoInput(''); setAppliedPromo(''); }}
                    className="rounded-xl border border-slate-200 px-3 py-2 text-xs font-medium text-slate-600 hover:bg-slate-50"
                  >
                    {t.clearPromo}
                  </button>
                )}
              </div>
              {quote?.promoCode && (
                <div className="mt-1.5 text-xs font-semibold text-emerald-700">
                  ✓ {quote.promoCode}: {quote.promoName} (-{formatTHB(quote.discountAmount)})
                </div>
              )}
              {quote?.promoError && (
                <div className="mt-1.5 text-xs font-semibold text-rose-600">✕ {quote.promoError}</div>
              )}
            </div>
          </div>

          <h2 className="border-t border-slate-100 pt-5 text-lg font-bold text-navy-900">{t.step2}</h2>
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-xs font-semibold text-slate-600">{t.firstName}</label>
              <input required value={firstName} onChange={(e) => setFirstName(e.target.value)} placeholder={lang === 'en' ? 'John' : 'สมชาย'}
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-slate-600">{t.lastName}</label>
              <input required value={lastName} onChange={(e) => setLastName(e.target.value)} placeholder={lang === 'en' ? 'Smith' : 'ใจดี'}
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-slate-600">{t.phone}</label>
              <input required value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="081-234-5678"
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-slate-600">{t.email}</label>
              <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="you@example.com"
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div className="sm:col-span-2">
              <label className="mb-1 block text-xs font-semibold text-slate-600">{t.idNumber}</label>
              <input value={idNumber} onChange={(e) => setIdNumber(e.target.value)} placeholder="1-1004-xxxxx-xx-x"
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div className="sm:col-span-2">
              <label className="mb-1 block text-xs font-semibold text-slate-600">{t.specialReq}</label>
              <textarea rows={3} value={specialRequests} onChange={(e) => setSpecialRequests(e.target.value)}
                placeholder={lang === 'en' ? 'High floor, extra pillows, late check-in...' : 'เช่น ขอชั้นสูง เตียงเสริม เช็คอินดึก'}
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
          </div>

          {error && (
            <div className="flex items-center gap-2 rounded-xl bg-rose-50 px-4 py-3 text-sm text-rose-700">
              <AlertCircle className="h-4 w-4 shrink-0" /> {error}
            </div>
          )}

          <button
            type="submit"
            disabled={submitting || isSoldOut || dateInvalid}
            className="flex w-full items-center justify-center gap-2 rounded-xl bg-navy-900 py-3.5 text-sm font-bold text-gold-400 transition hover:bg-navy-800 disabled:cursor-not-allowed disabled:opacity-50"
          >
            {submitting && <Loader2 className="h-4 w-4 animate-spin" />}
            {isSoldOut ? t.soldOutBtn : `${t.confirmBtn} (${formatTHB(total)})`}
          </button>
        </form>

        {/* Summary Card */}
        <aside className="lg:col-span-4">
          <div className="sticky top-24 overflow-hidden rounded-3xl border border-slate-200 bg-white shadow-sm">
            {selectedRoom && (
              <img src={selectedRoom.imageUrl} alt={selectedRoom.name} className="h-44 w-full object-cover" />
            )}
            <div className="p-6">
              <div className="flex items-center justify-between">
                <div className="text-xs font-semibold uppercase tracking-wider text-gold-600">{t.summaryTitle}</div>
                {quoteLoading && <Loader2 className="h-3.5 w-3.5 animate-spin text-slate-400" />}
              </div>
              <h3 className="mt-1 text-lg font-bold text-navy-900">
                {selectedRoom ? (lang === 'en' ? selectedRoom.nameEn : selectedRoom.name) : ''}
              </h3>
              {availChecked && selectedAvail && (
                <div className="mt-2 inline-flex items-center gap-1 rounded-md bg-emerald-50 px-2.5 py-1 text-[11px] font-semibold text-emerald-700">
                  {lang === 'th'
                    ? `เหลือว่าง ${selectedAvail.availableRooms} / ${selectedAvail.totalRooms} ห้อง`
                    : `${selectedAvail.availableRooms} / ${selectedAvail.totalRooms} rooms available`}
                </div>
              )}
              {quote && quote.appliedSeasons && quote.appliedSeasons.length > 0 && (
                <div className="mt-2 flex items-center gap-1 rounded-md bg-amber-50 px-2.5 py-1 text-[11px] font-semibold text-amber-800">
                  <TrendingUp className="h-3.5 w-3.5" /> {quote.appliedSeasons.join(', ')}
                </div>
              )}
              <div className="mt-4 space-y-2.5 border-t border-slate-100 pt-4 text-sm">
                <div className="flex justify-between text-slate-600">
                  <span>{t.nightlyAvg}</span>
                  <span>{formatTHB(avgNightly)}</span>
                </div>
                <div className="flex justify-between text-slate-600">
                  <span>{t.nightsLabel}</span>
                  <span>{nights} {t.nightUnit}</span>
                </div>
                <div className="flex justify-between text-slate-600">
                  <span>{t.roomSubtotal}</span>
                  <span>{formatTHB(roomSubtotal)}</span>
                </div>
                {seasonalAdj > 0 && (
                  <div className="flex justify-between text-xs text-amber-700">
                    <span>{t.seasonalAdj}</span>
                    <span>+{formatTHB(seasonalAdj)}</span>
                  </div>
                )}
                {discount > 0 && (
                  <div className="flex justify-between font-semibold text-emerald-700">
                    <span>{t.discount} ({quote?.promoCode})</span>
                    <span>-{formatTHB(discount)}</span>
                  </div>
                )}
                <div className="flex justify-between text-slate-600">
                  <span>{t.vat}</span>
                  <span>{formatTHB(tax)}</span>
                </div>
                <div className="flex justify-between border-t border-slate-200 pt-3 text-base font-extrabold text-navy-900">
                  <span>{t.netTotal}</span>
                  <span>{formatTHB(total)}</span>
                </div>
                {deposit > 0 && (
                  <div className="flex justify-between font-semibold text-amber-800">
                    <span>{t.depositLabel} ({policy?.depositPercent}%)</span>
                    <span>{formatTHB(deposit)}</span>
                  </div>
                )}
              </div>
              <p className="mt-4 rounded-xl bg-gold-50 p-3 text-xs text-gold-600">
                {deposit > 0 ? t.depositNote.replace('{hours}', String(policy?.holdHours)) : t.payNote}
              </p>
              {policy && !dateInvalid && (
                <div className="mt-3">
                  <CancellationTerms
                    freeCancelUntil={freeCancelUntil}
                    lateCancelFeePercent={policy.lateCancelFeePercent}
                    noShowFeePercent={policy.noShowFeePercent}
                  />
                </div>
              )}
            </div>
          </div>
        </aside>
      </div>
    </div>
  );
}

export default function BookPage() {
  return (
    <Suspense fallback={<div className="p-12 text-center text-sm text-slate-500">Loading...</div>}>
      <BookingContent />
    </Suspense>
  );
}
