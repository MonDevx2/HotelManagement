import React, { useEffect, useState } from 'react';
import { Plus, X, XCircle } from 'lucide-react';
import { apiRequest } from '../lib/bridge';

const THAI = 'THA';
const INPUT = 'mt-1 w-full rounded-xl border border-slate-200 bg-white px-3 py-2 text-xs font-normal text-slate-800';
const LABEL = 'text-[11px] font-semibold text-slate-500';
const EMPTY = { firstName: '', middleName: '', lastName: '', gender: '', nationality: THAI, idNumber: '', birthDate: '', phone: '' };

/** Everyone who sleeps in the room. The guest may have filled it in on the website already. */
export default function StayGuestsModal({ booking, onClose, onDone, notify }: {
  booking: any;
  onClose: () => void;
  onDone: () => void;
  notify: (msg: string) => void;
}) {
  const people = booking.adults + booking.children;
  const [guests, setGuests] = useState<any[] | null>(null);
  const [nationalities, setNationalities] = useState<{ code: string; nameTh: string }[]>([]);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    Promise.all([apiRequest('GET', `/api/v1/reservations/${booking.id}/guests`), apiRequest('GET', '/api/v1/nationalities')])
      .then(([saved, countries]) => {
        setNationalities(countries);
        const { firstName, lastName, phone, nationality } = booking.guest;
        setGuests(saved.length ? saved : [{ ...EMPTY, firstName, lastName, phone, nationality: nationality === 'Thai' ? THAI : '' }]);
      })
      .catch((e) => setError(e.message));
  }, [booking]);

  function change(index: number, patch: any) {
    setGuests((all) => all!.map((g, i) => (i === index ? { ...g, ...patch } : g)));
  }

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      await apiRequest('PUT', `/api/v1/reservations/${booking.id}/guests`, {
        guests: guests!.map(({ id, firstName, middleName, lastName, gender, nationality, idNumber, birthDate, phone }) =>
          ({ id, firstName, middleName, lastName, gender, nationality, idNumber, birthDate: birthDate || null, phone })),
      });
      notify('บันทึกผู้เข้าพักแล้ว');
      onDone();
    } catch (err: any) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 print:hidden">
      <form onSubmit={submit} className="flex max-h-full w-full max-w-3xl flex-col rounded-2xl bg-white shadow-2xl">
        <div className="flex items-start justify-between border-b px-6 py-4">
          <div>
            <h3 className="text-base font-bold text-navy-900">ผู้เข้าพัก {booking.confirmationCode}</h3>
            <p className="mt-0.5 text-xs text-slate-500">
              จองไว้ {people} คน {booking.onlineCheckInAt ? 'ลูกค้ากรอกมาจากเว็บไซต์แล้ว กรุณาตรวจกับบัตรตัวจริง' : 'กรอกตามบัตรประชาชนหรือหนังสือเดินทางตัวจริง'}
            </p>
          </div>
          <button type="button" onClick={onClose} aria-label="ปิด"><XCircle className="h-5 w-5 text-slate-400" /></button>
        </div>

        <div className="space-y-3 overflow-y-auto px-6 py-4">
          {guests?.map((g, i) => {
            const thai = g.nationality === THAI;
            return (
              <fieldset key={g.id ?? `new-${i}`} className="grid gap-3 rounded-xl border border-slate-200 p-4 sm:grid-cols-4">
                <div className="flex items-center justify-between sm:col-span-4">
                  <span className="text-xs font-bold text-navy-900">คนที่ {i + 1}{g.reportedAt && ' · แจ้ง ตม. แล้ว'}</span>
                  <button type="button" onClick={() => setGuests(guests.filter((_, j) => j !== i))}
                    className="inline-flex items-center gap-1 text-[11px] font-semibold text-slate-500 hover:text-rose-600"><X className="h-3 w-3" /> เอาออก</button>
                </div>
                <label className={LABEL}>สัญชาติ
                  <select required value={g.nationality} onChange={(e) => change(i, { nationality: e.target.value })} className={INPUT}>
                    <option value="">เลือก</option>
                    {nationalities.map((n) => <option key={n.code} value={n.code}>{n.nameTh} ({n.code})</option>)}
                  </select>
                </label>
                <label className={LABEL}>{thai ? 'เลขบัตรประชาชน' : 'เลขหนังสือเดินทาง'}
                  <input required value={g.idNumber} maxLength={24} onChange={(e) => change(i, { idNumber: e.target.value })} className={`${INPUT} uppercase`} />
                </label>
                <label className={LABEL}>เพศ
                  <select required value={g.gender} onChange={(e) => change(i, { gender: e.target.value })} className={INPUT}>
                    <option value="">เลือก</option>
                    <option value="F">หญิง</option>
                    <option value="M">ชาย</option>
                  </select>
                </label>
                <label className={LABEL}>วันเกิด
                  <input type="date" value={g.birthDate ?? ''} onChange={(e) => change(i, { birthDate: e.target.value })} className={INPUT} />
                </label>
                <label className={LABEL}>ชื่อ
                  <input required value={g.firstName} maxLength={100} onChange={(e) => change(i, { firstName: e.target.value })} className={INPUT} />
                </label>
                <label className={LABEL}>ชื่อกลาง
                  <input value={g.middleName ?? ''} maxLength={100} onChange={(e) => change(i, { middleName: e.target.value })} className={INPUT} />
                </label>
                <label className={LABEL}>นามสกุล
                  <input required={thai} value={g.lastName ?? ''} maxLength={100} onChange={(e) => change(i, { lastName: e.target.value })} className={INPUT} />
                </label>
                <label className={LABEL}>เบอร์โทรศัพท์
                  <input value={g.phone ?? ''} maxLength={32} onChange={(e) => change(i, { phone: e.target.value })} className={INPUT} />
                </label>
                {!thai && <p className="text-[11px] text-slate-500 sm:col-span-4">ชื่อต้องเป็นตัวอักษรอังกฤษตามหนังสือเดินทาง</p>}
              </fieldset>
            );
          })}
          {guests && (
            <button type="button" onClick={() => setGuests([...guests, { ...EMPTY }])}
              className="inline-flex items-center gap-1.5 rounded-lg border px-3 py-2 text-xs font-semibold text-slate-600 hover:bg-slate-50">
              <Plus className="h-3.5 w-3.5" /> เพิ่มผู้เข้าพัก
            </button>
          )}
        </div>

        <div className="space-y-3 border-t px-6 py-4">
          {error && <p role="alert" className="rounded-xl bg-rose-50 p-3 text-xs text-rose-700">{error}</p>}
          <div className="grid grid-cols-2 gap-2">
            <button type="button" onClick={onClose} className="rounded-xl border py-2.5 text-xs font-semibold text-slate-600">ไว้ทีหลัง</button>
            <button type="submit" disabled={busy || !guests} className="rounded-xl bg-navy-900 py-2.5 text-xs font-bold text-gold-400 hover:bg-navy-800 disabled:opacity-50">บันทึก</button>
          </div>
        </div>
      </form>
    </div>
  );
}
