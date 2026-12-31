import React, { useEffect, useState } from 'react';
import { apiRequest, formatTHB } from '../lib/bridge';

/** Cancels a booking or marks it as a no-show, after showing what the guest gets back. */
export default function CloseBookingModal({ booking, noShow, isManager, onClose, onDone, notify }: {
  booking: any;
  noShow: boolean;
  isManager: boolean;
  onClose: () => void;
  onDone: () => void;
  notify: (msg: string) => void;
}) {
  const [quote, setQuote] = useState<any>(null);
  const [error, setError] = useState('');
  const [reason, setReason] = useState('');
  const [refundAmount, setRefundAmount] = useState('');
  const [payoutDetails, setPayoutDetails] = useState('');
  const [busy, setBusy] = useState(false);

  useEffect(() => {
    apiRequest('GET', `/api/v1/reservations/${booking.id}/cancellation-quote?noShow=${noShow}`)
      .then((q) => { setQuote(q); setRefundAmount(String(q.refund)); })
      .catch((e) => setError(e.message));
  }, [booking.id, noShow]);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      await apiRequest('POST', `/api/v1/reservations/${booking.id}/${noShow ? 'no-show' : 'cancel'}`, {
        reason,
        payoutDetails,
        ...(isManager ? { refundAmount: Number(refundAmount) } : {}),
      });
      notify(Number(refundAmount) > 0 ? 'บันทึกแล้ว และส่งรายการไปที่หน้าคืนเงิน' : 'บันทึกแล้ว');
      onDone();
    } catch (err: any) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
      <form onSubmit={submit} className="w-full max-w-md space-y-3 rounded-2xl bg-white p-6 shadow-2xl">
        <h3 className="text-base font-bold text-navy-900">
          {noShow ? 'ลูกค้าไม่มาเข้าพัก' : 'ยกเลิกการจอง'} {booking.confirmationCode}
        </h3>
        {quote && (
          <div className="space-y-1.5 rounded-xl bg-slate-50 p-4 text-xs">
            <div className="flex justify-between"><span>รับเงินไว้</span><span>{formatTHB(quote.paid)}</span></div>
            <div className="flex justify-between"><span>หักตามเงื่อนไข</span><span>{formatTHB(quote.fee)}</span></div>
            <div className="flex justify-between border-t pt-1.5 text-sm font-bold text-navy-900"><span>ต้องคืนลูกค้า</span><span>{formatTHB(quote.refund)}</span></div>
            {!noShow && quote.freeCancelUntil && <div className="text-slate-500">ยกเลิกฟรีถึงวันที่ {quote.freeCancelUntil}</div>}
          </div>
        )}
        {quote?.pendingSlips > 0 && (
          <p className="rounded-xl bg-amber-50 p-3 text-xs text-amber-800">มีสลิปรอตรวจ {quote.pendingSlips} ใบ ถ้าตรวจแล้วเงินเข้าจริง ระบบจะตั้งรายการคืนเงินให้</p>
        )}
        <textarea rows={2} maxLength={500} value={reason} onChange={(e) => setReason(e.target.value)}
          placeholder="เหตุผล (ลูกค้าจะเห็นในข้อความแจ้งเตือน)" className="w-full rounded-xl border px-3 py-2 text-sm" />
        {quote && Number(quote.paid) > 0 && (
          <>
            {isManager && (
              <label className="block text-xs font-semibold text-slate-600">
                ยอดคืนเงิน (ปรับได้)
                <input required type="number" min={0} max={quote.paid} step="0.01" value={refundAmount} onChange={(e) => setRefundAmount(e.target.value)}
                  className="mt-1 w-full rounded-xl border px-3 py-2 text-sm font-normal" />
              </label>
            )}
            <input maxLength={200} value={payoutDetails} onChange={(e) => setPayoutDetails(e.target.value)}
              placeholder="พร้อมเพย์หรือบัญชีที่จะคืนเงิน" className="w-full rounded-xl border px-3 py-2 text-sm" />
          </>
        )}
        {error && <div className="rounded-xl bg-rose-50 p-3 text-xs text-rose-700">{error}</div>}
        <div className="grid grid-cols-2 gap-2">
          <button type="button" onClick={onClose} className="rounded-xl border py-2.5 text-xs font-semibold text-slate-600">ปิด</button>
          <button type="submit" disabled={busy || !quote} className="rounded-xl bg-rose-600 py-2.5 text-xs font-bold text-white hover:bg-rose-700 disabled:opacity-50">
            {noShow ? 'บันทึกว่าไม่มา' : 'ยืนยันยกเลิก'}
          </button>
        </div>
      </form>
    </div>
  );
}
