import React, { useCallback, useEffect, useState } from 'react';
import { Printer } from 'lucide-react';
import { apiRequest, formatTHB, localDate } from '../lib/bridge';

export const PAYMENT_METHOD: Record<string, string> = {
  CASH: 'เงินสด',
  PROMPTPAY: 'พร้อมเพย์',
  CREDIT_CARD: 'บัตรเครดิต',
  BANK_TRANSFER: 'โอนผ่านธนาคาร',
};

/** What the signed-in person took in on one day. */
export default function MyShiftReport({ notify }: { notify: (msg: string) => void }) {
  const [date, setDate] = useState(localDate());
  const [report, setReport] = useState<any>(null);

  const load = useCallback(async () => {
    try {
      setReport(await apiRequest('GET', `/api/v1/reports/my-shift?date=${date}`));
    } catch (e: any) {
      notify(e.message);
    }
  }, [date, notify]);
  useEffect(() => { if (date) load(); }, [date, load]);

  return (
    <div className="space-y-4">
      <div className="flex flex-wrap items-end justify-between gap-3 rounded-2xl border bg-white p-5 shadow-sm print:hidden">
        <label className="text-[11px] font-semibold text-slate-500">
          วันที่
          <input type="date" value={date} onChange={(e) => setDate(e.target.value)}
            className="mt-1 block rounded-xl border border-slate-200 px-3 py-2 text-xs font-normal text-slate-800" />
        </label>
        <button onClick={() => window.print()}
          className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50">
          <Printer className="h-3.5 w-3.5" /> พิมพ์สรุปยอด
        </button>
      </div>
      {report && (
        <div className="rounded-2xl border bg-white p-5 shadow-sm">
          <h3 className="text-sm font-bold text-navy-900">เงินที่ฉันรับและสลิปที่ฉันอนุมัติ วันที่ {report.date}</h3>
          <div className="mt-2 text-2xl font-extrabold text-emerald-700">{formatTHB(report.totalCollected)}</div>
          <div className="mt-3 flex flex-wrap gap-2 text-xs">
            {Object.entries<number>(report.byMethod).map(([method, amount]) => (
              <span key={method} className="rounded-full bg-slate-100 px-3 py-1">{PAYMENT_METHOD[method]} <strong>{formatTHB(amount)}</strong></span>
            ))}
          </div>
          <table className="mt-4 w-full text-left text-xs">
            <thead className="border-b text-slate-500">
              <tr><th className="py-2">เวลา</th><th>เลขที่ใบเสร็จ</th><th>การจอง</th><th>วิธีชำระ</th><th className="text-right">จำนวนเงิน</th></tr>
            </thead>
            <tbody className="divide-y">
              {report.payments.map((p: any) => (
                <tr key={p.paymentReference}>
                  <td className="py-2.5">{new Date(p.receivedAt).toLocaleTimeString('th-TH', { timeStyle: 'short' })}</td>
                  <td className="font-semibold text-navy-900">{p.paymentReference}</td>
                  <td>{p.confirmationCode}</td>
                  <td>{PAYMENT_METHOD[p.method]}</td>
                  <td className="text-right font-semibold">{formatTHB(p.amount)}</td>
                </tr>
              ))}
              {report.payments.length === 0 && <tr><td colSpan={5} className="py-8 text-center text-slate-400">วันนี้ยังไม่มีรายการรับเงิน</td></tr>}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
}
