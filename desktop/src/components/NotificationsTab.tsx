import React, { useCallback, useEffect, useState } from 'react';
import { Bell, Send, Mail, MessageSquare, Smartphone } from 'lucide-react';
import { apiRequest } from '../lib/bridge';

export default function NotificationsTab({ reservations, notify }: { reservations: any[]; notify: (msg: string) => void }) {
  const [logs, setLogs] = useState<any[]>([]);
  const [selectedResId, setSelectedResId] = useState<string>('');

  const load = useCallback(async () => {
    const data = await apiRequest('GET', '/api/v1/notifications');
    setLogs(data);
  }, []);

  useEffect(() => { load().catch((e) => notify(e.message)); }, [load, notify]);

  useEffect(() => {
    if (!selectedResId && reservations.length > 0) {
      setSelectedResId(String(reservations[0].id));
    }
  }, [reservations, selectedResId]);

  async function sendReminder() {
    if (!selectedResId) return;
    try {
      await apiRequest('POST', `/api/v1/notifications/reminder/${selectedResId}`);
      notify('ส่งแจ้งเตือนก่อนวันเช็คอิน (LINE + Email) เรียบร้อย!');
      load();
    } catch (e: any) {
      notify(e.message);
    }
  }

  const iconFor = (ch: string) => {
    if (ch === 'EMAIL') return <Mail className="h-3.5 w-3.5 text-sky-600" />;
    if (ch === 'LINE') return <MessageSquare className="h-3.5 w-3.5 text-emerald-600" />;
    return <Smartphone className="h-3.5 w-3.5 text-amber-600" />;
  };

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4 rounded-2xl border bg-white p-5 shadow-sm">
        <div className="flex items-center gap-3">
          <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-navy-900 text-gold-400">
            <Bell className="h-5 w-5" />
          </div>
          <div>
            <h3 className="text-sm font-bold text-navy-900">ศูนย์แจ้งเตือนอัตโนมัติ (Email / LINE OA / SMS)</h3>
            <p className="text-xs text-slate-500">รองรับต่อ LINE Messaging API และ Webhook จริงผ่าน Environment Variables</p>
          </div>
        </div>
        <div className="flex items-center gap-2">
          <select value={selectedResId} onChange={(e) => setSelectedResId(e.target.value)}
            className="rounded-xl border border-slate-200 px-3 py-2 text-xs">
            {reservations.map((r) => (
              <option key={r.id} value={r.id}>{r.confirmationCode} — {r.guest.firstName} ({r.checkInDate})</option>
            ))}
          </select>
          <button onClick={sendReminder} className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-4 py-2 text-xs font-bold text-white hover:bg-emerald-700">
            <Send className="h-3.5 w-3.5" /> ส่งแจ้งเตือนล่วงหน้า
          </button>
        </div>
      </div>

      <div className="overflow-x-auto rounded-2xl border bg-white p-5 shadow-sm">
        <table className="w-full text-left text-xs">
          <thead className="border-b text-slate-500">
            <tr><th className="py-2">ช่องทาง</th><th>ผู้รับ</th><th>หัวข้อ</th><th>ข้อความ</th><th>สถานะ</th><th>เวลา</th></tr>
          </thead>
          <tbody className="divide-y">
            {logs.map((n) => (
              <tr key={n.id}>
                <td className="py-3 whitespace-nowrap">
                  <span className="inline-flex items-center gap-1 rounded-full bg-slate-100 px-2.5 py-0.5 font-bold">
                    {iconFor(n.channel)} {n.channel}
                  </span>
                </td>
                <td className="font-mono text-[11px]">{n.recipient}</td>
                <td className="font-semibold text-navy-900">{n.subject}</td>
                <td className="max-w-xs truncate text-slate-600" title={n.message}>{n.message}</td>
                <td>
                  <span className={`rounded-full px-2 py-0.5 text-[10px] font-bold ${
                    n.status === 'SENT' ? 'bg-emerald-50 text-emerald-700' : n.status === 'FAILED' ? 'bg-rose-50 text-rose-700' : 'bg-amber-50 text-amber-700'
                  }`}>{n.status}</span>
                </td>
                <td className="whitespace-nowrap text-slate-400">{new Date(n.createdAt).toLocaleString('th-TH')}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>
    </div>
  );
}
