import React, { useCallback, useEffect, useState } from 'react';
import { ShieldCheck, Plus, KeyRound, XCircle, History } from 'lucide-react';
import { apiRequest, setAuthToken } from '../lib/bridge';

export default function StaffAuditTab({ user, hrmLogin, notify }: { user: any; hrmLogin: boolean; notify: (msg: string) => void }) {
  const [users, setUsers] = useState<any[]>([]);
  const [roles, setRoles] = useState<any[]>([]);
  const [logs, setLogs] = useState<any[]>([]);
  const [showNew, setShowNew] = useState(false);
  const [resetTarget, setResetTarget] = useState<any>(null);
  const [newPass, setNewPass] = useState('');
  const [showSelfPass, setShowSelfPass] = useState(false);
  const [selfForm, setSelfForm] = useState({ currentPassword: '', newPassword: '' });
  const [newUser, setNewUser] = useState({ username: '', email: '', password: '', fullName: '', phone: '', roleCode: 'RECEPTIONIST' });

  const isAdmin = user.role === 'ADMIN';

  const load = useCallback(async () => {
    const [u, r, l] = await Promise.all([
      apiRequest('GET', '/api/v1/users'),
      apiRequest('GET', '/api/v1/users/roles'),
      apiRequest('GET', '/api/v1/audit-logs'),
    ]);
    setUsers(u);
    setRoles(r);
    setLogs(l);
  }, []);

  useEffect(() => { load().catch((e) => notify(e.message)); }, [load, notify]);

  async function submitNew(e: React.FormEvent) {
    e.preventDefault();
    try {
      await apiRequest('POST', '/api/v1/users', newUser);
      setShowNew(false);
      setNewUser({ username: '', email: '', password: '', fullName: '', phone: '', roleCode: 'RECEPTIONIST' });
      notify('สร้างบัญชีพนักงานสำเร็จ!');
      load();
    } catch (err: any) {
      notify(err.message);
    }
  }

  async function toggleActive(u: any) {
    try {
      await apiRequest('PATCH', `/api/v1/users/${u.id}`, { active: !u.active });
      notify('อัปเดตสถานะผู้ใช้เรียบร้อย');
      load();
    } catch (err: any) {
      notify(err.message);
    }
  }

  async function linkHrm(u: any) {
    try {
      const linked = await apiRequest('POST', `/api/v1/users/${u.id}/link-hrm`);
      notify(`ผูกบัญชี ${u.username} กับ ${linked.fullName} ใน BF-HRM แล้ว`);
      load();
    } catch (err: any) {
      notify(err.message);
    }
  }

  async function submitReset(e: React.FormEvent) {
    e.preventDefault();
    try {
      await apiRequest('POST', `/api/v1/users/${resetTarget.id}/reset-password`, { newPassword: newPass });
      setResetTarget(null);
      setNewPass('');
      notify('รีเซ็ตรหัสผ่านเรียบร้อย!');
      load();
    } catch (err: any) {
      notify(err.message);
    }
  }

  async function submitSelfPass(e: React.FormEvent) {
    e.preventDefault();
    try {
      // The old token stops working once the password changes
      const { token } = await apiRequest('POST', '/api/v1/auth/change-password', selfForm);
      await setAuthToken(token);
      setShowSelfPass(false);
      setSelfForm({ currentPassword: '', newPassword: '' });
      notify('เปลี่ยนรหัสผ่านของคุณเรียบร้อยแล้ว!');
    } catch (err: any) {
      notify(err.message);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3 rounded-2xl border bg-white p-5 shadow-sm">
        <div className="flex items-center gap-3">
          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-navy-900 text-gold-400">
            <ShieldCheck className="h-5 w-5" />
          </div>
          <div>
            <h3 className="text-sm font-bold text-navy-900">จัดการพนักงาน & ประวัติการใช้งาน (Audit Logs)</h3>
            <p className="text-xs text-slate-500">ตรวจสอบสิทธิ์ RBAC บันทึกกิจกรรม และจัดการรหัสผ่านอย่างปลอดภัย</p>
          </div>
        </div>
        <div className="flex gap-2">
          {!user.hrmLinked && (
            <button onClick={() => setShowSelfPass(true)} className="inline-flex items-center gap-1.5 rounded-xl border px-3.5 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50">
              <KeyRound className="h-3.5 w-3.5" /> เปลี่ยนรหัสผ่านของฉัน
            </button>
          )}
          {isAdmin && !hrmLogin && (
            <button onClick={() => setShowNew(true)} className="inline-flex items-center gap-1.5 rounded-xl bg-navy-900 px-3.5 py-2 text-xs font-bold text-gold-400">
              <Plus className="h-3.5 w-3.5" /> เพิ่มพนักงาน
            </button>
          )}
        </div>
      </div>

      <div className="overflow-x-auto rounded-2xl border bg-white p-5 shadow-sm">
        <h4 className="mb-3 text-xs font-bold text-navy-900">รายชื่อบัญชีพนักงาน ({users.length})</h4>
        {hrmLogin && (
          <p className="mb-3 text-xs text-slate-500">
            เพิ่มพนักงาน เปลี่ยนบทบาท และรีเซ็ตรหัสผ่านที่ BF-HRM บัญชีเดิมที่ยังไม่ได้ผูกจะเข้าสู่ระบบไม่ได้ ยกเว้นบัญชีฉุกเฉิน
          </p>
        )}
        <table className="w-full text-left text-xs">
          <thead className="border-b text-slate-500">
            <tr><th className="py-2">Username</th><th>ชื่อ-นามสกุล</th><th>อีเมล</th><th>บทบาท</th><th>สถานะ</th>{isAdmin && <th className="text-right">จัดการ</th>}</tr>
          </thead>
          <tbody className="divide-y">
            {users.map((u) => (
              <tr key={u.id}>
                <td className="py-3 font-mono font-bold text-navy-900">{u.username}</td>
                <td className="font-semibold">{u.fullName}</td>
                <td>{u.email}</td>
                <td><span className="rounded-full bg-gold-400/20 px-2.5 py-0.5 font-bold text-navy-900">{u.role?.code}</span></td>
                <td>
                  <span className={`rounded-full px-2.5 py-0.5 font-semibold ${u.active ? 'bg-emerald-50 text-emerald-700' : 'bg-rose-50 text-rose-700'}`}>
                    {u.active ? 'ใช้งานอยู่' : 'ปิดใช้งาน'}
                  </span>
                </td>
                {isAdmin && (
                  <td className="space-x-1.5 text-right whitespace-nowrap">
                    {u.hrmLinked ? <span className="text-[11px] text-slate-500">จัดการที่ BF-HRM</span> : <>
                    {hrmLogin && (
                      <button onClick={() => linkHrm(u)} className="rounded-lg border px-2 py-1 text-[11px] font-semibold hover:bg-slate-50">ผูกกับ BF-HRM</button>
                    )}
                    <button onClick={() => setResetTarget(u)} className="rounded-lg border px-2 py-1 text-[11px] font-semibold hover:bg-slate-50">รีเซ็ตรหัส</button>
                    <button onClick={() => toggleActive(u)} className="rounded-lg bg-slate-100 px-2 py-1 text-[11px] font-semibold hover:bg-slate-200">
                      {u.active ? 'ระงับ' : 'เปิดใช้'}
                    </button>
                    </>}
                  </td>
                )}
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="rounded-2xl border bg-white p-5 shadow-sm">
        <h4 className="mb-3 flex items-center gap-1.5 text-xs font-bold text-navy-900"><History className="h-4 w-4 text-gold-500" /> Audit Logs ({logs.length} รายการล่าสุด)</h4>
        <div className="max-h-72 overflow-y-auto">
          <table className="w-full text-left text-xs">
            <thead className="border-b text-slate-500">
              <tr><th className="py-1.5">เวลา</th><th>Action</th><th>Entity</th><th>รายละเอียด</th></tr>
            </thead>
            <tbody className="divide-y">
              {logs.map((lg) => (
                <tr key={lg.id}>
                  <td className="py-2 whitespace-nowrap text-slate-400">{new Date(lg.createdAt).toLocaleString('th-TH')}</td>
                  <td><span className="rounded bg-navy-900/10 px-2 py-0.5 font-mono text-[10px] font-bold text-navy-900">{lg.action}</span></td>
                  <td className="font-mono text-[11px]">{lg.entityType} {lg.entityId ? `#${lg.entityId}` : ''}</td>
                  <td>{lg.details}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      </div>

      {showNew && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={submitNew} className="w-full max-w-md space-y-3 rounded-2xl bg-white p-6 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-base font-bold text-navy-900">เพิ่มบัญชีพนักงานใหม่</h3>
              <button type="button" onClick={() => setShowNew(false)}><XCircle className="h-5 w-5 text-slate-400" /></button>
            </div>
            <div className="grid grid-cols-2 gap-2">
              <input required placeholder="Username" value={newUser.username} onChange={(e) => setNewUser({ ...newUser, username: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
              <input required type="password" minLength={8} placeholder="รหัสผ่าน (8+ ตัว)" value={newUser.password} onChange={(e) => setNewUser({ ...newUser, password: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
            </div>
            <input required placeholder="ชื่อ-นามสกุล" value={newUser.fullName} onChange={(e) => setNewUser({ ...newUser, fullName: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <input required type="email" placeholder="อีเมล" value={newUser.email} onChange={(e) => setNewUser({ ...newUser, email: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <div className="grid grid-cols-2 gap-2">
              <input placeholder="เบอร์โทร" value={newUser.phone} onChange={(e) => setNewUser({ ...newUser, phone: e.target.value })} className="rounded-xl border px-3 py-2 text-sm" />
              <select value={newUser.roleCode} onChange={(e) => setNewUser({ ...newUser, roleCode: e.target.value })} className="rounded-xl border px-3 py-2 text-sm">
                {roles.filter((r) => r.code !== 'CUSTOMER').map((r) => <option key={r.code} value={r.code}>{r.code} — {r.name}</option>)}
              </select>
            </div>
            <button type="submit" className="w-full rounded-xl bg-navy-900 py-2.5 text-sm font-bold text-gold-400">สร้างบัญชี</button>
          </form>
        </div>
      )}

      {resetTarget && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={submitReset} className="w-full max-w-sm space-y-3 rounded-2xl bg-white p-6 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-bold text-navy-900">รีเซ็ตรหัสผ่าน: {resetTarget.username}</h3>
              <button type="button" onClick={() => setResetTarget(null)}><XCircle className="h-5 w-5 text-slate-400" /></button>
            </div>
            <input required type="password" minLength={8} placeholder="รหัสผ่านใหม่ (อย่างน้อย 8 ตัว)" value={newPass} onChange={(e) => setNewPass(e.target.value)} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <button type="submit" className="w-full rounded-xl bg-amber-500 py-2.5 text-sm font-bold text-white">ยืนยันรีเซ็ตรหัส</button>
          </form>
        </div>
      )}

      {showSelfPass && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4">
          <form onSubmit={submitSelfPass} className="w-full max-w-sm space-y-3 rounded-2xl bg-white p-6 shadow-2xl">
            <div className="flex items-center justify-between">
              <h3 className="text-sm font-bold text-navy-900">เปลี่ยนรหัสผ่านของฉัน</h3>
              <button type="button" onClick={() => setShowSelfPass(false)}><XCircle className="h-5 w-5 text-slate-400" /></button>
            </div>
            <input required type="password" placeholder="รหัสผ่านปัจจุบัน" value={selfForm.currentPassword} onChange={(e) => setSelfForm({ ...selfForm, currentPassword: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <input required type="password" minLength={8} placeholder="รหัสผ่านใหม่ (8+ ตัว)" value={selfForm.newPassword} onChange={(e) => setSelfForm({ ...selfForm, newPassword: e.target.value })} className="w-full rounded-xl border px-3 py-2 text-sm" />
            <button type="submit" className="w-full rounded-xl bg-navy-900 py-2.5 text-sm font-bold text-gold-400">บันทึกรหัสผ่านใหม่</button>
          </form>
        </div>
      )}
    </div>
  );
}
