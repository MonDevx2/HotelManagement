import React, { useCallback, useEffect, useState } from 'react';
import {
  LayoutDashboard,
  BedDouble,
  CalendarCheck,
  Users,
  CreditCard,
  Wrench,
  LogOut,
  RefreshCw,
  Plus,
  CheckCircle2,
  XCircle,
  Sparkles,
  Server,
  LogIn,
} from 'lucide-react';
import {
  apiRequest,
  formatTHB,
  getApiBaseUrl,
  isTauriRuntime,
  login,
  setApiBaseUrl,
  setAuthToken,
} from './lib/bridge';

type Tab = 'dashboard' | 'rooms' | 'reservations' | 'guests' | 'payments' | 'maintenance';

const ROOM_STATUS_STYLE: Record<string, string> = {
  AVAILABLE: 'border-emerald-300 bg-emerald-50 text-emerald-800',
  OCCUPIED: 'border-rose-300 bg-rose-50 text-rose-800',
  RESERVED: 'border-amber-300 bg-amber-50 text-amber-800',
  OUT_OF_ORDER: 'border-slate-300 bg-slate-200 text-slate-700',
};

const ROOM_STATUS_LABEL: Record<string, string> = {
  AVAILABLE: 'ว่าง',
  OCCUPIED: 'มีผู้เข้าพัก',
  RESERVED: 'ติดจอง',
  OUT_OF_ORDER: 'ปิดปรับปรุง',
};

const HK_LABEL: Record<string, string> = {
  CLEAN: 'สะอาด',
  DIRTY: 'รอทำความสะอาด',
  CLEANING: 'กำลังทำ',
  INSPECTING: 'รอตรวจ',
};

const RES_STATUS_LABEL: Record<string, string> = {
  PENDING: 'รอยืนยัน',
  CONFIRMED: 'ยืนยันแล้ว',
  CHECKED_IN: 'เข้าพักอยู่',
  CHECKED_OUT: 'เช็คเอาท์แล้ว',
  CANCELLED: 'ยกเลิก',
};

