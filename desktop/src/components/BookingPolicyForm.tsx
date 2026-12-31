import React, { useEffect, useState } from 'react';
import { apiRequest } from '../lib/bridge';

const FIELDS: { key: string; label: string; unit: string; min: number; max: number }[] = [
  { key: 'depositPercent', label: 'มัดจำของการจองผ่านเว็บ (0 = ไม่เก็บ)', unit: '%', min: 0, max: 100 },
  { key: 'holdHours', label: 'กันห้องรอมัดจำ', unit: 'ชั่วโมง', min: 1, max: 168 },
  { key: 'freeCancelDays', label: 'ยกเลิกฟรีก่อนเข้าพักอย่างน้อย', unit: 'วัน', min: 0, max: 90 },
  { key: 'lateCancelFeePercent', label: 'ยกเลิกช้ากว่านั้นหัก', unit: '% ของยอดจอง', min: 0, max: 100 },
  { key: 'noShowFeePercent', label: 'ไม่มาเข้าพักหัก', unit: '% ของยอดจอง', min: 0, max: 100 },
  { key: 'frontDeskSlipLimit', label: 'สลิปที่ผู้จัดการต้องอนุมัติ ตั้งแต่ (0 = ไม่จำกัด)', unit: 'บาท', min: 0, max: 9999999 },
];

export default function BookingPolicyForm({ notify }: { notify: (msg: string) => void }) {
  const [form, setForm] = useState<Record<string, string> | null>(null);

  useEffect(() => {
    apiRequest('GET', '/api/v1/booking-policy/staff')
      .then((p) => setForm(Object.fromEntries(FIELDS.map((f) => [f.key, String(p[f.key])]))))
      .catch((e) => notify(e.message));
  }, [notify]);

  async function save(e: React.FormEvent) {
    e.preventDefault();
    if (!form) return;
    try {
      await apiRequest('PUT', '/api/v1/booking-policy', Object.fromEntries(FIELDS.map((f) => [f.key, Number(form[f.key])])));
      notify('บันทึกเงื่อนไขแล้ว');
    } catch (err: any) {
      notify(err.message);
    }
  }

  if (!form) return null;
  return (
    <form onSubmit={save} className="max-w-xl space-y-4 rounded-2xl border bg-white p-6 shadow-sm">
      <div>
        <h3 className="text-sm font-bold text-navy-900">มัดจำ การยกเลิก และการอนุมัติสลิป</h3>
        <p className="mt-1 text-xs text-slate-500">ใช้กับการจองที่สร้างหลังจากนี้ การจองเดิมยังใช้เงื่อนไขตอนที่จอง ค่าธรรมเนียมจะหักไม่เกินเงินที่ลูกค้าจ่ายไว้</p>
      </div>
      {FIELDS.map((f) => (
        <label key={f.key} className="flex items-center justify-between gap-4 text-xs font-semibold text-slate-600">
          {f.label}
          <span className="flex shrink-0 items-center gap-2 font-normal">
            <input required type="number" min={f.min} max={f.max} value={form[f.key]} onChange={(e) => setForm({ ...form, [f.key]: e.target.value })}
              className="w-28 rounded-xl border px-3 py-2 text-right text-sm" />
            <span className="w-24">{f.unit}</span>
          </span>
        </label>
      ))}
      <button type="submit" className="rounded-xl bg-navy-900 px-5 py-2.5 text-xs font-bold text-gold-400 hover:bg-navy-800">บันทึกเงื่อนไข</button>
    </form>
  );
}
