// Risk skorunun açıklaması: toplam puan çubuğu + her kuralın puanı ve dayandığı bilgi.
// Skor backend'de bir CTE zinciriyle hesaplanır (InsightQueryRepository.riskScores); burada yalnızca gösterilir.
import { formatDate } from '../../lib/useApi.js';
import { formatMoney, RISK_ADVICE, RISK_LEVEL } from '../../lib/labels.js';
import { cx } from '../ui/index.jsx';
import { StatusBadge } from '../ui/kit.jsx';

const BAR = { HIGH: 'bg-red-500', MEDIUM: 'bg-amber-500', LOW: 'bg-emerald-500' };

/** Yatay skor çubuğu (0-100). Tablolarda ve kartta kullanılır. */
export function RiskBar({ score, level, className }) {
  return (
    <span className={cx('flex items-center gap-2', className)}>
      <span className="h-2 w-24 overflow-hidden rounded-full bg-slate-100" aria-hidden="true">
        <span className={cx('block h-full rounded-full', BAR[level])} style={{ width: `${Math.min(score, 100)}%` }} />
      </span>
      <span className="w-8 text-right font-semibold tabular-nums text-slate-900">{score}</span>
    </span>
  );
}

/** Garanti kuralının metni: bitiş tarihine göre. */
function warrantyFact(r) {
  if (!r.warrantyEndDate) return 'Garanti bilgisi yok';
  const end = new Date(r.warrantyEndDate);
  return end < new Date() ? `${formatDate(r.warrantyEndDate)} tarihinde bitti` : `${formatDate(r.warrantyEndDate)} tarihinde bitiyor`;
}

/** Beş kural: [başlık, puan, en fazla puan, dayanak bilgi]. */
function rules(r) {
  return [
    ['Yaş', r.agePoints, 30, `${Number(r.ageYears).toLocaleString('tr-TR')} yıl (kullanım başlangıcı ${formatDate(r.sinceDate)})`],
    ['Son 12 ay arıza', r.faultPoints, 30, `${r.faultCount} arıza kaydı (arıza başına 10 puan)`],
    ['Garanti', r.warrantyPoints, 15, warrantyFact(r)],
    ['Geciken bakım', r.maintenancePoints, 10, r.hasOverdueMaintenance ? 'Tarihi geçmiş planlı bakım var' : 'Geciken bakım yok'],
    ['Bakım maliyeti', r.costPoints, 15, `${formatMoney(r.maintenanceCost)} / alış ${formatMoney(r.purchasePrice)}`],
  ];
}

/** Kart içeriği: seviye rozeti, öneri, toplam çubuk ve kural kural döküm. */
export default function RiskBreakdown({ risk }) {
  return (
    <div>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <span className="flex items-center gap-2">
          <StatusBadge dict={RISK_LEVEL} value={risk.riskLevel} />
          <span className="text-sm font-medium text-slate-700">{RISK_ADVICE[risk.riskLevel]}</span>
        </span>
        <RiskBar score={risk.riskScore} level={risk.riskLevel} />
      </div>
      <ul className="divide-y divide-slate-100 text-sm">
        {rules(risk).map(([title, points, max, fact]) => (
          <li key={title} className="flex items-center justify-between gap-3 py-2">
            <span className="min-w-0">
              <span className="block font-medium text-slate-900">{title}</span>
              <span className="block truncate text-xs text-slate-500">{fact}</span>
            </span>
            <span className={cx('shrink-0 tabular-nums', points > 0 ? 'font-semibold text-slate-900' : 'text-slate-400')}>
              {points} / {max}
            </span>
          </li>
        ))}
      </ul>
    </div>
  );
}
