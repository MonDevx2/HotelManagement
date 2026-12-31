import React, { useCallback, useEffect, useState } from 'react';
import { Plus, XCircle } from 'lucide-react';
import { apiRequest, formatTHB } from '../lib/bridge';

const STATUS: Record<string, { label: string; cls: string }> = {
  PENDING: { label: 'รอคืนเงิน', cls: 'bg-amber-50 text-amber-800' },
  COMPLETED: { label: 'คืนแล้ว', cls: 'bg-emerald-50 text-emerald-700' },
  REJECTED: { label: 'ไม่อนุมัติ', cls: 'bg-rose-50 text-rose-700' },
};

const METHOD: Record<string, string> = {
  PROMPTPAY: 'พร้อมเพย์',
  BANK_TRANSFER: 'โอนผ่านธนาคาร',
  CREDIT_CARD: 'คืนเข้าบัตรเครดิต',
  CASH: 'เงินสด',
};

const field = 'w-full rounded-xl border px-3 py-2 text-sm';

export default function RefundsTab({ reservations, isManager, notify, onChanged }: {
  reservations: any[];
  isManager: boolean;
  notify: (msg: string) => void;
  onChanged: () => void;
}) {
  const [refunds, setRefunds] = useState<any[]>([]);
  const [busy, setBusy] = useState(false);
  const [paying, setPaying] = useState<any>(null);
  const [payout, setPayout] = useState({ method: 'PROMPTPAY', payoutReference: '', note: '' });
  const [rejecting, setRejecting] = useState<any>(null);
  const [rejectNote, setRejectNote] = useState('');
  const [request, setRequest] = useState<any>(null);

  const load = useCallback(async () => setRefunds(await apiRequest('GET', '/api/v1/refunds')), []);
  // The booking list reloads with the refresh button, so reload the refunds along with it
  useEffect(() => { load().catch((e) => notify(e.message)); }, [load, notify, reservations]);

  async function save(call: () => Promise<any>, done: string, close: () => void) {
    setBusy(true);
    try {
      await call();
      close();
      notify(done);
      onChanged();
    } catch (e: any) {
      notify(e.message);
    } finally {
      setBusy(false);
    }
  }

  const bookingOf = (id: number) => reservations.find((r) => r.id === id);
  const paidBookings = reservations.filter((r) => Number(r.paidAmount) > 0);

  return (
    <div className="space-y-4">
      <div className="flex items-center justify-between">
        <p className="text-xs text-slate-500">
          {isManager ? 'โอนเงินให้ลูกค้าก่อน แล้วค่อยกดบันทึกพร้อมเลขอ้างอิง' : 'พนักงานต้อนรับส่งคำขอได้ ผู้จัดการเป็นคนโอนและบันทึกการคืนเงิน'}
        </p>
        <button onClick={() => setRequest({ reservationId: '', amount: '', reason: '', payoutDetails: '' })}
          className="inline-flex items-center gap-1.5 rounded-lg bg-navy-900 px-3.5 py-2 text-xs font-bold text-gold-400 hover:bg-navy-800">
          <Plus className="h-3.5 w-3.5" /> ขอคืนเงิน
        </button>
      </div>

      <div className="overflow-x-auto rounded-2xl border bg-white p-5 shadow-sm">
        <table className="w-full text-left text-xs">
          <thead className="border-b text-slate-500">
            <tr><th className="py-2">เลขที่</th><th>การจอง</th><th>จำนวนเงิน</th><th>เหตุผล</th><th>คืนไปที่</th><th>สถานะ</th><th className="text-right">จัดการ</th></tr>
          </thead>
          <tbody className="divide-y">
            {refunds.map((f) => {
              const r = bookingOf(f.reservationId);
              return (
                <tr key={f.id}>
                  <td className="py-3 font-bold text-navy-900">{f.refundReference}</td>
                  <td>{r ? <>{r.confirmationCode}<div className="text-[11px] text-slate-400">{r.guest.firstName} {r.guest.lastName} · {r.guest.phone}</div></> : `#${f.reservationId}`}</td>
                  <td className="font-bold">{formatTHB(f.amount)}</td>
                  <td className="max-w-[200px]">{f.reason}</td>
                  <td className="max-w-[180px]">
                    {f.status === 'COMPLETED' ? `${METHOD[f.method]}${f.payoutReference ? ` · ${f.payoutReference}` : ''}` : f.payoutDetails || 'ยังไม่ระบุ'}
                  </td>
                  <td>
                    <span className={`rounded-full px-2 py-0.5 font-bold ${STATUS[f.status].cls}`}>{STATUS[f.status].label}</span>
                    {f.decisionNote && <div className="mt-1 text-[11px] text-slate-400">{f.decisionNote}</div>}
                  </td>
                  <td className="space-x-1 whitespace-nowrap text-right">
                    {isManager && f.status === 'PENDING' && (
                      <>
                        <button onClick={() => { setPayout({ method: 'PROMPTPAY', payoutReference: '', note: '' }); setPaying(f); }}
                          className="rounded-lg bg-emerald-600 px-2.5 py-1 text-[11px] font-bold text-white hover:bg-emerald-700">บันทึกว่าคืนแล้ว</button>
                        <button onClick={() => { setRejectNote(''); setRejecting(f); }}
                          className="rounded-lg bg-rose-50 px-2 py-1 text-[11px] font-bold text-rose-600 hover:bg-rose-100">ไม่อนุมัติ</button>
                      </>
                    )}
                  </td>
                </tr>
              );
            })}
            {refunds.length === 0 && <tr><td colSpan={7} className="py-10 text-center text-slate-400">ยังไม่มีรายการคืนเงิน</td></tr>}
          </tbody>
        </table>
      </div>

      {paying && (
        <Modal title={`คืนเงิน ${formatTHB(paying.amount)}`} onClose={() => setPaying(null)}
          onSubmit={() => save(() => apiRequest('PATCH', `/api/v1/refunds/${paying.id}/complete`, payout), 'บันทึกการคืนเงินแล้ว', () => setPaying(null))}>
          <p className="text-xs text-slate-600">คืนไปที่: <strong>{paying.payoutDetails || 'ยังไม่ระบุ กรุณาสอบถามลูกค้า'}</strong></p>
          <select value={payout.method} onChange={(e) => setPayout({ ...payout, method: e.target.value })} className={field}>
            {Object.entries(METHOD).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
          </select>
          <input required={payout.method !== 'CASH'} maxLength={100} value={payout.payoutReference}
            onChange={(e) => setPayout({ ...payout, payoutReference: e.target.value })}
            placeholder={payout.method === 'CASH' ? 'เลขที่ใบรับเงิน (ถ้ามี)' : 'เลขอ้างอิงการโอน'} className={field} />
          <input maxLength={500} value={payout.note} onChange={(e) => setPayout({ ...payout, note: e.target.value })} placeholder="หมายเหตุ (ถ้ามี)" className={field} />
          <button type="submit" disabled={busy} className="w-full rounded-xl bg-emerald-600 py-2.5 text-sm font-bold text-white disabled:opacity-50">คืนเงินแล้ว บันทึกเลย</button>
        </Modal>
      )}

      {rejecting && (
        <Modal title={`ไม่อนุมัติคืนเงิน ${formatTHB(rejecting.amount)}`} onClose={() => setRejecting(null)}
          onSubmit={() => save(() => apiRequest('PATCH', `/api/v1/refunds/${rejecting.id}/reject`, { note: rejectNote }), 'บันทึกว่าไม่อนุมัติแล้ว', () => setRejecting(null))}>
          <textarea required rows={3} maxLength={500} value={rejectNote} onChange={(e) => setRejectNote(e.target.value)} placeholder="เหตุผล" className={field} />
          <button type="submit" disabled={busy || !rejectNote.trim()} className="w-full rounded-xl bg-rose-600 py-2.5 text-sm font-bold text-white disabled:opacity-50">ไม่อนุมัติ</button>
        </Modal>
      )}

      {request && (
        <Modal title="ขอคืนเงิน" onClose={() => setRequest(null)}
          onSubmit={() => save(() => apiRequest('POST', '/api/v1/refunds', {
            ...request, reservationId: Number(request.reservationId), amount: Number(request.amount),
          }), 'ส่งคำขอคืนเงินแล้ว', () => setRequest(null))}>
          <select required value={request.reservationId} onChange={(e) => setRequest({ ...request, reservationId: e.target.value })} className={field}>
            <option value="">เลือกการจอง</option>
            {paidBookings.map((r) => (
              <option key={r.id} value={r.id}>{r.confirmationCode} · {r.guest.firstName} {r.guest.lastName} · รับไว้ {formatTHB(r.paidAmount)}</option>
            ))}
          </select>
          <input required type="number" min="0.01" step="0.01" value={request.amount} onChange={(e) => setRequest({ ...request, amount: e.target.value })} placeholder="จำนวนเงิน (บาท)" className={field} />
          <input required maxLength={500} value={request.reason} onChange={(e) => setRequest({ ...request, reason: e.target.value })} placeholder="เหตุผล" className={field} />
          <input maxLength={200} value={request.payoutDetails} onChange={(e) => setRequest({ ...request, payoutDetails: e.target.value })} placeholder="พร้อมเพย์หรือบัญชีที่จะคืนเงิน" className={field} />
          <button type="submit" disabled={busy} className="w-full rounded-xl bg-navy-900 py-2.5 text-sm font-bold text-gold-400 disabled:opacity-50">ส่งคำขอ</button>
        </Modal>
      )}
    </div>
  );
}

function Modal({ title, onClose, onSubmit, children }: {
  title: string; onClose: () => void; onSubmit: () => void; children: React.ReactNode;
}) {
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
      <form onSubmit={(e) => { e.preventDefault(); onSubmit(); }} className="w-full max-w-md space-y-3 rounded-2xl bg-white p-6 shadow-2xl">
        <div className="flex items-center justify-between">
          <h3 className="text-base font-bold text-navy-900">{title}</h3>
          <button type="button" aria-label="ปิด" onClick={onClose}><XCircle className="h-5 w-5 text-slate-400" /></button>
        </div>
        {children}
      </form>
    </div>
  );
}
