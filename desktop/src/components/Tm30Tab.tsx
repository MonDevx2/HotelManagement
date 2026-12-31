import React, { useCallback, useEffect, useState } from 'react';
import { Download, CheckCircle2 } from 'lucide-react';
import { apiRequest, localDate, saveFile } from '../lib/bridge';

const XLSX = 'application/vnd.openxmlformats-officedocument.spreadsheetml.sheet';

export function countWaiting(report: any): number {
  return report.waiting.reduce((sum: number, w: any) => sum + w.guests, 0);
}

function shortTime(at: string) {
  return new Date(at).toLocaleString('th-TH', { dateStyle: 'short', timeStyle: 'short' });
}

/** The foreigners who arrived on one day, the file for Immigration's website, and what has been reported. */
export default function Tm30Tab({ notify, onChanged, onRegister, paused }: {
  notify: (msg: string) => void;
  onChanged: (waiting: number) => void;
  onRegister: (reservationId: number) => void;
  /** True while the guests of a booking are being edited. The list is loaded again afterwards. */
  paused: boolean;
}) {
  const [date, setDate] = useState(localDate());
  const [report, setReport] = useState<any>(null);

  const show = useCallback((r: any) => {
    setReport(r);
    onChanged(countWaiting(r));
  }, [onChanged]);

  useEffect(() => {
    if (!date || paused) return;
    apiRequest('GET', `/api/v1/tm30?date=${date}`).then(show).catch((e) => notify(e.message));
  }, [date, paused, show, notify]);

  async function download() {
    try {
      const file = await apiRequest('GET', `/api/v1/tm30/file?date=${date}`);
      saveFile(file.content, file.fileName, XLSX);
      notify(`ดาวน์โหลดไฟล์ ${file.guests} คนแล้ว`);
    } catch (e: any) {
      notify(e.message);
    }
  }

  async function mark(guestIds: number[], reported: boolean) {
    try {
      show(await apiRequest('POST', '/api/v1/tm30/reported', { date, guestIds, reported }));
    } catch (e: any) {
      notify(e.message);
    }
  }

  const waitingHere = report?.guests.filter((g: any) => !g.guest.reportedAt) ?? [];

  return (
    <div className="space-y-4">
      <div className="rounded-2xl border bg-white p-5 shadow-sm">
        <div className="flex flex-wrap items-end gap-3">
          <label className="text-[11px] font-semibold text-slate-500">
            วันที่เข้าพัก
            <input type="date" value={date} onChange={(e) => setDate(e.target.value)}
              className="mt-1 block rounded-xl border border-slate-200 px-3 py-2 text-xs font-normal text-slate-800" />
          </label>
          <button onClick={download} disabled={!waitingHere.length}
            className="inline-flex items-center gap-1.5 rounded-xl bg-navy-900 px-4 py-2 text-xs font-bold text-gold-400 hover:bg-navy-800 disabled:opacity-40">
            <Download className="h-3.5 w-3.5" /> ดาวน์โหลดไฟล์แจ้ง ตม.
          </button>
          <button onClick={() => mark(waitingHere.map((g: any) => g.guest.id), true)} disabled={!waitingHere.length}
            className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-4 py-2 text-xs font-bold text-white hover:bg-emerald-700 disabled:opacity-40">
            <CheckCircle2 className="h-3.5 w-3.5" /> แจ้ง ตม. แล้ว
          </button>
        </div>
        <p className="mt-3 text-xs leading-relaxed text-slate-600">
          ดาวน์โหลดไฟล์ แล้วนำไปอัปโหลดที่เว็บไซต์แจ้งที่พัก (TM30) ของตรวจคนเข้าเมืองด้วยบัญชีของโรงแรม เลือกวันที่เข้าพักให้ตรงกับหน้านี้ เมื่อเว็บไซต์รับแล้วจึงกด แจ้ง ตม. แล้ว
        </p>
        {report?.waiting.length > 0 && (
          <div className="mt-3 flex flex-wrap items-center gap-2 text-xs">
            <span className="font-semibold text-rose-700">ยังไม่ได้แจ้ง</span>
            {report.waiting.map((w: any) => (
              <button key={w.date} onClick={() => setDate(w.date)}
                className={`rounded-full px-3 py-1 font-semibold ${w.date === date ? 'bg-rose-600 text-white' : 'bg-rose-50 text-rose-700 hover:bg-rose-100'}`}>
                {w.date} · {w.guests} คน
              </button>
            ))}
          </div>
        )}
      </div>

      {report && (
        <div className="overflow-x-auto rounded-2xl border bg-white p-5 shadow-sm">
          <h3 className="text-sm font-bold text-navy-900">ชาวต่างชาติที่เข้าพักวันที่ {report.date}</h3>
          <table className="mt-3 w-full text-left text-xs">
            <thead className="border-b text-slate-500">
              <tr><th className="py-2">การจอง</th><th>ห้อง</th><th>ชื่อ</th><th>สัญชาติ</th><th>เลขหนังสือเดินทาง</th><th>เช็คอิน</th><th>สถานะ</th></tr>
            </thead>
            <tbody className="divide-y">
              {report.guests.map((g: any) => (
                <tr key={g.guest.id}>
                  <td className="py-2.5 font-semibold text-navy-900">{g.confirmationCode}</td>
                  <td>{g.roomNumber}</td>
                  <td>{[g.guest.firstName, g.guest.middleName, g.guest.lastName].filter(Boolean).join(' ')}</td>
                  <td>{g.guest.nationality}</td>
                  <td>{g.guest.idNumber}</td>
                  <td>{shortTime(g.arrivedAt)}</td>
                  <td>
                    {g.guest.reportedAt ? (
                      <span className="text-emerald-700">แจ้งแล้ว {shortTime(g.guest.reportedAt)}
                        <button onClick={() => mark([g.guest.id], false)} className="ml-2 text-slate-500 underline">ยังไม่ได้แจ้ง</button>
                      </span>
                    ) : (
                      <span className={new Date(g.dueAt) < new Date() ? 'font-semibold text-rose-700' : 'text-amber-700'}>
                        {new Date(g.dueAt) < new Date() ? 'เลยกำหนด' : 'แจ้งภายใน'} {shortTime(g.dueAt)}
                      </span>
                    )}
                  </td>
                </tr>
              ))}
              {report.guests.length === 0 && <tr><td colSpan={7} className="py-8 text-center text-slate-400">ไม่มีชาวต่างชาติที่ลงทะเบียนไว้ในวันนี้</td></tr>}
            </tbody>
          </table>
        </div>
      )}

      {report?.incomplete.length > 0 && (
        <div className="overflow-x-auto rounded-2xl border border-amber-200 bg-amber-50 p-5 text-xs">
          <h3 className="text-sm font-bold text-amber-900">ยังลงทะเบียนผู้เข้าพักไม่ครบ</h3>
          <p className="mt-1 text-amber-800">ถ้ามีชาวต่างชาติในห้องเหล่านี้ จะยังไม่อยู่ในไฟล์</p>
          <table className="mt-3 w-full text-left">
            <tbody className="divide-y divide-amber-200">
              {report.incomplete.map((b: any) => (
                <tr key={b.reservationId}>
                  <td className="py-2 font-semibold">{b.confirmationCode}</td>
                  <td>ห้อง {b.roomNumber}</td>
                  <td>{b.bookedBy}{b.nationality && b.nationality !== 'Thai' && ` (${b.nationality})`}</td>
                  <td>{b.registered}/{b.expected} คน</td>
                  <td className="text-right">
                    <button onClick={() => onRegister(b.reservationId)} className="rounded-lg bg-white px-2.5 py-1 font-semibold text-navy-900 shadow-sm hover:bg-slate-50">ลงทะเบียน</button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
