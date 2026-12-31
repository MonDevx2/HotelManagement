import React, { useCallback, useEffect, useState } from 'react';
import { Package, Plus, AlertTriangle, ArrowUpDown, XCircle } from 'lucide-react';
import { apiRequest, formatTHB } from '../lib/bridge';

const CAT_LABEL: Record<string, string> = {
  MINIBAR: 'มินิบาร์',
  HOUSEKEEPING: 'แม่บ้าน',
  AMENITY: 'ของใช้ในห้อง',
};

export default function InventoryTab({ userRole, notify }: { userRole: string; notify: (msg: string) => void }) {
  const [items, setItems] = useState<any[]>([]);
  const [movements, setMovements] = useState<any[]>([]);
  const [showNew, setShowNew] = useState(false);
  const [adjustItem, setAdjustItem] = useState<any>(null);
  const [deltaQty, setDeltaQty] = useState('10');
  const [reason, setReason] = useState('เติมสต็อกสินค้า');
  const [newItem, setNewItem] = useState({ sku: '', name: '', category: 'MINIBAR', unitPrice: '100', stockQty: '20', reorderLevel: '5' });

  const canCreate = userRole === 'ADMIN' || userRole === 'MANAGER';
  const canAdjust = userRole !== 'HOUSEKEEPING';
  const [requests, setRequests] = useState<any[]>([]);
  const [withdrawing, setWithdrawing] = useState(false);
  const pending = requests.filter((r) => r.status === 'PENDING');

  const load = useCallback(async () => {
    const [it, mv, rq] = await Promise.all([
      apiRequest('GET', '/api/v1/inventory'),
      apiRequest('GET', '/api/v1/inventory/movements'),
      apiRequest('GET', '/api/v1/inventory/adjustments'),
    ]);
    setItems(it);
    setMovements(mv);
    setRequests(rq);
  }, []);

  useEffect(() => { load().catch((e) => notify(e.message)); }, [load, notify]);

  async function submitNew(e: React.FormEvent) {
    e.preventDefault();
    try {
      await apiRequest('POST', '/api/v1/inventory', {
        sku: newItem.sku,
        name: newItem.name,
        category: newItem.category,
        unitPrice: Number(newItem.unitPrice),
        stockQty: Number(newItem.stockQty),
        reorderLevel: Number(newItem.reorderLevel),
      });
      setShowNew(false);
      setNewItem({ sku: '', name: '', category: 'MINIBAR', unitPrice: '100', stockQty: '20', reorderLevel: '5' });
      notify('เพิ่มรายการสินค้าเรียบร้อย!');
      load();
    } catch (e: any) {
      notify(e.message);
    }
  }

  async function submitAdjust(e: React.FormEvent) {
    e.preventDefault();
    try {
      if (withdrawing) {
        await apiRequest('POST', `/api/v1/inventory/${adjustItem.id}/withdraw`, { quantity: Number(deltaQty), reason });
      } else {
        await apiRequest('POST', `/api/v1/inventory/${adjustItem.id}/${canAdjust ? 'adjust' : 'adjustments'}`, { deltaQty: Number(deltaQty), reason });
      }
      setAdjustItem(null);
      notify(withdrawing ? 'บันทึกการเบิกแล้ว' : canAdjust ? 'ปรับสต็อกแล้ว' : 'ส่งคำขอแล้ว รอผู้จัดการอนุมัติ');
      load();
    } catch (e: any) {
      notify(e.message);
    }
  }

  async function decide(id: number, approve: boolean) {
    try {
      await apiRequest('PATCH', `/api/v1/inventory/adjustments/${id}/${approve ? 'approve' : 'reject'}`);
      notify(approve ? 'อนุมัติและปรับสต็อกแล้ว' : 'ไม่อนุมัติคำขอแล้ว');
      load();
    } catch (e: any) {
      notify(e.message);
    }
  }

  const lowCount = items.filter((i) => i.stockQty <= i.reorderLevel).length;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border bg-white p-5 shadow-sm">
        <div className="flex items-center gap-3">
          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-navy-900 text-gold-400">
            <Package className="h-5 w-5" />
          </div>
          <div>
            <h3 className="text-sm font-bold text-navy-900">คลังสินค้า & มินิบาร์ ({items.length} รายการ)</h3>
            <p className="text-xs text-slate-500">
              เชื่อมต่อตรงกับหน้า Folio — ตัดสต็อกอัตโนมัติเมื่อคิดค่ามินิบาร์ให้แขก
              {lowCount > 0 && <span className="ml-2 inline-flex items-center gap-1 rounded-full bg-rose-50 px-2 py-0.5 font-bold text-rose-700"><AlertTriangle className="h-3 w-3" /> ใกล้หมด {lowCount} รายการ</span>}
            </p>
          </div>
        </div>
        {canCreate && (
          <button onClick={() => setShowNew(true)} className="inline-flex items-center gap-1.5 rounded-xl bg-navy-900 px-4 py-2 text-xs font-bold text-gold-400">
            <Plus className="h-3.5 w-3.5" /> เพิ่มสินค้าใหม่
          </button>
        )}
      </div>

      <div className="overflow-x-auto rounded-2xl border bg-white p-5 shadow-sm">
        <table className="w-full text-left text-xs">
          <thead className="border-b text-slate-500">
            <tr><th className="py-2">SKU</th><th>ชื่อสินค้า</th><th>หมวดหมู่</th><th className="text-right">ราคาขาย</th><th className="text-right">คงเหลือ</th><th className="text-right">จุดเตือนสั่งเพิ่ม</th><th>สถานะ</th><th className="text-right">จัดการ</th></tr>
          </thead>
          <tbody className="divide-y">
            {items.map((it) => {
              const low = it.stockQty <= it.reorderLevel;
              return (
                <tr key={it.id}>
                  <td className="py-3 font-mono font-bold text-navy-900">{it.sku}</td>
                  <td className="font-semibold">{it.name}</td>
                  <td><span className="rounded-full bg-slate-100 px-2.5 py-0.5 font-medium">{CAT_LABEL[it.category] || it.category}</span></td>
                  <td className="text-right font-semibold">{it.unitPrice > 0 ? formatTHB(it.unitPrice) : 'ฟรี / เบิกใช้'}</td>
                  <td className={`text-right text-sm font-extrabold ${low ? 'text-rose-600' : 'text-emerald-700'}`}>{it.stockQty}</td>
                  <td className="text-right text-slate-500">{it.reorderLevel}</td>
                  <td>
                    {low
                      ? <span className="inline-flex items-center gap-1 rounded-full bg-rose-50 px-2 py-0.5 font-bold text-rose-700"><AlertTriangle className="h-3 w-3" /> ใกล้หมด</span>
                      : <span className="rounded-full bg-emerald-50 px-2 py-0.5 font-semibold text-emerald-700">ปกติ</span>}
                  </td>
                  <td className="text-right">
                    <button onClick={() => { setWithdrawing(true); setAdjustItem(it); setDeltaQty('1'); setReason(''); }}
                      className="mr-1 rounded-lg bg-slate-100 px-2.5 py-1 text-[11px] font-semibold text-slate-700 hover:bg-slate-200">เบิก</button>
                    <button onClick={() => { setWithdrawing(false); setAdjustItem(it); setDeltaQty('10'); setReason(canAdjust ? 'เติมสต็อกสินค้า' : ''); }}
                      className="inline-flex items-center gap-1 rounded-lg bg-sky-600 px-2.5 py-1 text-[11px] font-semibold text-white hover:bg-sky-700">
                      <ArrowUpDown className="h-3 w-3" /> {canAdjust ? 'ปรับสต็อก' : 'ขอปรับสต็อก'}
                    </button>
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>

      {/* Movements log */}
      <div className="rounded-2xl border bg-white p-5 shadow-sm">
        <h4 className="mb-3 text-xs font-bold text-navy-900">ประวัติการเคลื่อนไหวสต็อกล่าสุด</h4>
        <div className="max-h-60 overflow-y-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b text-slate-500">
              <tr><th className="py-1.5">สินค้า</th><th className="text-right">จำนวน (+/-)</th><th>เหตุผล</th><th>เวลา</th></tr>
            </thead>
            <tbody className="divide-y">
              {movements.slice(0, 15).map((m) => (
                <tr key={m.id}>
                  <td className="py-2 font-medium">{m.item?.name}</td>
                  <td className={`text-right font-bold ${m.deltaQty >= 0 ? 'text-emerald-700' : 'text-rose-600'}`}>
                    {m.deltaQty >= 0 ? `+${m.deltaQty}` : m.deltaQty}
                  </td>
                  <td>{m.reason}</td>
                  <td className="text-slate-400">{new Date(m.createdAt).toLocaleString('th-TH')}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {pending.length > 0 && (
        <div className="rounded-2xl border border-amber-200 bg-white p-5 shadow-sm">
          <h3 className="mb-3 text-sm font-bold text-navy-900">คำขอปรับสต็อกที่รออนุมัติ</h3>
          <div className="divide-y text-xs">
            {pending.map((r) => (
              <div key={r.id} className="flex items-center justify-between gap-3 py-2">
                <span><strong>{r.item.name}</strong> {r.deltaQty > 0 ? `+${r.deltaQty}` : r.deltaQty} · {r.reason}</span>
                {canCreate ? (
                  <span className="shrink-0 space-x-1">
                    <button onClick={() => decide(r.id, true)} className="rounded-lg bg-emerald-600 px-2.5 py-1 text-[11px] font-bold text-white">อนุมัติ</button>
                    <button onClick={() => decide(r.id, false)} className="rounded-lg bg-rose-50 px-2 py-1 text-[11px] font-bold text-rose-600">ไม่อนุมัติ</button>
                  </span>
                ) : <span className="text-amber-700">รอผู้จัดการ</span>}
              </div>
            ))}
          </div>
        </div>
      )}

      {showNew && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={submitNew} className="w-full max-w-md space-y-3 rounded-2xl bg-white p-6 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-navy-900">เพิ่มสินค้าคลัง / มินิบาร์</h3>
              <button type="button" onClick={() => setShowNew(false)}><XCircle className="h-5 w-5 text-slate-400" /></button>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <input required placeholder="SKU เช่น MB-006" value={newItem.sku} onChange={(e) => setNewItem({ ...newItem, sku: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
              <select value={newItem.category} onChange={(e) => setNewItem({ ...newItem, category: e.target.value })} className="rounded-xl border px-3 py-2 text-sm">
                <option value="MINIBAR">มินิบาร์</option>
                <option value="HOUSEKEEPING">แม่บ้าน</option>
                <option value="AMENITY">ของใช้ในห้อง</option>
              </select>
            </div>
            <input required placeholder="ชื่อสินค้า" value={newItem.name} onChange={(e) => setNewItem({ ...newItem, name: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <div className="grid grid-cols-3 gap-2">
              <input type="number" step="0.01" placeholder="ราคา" value={newItem.unitPrice} onChange={(e) => setNewItem({ ...newItem, unitPrice: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
              <input type="number" placeholder="จำนวน" value={newItem.stockQty} onChange={(e) => setNewItem({ ...newItem, stockQty: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
              <input type="number" placeholder="จุดเตือน" value={newItem.reorderLevel} onChange={(e) => setNewItem({ ...newItem, reorderLevel: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
            </div>
            <button type="submit" className="w-full rounded-xl bg-navy-900 py-2.5 text-sm font-bold text-gold-400">บันทึกสินค้า</button>
          </form>
        </div>
      )}

      {adjustItem && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={submitAdjust} className="w-full max-w-sm space-y-3 rounded-2xl bg-white p-6 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-bold text-navy-900">{withdrawing ? 'เบิก' : canAdjust ? 'ปรับสต็อก' : 'ขอปรับสต็อก'}: {adjustItem.name}</h3>
              <button type="button" onClick={() => setAdjustItem(null)}><XCircle className="h-5 w-5 text-slate-400" /></button>
            </div>
            <div className="text-xs text-slate-500">คงเหลือปัจจุบัน: <strong>{adjustItem.stockQty}</strong></div>
            <input type="number" required min={withdrawing ? 1 : undefined} value={deltaQty} onChange={(e) => setDeltaQty(e.target.value)}
              placeholder={withdrawing ? 'จำนวนที่เบิก' : 'เลขบวกคือเพิ่ม เลขลบคือลด เช่น 10 หรือ -2'} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <input required maxLength={200} value={reason} onChange={(e) => setReason(e.target.value)} placeholder={withdrawing ? 'ใช้ที่ไหน เช่น ห้อง 201' : 'เหตุผล'} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <button type="submit" className="w-full rounded-xl bg-sky-600 py-2.5 text-sm font-bold text-white">{withdrawing ? 'บันทึกการเบิก' : canAdjust ? 'ยืนยันการปรับสต็อก' : 'ส่งคำขอ'}</button>
          </form>
        </div>
      )}
    </div>
  );
}
