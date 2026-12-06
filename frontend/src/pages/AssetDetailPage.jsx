// Cihaz detay sayfası (/assets/:assetId). Bir cihazın her şeyi tek yerde: özet kartları, işlemler, sekmeler.
// Veri ve işlemler components/assets/AssetDetail.jsx'teki ortak parçalardan gelir (çekmeceyle aynı kod).
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, Banknote, MapPin, Pencil, ShieldCheck, Wrench } from 'lucide-react';
import api from '../api/client.js';
import useApi, { formatDate } from '../lib/useApi.js';
import { ASSET_STATUS, formatMoney, WARRANTY_STATE } from '../lib/labels.js';
import { Button, Card, CardHeader, Skeleton, StatCard } from '../components/ui/index.jsx';
import { StatusBadge } from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';
import { AssetActions, AssetTabs, place, useAssetDetail } from '../components/assets/AssetDetail.jsx';
import AssetLifecycleTab from '../components/assets/AssetLifecycleTab.jsx';
import RiskBreakdown from '../components/assets/RiskBreakdown.jsx';

/** Garanti kartının alt satırı: kalan gün veya bitiş tarihi. */
function warrantyFootnote(a) {
  if (!a.warrantyEndDate) return 'Garanti bilgisi yok';
  if (a.warrantyDaysLeft != null && a.warrantyDaysLeft >= 0) return `${a.warrantyDaysLeft} gün kaldı · ${formatDate(a.warrantyEndDate)}`;
  return `${formatDate(a.warrantyEndDate)} tarihinde bitti`;
}

export default function AssetDetailPage() {
  const { assetId } = useParams();
  const ctl = useAssetDetail(Number(assetId));
  const { asset: a, staff } = ctl;
  // Risk skoru (yalnızca Admin/BT; emekli cihaz değerlendirilmez -> liste boş döner)
  const risk = useApi(
    () => (staff ? api.get('/reports/asset-risk', { params: { assetId } }).then((r) => r.data.items[0] ?? null) : Promise.resolve(null)),
    [assetId, staff, ctl.version]);

  if (ctl.error) return <ErrorState message={ctl.error} onRetry={ctl.reload} />;
  if (!a) {
    return (
      <div className="space-y-4" role="status" aria-label="Yükleniyor">
        <Skeleton className="h-10 w-72" />
        <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">{[1, 2, 3, 4].map((i) => <Skeleton key={i} className="h-28 rounded-2xl" />)}</div>
        <Skeleton className="h-96 w-full rounded-2xl" />
      </div>
    );
  }

  return (
    <>
      <Link to="/assets" className="mb-4 inline-flex items-center gap-1.5 text-sm text-slate-500 hover:text-slate-800">
        <ArrowLeft className="h-4 w-4" /> Cihaz listesi
      </Link>

      {/* Başlık: etiket, model ve durum */}
      <div className="mb-6 flex flex-wrap items-start justify-between gap-4">
        <div className="min-w-0">
          <div className="flex flex-wrap items-center gap-2">
            <h1 className="text-2xl font-semibold tracking-tight text-slate-900">{a.assetTag}</h1>
            <StatusBadge dict={ASSET_STATUS} value={a.status} />
            <StatusBadge dict={WARRANTY_STATE} value={a.warrantyState} />
          </div>
          <p className="mt-1 text-sm text-slate-500">
            {a.brand} {a.model} · {a.categoryName}
            {a.holderName && <> · Zimmetli: <b className="font-medium text-slate-700">{a.holderName}</b></>}
            {a.departmentName && <> · Ortak kullanım: {a.departmentName}</>}
          </p>
        </div>
        {staff && a.status !== 'RETIRED' && (
          <Button variant="secondary" onClick={ctl.edit}><Pencil className="h-4 w-4" /> Düzenle</Button>
        )}
      </div>

      {/* Özet kartları */}
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        <StatCard label="Güncel konum" icon={MapPin} value={<span className="text-base sm:text-lg">{a.currentLocation?.room ?? '—'}</span>}
          footnote={place(a.currentLocation) ?? 'Konum kaydı yok'} />
        <StatCard label="Garanti" icon={ShieldCheck}
          value={a.warrantyDaysLeft != null && a.warrantyDaysLeft >= 0 ? `${a.warrantyDaysLeft} gün` : 'Bitti'}
          footnote={warrantyFootnote(a)} />
        {staff && <StatCard label="Alış fiyatı" icon={Banknote} value={formatMoney(a.purchasePrice)}
          footnote={a.purchaseDate ? `${formatDate(a.purchaseDate)} · ${a.supplierName ?? ''}` : 'Satın alma bilgisi yok'} />}
        {staff && <StatCard label="Bakım/servis maliyeti" icon={Wrench} value={formatMoney(a.totalMaintenanceCost)}
          footnote="Garanti dışı bakım + servis" />}
      </div>

      {/* İşlemler + sekmeler (solda) ve risk skoru (sağda) */}
      <div className="mt-6 grid gap-6 xl:grid-cols-[1fr_340px]">
        <Card className="min-w-0 overflow-hidden">
          <AssetActions ctl={ctl} className="flex flex-wrap gap-2 border-b border-slate-100 px-5 py-3" />
          <AssetTabs ctl={ctl} cols={2} tabsClassName="px-3" extraTabs={staff ? [{
            key: 'lifecycle', label: 'Yaşam döngüsü', render: () => <AssetLifecycleTab assetId={a.assetId} version={ctl.version} />,
          }] : []} />
        </Card>
        {staff && risk.data && (
          <Card className="self-start">
            <CardHeader title={`Risk skoru · ${risk.data.riskScore}/100`} description="Kural bazlı sağlık değerlendirmesi" />
            <div className="p-5"><RiskBreakdown risk={risk.data} /></div>
          </Card>
        )}
      </div>
      {ctl.modals}
    </>
  );
}
