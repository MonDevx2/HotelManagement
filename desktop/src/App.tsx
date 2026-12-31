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
  Receipt,
  Printer,
  BarChart3,
  Package,
  Settings2,
  ShieldCheck,
  Bell,
  Eye,
  Undo2,
  Plane,
} from 'lucide-react';
import {
  apiRequest,
  formatTHB,
  getApiBaseUrl,
  isTauriRuntime,
  login,
  loginWithHrm,
  CODE_NEEDED,
  setApiBaseUrl,
  setAuthToken,
  setSessionEndedHandler,
  usesHrmLogin,
  localDate,
} from './lib/bridge';
import ReportsTab from './components/ReportsTab';
import InventoryTab from './components/InventoryTab';
import RoomRateSetupTab from './components/RoomRateSetupTab';
import ChangeStayModal from './components/ChangeStayModal';
import MyShiftReport from './components/MyShiftReport';
import RefundsTab from './components/RefundsTab';
import CloseBookingModal from './components/CloseBookingModal';
import StaffAuditTab from './components/StaffAuditTab';
import NotificationsTab from './components/NotificationsTab';
import StayGuestsModal from './components/StayGuestsModal';
import Tm30Tab, { countWaiting } from './components/Tm30Tab';

type Tab =
  | 'dashboard'
  | 'rooms'
  | 'reservations'
  | 'guests'
  | 'tm30'
  | 'payments'
  | 'refunds'
  | 'reports'
  | 'inventory'
  | 'setup'
  | 'maintenance'
  | 'staff'
  | 'notifications';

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
  NO_SHOW: 'ไม่มาพัก',
};

const CHARGE_LABEL: Record<string, string> = {
  ROOM_SERVICE: 'รูมเซอร์วิส',
  MINIBAR: 'มินิบาร์',
  LAUNDRY: 'ซักรีด',
  BREAKFAST: 'อาหารเช้าเพิ่มเติม',
  SPA: 'สปา',
  LATE_CHECKOUT: 'เช็คเอาท์ช้า',
  OTHER: 'อื่นๆ',
};

