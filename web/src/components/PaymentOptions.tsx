'use client';

import { useState } from 'react';
import { Clock } from 'lucide-react';
import { formatTHB } from '@/lib/api';
import { useLang } from '@/lib/i18n';
import PromptPayBox from '@/components/PromptPayBox';

/** PromptPay for the whole balance, or for just the deposit while one is owed. */
export default function PaymentOptions({
  confirmationCode,
  balanceDue,
  depositDue,
  depositDueAt,
  onUploaded,
}: {
  confirmationCode: string;
  balanceDue: number;
  depositDue: number;
  depositDueAt?: string | null;
  onUploaded?: () => void;
}) {
  const { lang } = useLang();
  const [payFull, setPayFull] = useState(false);
  const choice = depositDue > 0 && depositDue < balanceDue;
  const amount = choice && !payFull ? depositDue : balanceDue;
  const deadline = depositDueAt
    ? new Date(depositDueAt).toLocaleString(lang === 'th' ? 'th-TH' : 'en-GB', {
        dateStyle: 'medium', timeStyle: 'short', timeZone: 'Asia/Bangkok',
      })
    : '';

  if (balanceDue <= 0) return null;

  return (
    <div className="print:hidden">
      {depositDue > 0 && (
        <div className="mt-6 flex items-start gap-2 rounded-2xl border border-amber-200 bg-amber-50 p-4 text-left text-sm text-amber-900">
          <Clock className="mt-0.5 h-4 w-4 shrink-0" />
          <p>
            {lang === 'th'
              ? <>โอนมัดจำอย่างน้อย <strong>{formatTHB(depositDue)}</strong> และแนบสลิปภายใน <strong>{deadline} น.</strong> หากเลยเวลานี้ ระบบจะยกเลิกการจองให้อัตโนมัติ</>
              : <>Transfer a deposit of at least <strong>{formatTHB(depositDue)}</strong> and upload your slip by <strong>{deadline}</strong> (Bangkok time). After that, the booking is cancelled automatically.</>}
          </p>
        </div>
      )}
      {choice && (
        <div className="mt-3 grid gap-2 sm:grid-cols-2">
          {[false, true].map((full) => (
            <button
              key={String(full)}
              type="button"
              aria-pressed={payFull === full}
              onClick={() => setPayFull(full)}
              className={`rounded-xl border px-4 py-2.5 text-sm font-semibold ${
                payFull === full ? 'border-navy-900 bg-navy-900 text-gold-400' : 'border-slate-200 bg-white text-slate-600 hover:bg-slate-50'
              }`}
            >
              {full ? (lang === 'th' ? 'จ่ายเต็มจำนวน' : 'Pay in full') : (lang === 'th' ? 'จ่ายมัดจำ' : 'Pay deposit')}{' '}
              {formatTHB(full ? balanceDue : depositDue)}
            </button>
          ))}
        </div>
      )}
      <PromptPayBox key={amount} confirmationCode={confirmationCode} amount={amount} onUploaded={onUploaded} />
    </div>
  );
}
