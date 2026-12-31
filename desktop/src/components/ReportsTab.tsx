import React, { useCallback, useEffect, useState } from 'react';
import { BarChart3, Download, Printer, Moon, RefreshCw } from 'lucide-react';
import { apiDownloadText, apiRequest, formatTHB, localDate } from '../lib/bridge';

export default function ReportsTab({ notify }: { notify: (msg: string) => void }) {
  const today = localDate();
  const monthAgo = localDate(-30);
  const nextWeek = localDate(7);

  const [from, setFrom] = useState(monthAgo);
  const [to, setTo] = useState(nextWeek);
  const [auditDate, setAuditDate] = useState(today);
  const [overview, setOverview] = useState<any>(null);
  const [audit, setAudit] = useState<any>(null);
  const [loading, setLoading] = useState(false);

  const load = useCallback(async () => {
    setLoading(true);
    try {
      const [ov, na] = await Promise.all([
        apiRequest('GET', `/api/v1/reports/overview?from=${from}&to=${to}`),
        apiRequest('GET', `/api/v1/reports/night-audit?date=${auditDate}`),
      ]);
      setOverview(ov);
      setAudit(na);
    } catch (e: any) {
      notify(`โหลดรายงานไม่สำเร็จ: ${e.message}`);
    } finally {
      setLoading(false);
    }
  }, [from, to, auditDate, notify]);

  useEffect(() => { load(); }, [load]);

  async function handleExportCsv() {
    try {
      await apiDownloadText(`/api/v1/reports/export/csv?from=${from}&to=${to}`, `bfhotel-report-${from}-to-${to}.csv`);
      notify('ส่งออกไฟล์ Excel (CSV) เรียบร้อย!');
    } catch (e: any) {
      notify(`ส่งออกไม่สำเร็จ: ${e.message}`);
    }
  }

  const maxMethod = Math.max(
    1,
    ...Object.values<number>(overview?.byPaymentMethod || {}).map((v) => Number(v))
  );
  const maxRt = Math.max(
    1,
    ...Object.values<number>(overview?.byRoomType || {}).map((v) => Number(v))
  );

  return (
    <div className="space-y-6">
      {/* Controls */}
      <div className="flex flex-wrap items-end justify-between gap-4 rounded-2xl border bg-white p-5 shadow-sm print:hidden">
        <div className="flex flex-wrap items-end gap-3">
          <div>
            <label className="mb-1 block text-[11px] font-semibold text-slate-500">ตั้งแต่วันที่</label>
            <input type="date" value={from} onChange={(e) => setFrom(e.target.value)}
              className="rounded-xl border border-slate-200 px-3 py-2 text-xs" />
          </div>
          <div>
            <label className="mb-1 block text-[11px] font-semibold text-slate-500">ถึงวันที่</label>
            <input type="date" value={to} onChange={(e) => setTo(e.target.value)}
              className="rounded-xl border border-slate-200 px-3 py-2 text-xs" />
          </div>
          <button onClick={load} className="inline-flex items-center gap-1.5 rounded-xl bg-navy-900 px-4 py-2 text-xs font-bold text-gold-400">
            <RefreshCw className={`h-3.5 w-3.5 ${loading ? 'animate-spin' : ''}`} /> คำนวณรายงาน
          </button>
        </div>

        <div className="flex items-center gap-2">
          <button onClick={handleExportCsv}
            className="inline-flex items-center gap-1.5 rounded-xl bg-emerald-600 px-4 py-2 text-xs font-bold text-white hover:bg-emerald-700">
            <Download className="h-3.5 w-3.5" /> Export Excel (CSV)
          </button>
          <button onClick={() => window.print()}
            className="inline-flex items-center gap-1.5 rounded-xl border border-slate-200 px-4 py-2 text-xs font-semibold text-slate-700 hover:bg-slate-50">
            <Printer className="h-3.5 w-3.5" /> พิมพ์รายงาน PDF
          </button>
        </div>
      </div>

      {/* KPI Cards */}
      {overview && (
        <>
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <div className="rounded-2xl bg-navy-900 p-5 text-gold-400 shadow-sm">
              <div className="text-[11px] opacity-80">ADR (ราคาเฉลี่ยต่อคืนที่ขายได้)</div>
              <div className="mt-1 text-2xl font-bold">{formatTHB(overview.adr)}</div>
              <div className="mt-1 text-[11px] opacity-70">{overview.totalRoomNights} room-nights</div>
            </div>
            <div className="rounded-2xl bg-indigo-600 p-5 text-white shadow-sm">
              <div className="text-[11px] opacity-80">RevPAR (รายได้เฉลี่ยต่อห้องทั้งหมด)</div>
              <div className="mt-1 text-2xl font-bold">{formatTHB(overview.revPar)}</div>
              <div className="mt-1 text-[11px] opacity-75">Occupancy {overview.occupancyRate}%</div>
            </div>
            <div className="rounded-2xl bg-emerald-600 p-5 text-white shadow-sm">
              <div className="text-[11px] opacity-80">รายได้รวม</div>
              <div className="mt-1 text-2xl font-bold">{formatTHB(overview.totalRevenue)}</div>
              <div className="mt-1 text-[11px] opacity-75">ห้อง {formatTHB(overview.roomRevenue)} · เสริม {formatTHB(overview.extraRevenue)} · ค่ายกเลิก {formatTHB(overview.cancellationFees)}</div>
            </div>
            <div className="rounded-2xl bg-sky-600 p-5 text-white shadow-sm">
              <div className="text-[11px] opacity-80">ยอดรับชำระจริง (Completed)</div>
              <div className="mt-1 text-2xl font-bold">{formatTHB(overview.collectedRevenue)}</div>
              <div className="mt-1 text-[11px] opacity-75">คืนเงิน {formatTHB(overview.refundedAmount)} · สุทธิ {formatTHB(overview.netCollected)}</div>
              <div className="text-[11px] opacity-75">{overview.totalBookings} รายการจอง</div>
            </div>
          </div>

          <div className="grid gap-6 lg:grid-cols-2">
            {/* Revenue by payment method */}
            <div className="rounded-2xl border bg-white p-5 shadow-sm">
              <h3 className="mb-4 flex items-center gap-2 text-sm font-bold text-navy-900">
                <BarChart3 className="h-4 w-4 text-gold-500" /> รายรับตามช่องทางชำระเงิน
              </h3>
              <div className="space-y-3">
                {Object.entries<number>(overview.byPaymentMethod || {}).length === 0 ? (
                  <div className="text-xs text-slate-400">ยังไม่มีรายการรับชำระ</div>
                ) : (
                  Object.entries<number>(overview.byPaymentMethod || {}).map(([k, v]) => (
                    <div key={k}>
                      <div className="mb-1 flex justify-between text-xs">
                        <span className="font-semibold text-slate-700">{k}</span>
                        <span className="font-bold text-navy-900">{formatTHB(Number(v))}</span>
                      </div>
                      <div className="h-2.5 w-full overflow-hidden rounded-full bg-slate-100">
                        <div className="h-full rounded-full bg-gradient-to-r from-navy-900 to-gold-400" style={{ width: `${Math.max(4, (Number(v) / maxMethod) * 100)}%` }} />
                      </div>
                    </div>
                  ))
                )}
              </div>
            </div>

            {/* Revenue by room type */}
            <div className="rounded-2xl border bg-white p-5 shadow-sm">
              <h3 className="mb-4 flex items-center gap-2 text-sm font-bold text-navy-900">
                <BarChart3 className="h-4 w-4 text-emerald-500" /> รายได้ตามประเภทห้องพัก
              </h3>
              <div className="space-y-3">
                {Object.entries<number>(overview.byRoomType || {}).map(([k, v]) => (
                  <div key={k}>
                    <div className="mb-1 flex justify-between text-xs">
                      <span className="font-medium text-slate-700">{k}</span>
                      <span className="font-bold text-emerald-700">{formatTHB(Number(v))}</span>
                    </div>
                    <div className="h-2.5 w-full overflow-hidden rounded-full bg-slate-100">
                      <div className="h-full rounded-full bg-emerald-500" style={{ width: `${Math.max(4, (Number(v) / maxRt) * 100)}%` }} />
                    </div>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </>
      )}

      {/* Night Audit / Shift Closing */}
      {audit && (
        <div className="rounded-2xl border border-gold-400/30 bg-white p-6 shadow-sm">
          <div className="flex flex-wrap items-center justify-between gap-3 border-b pb-4">
            <div className="flex items-center gap-2">
              <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-navy-900 text-gold-400">
                <Moon className="h-4 w-4" />
              </div>
              <div>
                <h3 className="text-sm font-bold text-navy-900">รายงานปิดกะประจำวัน (Night Audit / Shift Closing)</h3>
                <p className="text-[11px] text-slate-500">สรุปยอดการเข้าพัก เงินสด/โอน และงานค้าง ณ วันที่เลือก</p>
              </div>
            </div>
            <input type="date" value={auditDate} onChange={(e) => setAuditDate(e.target.value)}
              className="rounded-xl border border-slate-200 px-3 py-1.5 text-xs print:hidden" />
          </div>

          <div className="mt-4 grid gap-3 sm:grid-cols-3 lg:grid-cols-7 text-center">
            <MiniStat label="เข้าพักวันนี้" val={audit.arrivals} cls="bg-sky-50 text-sky-800" />
            <MiniStat label="เช็คเอาท์วันนี้" val={audit.departures} cls="bg-amber-50 text-amber-800" />
            <MiniStat label="พักอยู่ในโรงแรม" val={audit.inHouse} cls="bg-emerald-50 text-emerald-800" />
            <MiniStat label="สลิปรอตรวจสอบ" val={audit.pendingSlips} cls="bg-rose-50 text-rose-800" />
            <MiniStat label="รอคืนเงิน" val={audit.pendingRefunds} cls="bg-indigo-50 text-indigo-800" />
            <MiniStat label="ห้องรอทำความสะอาด" val={audit.dirtyRooms} cls="bg-slate-100 text-slate-700" />
            <MiniStat label="งานซ่อมค้าง" val={audit.openMaintenanceTickets} cls="bg-orange-50 text-orange-800" />
          </div>

          <div className="mt-4 flex flex-wrap items-center justify-between rounded-xl bg-slate-50 px-4 py-3 text-xs">
            <span className="font-semibold text-slate-600">ยอดเก็บเงินรวมประจำวันที่ {audit.auditDate}:</span>
            <span className="text-lg font-extrabold text-emerald-700">
              {formatTHB(audit.dayTotalCollected)}
              {Number(audit.dayRefunded) > 0 && <span className="ml-2 text-xs font-semibold text-slate-500">คืนเงิน {formatTHB(audit.dayRefunded)} เหลือ {formatTHB(audit.dayNetCollected)}</span>}
            </span>
          </div>
        </div>
      )}
    </div>
  );
}

function MiniStat({ label, val, cls }: { label: string; val: any; cls: string }) {
  return (
    <div className={`rounded-xl p-3 ${cls}`}>
      <div className="text-[10px] font-semibold opacity-80">{label}</div>
      <div className="mt-0.5 text-xl font-extrabold">{val}</div>
    </div>
  );
}