export default function App() {
  const [user, setUser] = useState<any>(null);
  const [apiUrl, setApiUrl] = useState(getApiBaseUrl());
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [needsCode, setNeedsCode] = useState(false);
  const [code, setCode] = useState('');
  const [hrmLogin, setHrmLogin] = useState(false);
  const [emergency, setEmergency] = useState(false);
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
  const [inventoryItems, setInventoryItems] = useState<any[]>([]);

  // Walk-in Modal
  const [showWalkIn, setShowWalkIn] = useState(false);
  const [walkIn, setWalkIn] = useState({
    roomTypeId: 1,
    firstName: '',
    lastName: '',
    phone: '',
    checkInDate: localDate(),
    checkOutDate: localDate(2),
    adults: 2,
    promoCode: '',
    source: 'WALK_IN',
  });

  // Payment Modal & Slip Preview
  const [unpaidCheckout, setUnpaidCheckout] = useState<any>(null);
  const [unpaidReason, setUnpaidReason] = useState('');
  const [changing, setChanging] = useState<any>(null);
  const [registering, setRegistering] = useState<any>(null);
  const [tm30Waiting, setTm30Waiting] = useState(0);
  const [closing, setClosing] = useState<{ booking: any; noShow: boolean } | null>(null);
  const [payModal, setPayModal] = useState<any>(null);
  const [payAmount, setPayAmount] = useState('');
  const [payMethod, setPayMethod] = useState('PROMPTPAY');
  const [previewSlip, setPreviewSlip] = useState<any>(null);

  // Folio & Receipt Modal
  const [folioDetail, setFolioDetail] = useState<any>(null);
  const [folioLoading, setFolioLoading] = useState(false);
  const [chargeMode, setChargeMode] = useState<'inventory' | 'manual'>('inventory');
  const [invCharge, setInvCharge] = useState({ itemId: '', quantity: 1 });
  const [chargeForm, setChargeForm] = useState({
    category: 'ROOM_SERVICE',
    description: '',
    quantity: 1,
    unitPrice: '',
  });

  // Maintenance Ticket Modal
  const [showNewTicket, setShowNewTicket] = useState(false);
  const [ticketForm, setTicketForm] = useState({
    roomId: 1,
    title: '',
    description: '',
    priority: 'MEDIUM',
    assignedTo: 'ทีมช่างประจำกะ',
  });

  const notify = useCallback((msg: string) => {
    setToast(msg);
    setTimeout(() => setToast(''), 3500);
  }, []);

  const loadAll = useCallback(async () => {
    if (!user) return;
    setLoading(true);
    try {
      const role = user.role;
      const canFront = role === 'ADMIN' || role === 'MANAGER' || role === 'RECEPTIONIST';

      const [s, rm, rt, t, inv] = await Promise.all([
        apiRequest('GET', '/api/v1/dashboard/summary'),
        apiRequest('GET', '/api/v1/rooms'),
        apiRequest('GET', '/api/v1/room-types'),
        apiRequest('GET', '/api/v1/maintenance'),
        apiRequest('GET', '/api/v1/inventory'),
      ]);
      setSummary(s);
      setRooms(rm);
      setRoomTypes(rt);
      setTickets(t);
      setInventoryItems(inv);

      if (canFront) {
        const [res, g, p, tm30] = await Promise.all([
          apiRequest('GET', '/api/v1/reservations'),
          apiRequest('GET', '/api/v1/guests'),
          apiRequest('GET', '/api/v1/payments'),
          apiRequest('GET', '/api/v1/tm30'),
        ]);
        setReservations(res);
        setGuests(g);
        setPayments(p);
        setTm30Waiting(countWaiting(tm30));
      }
    } catch (e: any) {
      notify(`โหลดข้อมูลไม่สำเร็จ: ${e.message}`);
    } finally {
      setLoading(false);
    }
  }, [user, notify]);

  useEffect(() => {
    if (user) loadAll();
  }, [user, loadAll]);

  // Which sign-in this server uses. handleLogin asks again, so a failure here only leaves the plain form.
  const checkLogin = useCallback(async (url: string) => {
    try {
      await setApiBaseUrl(url);
      setHrmLogin(await usesHrmLogin());
    } catch {
      setHrmLogin(false);
    }
  }, []);

  useEffect(() => {
    checkLogin(getApiBaseUrl());
    setSessionEndedHandler(() => {
      setAuthToken(null);
      setUser(null);
      setAuthError('เซสชันสิ้นสุดแล้ว กรุณาเข้าสู่ระบบใหม่');
    });
  }, [checkLogin]);

  // An unattended screen must close too when the account loses access, and follow a new role.
  const userId = user?.id;
  useEffect(() => {
    if (!userId) return;
    const timer = setInterval(() => {
      apiRequest('GET', '/api/v1/auth/me')
        .then((me) => setUser((old: any) => (old && old.role !== me.role ? me : old)))
        .catch(() => {}); // offline: keep the screen
    }, 30_000);
    return () => clearInterval(timer);
  }, [userId]);

  async function handleLogin(e: React.FormEvent) {
    e.preventDefault();
    setAuthError('');
    setAuthLoading(true);
    try {
      await setApiBaseUrl(apiUrl);
      // Asked before every sign-in, so a BF-HRM password is never sent to BFhotel by mistake
      const hrm = await usesHrmLogin();
      setHrmLogin(hrm);
      const data =
        hrm && !emergency
          ? await loginWithHrm(username, password, needsCode ? code : undefined)
          : await login(username, password);
      setUser(data.user);
      setPassword('');
      forgetCode();
      setEmergency(false);
      setTab('dashboard');
    } catch (e: any) {
      if (e.message === CODE_NEEDED) setNeedsCode(true);
      else setAuthError(e.message || 'เข้าสู่ระบบไม่สำเร็จ');
    } finally {
      setAuthLoading(false);
    }
  }

  function forgetCode() {
    setNeedsCode(false);
    setCode('');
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
    try {
      const res = await apiRequest('POST', `/api/v1/reservations/${id}/check-in`, {});
      notify(`เช็คอินสำเร็จ! ห้อง ${res.room.roomNumber}`);
      if (!res.onlineCheckInAt) setRegistering(res);
      loadAll();
    } catch (err: any) {
      notify(err.message);
    }
  }

  async function handleCheckOut(res: any) {
    if (res.totalAmount > res.paidAmount && (user?.role === 'ADMIN' || user?.role === 'MANAGER')) {
      setUnpaidReason('');
      setUnpaidCheckout(res);
      return;
    }
    await checkOut(res.id);
  }

  async function checkOut(id: number, reason?: string) {
    try {
      await apiRequest('POST', `/api/v1/reservations/${id}/check-out`, reason ? { allowUnpaid: true, reason } : {});
      setUnpaidCheckout(null);
      notify('เช็คเอาท์สำเร็จ! ห้องถูกตั้งเป็นรอทำความสะอาด');
      loadAll();
    } catch (err: any) {
      notify(err.message);
    }
  }

  async function submitWalkIn(e: React.FormEvent) {
    e.preventDefault();
    try {
      await apiRequest('POST', '/api/v1/reservations', {
        ...walkIn,
        roomTypeId: Number(walkIn.roomTypeId),
        adults: Number(walkIn.adults),
        children: 0,
        promoCode: walkIn.promoCode.trim() || undefined,
      });
      setShowWalkIn(false);
      notify('สร้างรายการจอง Walk-in สำเร็จ!');
      loadAll();
    } catch (err: any) {
      notify(err.message);
    }
  }

  async function submitPayment(e: React.FormEvent) {
    e.preventDefault();
    try {
      await apiRequest('POST', '/api/v1/payments', {
        reservationId: payModal.id,
        amount: Number(payAmount),
        method: payMethod,
        note: `รับชำระผ่าน Front Desk (${user?.fullName})`,
      });
      setPayModal(null);
      notify('บันทึกการชำระเงินเรียบร้อย!');
      loadAll();
    } catch (err: any) {
      notify(err.message);
    }
  }

  async function handleVerifyPayment(id: number, approve: boolean) {
    try {
      await apiRequest('PATCH', `/api/v1/payments/${id}/${approve ? 'verify' : 'reject'}`, {
        note: approve ? `อนุมัติโดย ${user?.fullName}` : `ปฏิเสธโดย ${user?.fullName}`,
      });
      notify(approve ? 'อนุมัติสลิปและตัดยอดเรียบร้อย!' : 'ปฏิเสธสลิปเรียบร้อย');
      setPreviewSlip(null);
      loadAll();
    } catch (e: any) {
      notify(e.message);
    }
  }

  async function openFolio(reservationId: number) {
    setFolioLoading(true);
    try {
      const detail = await apiRequest('GET', `/api/v1/reservations/${reservationId}`);
      setFolioDetail(detail);
      const minibar = inventoryItems.filter((it) => it.unitPrice > 0);
      if (minibar.length > 0 && !invCharge.itemId) {
        setInvCharge({ itemId: String(minibar[0].id), quantity: 1 });
      }
    } catch (e: any) {
      notify(`โหลด Folio ไม่สำเร็จ: ${e.message}`);
    } finally {
      setFolioLoading(false);
    }
  }

  async function submitCharge(e: React.FormEvent) {
    e.preventDefault();
    if (!folioDetail) return;
    const resId = folioDetail.reservation.id;
    try {
      if (chargeMode === 'inventory') {
        await apiRequest('POST', '/api/v1/inventory/charge-folio', {
          reservationId: resId,
          itemId: Number(invCharge.itemId),
          quantity: Number(invCharge.quantity),
        });
        notify('เบิกมินิบาร์ ตัดสต็อก และคิดเข้าบิลเรียบร้อย!');
      } else {
        await apiRequest('POST', `/api/v1/reservations/${resId}/charges`, {
          category: chargeForm.category,
          description: chargeForm.description,
          quantity: Number(chargeForm.quantity),
          unitPrice: Number(chargeForm.unitPrice),
        });
        setChargeForm({ category: 'ROOM_SERVICE', description: '', quantity: 1, unitPrice: '' });
        notify('เพิ่มค่าใช้จ่ายเสริมเรียบร้อย!');
      }
      await openFolio(resId);
      loadAll();
    } catch (err: any) {
      notify(err.message);
    }
  }

  async function updateTicketStatus(id: number, status: string) {
    await apiRequest('PATCH', `/api/v1/maintenance/${id}/status`, { status });
    notify('อัปเดตสถานะใบแจ้งซ่อมเรียบร้อย');
    loadAll();
  }

  async function submitNewTicket(e: React.FormEvent) {
    e.preventDefault();
    await apiRequest('POST', '/api/v1/maintenance', {
      roomId: Number(ticketForm.roomId),
      title: ticketForm.title,
      description: ticketForm.description,
      priority: ticketForm.priority,
      assignedTo: ticketForm.assignedTo,
    });
    setShowNewTicket(false);
    setTicketForm({ roomId: rooms[0]?.id || 1, title: '', description: '', priority: 'MEDIUM', assignedTo: 'ทีมช่างประจำกะ' });
    notify('สร้างใบแจ้งซ่อมใหม่สำเร็จ!');
    loadAll();
  }

  if (!user) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-gradient-to-br from-navy-950 via-navy-900 to-[#14213d] p-4">
        <div className="w-full max-w-md rounded-3xl border border-gold-400/25 bg-white p-8 shadow-2xl">
          <div className="mb-6 text-center">
            <div className="mx-auto flex h-13 w-13 items-center justify-center rounded-2xl bg-navy-900 p-3 text-gold-400 shadow-lg">
              <Sparkles className="h-7 w-7" />
            </div>
            <h1 className="mt-3 text-xl font-bold text-navy-900">BFhotel Front Desk PMS</h1>
            <p className="mt-1 text-xs text-slate-500">
              {isTauriRuntime() ? 'Rust + Tauri v2 Native Desktop' : 'Web Preview Mode'} · Spring Boot 4 + Flyway
            </p>
          </div>

          <form onSubmit={handleLogin} className="space-y-4">
            <div>
              <label className="mb-1 flex items-center gap-1 text-xs font-semibold text-slate-600">
                <Server className="h-3.5 w-3.5" /> ที่อยู่เซิร์ฟเวอร์
              </label>
              <input value={apiUrl} onChange={(e) => setApiUrl(e.target.value)} onBlur={() => checkLogin(apiUrl)}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-slate-600">
                {!hrmLogin ? 'ชื่อผู้ใช้พนักงาน' : emergency ? 'ชื่อผู้ใช้ของบัญชีฉุกเฉิน' : 'อีเมลที่ใช้กับ BF-HRM'}
              </label>
              <input required autoComplete="off" value={username}
                onChange={(e) => { setUsername(e.target.value); forgetCode(); }}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm" />
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-slate-600">
                {hrmLogin && !emergency ? 'รหัสผ่าน BF-HRM' : 'รหัสผ่าน'}
              </label>
              <input required type="password" value={password} onChange={(e) => setPassword(e.target.value)}
                className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm" />
            </div>
            {hrmLogin && !emergency && needsCode && (
              <div>
                <label className="mb-1 block text-xs font-semibold text-slate-600">
                  รหัส 6 หลักจากแอปยืนยันตัวตน หรือรหัสสำรอง
                </label>
                <input required autoFocus autoComplete="one-time-code" maxLength={20} value={code}
                  onChange={(e) => setCode(e.target.value)}
                  className="w-full rounded-xl border border-slate-200 px-3 py-2 text-sm" />
              </div>
            )}
            {authError && <div className="rounded-xl bg-rose-50 p-3 text-xs text-rose-700">{authError}</div>}
            <button type="submit" disabled={authLoading}
              className="flex w-full items-center justify-center gap-2 rounded-xl bg-navy-900 py-3 text-sm font-bold text-gold-400 hover:bg-navy-800">
              <LogIn className="h-4 w-4" /> {authLoading ? 'กำลังเข้าสู่ระบบ...' : 'เข้าสู่ระบบ Front Desk'}
            </button>
          </form>

          {hrmLogin && (
            <button type="button" onClick={() => { setEmergency(!emergency); setUsername(''); setPassword(''); forgetCode(); setAuthError(''); }}
              className="mt-4 w-full text-center text-xs text-slate-500 underline hover:text-navy-900">
              {emergency ? 'กลับไปใช้บัญชี BF-HRM' : 'BF-HRM ใช้งานไม่ได้? เข้าด้วยบัญชีฉุกเฉิน'}
            </button>
          )}
        </div>
      </div>
    );
  }

  const isAdminOrManager = user.role === 'ADMIN' || user.role === 'MANAGER';
  const canFront = isAdminOrManager || user.role === 'RECEPTIONIST';
  const pendingSlipCount = payments.filter((p) => p.status === 'PENDING').length;

  const navItems: { id: Tab; label: string; icon: any; show: boolean; badge?: number }[] = [
    { id: 'dashboard', label: 'ภาพรวม', icon: LayoutDashboard, show: true },
    { id: 'rooms', label: 'ผังห้องพัก', icon: BedDouble, show: true },
    { id: 'reservations', label: 'การจอง / เช็คอิน', icon: CalendarCheck, show: canFront },
    { id: 'guests', label: 'ลูกค้า', icon: Users, show: canFront },
    { id: 'tm30', label: 'แจ้ง ตม. (TM30)', icon: Plane, show: canFront, badge: tm30Waiting },
    { id: 'payments', label: 'การชำระเงิน', icon: CreditCard, show: canFront, badge: pendingSlipCount },
    { id: 'refunds', label: 'คืนเงิน', icon: Undo2, show: canFront },
    { id: 'reports', label: isAdminOrManager ? 'รายงาน & Night Audit' : 'ยอดกะของฉัน', icon: BarChart3, show: canFront },
    { id: 'inventory', label: 'คลังสินค้า & มินิบาร์', icon: Package, show: true },
    { id: 'setup', label: 'ห้อง / ราคา / โปรฯ', icon: Settings2, show: isAdminOrManager },
    { id: 'maintenance', label: 'แจ้งซ่อม', icon: Wrench, show: true },
    { id: 'notifications', label: 'แจ้งเตือน LINE/Email', icon: Bell, show: canFront },
    { id: 'staff', label: 'พนักงาน & Audit', icon: ShieldCheck, show: isAdminOrManager },
  ];

  return (
    <div className="flex h-screen overflow-hidden bg-slate-100">
      {/* Sidebar */}
      <aside className="flex w-64 flex-col bg-gradient-to-b from-navy-950 via-navy-900 to-[#111d36] text-white shadow-xl print:hidden">
        <div className="flex items-center gap-3 border-b border-white/10 px-5 py-4">
          <div className="flex h-10 w-10 items-center justify-center rounded-2xl bg-gradient-to-br from-gold-400 to-gold-500 text-navy-950 shadow-lg">
            <Sparkles className="h-5 w-5" />
          </div>
          <div>
            <div className="text-sm font-bold tracking-wider text-gold-400">BFHOTEL</div>
            <div className="text-[10px] tracking-wide text-slate-400">Front Desk · Rust Desktop</div>
          </div>
        </div>

        <nav className="flex-1 space-y-1 overflow-y-auto p-3">
          {navItems.filter((n) => n.show).map((item) => (
            <button
              key={item.id}
              onClick={() => setTab(item.id)}
              className={`flex w-full items-center justify-between rounded-xl px-3.5 py-2 text-xs font-semibold transition duration-150 ${
                tab === item.id
                  ? 'bg-gradient-to-r from-gold-400 to-[#e2be52] text-navy-950 shadow-[0_6px_16px_-6px_rgba(212,175,55,0.65)]'
                  : 'text-slate-300 hover:bg-white/10 hover:text-white'
              }`}
            >
              <span className="flex items-center gap-2.5">
                <item.icon className="h-4 w-4 shrink-0" /> {item.label}
              </span>
              {item.badge && item.badge > 0 ? (
                <span className="rounded-full bg-rose-500 px-1.5 py-0.5 text-[10px] font-bold text-white">
                  {item.badge}
                </span>
              ) : null}
            </button>
          ))}
        </nav>

        <div className="border-t border-white/10 p-4">
          <div className="text-xs font-semibold">{user.fullName}</div>
          <div className="text-[11px] text-gold-400">{user.role} · {user.roleName}</div>
          <button
            onClick={handleLogout}
            className="mt-3 flex w-full items-center justify-center gap-1.5 rounded-lg border border-white/20 py-1.5 text-xs hover:bg-white/10"
          >
            <LogOut className="h-3.5 w-3.5" /> ออกจากระบบ
          </button>
        </div>
      </aside>

      {/* Main */}
      <main className="flex flex-1 flex-col overflow-hidden print:overflow-visible">
        <header className="flex items-center justify-between border-b bg-white px-6 py-3.5 print:hidden">
          <h2 className="text-lg font-bold text-navy-900">
            {navItems.find((n) => n.id === tab)?.label}
          </h2>
          <div className="flex items-center gap-2.5">
            {toast && <span className="rounded-full bg-emerald-50 px-3 py-1 text-xs font-semibold text-emerald-700">{toast}</span>}
            {tab === 'maintenance' && (
              <button onClick={() => { setTicketForm((f) => ({ ...f, roomId: rooms[0]?.id || 1 })); setShowNewTicket(true); }}
                className="flex items-center gap-1.5 rounded-lg bg-amber-500 px-3.5 py-2 text-xs font-bold text-white hover:bg-amber-600">
                <Plus className="h-3.5 w-3.5" /> แจ้งซ่อม
              </button>
            )}
            {canFront && (
              <button onClick={() => setShowWalkIn(true)}
                className="flex items-center gap-1.5 rounded-lg bg-navy-900 px-3.5 py-2 text-xs font-bold text-gold-400 hover:bg-navy-800">
                <Plus className="h-3.5 w-3.5" /> จอง Walk-in
              </button>
            )}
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
                {summary.totalRevenue != null && <StatCard label="รายรับรวมที่ชำระแล้ว" value={formatTHB(summary.totalRevenue)} sub={pendingSlipCount > 0 ? `สลิปรอตรวจสอบ ${pendingSlipCount} รายการ` : 'ยอดรวมจากระบบการชำระเงิน'} color="bg-sky-600 text-white" />}
              </div>

              {canFront && (
                <div className="rounded-2xl border bg-white p-5 shadow-sm">
                  <h3 className="mb-3 text-sm font-bold text-navy-900">รายการจองล่าสุด</h3>
                  <table className="w-full text-left text-xs">
                    <thead className="border-b text-slate-500">
                      <tr><th className="py-2">รหัส</th><th>ผู้เข้าพัก</th><th>ประเภทห้อง</th><th>เช็คอิน</th><th>ห้อง</th><th>สถานะ</th></tr>
                    </thead>
                    <tbody className="divide-y">
                      {reservations.slice(0, 6).map((r) => (
                        <tr key={r.id}>
                          <td className="py-2.5 font-bold text-navy-900">{r.confirmationCode}{r.partnerReference && <div className="text-[11px] font-medium text-sky-700">BF-property</div>}</td>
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
              )}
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
                    {canFront && (
                      <select value={rm.status} onChange={(e) => updateRoomStatus(rm.id, e.target.value)}
                        className="w-full rounded-lg border border-black/10 bg-white/90 px-2 py-1 text-[11px] text-slate-800">
                        <option value="AVAILABLE">ว่าง</option>
                        <option value="OCCUPIED">มีผู้เข้าพัก</option>
                        <option value="RESERVED">ติดจอง</option>
                        <option value="OUT_OF_ORDER">ปิดปรับปรุง</option>
                      </select>
                    )}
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
            <div className="overflow-x-auto rounded-2xl border bg-white p-5 shadow-sm">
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
                      <td className="py-3 font-bold text-navy-900">{r.confirmationCode}{r.partnerReference && <div className="text-[11px] font-medium text-sky-700">BF-property</div>}</td>
                      <td>{r.guest.firstName} {r.guest.lastName}<div className="text-[11px] text-slate-400">{r.guest.phone}</div></td>
                      <td>{r.room ? `ห้อง ${r.room.roomNumber}` : r.roomType.code}</td>
                      <td>{r.checkInDate} → {r.checkOutDate}
                        {r.onlineCheckInAt && (
                          <div className="text-[11px] text-emerald-700">เช็คอินล่วงหน้าแล้ว{r.arrivalTime && ` · มาถึง ${r.arrivalTime}`}</div>
                        )}
                      </td>
                      <td className="font-semibold">{formatTHB(r.totalAmount)}</td>
                      <td className="text-emerald-700">{formatTHB(r.paidAmount)}</td>
                      <td><span className="rounded-full bg-slate-100 px-2.5 py-0.5 font-semibold">{RES_STATUS_LABEL[r.status]}</span>
                        {r.status === 'PENDING' && r.depositDueAt && (
                          <div className="mt-1 text-[11px] text-amber-700">{formatTHB(r.depositAmount)} มัดจำภายใน {new Date(r.depositDueAt).toLocaleString('th-TH', { dateStyle: 'short', timeStyle: 'short' })}</div>
                        )}
                      </td>
                      <td className="space-x-1.5 text-right whitespace-nowrap">
                        {(r.status === 'PENDING' || r.status === 'CONFIRMED') && (
                          <button onClick={() => handleCheckIn(r.id)} className="rounded-lg bg-emerald-600 px-2.5 py-1 text-[11px] font-semibold text-white hover:bg-emerald-700">เช็คอิน</button>
                        )}
                        {r.status === 'CHECKED_IN' && (
                          <button onClick={() => handleCheckOut(r)} className="rounded-lg bg-amber-500 px-2.5 py-1 text-[11px] font-semibold text-white hover:bg-amber-600">เช็คเอาท์</button>
                        )}
                        {r.status !== 'CANCELLED' && r.status !== 'NO_SHOW' && (
                          <button onClick={() => setRegistering(r)} className="rounded-lg bg-slate-100 px-2 py-1 text-[11px] font-semibold text-slate-600 hover:bg-slate-200">ผู้เข้าพัก</button>
                        )}
                        <button onClick={() => openFolio(r.id)}
                          className="inline-flex items-center gap-1 rounded-lg bg-navy-900 px-2.5 py-1 text-[11px] font-semibold text-gold-400 hover:bg-navy-800">
                          <Receipt className="h-3 w-3" /> Folio/ใบเสร็จ
                        </button>
                        {r.status !== 'CANCELLED' && r.status !== 'NO_SHOW' && (
                          <button onClick={() => { setPayModal(r); setPayAmount(String(Math.max(0, r.totalAmount - r.paidAmount))); }}
                            className="rounded-lg bg-sky-600 px-2.5 py-1 text-[11px] font-semibold text-white hover:bg-sky-700">รับชำระ</button>
                        )}
                        {['PENDING', 'CONFIRMED', 'CHECKED_IN'].includes(r.status) && (
                          <button onClick={() => setChanging(r)} className="rounded-lg bg-slate-100 px-2 py-1 text-[11px] font-semibold text-slate-600 hover:bg-slate-200">เปลี่ยนวัน/ห้อง</button>
                        )}
                        {(r.status === 'PENDING' || r.status === 'CONFIRMED') && r.checkInDate < localDate() && (
                          <button onClick={() => setClosing({ booking: r, noShow: true })} className="rounded-lg bg-slate-100 px-2 py-1 text-[11px] font-semibold text-slate-600 hover:bg-slate-200">ไม่มาพัก</button>
                        )}
                        {(r.status === 'PENDING' || r.status === 'CONFIRMED') && (
                          <button onClick={() => setClosing({ booking: r, noShow: false })} className="rounded-lg bg-rose-50 px-2 py-1 text-[11px] font-semibold text-rose-600 hover:bg-rose-100">ยกเลิก</button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {tab === 'guests' && (
            <div className="rounded-2xl border bg-white p-5 shadow-sm">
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

          {tab === 'tm30' && (
            <Tm30Tab notify={notify} onChanged={setTm30Waiting} paused={!!registering}
              onRegister={(id) => setRegistering(reservations.find((r) => r.id === id))} />
          )}

          {tab === 'payments' && (
            <div className="overflow-x-auto rounded-2xl border bg-white p-5 shadow-sm">
              <table className="w-full text-left text-xs">
                <thead className="border-b text-slate-500">
                  <tr><th className="py-2">เลขที่ใบเสร็จ</th><th>การจอง (ID)</th><th>วิธีชำระ</th><th>จำนวนเงิน</th><th>สลิป</th><th>สถานะ</th><th>หมายเหตุ</th><th className="text-right">ตรวจสอบ</th></tr>
                </thead>
                <tbody className="divide-y">
                  {payments.map((p) => (
                    <tr key={p.id}>
                      <td className="py-3 font-bold text-navy-900">{p.paymentReference}</td>
                      <td>#{p.reservationId}</td>
                      <td>{p.method}</td>
                      <td className="font-bold text-emerald-700">{formatTHB(p.amount)}</td>
                      <td>
                        {p.slipData ? (
                          <button onClick={() => setPreviewSlip(p)} className="inline-flex items-center gap-1 rounded-lg bg-sky-50 px-2 py-1 text-[11px] font-semibold text-sky-700 hover:bg-sky-100">
                            <Eye className="h-3 w-3" /> ดูสลิป
                          </button>
                        ) : <span className="text-slate-300">-</span>}
                      </td>
                      <td>
                        <span className={`rounded-full px-2 py-0.5 font-bold ${
                          p.status === 'COMPLETED' ? 'bg-emerald-50 text-emerald-700'
                          : p.status === 'PENDING' ? 'bg-amber-50 text-amber-800'
                          : 'bg-rose-50 text-rose-700'
                        }`}>{p.status}</span>
                      </td>
                      <td className="max-w-[180px] truncate">{p.note || '-'}</td>
                      <td className="space-x-1 text-right whitespace-nowrap">
                        {p.status === 'PENDING' && (
                          <>
                            <button onClick={() => handleVerifyPayment(p.id, true)} className="rounded-lg bg-emerald-600 px-2.5 py-1 text-[11px] font-bold text-white hover:bg-emerald-700">อนุมัติ</button>
                            <button onClick={() => handleVerifyPayment(p.id, false)} className="rounded-lg bg-rose-50 px-2 py-1 text-[11px] font-bold text-rose-600 hover:bg-rose-100">ปฏิเสธ</button>
                          </>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {tab === 'refunds' && <RefundsTab reservations={reservations} isManager={isAdminOrManager} notify={notify} onChanged={loadAll} />}
          {tab === 'reports' && (isAdminOrManager ? <ReportsTab notify={notify} /> : <MyShiftReport notify={notify} />)}
          {tab === 'inventory' && <InventoryTab userRole={user.role} notify={notify} />}
          {tab === 'setup' && <RoomRateSetupTab notify={notify} onChanged={loadAll} />}
          {tab === 'staff' && <StaffAuditTab user={user} hrmLogin={hrmLogin} notify={notify} />}
          {tab === 'notifications' && <NotificationsTab reservations={reservations} notify={notify} />}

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

      {changing && (
        <ChangeStayModal booking={changing} isManager={isAdminOrManager} notify={notify}
          onClose={() => setChanging(null)} onDone={() => { setChanging(null); loadAll(); }} />
      )}

      {registering && (
        <StayGuestsModal booking={registering} notify={notify}
          onClose={() => setRegistering(null)} onDone={() => { setRegistering(null); loadAll(); }} />
      )}

      {closing && (
        <CloseBookingModal booking={closing.booking} noShow={closing.noShow} isManager={isAdminOrManager} notify={notify}
          onClose={() => setClosing(null)} onDone={() => { setClosing(null); loadAll(); }} />
      )}

      {/* Check-out with a balance: managers only */}
      {unpaidCheckout && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={(e) => { e.preventDefault(); checkOut(unpaidCheckout.id, unpaidReason.trim()); }}
            className="w-full max-w-md space-y-3 rounded-2xl bg-white p-6 shadow-2xl">
            <h3 className="text-base font-bold text-navy-900">{unpaidCheckout.confirmationCode} ยังมียอดค้างชำระ</h3>
            <p className="text-sm text-slate-600">
              ค้างอยู่ <strong className="text-rose-600">{formatTHB(unpaidCheckout.totalAmount - unpaidCheckout.paidAmount)}</strong> ถ้าจะให้เช็คเอาท์เลย กรุณาระบุเหตุผล ระบบจะบันทึกชื่อผู้อนุมัติไว้
            </p>
            <textarea required maxLength={500} rows={3} value={unpaidReason} onChange={(e) => setUnpaidReason(e.target.value)}
              placeholder="เช่น บริษัทวางบิลภายหลัง" className="w-full rounded-xl border px-3 py-2 text-sm" />
            <div className="grid grid-cols-2 gap-2">
              <button type="button" onClick={() => setUnpaidCheckout(null)} className="rounded-xl border py-2.5 text-xs font-semibold text-slate-600">กลับไปรับชำระ</button>
              <button type="submit" disabled={!unpaidReason.trim()} className="rounded-xl bg-amber-500 py-2.5 text-xs font-bold text-white hover:bg-amber-600 disabled:opacity-50">เช็คเอาท์ทั้งที่ค้าง</button>
            </div>
          </form>
        </div>
      )}

      {/* Slip Preview Modal */}
      {previewSlip && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 p-4">
          <div className="w-full max-w-md rounded-2xl bg-white p-6 shadow-2xl">
            <div className="mb-3 flex items-center justify-between">
              <h3 className="text-sm font-bold text-navy-900">ตรวจสอบสลิป {previewSlip.paymentReference}</h3>
              <button onClick={() => setPreviewSlip(null)}><XCircle className="h-5 w-5 text-slate-400" /></button>
            </div>
            <img src={previewSlip.slipData} alt="Payment slip" className="mx-auto max-h-80 rounded-xl border object-contain" />
            <div className="mt-3 flex justify-between rounded-xl bg-slate-50 px-4 py-2 text-xs">
              <span>จำนวนเงินที่แจ้งโอน</span>
              <strong className="text-base text-emerald-700">{formatTHB(previewSlip.amount)}</strong>
            </div>
            {previewSlip.status === 'PENDING' && (
              <div className="mt-4 grid grid-cols-2 gap-2">
                <button onClick={() => handleVerifyPayment(previewSlip.id, true)} className="rounded-xl bg-emerald-600 py-2.5 text-xs font-bold text-white hover:bg-emerald-700">✓ อนุมัติสลิป</button>
                <button onClick={() => handleVerifyPayment(previewSlip.id, false)} className="rounded-xl bg-rose-600 py-2.5 text-xs font-bold text-white hover:bg-rose-700">✕ ปฏิเสธ</button>
              </div>
            )}
          </div>
        </div>
      )}

      {/* Walk-in Modal */}
      {showWalkIn && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 print:hidden">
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
            <input placeholder="โค้ดส่วนลด (ถ้ามี เช่น WELCOME10)" value={walkIn.promoCode} onChange={(e) => setWalkIn({ ...walkIn, promoCode: e.target.value.toUpperCase() })} className="w-full rounded-xl border px-3 py-2 text-sm uppercase" />
            <button type="submit" className="w-full rounded-xl bg-navy-900 py-2.5 text-sm font-bold text-gold-400">
              บันทึกการจอง
            </button>
          </form>
        </div>
      )}

      {/* Payment Modal */}
      {payModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 print:hidden">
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
            <button type="submit" className="flex w-full items-center justify-center gap-1.5 rounded-xl bg-emerald-600 py-2.5 text-sm font-bold text-white">
              <CheckCircle2 className="h-4 w-4" /> ยืนยันการรับชำระ
            </button>
          </form>
        </div>
      )}

      {/* New Maintenance Ticket Modal */}
      {showNewTicket && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 print:hidden">
          <form onSubmit={submitNewTicket} className="w-full max-w-md space-y-3 rounded-2xl bg-white p-6 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-navy-900">สร้างใบแจ้งซ่อมใหม่</h3>
              <button type="button" onClick={() => setShowNewTicket(false)}><XCircle className="h-5 w-5 text-slate-400" /></button>
            </div>
            <div>
              <label className="mb-1 block text-xs font-semibold text-slate-600">ห้องพัก</label>
              <select value={ticketForm.roomId} onChange={(e) => setTicketForm({ ...ticketForm, roomId: Number(e.target.value) })}
                className="w-full rounded-xl border px-3 py-2 text-sm">
                {rooms.map((rm) => <option key={rm.id} value={rm.id}>ห้อง {rm.roomNumber} ({rm.roomType.code} · ชั้น {rm.floor})</option>)}
              </select>
            </div>
            <input required placeholder="หัวข้อปัญหา เช่น แอร์ไม่เย็น / หลอดไฟขาด" value={ticketForm.title}
              onChange={(e) => setTicketForm({ ...ticketForm, title: e.target.value })}
              className="w-full rounded-xl border px-3 py-2 text-sm" />
            <textarea rows={3} placeholder="รายละเอียดเพิ่มเติม" value={ticketForm.description}
              onChange={(e) => setTicketForm({ ...ticketForm, description: e.target.value })}
              className="w-full rounded-xl border px-3 py-2 text-sm" />
            <div className="grid grid-cols-2 gap-2">
              <select value={ticketForm.priority} onChange={(e) => setTicketForm({ ...ticketForm, priority: e.target.value })}
                className="rounded-xl border px-3 py-2 text-sm">
                <option value="LOW">LOW (ต่ำ)</option>
                <option value="MEDIUM">MEDIUM (ปานกลาง)</option>
                <option value="HIGH">HIGH (สูง)</option>
                <option value="URGENT">URGENT (เร่งด่วน)</option>
              </select>
              <input placeholder="ผู้รับผิดชอบ" value={ticketForm.assignedTo}
                onChange={(e) => setTicketForm({ ...ticketForm, assignedTo: e.target.value })}
                className="rounded-xl border px-3 py-2 text-sm" />
            </div>
            <button type="submit" className="w-full rounded-xl bg-amber-500 py-2.5 text-sm font-bold text-white hover:bg-amber-600">
              บันทึกใบแจ้งซ่อม
            </button>
          </form>
        </div>
      )}

      {/* Folio & Printable Receipt Modal */}
      {(folioDetail || folioLoading) && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4 print:static print:bg-white print:p-0">
          <div className="max-h-[92vh] w-full max-w-2xl overflow-y-auto rounded-2xl bg-white p-7 shadow-2xl print:max-h-none print:shadow-none">
            {folioLoading || !folioDetail ? (
              <div className="py-12 text-center text-sm text-slate-500">กำลังโหลดข้อมูล Folio...</div>
            ) : (
              <>
                <div className="flex items-start justify-between border-b pb-4">
                  <div>
                    <div className="text-lg font-bold tracking-wider text-navy-900">BFHOTEL</div>
                    <div className="text-[11px] text-slate-500">888 ถนนสุขุมวิท เขตวัฒนา กรุงเทพฯ 10110 · โทร 02-888-9999</div>
                    <div className="mt-1 text-xs font-semibold text-gold-500">ใบสรุปค่าใช้จ่าย / ใบเสร็จรับเงิน (Guest Folio)</div>
                  </div>
                  <div className="flex items-center gap-2 print:hidden">
                    <button onClick={() => window.print()}
                      className="inline-flex items-center gap-1.5 rounded-lg bg-navy-900 px-3 py-1.5 text-xs font-bold text-gold-400">
                      <Printer className="h-3.5 w-3.5" /> พิมพ์ใบเสร็จ
                    </button>
                    <button onClick={() => setFolioDetail(null)}><XCircle className="h-5 w-5 text-slate-400" /></button>
                  </div>
                </div>

                <div className="mt-4 grid grid-cols-2 gap-2 rounded-xl bg-slate-50 p-4 text-xs">
                  <div><span className="text-slate-500">รหัสการจอง:</span> <strong>{folioDetail.reservation.confirmationCode}</strong></div>
                  <div><span className="text-slate-500">ผู้เข้าพัก:</span> <strong>{folioDetail.reservation.guest.firstName} {folioDetail.reservation.guest.lastName}</strong></div>
                  <div><span className="text-slate-500">ห้องพัก:</span> <strong>{folioDetail.reservation.room ? `ห้อง ${folioDetail.reservation.room.roomNumber}` : folioDetail.reservation.roomType.name}</strong></div>
                  <div><span className="text-slate-500">ช่วงเข้าพัก:</span> <strong>{folioDetail.reservation.checkInDate} → {folioDetail.reservation.checkOutDate} ({folioDetail.reservation.nights} คืน)</strong></div>
                </div>

                <table className="mt-4 w-full text-left text-xs">
                  <thead className="border-b text-slate-500">
                    <tr><th className="py-2">รายการ</th><th className="text-right">จำนวน</th><th className="text-right">ราคาต่อหน่วย</th><th className="text-right">รวม (บาท)</th></tr>
                  </thead>
                  <tbody className="divide-y">
                    <tr>
                      <td className="py-2 font-medium">ค่าห้องพัก {folioDetail.reservation.roomType.name}</td>
                      <td className="text-right">{folioDetail.reservation.nights} คืน</td>
                      <td className="text-right">{formatTHB(folioDetail.reservation.nightlyRate)}</td>
                      <td className="text-right font-semibold">{formatTHB(folioDetail.reservation.roomSubtotal)}</td>
                    </tr>
                    {(folioDetail.charges || []).map((c: any) => (
                      <tr key={c.id}>
                        <td className="py-2">
                          <span className="mr-1.5 rounded bg-slate-100 px-1.5 py-0.5 text-[10px] font-semibold text-slate-600">
                            {CHARGE_LABEL[c.category] || c.category}
                          </span>
                          {c.description}
                        </td>
                        <td className="text-right">{c.quantity}</td>
                        <td className="text-right">{formatTHB(c.unitPrice)}</td>
                        <td className="text-right font-semibold">{formatTHB(c.amount)}</td>
                      </tr>
                    ))}
                  </tbody>
                </table>

                <div className="mt-4 space-y-1.5 border-t pt-3 text-xs">
                  <div className="flex justify-between"><span>ค่าใช้จ่ายเสริมรวม</span><span>{formatTHB(folioDetail.reservation.extraCharges || 0)}</span></div>
                  {Number(folioDetail.reservation.discountAmount || 0) > 0 && (
                    <div className="flex justify-between text-emerald-700"><span>ส่วนลด ({folioDetail.reservation.promoCode})</span><span>-{formatTHB(folioDetail.reservation.discountAmount)}</span></div>
                  )}
                  <div className="flex justify-between"><span>ภาษีมูลค่าเพิ่ม (VAT 7%)</span><span>{formatTHB(folioDetail.reservation.taxAmount)}</span></div>
                  <div className="flex justify-between border-t pt-1.5 text-sm font-bold text-navy-900"><span>ยอดสุทธิทั้งสิ้น</span><span>{formatTHB(folioDetail.reservation.totalAmount)}</span></div>
                  <div className="flex justify-between text-emerald-700"><span>ชำระแล้ว</span><span className="font-semibold">{formatTHB(folioDetail.reservation.paidAmount)}</span></div>
                  {Number(folioDetail.reservation.refundedAmount) > 0 && (
                    <div className="flex justify-between text-sky-700"><span>คืนเงินแล้ว</span><span className="font-semibold">{formatTHB(folioDetail.reservation.refundedAmount)}</span></div>
                  )}
                  <div className="flex justify-between text-rose-600"><span>ยอดคงค้างชำระ</span><span className="font-bold">{formatTHB(folioDetail.balanceDue)}</span></div>
                </div>

                {/* Add Extra Charge Form: toggle Minibar Stock vs Manual */}
                <form onSubmit={submitCharge} className="mt-5 rounded-xl border border-dashed border-slate-300 bg-slate-50 p-4 print:hidden">
                  <div className="mb-3 flex items-center justify-between">
                    <span className="text-xs font-bold text-navy-900">+ เพิ่มค่าใช้จ่ายเสริม (Extra Charge)</span>
                    <div className="flex gap-1 rounded-lg bg-slate-200 p-0.5 text-[11px] font-semibold">
                      <button type="button" onClick={() => setChargeMode('inventory')}
                        className={`rounded-md px-2.5 py-1 ${chargeMode === 'inventory' ? 'bg-navy-900 text-gold-400' : 'text-slate-600'}`}>
                        เลือกจากสต็อกมินิบาร์
                      </button>
                      <button type="button" onClick={() => setChargeMode('manual')}
                        className={`rounded-md px-2.5 py-1 ${chargeMode === 'manual' ? 'bg-navy-900 text-gold-400' : 'text-slate-600'}`}>
                        กรอกรายการเอง
                      </button>
                    </div>
                  </div>

                  {chargeMode === 'inventory' ? (
                    <div className="grid grid-cols-12 gap-2">
                      <select required value={invCharge.itemId} onChange={(e) => setInvCharge({ ...invCharge, itemId: e.target.value })}
                        className="col-span-8 rounded-lg border bg-white px-2.5 py-1.5 text-xs">
                        {inventoryItems.filter((it) => it.unitPrice > 0).map((it) => (
                          <option key={it.id} value={it.id}>
                            {it.name} — {formatTHB(it.unitPrice)} (คงเหลือ {it.stockQty})
                          </option>
                        ))}
                      </select>
                      <input type="number" min={1} required value={invCharge.quantity}
                        onChange={(e) => setInvCharge({ ...invCharge, quantity: Number(e.target.value) })}
                        className="col-span-2 rounded-lg border bg-white px-2 py-1.5 text-xs" />
                      <button type="submit" className="col-span-2 rounded-lg bg-navy-900 py-1.5 text-xs font-bold text-gold-400">
                        เพิ่ม+ตัดสต็อก
                      </button>
                    </div>
                  ) : (
                    <>
                      <div className="grid grid-cols-12 gap-2">
                        <select value={chargeForm.category} onChange={(e) => setChargeForm({ ...chargeForm, category: e.target.value })}
                          className="col-span-3 rounded-lg border bg-white px-2 py-1.5 text-xs">
                          {Object.entries(CHARGE_LABEL).map(([k, v]) => <option key={k} value={k}>{v}</option>)}
                        </select>
                        <input required placeholder="รายละเอียด เช่น รูมเซอร์วิส/ซักรีด" value={chargeForm.description}
                          onChange={(e) => setChargeForm({ ...chargeForm, description: e.target.value })}
                          className="col-span-4 rounded-lg border bg-white px-2 py-1.5 text-xs" />
                        <input type="number" min={1} required value={chargeForm.quantity}
                          onChange={(e) => setChargeForm({ ...chargeForm, quantity: Number(e.target.value) })}
                          className="col-span-2 rounded-lg border bg-white px-2 py-1.5 text-xs" />
                        <input type="number" min={1} step="0.01" required value={chargeForm.unitPrice}
                          onChange={(e) => setChargeForm({ ...chargeForm, unitPrice: e.target.value })}
                          className="col-span-3 rounded-lg border bg-white px-2 py-1.5 text-xs" placeholder="ราคา/หน่วย" />
                      </div>
                      <button type="submit" className="mt-2.5 rounded-lg bg-navy-900 px-4 py-1.5 text-xs font-bold text-gold-400">
                        เพิ่มรายการค่าใช้จ่าย
                      </button>
                    </>
                  )}
                </form>
              </>
            )}
          </div>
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
