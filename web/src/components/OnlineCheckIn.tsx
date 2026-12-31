'use client';

import { useEffect, useState } from 'react';
import { AlertCircle, CheckCircle2, Loader2, UserPlus, X } from 'lucide-react';
import { fetchNationalities, submitOnlineCheckIn, type Nationality, type OnlineCheckInState, type StayGuestInput } from '@/lib/api';
import { T, useLang } from '@/lib/i18n';

const THAI = 'THA';
const INPUT = 'w-full rounded-xl border border-slate-200 bg-white px-3 py-2.5 text-sm';
const NAME = "[A-Za-zÀ-ž .'’\\-]+"; // the server turns these into A to Z

function emptyGuest(nationality: string, phone = ''): StayGuestInput {
  return { firstName: '', middleName: '', lastName: '', gender: '', nationality, idNumber: '', birthDate: '', phone };
}

function Field({ label, className = '', children }: { label: string; className?: string; children: React.ReactNode }) {
  return (
    <label className={`block ${className}`}>
      <span className="mb-1 block text-xs font-semibold text-slate-600">{label}</span>
      {children}
    </label>
  );
}

/** The guest gives everyone's details before arriving. What was sent is never shown here again. */
export default function OnlineCheckIn({ code, phone, people, checkInDate, state, onDone }: {
  code: string;
  phone: string;
  people: number;
  checkInDate: string;
  state: OnlineCheckInState;
  onDone: (state: OnlineCheckInState) => void;
}) {
  const { lang } = useLang();
  const t = T[lang];
  const [editing, setEditing] = useState(false);
  const [nationalities, setNationalities] = useState<Nationality[]>([]);
  const [guests, setGuests] = useState<StayGuestInput[]>([]);
  const [arrivalTime, setArrivalTime] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!editing || nationalities.length) return;
    fetchNationalities().then(setNationalities).catch(() => setError(t.ociLoadFailed));
  }, [editing, nationalities.length, t.ociLoadFailed]);

  function start() {
    const nationality = lang === 'th' ? THAI : '';
    setGuests(Array.from({ length: people }, (_, i) => emptyGuest(nationality, i === 0 ? phone : '')));
    setArrivalTime(state.arrivalTime || '');
    setError('');
    setEditing(true);
  }

  function change(index: number, patch: Partial<StayGuestInput>) {
    setGuests((all) => all.map((g, i) => (i === index ? { ...g, ...patch } : g)));
  }

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setBusy(true);
    setError('');
    try {
      onDone(await submitOnlineCheckIn({ code, phone, arrivalTime, guests }));
      setEditing(false);
    } catch (err: any) {
      // The server explains itself in Thai only
      const inEnglish: Record<number, string> = { 400: t.ociCheckDetails, 409: t.ociClosed, 429: t.ociTooMany };
      setError(lang === 'th' && err.status ? err.message : inEnglish[err.status] || t.ociFailed);
    } finally {
      setBusy(false);
    }
  }

  if (!state.open) {
    const early = new Date(state.opensOn) > new Date();
    if (!early && !state.submittedAt) return null;
    return (
      <p className="mt-6 rounded-2xl bg-slate-50 p-4 text-sm text-slate-600">
        {state.submittedAt ? t.ociDone.replace('{count}', String(state.guests)) : t.ociOpensOn.replace('{date}', state.opensOn)}
      </p>
    );
  }

  if (!editing) {
    return (
      <div className="mt-6 rounded-2xl border border-gold-400/50 bg-gold-400/10 p-5">
        {state.submittedAt ? (
          <>
            <p className="flex items-center gap-2 font-bold text-emerald-700">
              <CheckCircle2 className="h-5 w-5 shrink-0" /> {t.ociDone.replace('{count}', String(state.guests))}
            </p>
            <p className="mt-1 text-sm text-slate-600">{t.ociBring}</p>
            <button type="button" onClick={start} className="mt-3 text-sm font-semibold text-navy-900 underline">{t.ociAgain}</button>
          </>
        ) : (
          <>
            <p className="font-bold text-navy-900">{t.ociTitle}</p>
            <p className="mt-1 text-sm text-slate-600">{t.ociDesc}</p>
            <button type="button" onClick={start}
              className="mt-3 w-full rounded-xl bg-navy-900 px-5 py-2.5 text-sm font-bold text-gold-400 hover:bg-navy-800 sm:w-auto">
              {t.ociStart}
            </button>
          </>
        )}
      </div>
    );
  }

  return (
    <form onSubmit={submit} className="mt-6 space-y-4 rounded-2xl border border-gold-400/50 bg-gold-400/10 p-4 sm:p-5">
      <div>
        <h2 className="font-bold text-navy-900">{t.ociTitle}</h2>
        <p className="mt-1 text-xs leading-relaxed text-slate-600">{t.ociWhy}</p>
      </div>

      {guests.map((g, i) => {
        const thai = g.nationality === THAI;
        const nameRule = thai ? {} : { pattern: NAME, title: t.ociLatin };
        return (
          <fieldset key={i} className="space-y-3 rounded-2xl border border-slate-200 bg-white p-4">
            <div className="flex items-center justify-between">
              <span className="text-sm font-bold text-navy-900">{t.ociPerson} {i + 1}</span>
              {guests.length > 1 && (
                <button type="button" onClick={() => setGuests((all) => all.filter((_, j) => j !== i))}
                  className="inline-flex items-center gap-1 text-xs font-semibold text-slate-500 hover:text-rose-600">
                  <X className="h-3.5 w-3.5" /> {t.ociRemove}
                </button>
              )}
            </div>
            <Field label={t.ociNationality}>
              <select required value={g.nationality} onChange={(e) => change(i, { nationality: e.target.value })} className={INPUT}>
                <option value="">{t.ociChoose}</option>
                {nationalities.map((n) => <option key={n.code} value={n.code}>{lang === 'th' ? n.nameTh : n.nameEn}</option>)}
              </select>
            </Field>
            {!thai && <p className="text-xs text-slate-500">{t.ociAsPassport}</p>}
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label={t.firstName}>
                <input required maxLength={100} value={g.firstName} onChange={(e) => change(i, { firstName: e.target.value })} className={INPUT} {...nameRule} />
              </Field>
              <Field label={t.ociMiddleName}>
                <input maxLength={100} value={g.middleName} onChange={(e) => change(i, { middleName: e.target.value })} className={INPUT} {...nameRule} />
              </Field>
              <Field label={thai ? t.lastName : t.ociLastName}>
                <input required={thai} maxLength={100} value={g.lastName} onChange={(e) => change(i, { lastName: e.target.value })} className={INPUT} {...nameRule} />
              </Field>
              <Field label={t.ociGender}>
                <select required value={g.gender} onChange={(e) => change(i, { gender: e.target.value })} className={INPUT}>
                  <option value="">{t.ociChoose}</option>
                  <option value="F">{t.ociFemale}</option>
                  <option value="M">{t.ociMale}</option>
                </select>
              </Field>
              <Field label={thai ? t.ociThaiId : t.ociPassport}>
                <input required maxLength={24} autoComplete="off" value={g.idNumber} onChange={(e) => change(i, { idNumber: e.target.value })}
                  inputMode={thai ? 'numeric' : 'text'} className={`${INPUT} uppercase`}
                  {...(thai ? { pattern: '(\\D*\\d){13}\\D*', title: t.ociThaiIdRule } : { pattern: '[A-Za-z0-9 \\-]{4,24}', title: t.ociPassportRule })} />
              </Field>
              <Field label={t.ociBirthDate}>
                <input type="date" min="1900-01-01" max={new Date().toISOString().slice(0, 10)} value={g.birthDate}
                  onChange={(e) => change(i, { birthDate: e.target.value })} className={INPUT} />
              </Field>
              {i === 0 && (
                <Field label={t.ociPhone}>
                  <input type="tel" maxLength={32} value={g.phone} onChange={(e) => change(i, { phone: e.target.value })} className={INPUT} />
                </Field>
              )}
            </div>
          </fieldset>
        );
      })}

      {guests.length < people && (
        <button type="button" onClick={() => setGuests((all) => [...all, emptyGuest(lang === 'th' ? THAI : '')])}
          className="inline-flex items-center gap-1.5 text-sm font-semibold text-navy-900">
          <UserPlus className="h-4 w-4" /> {t.ociAdd}
        </button>
      )}

      <Field label={t.ociArrival.replace('{date}', checkInDate)}>
        <input type="time" value={arrivalTime} onChange={(e) => setArrivalTime(e.target.value)} className={`${INPUT} sm:w-48`} />
      </Field>

      {error && (
        <p role="alert" className="flex items-start gap-2 rounded-xl bg-rose-50 px-4 py-3 text-sm text-rose-700">
          <AlertCircle className="mt-0.5 h-4 w-4 shrink-0" /> {error}
        </p>
      )}
      <div className="flex flex-col gap-2 sm:flex-row">
        <button type="submit" disabled={busy}
          className="inline-flex items-center justify-center gap-2 rounded-xl bg-navy-900 px-6 py-3 text-sm font-bold text-gold-400 hover:bg-navy-800 disabled:opacity-60">
          {busy && <Loader2 className="h-4 w-4 animate-spin" />} {t.ociSubmit}
        </button>
        <button type="button" onClick={() => setEditing(false)} className="rounded-xl px-6 py-3 text-sm font-semibold text-slate-600">{t.ociLater}</button>
      </div>
    </form>
  );
}
