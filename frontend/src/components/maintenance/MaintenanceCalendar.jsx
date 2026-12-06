// Bakım takvimi: seçilen ayın bakımları gün kutularında (Pazartesi başlangıçlı). Geciken bakım kırmızı görünür.
// Veri: GET /maintenance?from=ayın ilk günü&to=ayın son günü (scheduled_date aralığı).
import { useMemo, useState } from 'react';
import { ChevronLeft, ChevronRight } from 'lucide-react';
import api from '../../api/client.js';
import useApi from '../../lib/useApi.js';
import { label, MAINT_TYPE } from '../../lib/labels.js';
import { Button, Card, cx, Skeleton } from '../ui/index.jsx';

/** Yerel tarihi "YYYY-AA-GG" biçimine çevirir (toISOString UTC'ye kaydırabileceği için kullanılmaz). */
export const isoDate = (d) => `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;

const DAYS = ['Pzt', 'Sal', 'Çar', 'Per', 'Cum', 'Cmt', 'Paz'];
/** Durum -> kutucuk rengi. */
const CHIP = {
  PLANNED: 'bg-sky-50 text-sky-800 ring-sky-200',
  IN_PROGRESS: 'bg-brand-50 text-brand-800 ring-brand-200',
  WAITING: 'bg-amber-50 text-amber-800 ring-amber-200',
  COMPLETED: 'bg-emerald-50 text-emerald-800 ring-emerald-200',
  CANCELLED: 'bg-slate-100 text-slate-500 ring-slate-200',
};
const OVERDUE_CHIP = 'bg-red-50 text-red-800 ring-red-200';

const firstOfMonth = (d) => new Date(d.getFullYear(), d.getMonth(), 1);

/** Ayın günlerini 7'li haftalara yerleştirir; ay dışındaki kutular null. */
function monthCells(month) {
  const last = new Date(month.getFullYear(), month.getMonth() + 1, 0);
  const offset = (month.getDay() + 6) % 7;   // Pazartesi = 0
  const cells = Array(offset).fill(null);
  for (let d = 1; d <= last.getDate(); d++) cells.push(new Date(month.getFullYear(), month.getMonth(), d));
  while (cells.length % 7) cells.push(null);
  return cells;
}

export default function MaintenanceCalendar({ onOpen, version }) {
  const [month, setMonth] = useState(() => firstOfMonth(new Date()));
  const last = new Date(month.getFullYear(), month.getMonth() + 1, 0);
  const { data, loading } = useApi(
    () => api.get('/maintenance', { params: { from: isoDate(month), to: isoDate(last), size: 100, sort: 'scheduledDate,asc' } })
      .then((r) => r.data.content),
    [month.getTime(), version]);

  const cells = useMemo(() => monthCells(month), [month]);
  // Bakımları gün anahtarına göre grupla: { '2026-11-17': [..] }
  const byDay = useMemo(() => {
    const groups = {};
    (data ?? []).forEach((m) => { (groups[m.scheduledDate] ??= []).push(m); });
    return groups;
  }, [data]);
  const today = isoDate(new Date());
  const shift = (n) => setMonth(new Date(month.getFullYear(), month.getMonth() + n, 1));

  return (
    <Card className="overflow-hidden">
      <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3">
        <h2 className="text-base font-semibold capitalize text-slate-900">
          {new Intl.DateTimeFormat('tr-TR', { month: 'long', year: 'numeric' }).format(month)}
        </h2>
        <div className="flex items-center gap-1">
          <Button size="sm" variant="ghost" aria-label="Önceki ay" onClick={() => shift(-1)}><ChevronLeft className="h-4 w-4" /></Button>
          <Button size="sm" variant="secondary" onClick={() => setMonth(firstOfMonth(new Date()))}>Bugün</Button>
          <Button size="sm" variant="ghost" aria-label="Sonraki ay" onClick={() => shift(1)}><ChevronRight className="h-4 w-4" /></Button>
        </div>
      </div>
      {loading ? <Skeleton className="m-4 h-96" /> : (
        <div className="overflow-x-auto">
          <div className="grid min-w-[720px] grid-cols-7 text-xs">
            {DAYS.map((d) => (
              <div key={d} className="border-b border-slate-100 bg-slate-50 px-2 py-2 font-semibold uppercase tracking-wide text-slate-500">{d}</div>
            ))}
            {cells.map((d, i) => (
              <div key={i} className={cx('min-h-24 border-b border-r border-slate-100 p-1.5', !d && 'bg-slate-50/50')}>
                {d && (
                  <>
                    <p className={cx('mb-1 inline-grid h-6 w-6 place-items-center rounded-full text-xs',
                      isoDate(d) === today ? 'bg-brand-600 font-semibold text-white' : 'text-slate-500')}>{d.getDate()}</p>
                    <div className="space-y-1">
                      {(byDay[isoDate(d)] ?? []).map((m) => (
                        <button key={m.maintenanceId} onClick={() => onOpen(m.maintenanceId)}
                          className={cx('block w-full truncate rounded-md px-1.5 py-0.5 text-left ring-1 ring-inset', m.overdue ? OVERDUE_CHIP : CHIP[m.status])}>
                          {m.assetTag} · {label(MAINT_TYPE, m.maintenanceType)}
                        </button>
                      ))}
                    </div>
                  </>
                )}
              </div>
            ))}
          </div>
        </div>
      )}
    </Card>
  );
}
