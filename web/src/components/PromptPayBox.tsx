'use client';

import { useEffect, useState } from 'react';
import QRCode from 'qrcode';
import { QrCode, Upload, CheckCircle2, Loader2, AlertCircle } from 'lucide-react';
import { fetchPromptPayQr, formatTHB, submitPaymentSlip, PromptPayResponse } from '@/lib/api';
import { T, useLang } from '@/lib/i18n';

const MAX_SLIP_BYTES = 2_900_000;

export default function PromptPayBox({
  confirmationCode,
  amount,
  onUploaded,
}: {
  confirmationCode: string;
  amount: number;
  onUploaded?: () => void;
}) {
  const { lang } = useLang();
  const t = T[lang];

  const [qrInfo, setQrInfo] = useState<PromptPayResponse | null>(null);
  const [qrDataUrl, setQrDataUrl] = useState('');
  const [slipData, setSlipData] = useState('');
  const [slipName, setSlipName] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [submittedRef, setSubmittedRef] = useState('');
  const [error, setError] = useState('');

  useEffect(() => {
    if (!confirmationCode || amount <= 0) return;
    let cancelled = false;
    fetchPromptPayQr(confirmationCode, amount)
      .then(async (info) => {
        if (cancelled) return;
        setQrInfo(info);
        const url = await QRCode.toDataURL(info.payload, {
          width: 240,
          margin: 2,
          color: { dark: '#0b1324', light: '#ffffff' },
        });
        if (!cancelled) setQrDataUrl(url);
      })
      .catch((e: any) => {
        if (!cancelled) setError(e.message || 'QR error');
      });
    return () => { cancelled = true; };
  }, [confirmationCode, amount]);

  function handleFileChange(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file) return;
    if (file.size > MAX_SLIP_BYTES) {
      setSlipData('');
      setSlipName('');
      setError(lang === 'th' ? 'ไฟล์สลิปใหญ่เกินไป (ไม่เกิน 3 MB)' : 'The slip image is too large (3 MB at most).');
      return;
    }
    setSlipName(file.name);
    setError('');
    const reader = new FileReader();
    reader.onload = () => setSlipData(String(reader.result || ''));
    reader.readAsDataURL(file);
  }

  async function handleUpload() {
    if (!slipData) {
      setError(lang === 'th' ? 'กรุณาเลือกรูปสลิปการโอนเงินก่อน' : 'Please select a slip image first.');
      return;
    }
    setSubmitting(true);
    setError('');
    try {
      const payment = await submitPaymentSlip({
        confirmationCode,
        amount,
        method: 'PROMPTPAY',
        slipData,
        note: `อัปโหลดสลิปออนไลน์ (${slipName || 'e-slip'})`,
      });
      setSubmittedRef(payment.paymentReference || 'OK');
      onUploaded?.();
    } catch (e: any) {
      setError(e.message || 'Upload failed');
    } finally {
      setSubmitting(false);
    }
  }

  if (amount <= 0) return null;

  return (
    <div className="mt-6 rounded-2xl border border-gold-400/35 bg-gradient-to-br from-[#fdfbf5] to-white p-6 text-left shadow-sm print:hidden">
      <div className="flex items-center gap-2 text-navy-900">
        <div className="flex h-8 w-8 items-center justify-center rounded-xl bg-navy-900 text-gold-400">
          <QrCode className="h-4 w-4" />
        </div>
        <div>
          <h3 className="text-sm font-bold">{t.qrTitle}</h3>
          <p className="text-[11px] text-slate-500">{t.qrDesc}</p>
        </div>
      </div>

      <div className="mt-5 grid gap-5 sm:grid-cols-12 sm:items-center">
        <div className="flex flex-col items-center rounded-2xl border border-slate-200 bg-white p-4 sm:col-span-5">
          {qrDataUrl ? (
            <img src={qrDataUrl} alt="PromptPay QR" className="h-44 w-44 rounded-lg" />
          ) : (
            <div className="flex h-44 w-44 items-center justify-center text-xs text-slate-400">
              <Loader2 className="mr-1.5 h-4 w-4 animate-spin" /> Loading QR...
            </div>
          )}
          <div className="mt-2 text-center">
            <div className="text-[10px] font-semibold uppercase tracking-wider text-sky-700">PromptPay · {qrInfo?.merchantName || 'BFhotel'}</div>
            <div className="text-xs text-slate-500">ID: {qrInfo?.promptPayId || '0811111111'}</div>
            <div className="mt-0.5 text-base font-bold text-navy-900">{formatTHB(amount)}</div>
          </div>
        </div>

        <div className="space-y-3 sm:col-span-7">
          {submittedRef ? (
            <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-emerald-800">
              <div className="flex items-center gap-2 text-sm font-bold">
                <CheckCircle2 className="h-5 w-5" /> {t.qrSlipSuccess}
              </div>
              <div className="mt-1 text-xs">Ref: <strong>{submittedRef}</strong></div>
              <div className="mt-1 text-[11px] text-emerald-700">{t.qrPendingNote}</div>
            </div>
          ) : (
            <>
              <label className="block text-xs font-semibold text-slate-700">{t.qrSlipLabel}</label>
              <label className="flex cursor-pointer items-center justify-center gap-2 rounded-xl border-2 border-dashed border-slate-300 bg-slate-50 px-4 py-4 text-xs font-medium text-slate-600 transition hover:border-gold-400 hover:bg-gold-50/40">
                <Upload className="h-4 w-4 text-gold-500" />
                <span className="truncate">{slipName || (lang === 'th' ? 'คลิกเพื่อเลือกไฟล์สลิป...' : 'Click to choose slip image...')}</span>
                <input type="file" accept="image/png,image/jpeg,image/webp" onChange={handleFileChange} className="hidden" />
              </label>

              {slipData && (
                <div className="flex items-center gap-3 rounded-xl border bg-white p-2">
                  <img src={slipData} alt="Slip preview" className="h-14 w-14 rounded-lg object-cover" />
                  <span className="truncate text-xs text-slate-600">{slipName}</span>
                </div>
              )}

              {error && (
                <div className="flex items-center gap-1.5 rounded-lg bg-rose-50 px-3 py-2 text-xs text-rose-700">
                  <AlertCircle className="h-3.5 w-3.5" /> {error}
                </div>
              )}

              <button
                type="button"
                onClick={handleUpload}
                disabled={submitting || !slipData}
                className="flex w-full items-center justify-center gap-2 rounded-xl bg-navy-900 py-2.5 text-xs font-bold text-gold-400 transition hover:bg-navy-800 disabled:opacity-50"
              >
                {submitting && <Loader2 className="h-3.5 w-3.5 animate-spin" />}
                {t.qrSubmitSlip}
              </button>
              <p className="text-[11px] text-slate-400">{t.qrPendingNote}</p>
            </>
          )}
        </div>
      </div>
    </div>
  );
}
