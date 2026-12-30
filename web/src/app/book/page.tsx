'use client';

import { Suspense, useEffect, useState } from 'react';
import { useSearchParams } from 'next/navigation';
import { CheckCircle2, Calendar, Users, Loader2, AlertCircle, Printer, ShieldCheck } from 'lucide-react';
import {
  fetchRoomTypes,
  checkAvailability,
  createPublicBooking,
  formatTHB,
  AvailabilityItem,
  RoomType,
} from '@/lib/api';

function todayPlus(days: number): string {
  const d = new Date();
  d.setDate(d.getDate() + days);
  return d.toISOString().split('T')[0];
}

function BookingContent() {
  const params = useSearchParams();
  const [roomTypes, setRoomTypes] = useState<RoomType[]>([]);
  const [roomTypeId, setRoomTypeId] = useState<number>(Number(params.get('roomTypeId')) || 1);
  const [checkIn, setCheckIn] = useState(params.get('checkIn') || todayPlus(0));
  const [checkOut, setCheckOut] = useState(params.get('checkOut') || todayPlus(2));
  const [adults, setAdults] = useState(Number(params.get('guests')) || 2);
  const [children, setChildren] = useState(0);

  const [availability, setAvailability] = useState<Record<number, AvailabilityItem>>({});
  const [availLoading, setAvailLoading] = useState(false);
  const [availChecked, setAvailChecked] = useState(false);

  const [firstName, setFirstName] = useState('');
  const [lastName, setLastName] = useState('');
  const [phone, setPhone] = useState('');
  const [email, setEmail] = useState('');
  const [idNumber, setIdNumber] = useState('');
  const [specialRequests, setSpecialRequests] = useState('');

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

  // Live availability check whenever dates or guest count change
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

  const selectedRoom = roomTypes.find((r) => r.id === roomTypeId) || roomTypes[0];
  const selectedAvail = selectedRoom ? availability[selectedRoom.id] : undefined;
  const isSoldOut = availChecked && (!selectedAvail || selectedAvail.availableRooms <= 0);
  const dateInvalid = !checkIn || !checkOut || checkOut <= checkIn;

  const nights = selectedAvail?.nights ?? Math.max(
    1,
    Math.round((new Date(checkOut).getTime() - new Date(checkIn).getTime()) / (1000 * 60 * 60 * 24)) || 1
  );
  const subtotal = selectedAvail?.roomSubtotal ?? (selectedRoom ? selectedRoom.basePrice * nights : 0);
  const tax = selectedAvail?.taxAmount ?? Math.round(subtotal * 0.07 * 100) / 100;
  const total = selectedAvail?.totalEstimate ?? (subtotal + tax);

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault();
    if (dateInvalid) {
      setError('วันที่เช็คเอาท์ต้องมากกว่าวันที่เช็คอิน');
      return;
    }
    if (isSoldOut) {
      setError('ห้องพักประเภทนี้เต็มในช่วงวันที่เลือก กรุณาเลือกห้องประเภทอื่นหรือเปลี่ยนวันเข้าพัก');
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
        nationality: 'Thai',
        specialRequests,
      });
      setConfirmation(result);
    } catch (err: any) {
      setError(err.message || 'ไม่สามารถเชื่อมต่อเซิร์ฟเวอร์ API ได้ กรุณาตรวจสอบว่า Spring Boot 4 API เปิดอยู่');
    } finally {
      setSubmitting(false);
    }
  }

  if (confirmation) {
    return (
      <div className="mx-auto max-w-2xl px-4 py-16">
        <div className="rounded-3xl border border-emerald-200 bg-white p-8 text-center shadow-lg">
          <CheckCircle2 className="mx-auto h-14 w-14 text-emerald-500" />
          <h1 className="mt-4 text-2xl font-bold text-navy-900">จองห้องพักสำเร็จ!</h1>
          <p className="mt-1 text-sm text-slate-600">กรุณาบันทึกรหัสการจองด้านล่างสำหรับใช้เช็คอินที่เคาน์เตอร์ Front Desk</p>

          <div className="my-6 rounded-2xl bg-navy-900 py-5 text-white">
            <div className="text-xs uppercase tracking-widest text-slate-300">Confirmation Code</div>
            <div className="mt-1 text-3xl font-bold tracking-wider text-gold-400">
              {confirmation.confirmationCode}
            </div>
          </div>

          <div className="space-y-2 rounded-xl bg-slate-50 p-5 text-left text-sm">
            <div className="flex justify-between"><span className="text-slate-500">ผู้เข้าพัก:</span><span className="font-semibold">{confirmation.guest?.firstName} {confirmation.guest?.lastName}</span></div>
            <div className="flex justify-between"><span className="text-slate-500">ประเภทห้อง:</span><span className="font-semibold">{confirmation.roomType?.name}</span></div>
            <div className="flex justify-between"><span className="text-slate-500">วันที่เข้าพัก:</span><span className="font-semibold">{confirmation.checkInDate} ถึง {confirmation.checkOutDate} ({confirmation.nights} คืน)</span></div>
            <div className="flex justify-between"><span className="text-slate-500">ห้องที่จัดสรร:</span><span className="font-semibold">{confirmation.room ? `ห้อง ${confirmation.room.roomNumber}` : 'จัดสรรเมื่อเช็คอิน'}</span></div>
            <div className="flex justify-between border-t pt-2 text-base"><span className="font-semibold">ยอดสุทธิรวม VAT 7%:</span><span className="font-bold text-navy-900">{formatTHB(confirmation.totalAmount)}</span></div>
          </div>

          <button
            onClick={() => window.print()}
            className="mt-6 inline-flex items-center gap-2 rounded-full bg-navy-900 px-6 py-2.5 text-sm font-semibold text-gold-400 print:hidden"
          >
            <Printer className="h-4 w-4" /> พิมพ์ใบยืนยันการจอง
          </button>
        </div>
      </div>
    );
  }

  return (
    <div className="mx-auto max-w-6xl px-4 py-12 sm:px-6 lg:px-8">
      <div className="mb-8">
        <p className="text-xs font-bold uppercase tracking-[0.2em] text-gold-500">ONLINE RESERVATION</p>
        <h1 className="mt-1 text-3xl font-bold text-navy-900">จองห้องพักออนไลน์</h1>
      </div>

      <div className="grid gap-8 lg:grid-cols-12">
        <form onSubmit={handleSubmit} className="space-y-6 rounded-2xl border border-slate-200 bg-white p-7 shadow-sm lg:col-span-8">
          <div className="flex flex-wrap items-center justify-between gap-2">
            <h2 className="text-lg font-bold text-navy-900">1. เลือกห้องพักและวันที่เข้าพัก</h2>
            {availLoading ? (
              <span className="inline-flex items-center gap-1.5 rounded-full bg-slate-100 px-3 py-1 text-xs text-slate-600">
                <Loader2 className="h-3.5 w-3.5 animate-spin" /> กำลังตรวจสอบห้องว่าง...
              </span>
            ) : availChecked ? (
              <span className={`inline-flex items-center gap-1.5 rounded-full px-3 py-1 text-xs font-semibold ${
                isSoldOut ? 'bg-rose-50 text-rose-700' : 'bg-emerald-50 text-emerald-700'
              }`}>
                {isSoldOut ? <AlertCircle className="h-3.5 w-3.5" /> : <ShieldCheck className="h-3.5 w-3.5" />}
                {isSoldOut ? 'เต็มแล้วในช่วงวันที่เลือก' : `เช็คสดแล้ว: ว่าง ${selectedAvail?.availableRooms} ห้อง`}
              </span>
            ) : null}
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div className="sm:col-span-2">
              <label className="mb-1 block text-xs font-semibold text-slate-600">ประเภทห้องพัก</label>
              <select
                value={roomTypeId}
                onChange={(e) => setRoomTypeId(Number(e.target.value))}
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm outline-none focus:border-gold-400"
              >
                {roomTypes.map((rt) => {
                  const av = availability[rt.id];
                  const tag = availChecked
                    ? av && av.availableRooms > 0
                      ? ` — ว่าง ${av.availableRooms} ห้อง`
                      : ' — เต็มแล้ว'
                    : '';
                  return (
                    <option key={rt.id} value={rt.id}>
                      {rt.name} ({rt.code}) — {formatTHB(rt.basePrice)} / คืน{tag}
                    </option>
                  );
                })}
              </select>
            </div>
            <div>
              <label className="mb-1 flex items-center gap-1 text-xs font-semibold text-slate-600">
                <Calendar className="h-3.5 w-3.5 text-gold-500" /> วันเช็คอิน
              </label>
              <input type="date" value={checkIn} onChange={(e) => setCheckIn(e.target.value)} required
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div>
              <label className="mb-1 flex items-center gap-1 text-xs font-semibold text-slate-600">
                <Calendar className="h-3.5 w-3.5 text-gold-500" /> วันเช็คเอาท์
              </label>
              <input type="date" value={checkOut} min={checkIn} onChange={(e) => setCheckOut(e.target.value)} required
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div>
              <label className="mb-1 flex items-center gap-1 text-xs font-semibold text-slate-600">
                <Users className="h-3.5 w-3.5 text-gold-500" /> ผู้ใหญ่
              </label>
              <input type="number" min={1} max={6} value={adults} onChange={(e) => setAdults(Number(e.target.value))}
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-slate-600">เด็ก</label>
              <input type="number" min={0} max={4} value={children} onChange={(e) => setChildren(Number(e.target.value))}
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
          </div>

          <h2 className="border-t border-slate-100 pt-5 text-lg font-bold text-navy-900">2. ข้อมูลผู้เข้าพัก</h2>
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-xs font-semibold text-slate-600">ชื่อจริง *</label>
              <input required value={firstName} onChange={(e) => setFirstName(e.target.value)} placeholder="เช่น สมชาย"
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-slate-600">นามสกุล *</label>
              <input required value={lastName} onChange={(e) => setLastName(e.target.value)} placeholder="เช่น ใจดี"
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-slate-600">เบอร์โทรศัพท์ *</label>
              <input required value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="081-234-5678"
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-slate-600">อีเมล</label>
              <input type="email" value={email} onChange={(e) => setEmail(e.target.value)} placeholder="you@example.com"
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div className="sm:col-span-2">
              <label className="mb-1 block text-xs font-semibold text-slate-600">เลขบัตรประชาชน / พาสปอร์ต (ถ้ามี)</label>
              <input value={idNumber} onChange={(e) => setIdNumber(e.target.value)} placeholder="1-1004-xxxxx-xx-x"
                className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
            </div>
            <div className="sm:col-span-2">
              <label className="mb-1 block text-xs font-semibold text-slate-600">คำขอพิเศษ</label>
              <textarea rows={3} value={specialRequests} onChange={(e) => setSpecialRequests(e.target.value)}
                placeholder="เช่น ขอชั้นสูง เตียงเสริม เช็คอินดึก"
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
            className="flex w-full items-center justify-center gap-2 rounded-xl bg-navy-900 py-3.5 text-sm font-semibold text-gold-400 transition hover:bg-navy-800 disabled:cursor-not-allowed disabled:opacity-50"
          >
            {submitting && <Loader2 className="h-4 w-4 animate-spin" />}
            {isSoldOut ? 'ห้องเต็มในช่วงวันที่เลือก' : `ยืนยันการจองห้องพัก (${formatTHB(total)})`}
          </button>
        </form>

        {/* Summary Card */}
        <aside className="lg:col-span-4">
          <div className="sticky top-24 overflow-hidden rounded-2xl border border-slate-200 bg-white shadow-sm">
            {selectedRoom && (
              <img src={selectedRoom.imageUrl} alt={selectedRoom.name} className="h-44 w-full object-cover" />
            )}
            <div className="p-6">
              <div className="text-xs font-semibold uppercase tracking-wider text-gold-600">สรุปค่าใช้จ่าย</div>
              <h3 className="mt-1 text-lg font-bold text-navy-900">{selectedRoom?.name}</h3>
              {availChecked && selectedAvail && (
                <div className="mt-2 inline-flex items-center gap-1 rounded-md bg-emerald-50 px-2.5 py-1 text-[11px] font-semibold text-emerald-700">
                  เหลือว่าง {selectedAvail.availableRooms} / {selectedAvail.totalRooms} ห้อง
                </div>
              )}
              <div className="mt-4 space-y-2.5 border-t border-slate-100 pt-4 text-sm">
                <div className="flex justify-between text-slate-600">
                  <span>ราคาต่อคืน</span>
                  <span>{formatTHB(selectedRoom?.basePrice || 0)}</span>
                </div>
                <div className="flex justify-between text-slate-600">
                  <span>จำนวนคืน</span>
                  <span>{nights} คืน</span>
                </div>
                <div className="flex justify-between text-slate-600">
                  <span>ค่าห้องพักรวม</span>
                  <span>{formatTHB(subtotal)}</span>
                </div>
                <div className="flex justify-between text-slate-600">
                  <span>ภาษีมูลค่าเพิ่ม 7%</span>
                  <span>{formatTHB(tax)}</span>
                </div>
                <div className="flex justify-between border-t border-slate-200 pt-3 text-base font-bold text-navy-900">
                  <span>ยอดสุทธิ</span>
                  <span>{formatTHB(total)}</span>
                </div>
              </div>
              <p className="mt-4 rounded-xl bg-gold-50 p-3 text-xs text-gold-600">
                ชำระเงินได้ที่เคาน์เตอร์ Front Desk ในวันเช็คอิน (เงินสด / บัตรเครดิต / พร้อมเพย์)
              </p>
            </div>
          </div>
        </aside>
      </div>
    </div>
  );
}

export default function BookPage() {
  return (
    <Suspense fallback={<div className="p-12 text-center text-sm text-slate-500">กำลังโหลด...</div>}>
      <BookingContent />
    </Suspense>
  );
}
