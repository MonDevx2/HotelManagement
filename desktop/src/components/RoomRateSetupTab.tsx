import React, { useCallback, useEffect, useState } from 'react';
import { Settings2, Plus, Trash2, Edit3, XCircle, Tag, CalendarRange, BedDouble } from 'lucide-react';
import BookingPolicyForm from './BookingPolicyForm';
import { apiRequest, formatTHB } from '../lib/bridge';

export default function RoomRateSetupTab({ notify, onChanged }: { notify: (msg: string) => void; onChanged: () => void }) {
  const [subTab, setSubTab] = useState<'types' | 'rooms' | 'promos' | 'policy'>('types');
  const [roomTypes, setRoomTypes] = useState<any[]>([]);
  const [rooms, setRooms] = useState<any[]>([]);
  const [promos, setPromos] = useState<any[]>([]);
  const [seasons, setSeasons] = useState<any[]>([]);

  const [editRt, setEditRt] = useState<any>(null);
  const [editRoom, setEditRoom] = useState<any>(null);
  const [showPromoForm, setShowPromoForm] = useState(false);
  const [showSeasonForm, setShowSeasonForm] = useState(false);

  const [promoForm, setPromoForm] = useState({
    code: '', name: '', discountType: 'PERCENT', discountValue: '15', minNights: '1',
    validFrom: '2026-01-01', validTo: '2027-12-31', maxUses: '100',
  });
  const [seasonForm, setSeasonForm] = useState({
    name: '', roomTypeId: '', startDate: '2027-02-01', endDate: '2027-02-15', priceMultiplier: '1.15',
  });

  const load = useCallback(async () => {
    const [rt, rm, pr, sr] = await Promise.all([
      apiRequest('GET', '/api/v1/room-types'),
      apiRequest('GET', '/api/v1/rooms'),
      apiRequest('GET', '/api/v1/promotions'),
      apiRequest('GET', '/api/v1/seasonal-rates'),
    ]);
    setRoomTypes(rt);
    setRooms(rm);
    setPromos(pr);
    setSeasons(sr);
  }, []);

  useEffect(() => { load().catch((e) => notify(e.message)); }, [load, notify]);

  async function saveRoomType(e: React.FormEvent) {
    e.preventDefault();
    try {
      const payload = {
        ...editRt,
        basePrice: Number(editRt.basePrice),
        maxAdults: Number(editRt.maxAdults),
        maxChildren: Number(editRt.maxChildren),
        sizeSqm: Number(editRt.sizeSqm),
      };
      if (editRt.id) {
        await apiRequest('PUT', `/api/v1/room-types/${editRt.id}`, payload);
      } else {
        await apiRequest('POST', '/api/v1/room-types', payload);
      }
      setEditRt(null);
      notify('บันทึกประเภทห้องพักเรียบร้อย!');
      load();
      onChanged();
    } catch (err: any) {
      notify(err.message);
    }
  }

  function handleRtImageUpload(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file) return;
    const reader = new FileReader();
    reader.onload = () => setEditRt((prev: any) => ({ ...prev, imageUrl: String(reader.result || '') }));
    reader.readAsDataURL(file);
  }

  async function saveRoom(e: React.FormEvent) {
    e.preventDefault();
    try {
      const payload = {
        roomNumber: editRoom.roomNumber,
        floor: Number(editRoom.floor),
        roomTypeId: Number(editRoom.roomTypeId),
        notes: editRoom.notes || '',
      };
      if (editRoom.id) {
        await apiRequest('PUT', `/api/v1/rooms/${editRoom.id}`, payload);
      } else {
        await apiRequest('POST', '/api/v1/rooms', payload);
      }
      setEditRoom(null);
      notify('บันทึกห้องพักเรียบร้อย!');
      load();
      onChanged();
    } catch (err: any) {
      notify(err.message);
    }
  }

  async function createPromo(e: React.FormEvent) {
    e.preventDefault();
    try {
      await apiRequest('POST', '/api/v1/promotions', {
        ...promoForm,
        discountValue: Number(promoForm.discountValue),
        minNights: Number(promoForm.minNights),
        maxUses: promoForm.maxUses ? Number(promoForm.maxUses) : null,
        active: true,
      });
      setShowPromoForm(false);
      notify('สร้างโค้ดส่วนลดเรียบร้อย!');
      load();
    } catch (err: any) {
      notify(err.message);
    }
  }

  async function togglePromo(id: number) {
    await apiRequest('DELETE', `/api/v1/promotions/${id}`);
    notify('สลับสถานะโปรโมชันแล้ว');
    load();
  }

  async function createSeason(e: React.FormEvent) {
    e.preventDefault();
    try {
      await apiRequest('POST', '/api/v1/seasonal-rates', {
        name: seasonForm.name,
        roomTypeId: seasonForm.roomTypeId ? Number(seasonForm.roomTypeId) : null,
        startDate: seasonForm.startDate,
        endDate: seasonForm.endDate,
        priceMultiplier: Number(seasonForm.priceMultiplier),
        active: true,
      });
      setShowSeasonForm(false);
      notify('เพิ่มช่วงราคาฤดูกาลเรียบร้อย!');
      load();
    } catch (err: any) {
      notify(err.message);
    }
  }

  async function deleteSeason(id: number) {
    await apiRequest('DELETE', `/api/v1/seasonal-rates/${id}`);
    notify('ลบช่วงราคาแล้ว');
    load();
  }

  return (
    <div className="space-y-5">
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border bg-white p-4 shadow-sm">
        <div className="flex items-center gap-2">
          <Settings2 className="h-5 w-5 text-gold-500" />
          <div className="flex gap-1.5">
            <button onClick={() => setSubTab('types')} className={`rounded-xl px-3.5 py-2 text-xs font-bold ${subTab === 'types' ? 'bg-navy-900 text-gold-400' : 'bg-slate-100 text-slate-600'}`}>
              ประเภทห้อง & ราคา
            </button>
            <button onClick={() => setSubTab('rooms')} className={`rounded-xl px-3.5 py-2 text-xs font-bold ${subTab === 'rooms' ? 'bg-navy-900 text-gold-400' : 'bg-slate-100 text-slate-600'}`}>
              จัดการห้องพัก ({rooms.length})
            </button>
            <button onClick={() => setSubTab('promos')} className={`rounded-xl px-3.5 py-2 text-xs font-bold ${subTab === 'promos' ? 'bg-navy-900 text-gold-400' : 'bg-slate-100 text-slate-600'}`}>
              โปรโมชัน & ราคาฤดูกาล
            </button>
            <button onClick={() => setSubTab('policy')} className={`rounded-xl px-3.5 py-2 text-xs font-bold ${subTab === 'policy' ? 'bg-navy-900 text-gold-400' : 'bg-slate-100 text-slate-600'}`}>
              มัดจำ & การยกเลิก
            </button>
          </div>
        </div>
        {subTab === 'types' && (
          <button onClick={() => setEditRt({ code: '', name: '', nameEn: '', description: '', basePrice: 2500, maxAdults: 2, maxChildren: 1, sizeSqm: 32, bedType: '1 เตียงคิงไซส์', imageUrl: '' })}
            className="inline-flex items-center gap-1.5 rounded-xl bg-navy-900 px-3.5 py-2 text-xs font-bold text-gold-400">
            <Plus className="h-3.5 w-3.5" /> เพิ่มประเภทห้อง
          </button>
        )}
        {subTab === 'rooms' && (
          <button onClick={() => setEditRoom({ roomNumber: '', floor: 2, roomTypeId: roomTypes[0]?.id || 1, notes: '' })}
            className="inline-flex items-center gap-1.5 rounded-xl bg-navy-900 px-3.5 py-2 text-xs font-bold text-gold-400">
            <Plus className="h-3.5 w-3.5" /> เพิ่มห้องพักใหม่
          </button>
        )}
      </div>

      {subTab === 'policy' && <BookingPolicyForm notify={notify} />}

      {subTab === 'types' && (
        <div className="grid gap-4 md:grid-cols-2 lg:grid-cols-3">
          {roomTypes.map((rt) => (
            <div key={rt.id} className="overflow-hidden rounded-2xl border bg-white shadow-sm">
              <img src={rt.imageUrl} alt={rt.name} className="h-36 w-full object-cover" />
              <div className="p-4">
                <div className="flex items-center justify-between">
                  <span className="rounded bg-navy-900 px-2 py-0.5 text-[10px] font-bold text-gold-400">{rt.code}</span>
                  <span className="text-base font-extrabold text-navy-900">{formatTHB(rt.basePrice)}/คืน</span>
                </div>
                <div className="mt-1.5 text-sm font-bold">{rt.name}</div>
                <div className="text-[11px] text-slate-400">{rt.nameEn} · {rt.sizeSqm} ตร.ม.</div>
                <button onClick={() => setEditRt({ ...rt })}
                  className="mt-3 flex w-full items-center justify-center gap-1.5 rounded-xl border border-slate-200 py-1.5 text-xs font-semibold text-slate-700 hover:bg-slate-50">
                  <Edit3 className="h-3.5 w-3.5" /> แก้ไขราคา / รูปภาพ
                </button>
              </div>
            </div>
          ))}
        </div>
      )}

      {subTab === 'rooms' && (
        <div className="overflow-x-auto rounded-2xl border bg-white p-5 shadow-sm">
          <table className="w-full text-left text-xs">
            <thead className="border-b text-slate-500">
              <tr><th className="py-2">หมายเลขห้อง</th><th>ชั้น</th><th>ประเภทห้อง</th><th>สถานะ</th><th>หมายเหตุ</th><th className="text-right">จัดการ</th></tr>
            </thead>
            <tbody className="divide-y">
              {rooms.map((rm) => (
                <tr key={rm.id}>
                  <td className="py-2.5 text-sm font-bold text-navy-900"><BedDouble className="mr-1 inline h-3.5 w-3.5 text-gold-500" /> {rm.roomNumber}</td>
                  <td>ชั้น {rm.floor}</td>
                  <td>{rm.roomType.name} ({rm.roomType.code})</td>
                  <td>{rm.status}</td>
                  <td className="text-slate-500">{rm.notes || '-'}</td>
                  <td className="text-right">
                    <button onClick={() => setEditRoom({ id: rm.id, roomNumber: rm.roomNumber, floor: rm.floor, roomTypeId: rm.roomType.id, notes: rm.notes || '' })}
                      className="inline-flex items-center gap-1 rounded-lg border px-2.5 py-1 text-[11px] font-semibold hover:bg-slate-50">
                      <Edit3 className="h-3 w-3" /> แก้ไข
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {subTab === 'promos' && (
        <div className="grid gap-6 lg:grid-cols-2">
          <div className="rounded-2xl border bg-white p-5 shadow-sm">
            <div className="mb-3 flex items-center justify-between">
              <h4 className="flex items-center gap-1.5 text-sm font-bold text-navy-900"><Tag className="h-4 w-4 text-gold-500" /> โค้ดส่วนลด (Promo Codes)</h4>
              <button onClick={() => setShowPromoForm(true)} className="rounded-lg bg-navy-900 px-3 py-1.5 text-[11px] font-bold text-gold-400">+ เพิ่มโค้ด</button>
            </div>
            <div className="space-y-2.5">
              {promos.map((p) => (
                <div key={p.id} className="flex items-center justify-between rounded-xl border p-3 text-xs">
                  <div>
                    <div className="font-bold text-navy-900">{p.code} <span className="ml-1 rounded bg-emerald-50 px-1.5 py-0.5 text-[10px] text-emerald-700">{p.discountType === 'PERCENT' ? `-${p.discountValue}%` : `-฿${p.discountValue}`}</span></div>
                    <div className="text-slate-500">{p.name} · ขั้นต่ำ {p.minNights} คืน · ใช้แล้ว {p.usedCount}/{p.maxUses || '∞'}</div>
                  </div>
                  <button onClick={() => togglePromo(p.id)}
                    className={`rounded-full px-3 py-1 text-[10px] font-bold ${p.active ? 'bg-emerald-100 text-emerald-700' : 'bg-slate-200 text-slate-600'}`}>
                    {p.active ? 'เปิดใช้งาน' : 'ปิดอยู่'}
                  </button>
                </div>
              ))}
            </div>
          </div>

          <div className="rounded-2xl border bg-white p-5 shadow-sm">
            <div className="mb-3 flex items-center justify-between">
              <h4 className="flex items-center gap-1.5 text-sm font-bold text-navy-900"><CalendarRange className="h-4 w-4 text-amber-500" /> ราคาตามฤดูกาล (Seasonal Rates)</h4>
              <button onClick={() => setShowSeasonForm(true)} className="rounded-lg bg-amber-500 px-3 py-1.5 text-[11px] font-bold text-white">+ เพิ่มช่วงราคา</button>
            </div>
            <div className="space-y-2.5">
              {seasons.map((sr) => (
                <div key={sr.id} className="flex items-center justify-between rounded-xl border p-3 text-xs">
                  <div>
                    <div className="font-bold text-navy-900">{sr.name} <span className="ml-1 rounded bg-amber-50 px-1.5 py-0.5 text-[10px] text-amber-800">×{sr.priceMultiplier}</span></div>
                    <div className="text-slate-500">{sr.startDate} → {sr.endDate} · {sr.roomType ? sr.roomType.name : 'ทุกประเภทห้อง'}</div>
                  </div>
                  <button onClick={() => deleteSeason(sr.id)} className="rounded-lg p-1.5 text-rose-500 hover:bg-rose-50"><Trash2 className="h-4 w-4" /></button>
                </div>
              ))}
            </div>
          </div>
        </div>
      )}

      {/* Edit Room Type Modal */}
      {editRt && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={saveRoomType} className="max-h-[90vh] w-full max-w-lg space-y-3 overflow-y-auto rounded-2xl bg-white p-6 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-navy-900">{editRt.id ? 'แก้ไขประเภทห้องพัก' : 'เพิ่มประเภทห้องพัก'}</h3>
              <button type="button" onClick={() => setEditRt(null)}><XCircle className="h-5 w-5 text-slate-400" /></button>
            </div>
            <div className="grid grid-cols-3 gap-2">
              <input required placeholder="Code (DLX)" value={editRt.code} onChange={(e) => setEditRt({ ...editRt, code: e.target.value })} className="rounded-xl border px-3 py-2 text-sm uppercase" />
              <input required type="number" placeholder="ราคา/คืน" value={editRt.basePrice} onChange={(e) => setEditRt({ ...editRt, basePrice: e.target.value })} className="col-span-2 rounded-xl border px-3 py-2 text-sm" />
            </div>
            <input required placeholder="ชื่อภาษาไทย" value={editRt.name} onChange={(e) => setEditRt({ ...editRt, name: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <input required placeholder="English Name" value={editRt.nameEn} onChange={(e) => setEditRt({ ...editRt, nameEn: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <div className="grid grid-cols-3 gap-2">
              <input type="number" placeholder="ขนาด (ตร.ม.)" value={editRt.sizeSqm} onChange={(e) => setEditRt({ ...editRt, sizeSqm: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
              <input type="number" placeholder="ผู้ใหญ่" value={editRt.maxAdults} onChange={(e) => setEditRt({ ...editRt, maxAdults: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
              <input type="number" placeholder="เด็ก" value={editRt.maxChildren} onChange={(e) => setEditRt({ ...editRt, maxChildren: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
            </div>
            <input required placeholder="ประเภทเตียง" value={editRt.bedType} onChange={(e) => setEditRt({ ...editRt, bedType: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <textarea rows={2} placeholder="คำอธิบาย" value={editRt.description || ''} onChange={(e) => setEditRt({ ...editRt, description: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <div className="space-y-1.5">
              <label className="text-xs font-semibold text-slate-600">URL รูปภาพ หรืออัปโหลดไฟล์</label>
              <input placeholder="https://..." value={editRt.imageUrl || ''} onChange={(e) => setEditRt({ ...editRt, imageUrl: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-xs" />
              <input type="file" accept="image/*" onChange={handleRtImageUpload} className="text-xs" />
            </div>
            <button type="submit" className="w-full rounded-xl bg-navy-900 py-2.5 text-sm font-bold text-gold-400">บันทึกประเภทห้องพัก</button>
          </form>
        </div>
      )}

      {/* Edit Room Modal */}
      {editRoom && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={saveRoom} className="w-full max-w-sm space-y-3 rounded-2xl bg-white p-6 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-navy-900">{editRoom.id ? 'แก้ไขห้องพัก' : 'เพิ่มห้องพักใหม่'}</h3>
              <button type="button" onClick={() => setEditRoom(null)}><XCircle className="h-5 w-5 text-slate-400" /></button>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <input required placeholder="เลขห้อง เช่น 601" value={editRoom.roomNumber} onChange={(e) => setEditRoom({ ...editRoom, roomNumber: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
              <input required type="number" min={1} placeholder="ชั้น" value={editRoom.floor} onChange={(e) => setEditRoom({ ...editRoom, floor: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
            </div>
            <select value={editRoom.roomTypeId} onChange={(e) => setEditRoom({ ...editRoom, roomTypeId: Number(e.target.value) })} className="w-full rounded-xl border px-3 py-2 text-sm">
              {roomTypes.map((rt) => <option key={rt.id} value={rt.id}>{rt.name} ({rt.code})</option>)}
            </select>
            <input placeholder="หมายเหตุ" value={editRoom.notes} onChange={(e) => setEditRoom({ ...editRoom, notes: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <button type="submit" className="w-full rounded-xl bg-navy-900 py-2.5 text-sm font-bold text-gold-400">บันทึกห้องพัก</button>
          </form>
        </div>
      )}

      {/* New Promo Modal */}
      {showPromoForm && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={createPromo} className="w-full max-w-md space-y-3 rounded-2xl bg-white p-6 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-navy-900">สร้างโค้ดส่วนลดใหม่</h3>
              <button type="button" onClick={() => setShowPromoForm(false)}><XCircle className="h-5 w-5 text-slate-400" /></button>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <input required placeholder="CODE เช่น SUMMER15" value={promoForm.code} onChange={(e) => setPromoForm({ ...promoForm, code: e.target.value })} className="rounded-xl border px-3 py-2 text-sm uppercase" />
              <select value={promoForm.discountType} onChange={(e) => setPromoForm({ ...promoForm, discountType: e.target.value })} className="rounded-xl border px-3 py-2 text-sm">
                <option value="PERCENT">เปอร์เซ็นต์ (%)</option>
                <option value="FIXED">จำนวนเงิน (บาท)</option>
              </select>
            </div>
            <input required placeholder="ชื่อโปรโมชัน" value={promoForm.name} onChange={(e) => setPromoForm({ ...promoForm, name: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <div className="grid grid-cols-3 gap-2">
              <input required type="number" step="0.01" placeholder="ส่วนลด" value={promoForm.discountValue} onChange={(e) => setPromoForm({ ...promoForm, discountValue: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
              <input required type="number" min={1} placeholder="ขั้นต่ำ(คืน)" value={promoForm.minNights} onChange={(e) => setPromoForm({ ...promoForm, minNights: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
              <input type="number" placeholder="จำนวนสิทธิ์" value={promoForm.maxUses} onChange={(e) => setPromoForm({ ...promoForm, maxUses: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
            </div>
            <div className="grid grid-cols-2 gap-2">
              <input type="date" value={promoForm.validFrom} onChange={(e) => setPromoForm({ ...promoForm, validFrom: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
              <input type="date" value={promoForm.validTo} onChange={(e) => setPromoForm({ ...promoForm, validTo: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
            </div>
            <button type="submit" className="w-full rounded-xl bg-navy-900 py-2.5 text-sm font-bold text-gold-400">บันทึกโปรโมชัน</button>
          </form>
        </div>
      )}

      {/* New Seasonal Rate Modal */}
      {showSeasonForm && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={createSeason} className="w-full max-w-md space-y-3 rounded-2xl bg-white p-6 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-navy-900">เพิ่มช่วงราคาตามฤดูกาล</h3>
              <button type="button" onClick={() => setShowSeasonForm(false)}><XCircle className="h-5 w-5 text-slate-400" /></button>
            </div>
            <input required placeholder="ชื่อช่วงเทศกาล" value={seasonForm.name} onChange={(e) => setSeasonForm({ ...seasonForm, name: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <select value={seasonForm.roomTypeId} onChange={(e) => setSeasonForm({ ...seasonForm, roomTypeId: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-sm">
              <option value="">ทุกประเภทห้องพัก</option>
              {roomTypes.map((rt) => <option key={rt.id} value={rt.id}>{rt.name}</option>)}
            </select>
            <div className="grid grid-cols-2 gap-2">
              <input type="date" value={seasonForm.startDate} onChange={(e) => setSeasonForm({ ...seasonForm, startDate: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
              <input type="date" value={seasonForm.endDate} onChange={(e) => setSeasonForm({ ...seasonForm, endDate: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
            </div>
            <input required type="number" step="0.05" min="0.5" placeholder="ตัวคูณราคา เช่น 1.25 = +25%" value={seasonForm.priceMultiplier} onChange={(e) => setSeasonForm({ ...seasonForm, priceMultiplier: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <button type="submit" className="w-full rounded-xl bg-amber-500 py-2.5 text-sm font-bold text-white">บันทึกช่วงราคา</button>
          </form>
        </div>
      )}
    </div>
  );
}
