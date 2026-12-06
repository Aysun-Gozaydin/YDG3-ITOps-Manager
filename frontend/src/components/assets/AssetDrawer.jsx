// Cihazın hızlı bakış çekmecesi (zimmet ekranlarında kullanılır). Tam ekran detay: pages/AssetDetailPage.jsx.
// İçerik ve işlemler AssetDetail.jsx'teki ortak parçalardan gelir; iki görünüm aynı kodu paylaşır.
import { Link } from 'react-router-dom';
import { ExternalLink, Pencil } from 'lucide-react';
import { ASSET_STATUS } from '../../lib/labels.js';
import { Button, Skeleton } from '../ui/index.jsx';
import { Drawer, StatusBadge } from '../ui/kit.jsx';
import ErrorState from '../ErrorState.jsx';
import { AssetActions, AssetTabs, useAssetDetail } from './AssetDetail.jsx';

/** assetId null ise kapalı. onChanged: bir işlemden sonra liste yenilensin. */
export default function AssetDrawer({ assetId, onClose, onChanged }) {
  const ctl = useAssetDetail(assetId, onChanged);
  const { asset: a, staff } = ctl;

  return (
    <Drawer open={Boolean(assetId)} onClose={onClose}
      title={a ? `${a.assetTag} · ${a.brand} ${a.model}` : 'Cihaz'}
      subtitle={a && (
        <span className="flex flex-wrap items-center gap-2">
          <StatusBadge dict={ASSET_STATUS} value={a.status} />
          <span>{a.categoryName}</span>
          {a.holderName && <span>· Zimmetli: <b className="font-medium text-slate-700">{a.holderName}</b></span>}
          {a.departmentName && <span>· Ortak: {a.departmentName}</span>}
        </span>
      )}
      actions={a && staff && (
        <span className="flex gap-2">
          <Link to={`/assets/${a.assetId}`}><Button size="sm" variant="secondary"><ExternalLink className="h-3.5 w-3.5" /> Tam sayfa</Button></Link>
          {a.status !== 'RETIRED' && <Button size="sm" variant="secondary" onClick={ctl.edit}><Pencil className="h-3.5 w-3.5" /> Düzenle</Button>}
        </span>
      )}>
      {ctl.error ? <div className="p-5"><ErrorState message={ctl.error} onRetry={ctl.reload} /></div>
        : !a || ctl.loading ? <div className="space-y-3 p-5"><Skeleton className="h-6 w-1/2" /><Skeleton className="h-40 w-full" /></div>
          : (
            <>
              <AssetActions ctl={ctl} className="flex flex-wrap gap-2 border-b border-slate-100 px-5 py-3" />
              <AssetTabs ctl={ctl} />
            </>
          )}
      {ctl.modals}
    </Drawer>
  );
}
