// Risk ve yenileme sayfası (Admin/BT): cihaz sağlık/risk skoru ve "yenileme önerisi" listesi.
// Skor açıklanabilir kurallardan hesaplanır (yaş, son 12 ay arıza, garanti, geciken bakım, bakım maliyeti);
// makine öğrenmesi yoktur. SQL: backend InsightQueryRepository.riskScores (CTE zinciri).
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Activity, AlertTriangle, CheckCircle2, Eye } from 'lucide-react';
import api from '../api/client.js';
import useApi from '../lib/useApi.js';
import { RISK_LEVEL } from '../lib/labels.js';
import { Card, CardHeader, PageHeader, StatCard } from '../components/ui/index.jsx';
import { DataGrid, EmptyState, StatusBadge, Tabs } from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';
import RiskBreakdown, { RiskBar } from '../components/assets/RiskBreakdown.jsx';

const columns = [
  { key: 'assetTag', header: 'Cihaz', render: (r) => (
    <span><span className="block font-medium text-slate-900">{r.assetTag}</span>
      <span className="text-xs text-slate-500">{r.brand} {r.model} · {r.categoryName}</span></span>) },
  { key: 'ageYears', header: 'Yaş', className: 'text-right', render: (r) => `${Number(r.ageYears).toLocaleString('tr-TR')} yıl` },
  { key: 'faultCount', header: 'Arıza (12 ay)', className: 'text-right' },
  { key: 'riskScore', header: 'Skor', render: (r) => <RiskBar score={r.riskScore} level={r.riskLevel} /> },
  { key: 'riskLevel', header: 'Seviye', render: (r) => <StatusBadge dict={RISK_LEVEL} value={r.riskLevel} /> },
];

/** Kuralların kısa özeti (sunumda "skor nasıl hesaplanıyor?" sorusunun cevabı). */
function RulesCard({ thresholds }) {
  const rows = [
    ['Yaş', '2 yıl 8 · 3 yıl 15 · 4 yıl 22 · 5+ yıl 30'],
    ['Son 12 ay arıza', 'Arıza başına 10 (en fazla 30)'],
    ['Garanti', 'Yok 10 · 60 gün içinde bitiyor 8 · Bitmiş 15'],
    ['Geciken bakım', 'Tarihi geçmiş planlı bakım varsa 10'],
    ['Bakım maliyeti', 'Alış fiyatının %25\'i 8 · %50\'si 15'],
  ];
  return (
    <Card>
      <CardHeader title="Skor nasıl hesaplanır?" description={`${thresholds.high}+ yüksek, ${thresholds.medium}-${thresholds.high - 1} orta, altı düşük`} />
      <ul className="divide-y divide-slate-100 px-5 py-2 text-sm">
        {rows.map(([title, text]) => (
          <li key={title} className="flex justify-between gap-4 py-2">
            <span className="font-medium text-slate-900">{title}</span>
            <span className="text-right text-slate-600">{text}</span>
          </li>
        ))}
      </ul>
    </Card>
  );
}

export default function RiskPage() {
  const navigate = useNavigate();
  const [level, setLevel] = useState('HIGH');
  const [selected, setSelected] = useState(null);
  const { data, loading, error, reload } = useApi(
    () => api.get('/reports/asset-risk', { params: { level: level === 'ALL' ? undefined : level, limit: 200 } }).then((r) => r.data),
    [level]);

  const count = (lvl) => data?.summary.find((s) => s.riskLevel === lvl)?.count ?? 0;
  const tabs = [
    { key: 'HIGH', label: 'Yenileme önerilen', count: data ? count('HIGH') : undefined },
    { key: 'MEDIUM', label: 'İzlenecek', count: data ? count('MEDIUM') : undefined },
    { key: 'LOW', label: 'Düşük risk', count: data ? count('LOW') : undefined },
    { key: 'ALL', label: 'Tümü' },
  ];

  if (error) return <ErrorState message={error} onRetry={reload} />;
  return (
    <>
      <PageHeader title="Risk ve yenileme" description="Cihaz sağlık skoru: yaş, arıza, garanti, bakım ve maliyet kurallarından (0-100)" />
      <div className="mb-6 grid grid-cols-2 gap-4 lg:grid-cols-4">
        <StatCard label="Yenileme önerilen" icon={AlertTriangle} value={count('HIGH')} loading={!data} footnote="Yüksek risk" />
        <StatCard label="İzlenecek" icon={Eye} value={count('MEDIUM')} loading={!data} footnote="Orta risk" />
        <StatCard label="Sağlıklı" icon={CheckCircle2} value={count('LOW')} loading={!data} footnote="Düşük risk" />
        <StatCard label="Değerlendirilen" icon={Activity} value={count('HIGH') + count('MEDIUM') + count('LOW')} loading={!data}
          footnote="Emekli cihazlar hariç" />
      </div>
      <div className="grid gap-6 xl:grid-cols-[1fr_380px]">
        <div className="min-w-0">
          <Tabs className="mb-4" value={level} onChange={(v) => { setLevel(v); setSelected(null); }} tabs={tabs} />
          <DataGrid caption="Risk listesi" columns={columns} rows={data?.items} loading={loading} rowKey={(r) => r.assetId}
            onRowClick={setSelected} empty={<EmptyState icon={CheckCircle2} title="Bu seviyede cihaz yok" />} />
        </div>
        <div className="space-y-6">
          {selected ? (
            <Card>
              <CardHeader title={`${selected.assetTag} · ${selected.brand} ${selected.model}`} description="Puan dökümü"
                action={<button onClick={() => navigate(`/assets/${selected.assetId}`)} className="text-sm font-medium text-brand-600 hover:text-brand-700">Cihaza git</button>} />
              <div className="p-5"><RiskBreakdown risk={selected} /></div>
            </Card>
          ) : (
            <Card><EmptyState icon={Activity} title="Bir cihaz seçin" message="Satıra tıklayınca puanın kural kural dökümü burada görünür." /></Card>
          )}
          {data && <RulesCard thresholds={data.thresholds} />}
        </div>
      </div>
    </>
  );
}
