// Cihazlarım sayfası (çalışan): şu an üzerine zimmetli cihazlar, kart görünümü.
// Karta tıklanınca hızlı bakış çekmecesi açılır; çalışana fiyat/maliyet bilgisi backend'den gelmez.
import { useState } from 'react';
import { Monitor } from 'lucide-react';
import api from '../api/client.js';
import useApi from '../lib/useApi.js';
import { Card, PageHeader, Skeleton } from '../components/ui/index.jsx';
import { EmptyState } from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';
import AssetDrawer from '../components/assets/AssetDrawer.jsx';

export default function MyAssetsPage() {
  const { data, loading, error, reload } = useApi(() => api.get('/assets/my').then((r) => r.data));
  const [open, setOpen] = useState(null);

  let content;
  if (error) content = <ErrorState message={error} onRetry={reload} />;
  else if (loading) content = <Skeleton className="h-40 w-full rounded-2xl" />;
  else if (!data?.length) content = <Card><EmptyState icon={Monitor} title="Size zimmetli cihaz yok" /></Card>;
  else {
    content = (
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {data.map((a) => (
          <button key={a.assetId} data-testid="my-asset-card" onClick={() => setOpen(a.assetId)} className="text-left">
            <Card className="h-full p-5 transition hover:border-brand-300 hover:shadow-raised">
              <span className="grid h-10 w-10 place-items-center rounded-xl bg-brand-50 text-brand-600"><Monitor className="h-5 w-5" /></span>
              <p className="mt-3 font-semibold text-slate-900">{a.assetTag}</p>
              <p className="text-sm text-slate-500">{a.brand} {a.model}</p>
              <p className="mt-2 text-xs text-slate-500">{a.categoryName}{a.location ? ` · ${a.location}` : ''}</p>
            </Card>
          </button>
        ))}
      </div>
    );
  }

  return (
    <>
      <PageHeader title="Cihazlarım" description="Şu an size zimmetli cihazlar" />
      {content}
      <AssetDrawer assetId={open} onClose={() => setOpen(null)} />
    </>
  );
}