export default function App() {
  const [user, setUser] = useState<any>(null);
  const [apiUrl, setApiUrl] = useState(getApiBaseUrl());
  const [username, setUsername] = useState('frontdesk');
  const [password, setPassword] = useState('front123');
  const [authError, setAuthError] = useState('');
  const [authLoading, setAuthLoading] = useState(false);

  const [tab, setTab] = useState<Tab>('dashboard');
  const [loading, setLoading] = useState(false);
  const [toast, setToast] = useState('');

  const [summary, setSummary] = useState<any>(null);
  const [rooms, setRooms] = useState<any[]>([]);
  const [roomTypes, setRoomTypes] = useState<any[]>([]);
  const [reservations, setReservations] = useState<any[]>([]);
  const [guests, setGuests] = useState<any[]>([]);
  const [payments, setPayments] = useState<any[]>([]);
  const [tickets, setTickets] = useState<any[]>([]);

  const [showWalkIn, setShowWalkIn] = useState(false);
  const [walkIn, setWalkIn] = useState({
    roomTypeId: 1,
    firstName: '',
    lastName: '',
    phone: '',
    checkInDate: new Date().toISOString().split('T')[0],
    checkOutDate: new Date(Date.now() + 86400000 * 2).toISOString().split('T')[0],
    adults: 2,
    source: 'WALK_IN',
  });

  const [payModal, setPayModal] = useState<any>(null);
  const [payAmount, setPayAmount] = useState('');
  const [payMethod, setPayMethod] = useState('PROMPTPAY');

  const notify = (msg: string) => {
    setToast(msg);
    setTimeout(() => setToast(''), 3000);
  };

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [s, rm, rt, res, g, p, t] = await Promise.all([
        apiRequest('GET', '/api/v1/dashboard/summary'),
        apiRequest('GET', '/api/v1/rooms'),
        apiRequest('GET', '/api/v1/room-types'),
        apiRequest('GET', '/api/v1/reservations'),
        apiRequest('GET', '/api/v1/guests'),
        apiRequest('GET', '/api/v1/payments'),
        apiRequest('GET', '/api/v1/maintenance'),
      ]);
      setSummary(s);
      setRooms(rm);
      setRoomTypes(rt);
      setReservations(res);
      setGuests(g);
      setPayments(p);
      setTickets(t);
    } catch (e: any) {
      notify(`โหลดข้อมูลไม่สำเร็จ: ${e.message}`);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    if (user) loadAll();
  }, [user, loadAll]);

  async function handleLogin(e: React.FormEvent) {
    e.preventDefault();
    setAuthError('');
    setAuthLoading(true);
    try {
      await setApiBaseUrl(apiUrl);
      const data = await login(username, password);
      setUser(data.user);
    } catch (e: any) {
      setAuthError(e.message || 'ไม่สามารถเชื่อมต่อ Spring Boot 4 API');
    } finally {
      setAuthLoading(false);
    }
  }

  async function handleLogout() {
    await setAuthToken(null);
    setUser(null);
  }

  async function updateRoomStatus(id: number, status: string) {
    await apiRequest('PATCH', `/api/v1/rooms/${id}/status`, { status });
    notify('อัปเดตสถานะห้องพักเรียบร้อย');
    loadAll();
  }

  async function updateHousekeeping(id: number, housekeepingStatus: string) {
    await apiRequest('PATCH', `/api/v1/rooms/${id}/housekeeping`, { housekeepingStatus });
    notify('อัปเดตสถานะความสะอาดเรียบร้อย');
    loadAll();
  }

  async function handleCheckIn(id: number) {
    await apiRequest('POST', `/api/v1/reservations/${id}/check-in`, {});
    notify('เช็คอินสำเร็จ!');
    loadAll();
  }

  async function handleCheckOut(id: number) {
    await apiRequest('POST', `/api/v1/reservations/${id}/check-out`);
    notify('เช็คเอาท์สำเร็จ! ห้องถูกตั้งเป็นรอทำความสะอาด');
    loadAll();
  }

  async function handleCancel(id: number) {
    await apiRequest('POST', `/api/v1/reservations/${id}/cancel`);
    notify('ยกเลิกการจองเรียบร้อย');
    loadAll();
  }

  async function submitWalkIn(e: React.FormEvent) {
    e.preventDefault();
    await apiRequest('POST', '/api/v1/reservations', {
      ...walkIn,
      roomTypeId: Number(walkIn.roomTypeId),
      adults: Number(walkIn.adults),
      children: 0,
    });
    setShowWalkIn(false);
    notify('สร้างรายการจอง Walk-in สำเร็จ!');
    loadAll();
  }

  async function submitPayment(e: React.FormEvent) {
    e.preventDefault();
    await apiRequest('POST', '/api/v1/payments', {
      reservationId: payModal.id,
      amount: Number(payAmount),
      method: payMethod,
      note: `รับชำระผ่าน Front Desk (${user?.fullName})`,
    });
    setPayModal(null);
    notify('บันทึกการชำระเงินเรียบร้อย!');
    loadAll();
  }

  async function updateTicketStatus(id: number, status: string) {
    await apiRequest('PATCH', `/api/v1/maintenance/${id}/status`, { status });
    notify('อัปเดตสถานะใบแจ้งซ่อมเรียบร้อย');
    loadAll();
  }

  if (!user) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-navy-950 p-4">
        <div className="w-full max-w-md rounded-3xl border border-gold-400/20 bg-white p-8 shadow-2xl">
          <div className="mb-6 text-center">
            <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-navy-900 text-gold-400">
              <Sparkles className="h-6 w-6" />
            </div>
            <h1 className="mt-3 text-xl font-bold text-navy-900">Grand Aurora Front Desk</h1>
            <p className="mt-1 text-xs text-slate-500">
              Desktop PMS ({isTauriRuntime() ? 'Rust + Tauri Native' : 'Web Preview Mode'}) · Spring Boot 4 API
            </p>
          </div>

          <form onSubmit={handleLogin} className="space-y-4">
            <div>
              <label className="mb-1 flex items-center gap-1 text-xs font-semibold text-slate-600">
                <Server className="h-3.5 w-3.5" /> API Endpoint (Spring Boot 4)
              </label>
              <input value={apiUrl} onChange={(e) => setApiUrl(e.target.value)}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-slate-600">ชื่อผู้ใช้พนักงาน</label>
              <input required value={username} onChange={(e) => setUsername(e.target.value)}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-slate-600">รหัสผ่าน</label>
              <input required type="password" value={password} onChange={(e) => setPassword(e.target.value)}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm" />
            </div>
            {authError && <div className="rounded-xl bg-rose-50 p-3 text-xs text-rose-700">{authError}</div>}
            <button type="submit" disabled={authLoading}
              className="flex w-full items-center justify-center gap-2 rounded-xl bg-navy-900 py-3 text-sm font-semibold text-gold-400 hover:bg-navy-800">
              <LogIn className="h-4 w-4" /> {authLoading ? 'กำลังเข้าสู่ระบบ...' : 'เข้าสู่ระบบ Front Desk'}
            </button>
          </form>

          <div className="mt-5 rounded-xl bg-slate-50 p-3 text-[11px] text-slate-500">
            <div className="font-semibold text-slate-700">บัญชีทดสอบ:</div>
            <div>frontdesk / front123 (พนักงานต้อนรับ)</div>
            <div>admin / admin123 (ผู้ดูแลระบบ)</div>
          </div>
        </div>
      </div>
    );
  }

  const navItems: { id: Tab; label: string; icon: any }[] = [
    { id: 'dashboard', label: 'ภาพรวม', icon: LayoutDashboard },
    { id: 'rooms', label: 'ผังห้องพัก', icon: BedDouble },
    { id: 'reservations', label: 'การจอง / เช็คอิน', icon: CalendarCheck },
    { id: 'guests', label: 'ลูกค้า', icon: Users },
    { id: 'payments', label: 'การชำระเงิน', icon: CreditCard },
    { id: 'maintenance', label: 'แจ้งซ่อม', icon: Wrench },
  ];

  return (
    <div className="flex h-screen overflow-hidden bg-slate-100">
      {/* Sidebar */}
      <aside className="flex w-60 flex-col bg-navy-900 text-white">
        <div className="flex items-center gap-2.5 border-b border-white/10 px-5 py-4">
          <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-gold-400 text-navy-950">
            <Sparkles className="h-5 w-5" />
          </div>
          <div>
            <div className="text-sm font-bold text-gold-400">GRAND AURORA</div>
            <div className="text-[10px] text-slate-400">Front Desk · Rust Desktop</div>
          </div>
        </div>

        <nav className="flex-1 space-y-1 p-3">
          {navItems.map((item) => (
            <button
              key={item.id}
              onClick={() => setTab(item.id)}
              className={`flex w-full items-center gap-3 rounded-xl px-3.5 py-2.5 text-sm font-medium transition ${
                tab === item.id ? 'bg-gold-400 text-navy-950' : 'text-slate-300 hover:bg-white/10 hover:text-white'
              }`}
            >
              <item.icon className="h-4 w-4" /> {item.label}
            </button>
          ))}
        </nav>

        <div className="border-t border-white/10 p-4">
          <div className="text-xs font-semibold">{user.fullName}</div>
          <div className="text-[11px] text-slate-400">{user.roleName}</div>
          <button
            onClick={handleLogout}
            className="mt-3 flex w-full items-center justify-center gap-1.5 rounded-lg border border-white/20 py-1.5 text-xs hover:bg-white/10"
          >
            <LogOut className="h-3.5 w-3.5" /> ออกจากระบบ
          </button>
        </div>
      </aside>

      {/* Main */}
      <main className="flex flex-1 flex-col overflow-hidden">
        <header className="flex items-center justify-between border-b bg-white px-6 py-3.5">
          <h2 className="text-lg font-bold text-navy-900">
            {navItems.find((n) => n.id === tab)?.label}
          </h2>
          <div className="flex items-center gap-3">
            {toast && <span className="rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-700">{toast}</span>}
            <button onClick={() => setShowWalkIn(true)}
              className="flex items-center gap-1.5 rounded-lg bg-navy-900 px-3.5 py-2 text-xs font-semibold text-gold-400 hover:bg-navy-800">
              <Plus className="h-3.5 w-3.5" /> จอง Walk-in
            </button>
            <button onClick={loadAll}
              className="flex items-center gap-1.5 rounded-lg border px-3 py-2 text-xs font-medium text-slate-600 hover:bg-slate-50">
              <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} /> รีเฟรช
            </button>
          </div>
        </header>

        <div className="flex-1 overflow-y-auto p-6">
          {tab === 'dashboard' && summary && (
            <div className="space-y-6">
              <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
                <StatCard label="อัตราเข้าพัก (Occupancy)" value={`${summary.occupancyRate}%`} sub={`${summary.occupiedRooms + summary.reservedRooms}/${summary.totalRooms} ห้อง`} color="bg-navy-900 text-gold-400" />
                <StatCard label="ห้องว่างพร้อมขาย" value={summary.availableRooms} sub={`รอทำความสะอาด ${summary.dirtyRooms} ห้อง`} color="bg-emerald-600 text-white" />
                <StatCard label="เช็คอิน / เช็คเอาท์วันนี้" value={`${summary.arrivalsToday} / ${summary.departuresToday}`} sub={`ใบแจ้งซ่อมค้าง ${summary.openMaintenanceTickets} งาน`} color="bg-amber-500 text-white" />
                <StatCard label="รายรับรวมที่ชำระแล้ว" value={formatTHB(summary.totalRevenue)} sub="ยอดรวมจากระบบการชำระเงิน" color="bg-sky-600 text-white" />
              </div>

              <div className="rounded-2xl border bg-white p-5">
                <h3 className="mb-3 text-sm font-bold text-navy-900">รายการจองล่าสุด</h3>
                <table className="w-full text-left text-xs">
                  <thead className="border-b text-slate-500">
                    <tr><th className="py-2">รหัส</th><th>ผู้เข้าพัก</th><th>ประเภทห้อง</th><th>เช็คอิน</th><th>ห้อง</th><th>สถานะ</th></tr>
                  </thead>
                  <tbody className="divide-y">
                    {reservations.slice(0, 6).map((r) => (
                      <tr key={r.id}>
                        <td className="py-2.5 font-semibold text-navy-900">{r.confirmationCode}</td>
                        <td>{r.guest.firstName} {r.guest.lastName}</td>
                        <td>{r.roomType.name}</td>
                        <td>{r.checkInDate}</td>
                        <td>{r.room ? `ห้อง ${r.room.roomNumber}` : '-'}</td>
                        <td><span className="rounded-full bg-slate-100 px-2.5 py-0.5 font-medium">{RES_STATUS_LABEL[r.status] || r.status}</span></td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            </div>
          )}

          {tab === 'rooms' && (
            <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4 xl:grid-cols-5">
              {rooms.map((rm) => (
                <div key={rm.id} className={`rounded-2xl border-2 p-4 shadow-sm ${ROOM_STATUS_STYLE[rm.status] || ''}`}>
                  <div className="flex items-center justify-between">
                    <span className="text-xl font-bold">{rm.roomNumber}</span>
                    <span className="rounded-full bg-white/70 px-2 py-0.5 text-[10px] font-bold">{rm.roomType.code}</span>
                  </div>
                  <div className="mt-1 text-xs font-medium">{ROOM_STATUS_LABEL[rm.status]} · ชั้น {rm.floor}</div>
                  <div className="mt-0.5 text-[11px] opacity-80">ความสะอาด: {HK_LABEL[rm.housekeepingStatus]}</div>
                  <div className="mt-3 space-y-1.5">
                    <select value={rm.status} onChange={(e) => updateRoomStatus(rm.id, e.target.value)}
                      className="w-full rounded-lg border border-black/10 bg-white/90 px-2 py-1 text-[11px] text-slate-800">
                      <option value="AVAILABLE">ว่าง</option>
                      <option value="OCCUPIED">มีผู้เข้าพัก</option>
                      <option value="RESERVED">ติดจอง</option>
                      <option value="OUT_OF_ORDER">ปิดปรับปรุง</option>
                    </select>
                    <select value={rm.housekeepingStatus} onChange={(e) => updateHousekeeping(rm.id, e.target.value)}
                      className="w-full rounded-lg border border-black/10 bg-white/90 px-2 py-1 text-[11px] text-slate-800">
                      <option value="CLEAN">สะอาด</option>
                      <option value="DIRTY">รอทำความสะอาด</option>
                      <option value="CLEANING">กำลังทำความสะอาด</option>
                      <option value="INSPECTING">รอตรวจสอบ</option>
                    </select>
                  </div>
                </div>
              ))}
            </div>
          )}

          {tab === 'reservations' && (
            <div className="overflow-x-auto rounded-2xl border bg-white p-5">
              <table className="w-full text-left text-xs">
                <thead className="border-b text-slate-500">
                  <tr>
                    <th className="py-2">รหัส</th><th>ผู้เข้าพัก</th><th>ห้อง</th><th>เข้า-ออก</th>
                    <th>ยอดรวม</th><th>ชำระแล้ว</th><th>สถานะ</th><th className="text-right">จัดการ</th>
                  </tr>
                </thead>
                <tbody className="divide-y">
                  {reservations.map((r) => (
                    <tr key={r.id}>
                      <td className="py-3 font-bold text-navy-900">{r.confirmationCode}</td>
                      <td>{r.guest.firstName} {r.guest.lastName}<div className="text-[11px] text-slate-400">{r.guest.phone}</div></td>
                      <td>{r.room ? `ห้อง ${r.room.roomNumber}` : r.roomType.code}</td>
                      <td>{r.checkInDate} → {r.checkOutDate}</td>
                      <td className="font-semibold">{formatTHB(r.totalAmount)}</td>
                      <td className="text-emerald-700">{formatTHB(r.paidAmount)}</td>
                      <td><span className="rounded-full bg-slate-100 px-2.5 py-0.5 font-semibold">{RES_STATUS_LABEL[r.status]}</span></td>
                      <td className="space-x-1.5 text-right whitespace-nowrap">
                        {(r.status === 'PENDING' || r.status === 'CONFIRMED') && (
                          <button onClick={() => handleCheckIn(r.id)} className="rounded-lg bg-emerald-600 px-2.5 py-1 text-[11px] font-semibold text-white hover:bg-emerald-700">เช็คอิน</button>
                        )}
                        {r.status === 'CHECKED_IN' && (
                          <button onClick={() => handleCheckOut(r.id)} className="rounded-lg bg-amber-500 px-2.5 py-1 text-[11px] font-semibold text-white hover:bg-amber-600">เช็คเอาท์</button>
                        )}
                        <button onClick={() => { setPayModal(r); setPayAmount(String(Math.max(0, r.totalAmount - r.paidAmount))); }}
                          className="rounded-lg bg-sky-600 px-2.5 py-1 text-[11px] font-semibold text-white hover:bg-sky-700">รับชำระ</button>
                        {(r.status === 'PENDING' || r.status === 'CONFIRMED') && (
                          <button onClick={() => handleCancel(r.id)} className="rounded-lg bg-rose-50 px-2 py-1 text-[11px] font-semibold text-rose-600 hover:bg-rose-100">ยกเลิก</button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {tab === 'guests' && (
            <div className="rounded-2xl border bg-white p-5">
              <table className="w-full text-left text-xs">
                <thead className="border-b text-slate-500">
                  <tr><th className="py-2">ชื่อ-นามสกุล</th><th>เบอร์โทร</th><th>อีเมล</th><th>เลขเอกสาร</th><th>สัญชาติ</th><th>ระดับ VIP</th></tr>
                </thead>
                <tbody className="divide-y">
                  {guests.map((g) => (
                    <tr key={g.id}>
                      <td className="py-3 font-semibold">{g.firstName} {g.lastName}</td>
                      <td>{g.phone}</td>
                      <td>{g.email || '-'}</td>
                      <td>{g.idNumber || '-'}</td>
                      <td>{g.nationality}</td>
                      <td><span className="rounded-full bg-gold-400/20 px-2.5 py-0.5 font-semibold text-navy-900">{g.vipLevel}</span></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {tab === 'payments' && (
            <div className="rounded-2xl border bg-white p-5">
              <table className="w-full text-left text-xs">
                <thead className="border-b text-slate-500">
                  <tr><th className="py-2">เลขที่ใบเสร็จ</th><th>รหัสการจอง (ID)</th><th>วิธีชำระ</th><th>จำนวนเงิน</th><th>สถานะ</th><th>หมายเหตุ</th></tr>
                </thead>
                <tbody className="divide-y">
                  {payments.map((p) => (
                    <tr key={p.id}>
                      <td className="py-3 font-semibold">{p.paymentReference}</td>
                      <td>#{p.reservationId}</td>
                      <td>{p.method}</td>
                      <td className="font-bold text-emerald-700">{formatTHB(p.amount)}</td>
                      <td><span className="rounded-full bg-emerald-50 px-2 py-0.5 font-semibold text-emerald-700">{p.status}</span></td>
                      <td>{p.note || '-'}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {tab === 'maintenance' && (
            <div className="grid gap-4 md:grid-cols-2">
              {tickets.map((t) => (
                <div key={t.id} className="rounded-2xl border bg-white p-5 shadow-sm">
                  <div className="flex items-start justify-between">
                    <div>
                      <span className="rounded-md bg-rose-50 px-2 py-0.5 text-[10px] font-bold text-rose-700">{t.priority}</span>
                      <h4 className="mt-1 font-bold text-navy-900">ห้อง {t.room?.roomNumber}: {t.title}</h4>
                      <p className="mt-1 text-xs text-slate-600">{t.description}</p>
                      <div className="mt-2 text-[11px] text-slate-400">ผู้รับผิดชอบ: {t.assignedTo || '-'}</div>
                    </div>
                    <select value={t.status} onChange={(e) => updateTicketStatus(t.id, e.target.value)}
                      className="rounded-lg border px-2 py-1 text-xs">
                      <option value="OPEN">OPEN</option>
                      <option value="IN_PROGRESS">IN_PROGRESS</option>
                      <option value="RESOLVED">RESOLVED</option>
                      <option value="CANCELLED">CANCELLED</option>
                    </select>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      </main>

      {/* Walk-in Modal */}
      {showWalkIn && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={submitWalkIn} className="w-full max-w-md space-y-3 rounded-2xl bg-white p-6 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-navy-900">สร้างการจอง Walk-in</h3>
              <button type="button" onClick={() => setShowWalkIn(false)}><XCircle className="h-5 w-5 text-slate-400" /></button>
            </div>
            <select value={walkIn.roomTypeId} onChange={(e) => setWalkIn({ ...walkIn, roomTypeId: Number(e.target.value) })}
              className="w-full rounded-xl border px-3 py-2 text-sm">
              {roomTypes.map((rt) => <option key={rt.id} value={rt.id}>{rt.name} ({formatTHB(rt.basePrice)}/คืน)</option>)}
            </select>
            <div className="grid grid-cols-2 gap-2">
              <input required placeholder="ชื่อจริง" value={walkIn.firstName} onChange={(e) => setWalkIn({ ...walkIn, firstName: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
              <input required placeholder="นามสกุล" value={walkIn.lastName} onChange={(e) => setWalkIn({ ...walkIn, lastName: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
            </div>
            <input required placeholder="เบอร์โทรศัพท์" value={walkIn.phone} onChange={(e) => setWalkIn({ ...walkIn, phone: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <div className="grid grid-cols-2 gap-2">
              <input type="date" value={walkIn.checkInDate} onChange={(e) => setWalkIn({ ...walkIn, checkInDate: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
              <input type="date" value={walkIn.checkOutDate} onChange={(e) => setWalkIn({ ...walkIn, checkOutDate: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
            </div>
            <button type="submit" className="w-full rounded-xl bg-navy-900 py-2.5 text-sm font-semibold text-gold-400">
              บันทึกการจอง
            </button>
          </form>
        </div>
      )}

      {/* Payment Modal */}
      {payModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={submitPayment} className="w-full max-w-sm space-y-3 rounded-2xl bg-white p-6 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-navy-900">รับชำระเงิน {payModal.confirmationCode}</h3>
              <button type="button" onClick={() => setPayModal(null)}><XCircle className="h-5 w-5 text-slate-400" /></button>
            </div>
            <input type="number" step="0.01" required value={payAmount} onChange={(e) => setPayAmount(e.target.value)}
              className="w-full rounded-xl border px-3 py-2 text-sm" placeholder="จำนวนเงิน (บาท)" />
            <select value={payMethod} onChange={(e) => setPayMethod(e.target.value)}
              className="w-full rounded-xl border px-3 py-2 text-sm">
              <option value="PROMPTPAY">พร้อมเพย์ (PromptPay)</option>
              <option value="CASH">เงินสด (Cash)</option>
              <option value="CREDIT_CARD">บัตรเครดิต (Credit Card)</option>
              <option value="BANK_TRANSFER">โอนผ่านธนาคาร (Transfer)</option>
            </select>
            <button type="submit" className="flex w-full items-center justify-center gap-1.5 rounded-xl bg-emerald-600 py-2.5 text-sm font-semibold text-white">
              <CheckCircle2 className="h-4 w-4" /> ยืนยันการรับชำระ
            </button>
          </form>
        </div>
      )}
    </div>
  );
}

function StatCard({ label, value, sub, color }: { label: string; value: any; sub: string; color: string }) {
  return (
    <div className={`rounded-2xl p-5 shadow-sm ${color}`}>
      <div className="text-xs opacity-80">{label}</div>
      <div className="mt-1 text-2xl font-bold">{value}</div>
      <div className="mt-1 text-[11px] opacity-75">{sub}</div>
    </div>
  );
}
