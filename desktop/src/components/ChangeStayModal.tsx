import React, { useEffect, useState } from 'react';
import { apiRequest, formatTHB } from '../lib/bridge';

/** New dates, a longer stay or another room, with the new price shown before saving. */
export default function ChangeStayModal({ booking, isManager, onClose, onDone, notify }: {
  booking: any;
  isManager: boolean;
  onClose: () => void;
  onDone: () => void;
  notify: (msg: string) => void;
}) {
  const inHouse = booking.status === 'CHECKED_IN';
  const [checkInDate, setCheckInDate] = useState(booking.checkInDate);
  const [checkOutDate, setCheckOutDate] = useState(booking.checkOutDate);
  const [roomId, setRoomId] = useState('');
  const [keepPrice, setKeepPrice] = useState(false);
  const [reason, setReason] = useState('');
  const [rooms, setRooms] = useState<any[]>([]);
  const [quote, setQuote] = useState<any>(null);
  const [error, setError] = useState('');
  const [busy, setBusy] = useState(false);

  const room = rooms.find((r) => String(r.id) === roomId);
  const otherType = !!room && !room.sameType;
  const change = { checkInDate, checkOutDate, roomId: roomId ? Number(roomId) : null, keepPrice: otherType && keepPrice };
  const unchanged = checkInDate === booking.checkInDate && checkOutDate === booking.checkOutDate && !roomId;

  useEffect(() => {
    let stale = false;
    if (!checkInDate || !checkOutDate) return;
    apiRequest('GET', `/api/v1/reservations/${booking.id}/room-options?checkIn=${checkInDate}&checkOut=${checkOutDate}`)
      .then((list) => {
        if (stale) return;
        setRooms(list);
        setRoomId((id) => (list.some((r: any) => String(r.id) === id) ? id : ''));
      })
      .catch(() => { if (!stale) setRooms([]); }); // the quote below shows the reason
    return () => { stale = true; };
  }, [booking.id, checkInDate, checkOutDate]);

  useEffect(() => {
    let stale = false;
    setQuote(null);
    setError('');
    if (!checkInDate || !checkOutDate) return;
    apiRequest('POST', `/api/v1/reservations/${booking.id}/change/quote`, change)
      .then((q) => { if (!stale) setQuote(q); })
      .catch((e) => { if (!stale) setError(e.message); });
    return () => { stale = true; };
  }, [booking.id, checkInDate, checkOutDate, roomId, change.keepPrice]);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      await apiRequest('POST', `/api/v1/reservations/${booking.id}/change`, { ...change, reason });
      notify(Number(quote?.overpaid) > 0
        ? `เปลี่ยนแล้ว ลูกค้าจ่ายเกิน ${formatTHB(quote.overpaid)} ขอคืนได้ที่หน้าคืนเงิน`
        : 'เปลี่ยนการจองแล้ว');
      onDone();
    } catch (err: any) {
      setError(err.message);
    } finally {
      setBusy(false);
    }
  }

  const field = 'mt-1 w-full rounded-xl border px-3 py-2 text-sm font-normal text-slate-800 disabled:bg-slate-100';
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
      <form onSubmit={submit} className="w-full max-w-md space-y-3 rounded-2xl bg-white p-6 shadow-2xl">
        <h3 className="text-base font-bold text-navy-900">เปลี่ยนวันหรือห้อง {booking.confirmationCode}</h3>
        <div className="grid grid-cols-2 gap-2 text-xs font-semibold text-slate-600">
          <label>เช็คอิน
            <input type="date" required disabled={inHouse} value={checkInDate} onChange={(e) => setCheckInDate(e.target.value)} className={field} />
          </label>
          <label>เช็คเอาท์
            <input type="date" required value={checkOutDate} onChange={(e) => setCheckOutDate(e.target.value)} className={field} />
          </label>
        </div>
        <label className="block text-xs font-semibold text-slate-600">ห้อง
          <select value={roomId} onChange={(e) => setRoomId(e.target.value)} className={field}>
            <option value="">{booking.room ? `ห้องเดิม (${booking.room.roomNumber})` : 'ให้ระบบเลือก'}{inHouse ? '' : ' หรือห้องประเภทเดียวกันที่ว่าง'}</option>
            {rooms.filter((r) => r.id !== booking.room?.id).map((r) => (
              <option key={r.id} value={r.id}>ห้อง {r.roomNumber} · {r.roomTypeName}{r.ready ? '' : ' (ยังไม่พร้อมตอนนี้)'}</option>
            ))}
          </select>
        </label>
        {otherType && isManager && (
          <label className="flex items-center gap-2 text-xs text-slate-600">
            <input type="checkbox" checked={keepPrice} onChange={(e) => setKeepPrice(e.target.checked)} /> คงราคาเดิม (อัปเกรดให้)
          </label>
        )}
        <input maxLength={300} value={reason} onChange={(e) => setReason(e.target.value)} placeholder="เหตุผล (ถ้ามี)" className="w-full rounded-xl border px-3 py-2 text-sm" />
        {quote && (
          <div className="space-y-1.5 rounded-xl bg-slate-50 p-4 text-xs">
            <div className="flex justify-between"><span>ห้อง {quote.roomNumber} · {quote.roomTypeName}</span><span>{quote.nights} คืน</span></div>
            <div className="flex justify-between"><span>ยอดเดิม</span><span>{formatTHB(quote.oldTotal)}</span></div>
            <div className="flex justify-between border-t pt-1.5 text-sm font-bold text-navy-900"><span>ยอดใหม่</span><span>{formatTHB(quote.newTotal)}</span></div>
            {Number(quote.overpaid) > 0
              ? <div className="flex justify-between text-sky-700"><span>จ่ายเกิน</span><span>{formatTHB(quote.overpaid)}</span></div>
              : <div className="flex justify-between text-rose-600"><span>ค้างชำระ</span><span>{formatTHB(quote.balanceDue)}</span></div>}
            {quote.droppedPromo && <div className="text-amber-700">จำนวนคืนไม่ถึงเงื่อนไข โค้ด {quote.droppedPromo} จะถูกยกเลิก</div>}
          </div>
        )}
        {error && <div className="rounded-xl bg-rose-50 p-3 text-xs text-rose-700">{error}</div>}
        <div className="grid grid-cols-2 gap-2">
          <button type="button" onClick={onClose} className="rounded-xl border py-2.5 text-xs font-semibold text-slate-600">ปิด</button>
          <button type="submit" disabled={busy || !quote || unchanged} className="rounded-xl bg-navy-900 py-2.5 text-xs font-bold text-gold-400 disabled:opacity-50">บันทึก</button>
        </div>
      </form>
    </div>
  );
}
