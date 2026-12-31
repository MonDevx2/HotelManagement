'use client';

import { useLang } from '@/lib/i18n';

/** @param freeCancelUntil last day (YYYY-MM-DD) to cancel without a fee */
export default function CancellationTerms({
  freeCancelUntil,
  lateCancelFeePercent,
  noShowFeePercent,
}: {
  freeCancelUntil?: string | null;
  lateCancelFeePercent: number;
  noShowFeePercent: number;
}) {
  const { lang } = useLang();
  const th = lang === 'th';
  const today = new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Bangkok' });
  const stillFree = !!freeCancelUntil && freeCancelUntil >= today;
  const day = freeCancelUntil
    ? new Date(`${freeCancelUntil}T12:00:00Z`).toLocaleDateString(th ? 'th-TH' : 'en-GB', { dateStyle: 'medium', timeZone: 'UTC' })
    : '';

  let cancel: string;
  if (lateCancelFeePercent === 0) {
    cancel = th ? 'ยกเลิกก่อนเข้าพักได้โดยไม่เสียค่าธรรมเนียม' : 'You can cancel free of charge before check-in.';
  } else if (stillFree) {
    cancel = th
      ? `ยกเลิกได้ฟรีถึงวันที่ ${day} หลังจากนั้นหัก ${lateCancelFeePercent}% ของยอดจอง`
      : `Free cancellation until ${day}. After that, ${lateCancelFeePercent}% of the total is charged.`;
  } else {
    cancel = th
      ? `หากยกเลิก โรงแรมจะหัก ${lateCancelFeePercent}% ของยอดจอง`
      : `If you cancel, ${lateCancelFeePercent}% of the total is charged.`;
  }

  return (
    <p className="text-left text-xs leading-relaxed text-slate-500">
      {cancel}
      {noShowFeePercent > 0 && (th
        ? ` หากไม่มาเข้าพัก หัก ${noShowFeePercent}%`
        : ` No-shows are charged ${noShowFeePercent}%.`)}
      {(lateCancelFeePercent > 0 || noShowFeePercent > 0) && (th
        ? ' โดยหักไม่เกินยอดที่ชำระไว้'
        : ' The charge never exceeds what you have paid.')}
    </p>
  );
}
