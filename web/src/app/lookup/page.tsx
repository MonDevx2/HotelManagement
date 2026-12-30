'use client';

import { useState } from 'react';
import { Search, AlertCircle, CheckCircle2, Clock } from 'lucide-react';
import { lookupReservation, formatTHB } from '@/lib/api';

const STATUS_LABEL: Record<string, string> = {
  PENDING: 'รอการยืนยัน',
  CONFIRMED: 'ยืนยันแล้ว',
  CHECKED_IN: 'กำลังเข้าพัก',
  CHECKED_OUT: 'เช็คเอาท์แล้ว',
  CANCELLED: 'ยกเลิกแล้ว',
};

export default function LookupPage() {
  const [code, setCode] = useState('GA-202601');
  const [phone, setPhone] = useState('');
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState('');
  const [data, setData] = useState<any>(null);

  async function handleSearch(e: React.FormEvent) {
    e.preventDefault();
    setError('');
    setData(null);
    setLoading(true);
    try {
      const res = await lookupReservation(code.trim(), phone.trim() || undefined);
      setData(res);
    } catch (err: any) {
      setError(err.message || 'ไม่พบรหัสการจอง');
    } finally {
      setLoading(false);
    }
  }

  return (
    <div className="mx-auto max-w-3xl px-4 py-14 sm:px-6">
      <div className="mb-8 text-center">
        <p className="text-xs font-bold uppercase tracking-[0.2em] text-gold-500">MANAGE BOOKING</p>
        <h1 className="mt-1 text-3xl font-bold text-navy-900">ตรวจสอบสถานะการจอง</h1>
        <p className="mt-2 text-sm text-slate-600">กรอกรหัสการจอง (เช่น GA-202601) เพื่อตรวจสอบรายละเอียดห้องพักและยอดชำระ</p>
      </div>

      <form onSubmit={handleSearch} className="grid gap-4 rounded-2xl border border-slate-200 bg-white p-6 shadow-sm sm:grid-cols-3 sm:items-end">
        <div>
          <label className="mb-1 block text-xs font-semibold text-slate-600">รหัสการจอง *</label>
          <input required value={code} onChange={(e) => setCode(e.target.value)} placeholder="GA-XXXXXX"
            className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm uppercase" />
        </div>
        <div>
          <label className="mb-1 block text-xs font-semibold text-slate-600">เบอร์โทรศัพท์ (ไม่บังคับ)</label>
          <input value={phone} onChange={(e) => setPhone(e.target.value)} placeholder="089-123-4567"
            className="w-full rounded-xl border border-slate-200 px-3 py-2.5 text-sm" />
        </div>
        <button type="submit" disabled={loading}
          className="flex h-[42px] items-center justify-center gap-2 rounded-xl bg-navy-900 px-5 text-sm font-semibold text-gold-400 hover:bg-navy-800">
          <Search className="h-4 w-4" /> {loading ? 'กำลังค้นหา...' : 'ค้นหา'}
        </button>
      </form>

      {error && (
        <div className="mt-6 flex items-center gap-2 rounded-xl bg-rose-50 px-4 py-3 text-sm text-rose-700">
          <AlertCircle className="h-4 w-4" /> {error}
        </div>
      )}

      {data && (
        <div className="mt-8 rounded-2xl border border-slate-200 bg-white p-7 shadow-sm">
          <div className="flex flex-wrap items-center justify-between gap-3 border-b border-slate-100 pb-4">
            <div>
              <div className="text-xs text-slate-400">รหัสการจอง</div>
              <div className="text-2xl font-bold text-navy-900">{data.reservation.confirmationCode}</div>
            </div>
            <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-3.5 py-1.5 text-xs font-semibold text-emerald-700">
              {data.reservation.status === 'PENDING' ? <Clock className="h-3.5 w-3.5" /> : <CheckCircle2 className="h-3.5 w-3.5" />}
              {STATUS_LABEL[data.reservation.status] || data.reservation.status}
            </span>
          </div>

          <div className="mt-5 grid gap-3 text-sm sm:grid-cols-2">
            <div><span className="text-slate-400">ผู้เข้าพัก:</span> <span className="font-semibold">{data.reservation.guest.firstName} {data.reservation.guest.lastName}</span></div>
            <div><span className="text-slate-400">เบอร์โทร:</span> <span className="font-semibold">{data.reservation.guest.phone}</span></div>
            <div><span className="text-slate-400">ประเภทห้อง:</span> <span className="font-semibold">{data.reservation.roomType.name}</span></div>
            <div><span className="text-slate-400">หมายเลขห้อง:</span> <span className="font-semibold">{data.reservation.room ? data.reservation.room.roomNumber : 'รอจัดสรร'}</span></div>
            <div><span className="text-slate-400">เช็คอิน:</span> <span className="font-semibold">{data.reservation.checkInDate}</span></div>
            <div><span className="text-slate-400">เช็คเอาท์:</span> <span className="font-semibold">{data.reservation.checkOutDate} ({data.reservation.nights} คืน)</span></div>
          </div>

          <div className="mt-6 space-y-2 rounded-xl bg-slate-50 p-4 text-sm">
            <div className="flex justify-between"><span>ยอดรวมทั้งสิ้น (รวม VAT 7%)</span><span className="font-bold">{formatTHB(data.reservation.totalAmount)}</span></div>
            <div className="flex justify-between text-emerald-700"><span>ชำระแล้ว</span><span className="font-semibold">{formatTHB(data.reservation.paidAmount)}</span></div>
            <div className="flex justify-between border-t pt-2 text-rose-600"><span>ยอดคงค้างชำระ</span><span className="font-bold">{formatTHB(data.balanceDue)}</span></div>
          </div>
        </div>
      )}
    </div>
  );
}
