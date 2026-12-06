// Cihazlar sayfası (Admin/BT): durum çipleri, arama ve süzgeçli sunucu sayfalı liste; satıra tıklayınca detay sayfası.
import { useEffect, useState } from 'react';
import { Navigate, useNavigate, useSearchParams } from 'react-router-dom';
import { Monitor, Plus } from 'lucide-react';
import api from '../api/client.js';
import useApi, { formatDate } from '../lib/useApi.js';
import usePaged from '../lib/usePaged.js';
import { ASSET_STATUS, options, WARRANTY_STATE } from '../lib/labels.js';
import { Button, cx, PageHeader } from '../components/ui/index.jsx';
import { DataGrid, EmptyState, FilterSelect, Pagination, SearchInput, StatusBadge, useDebounced } from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';
import AssetFormModal from '../components/assets/AssetFormModal.jsx';

/** Listenin üstündeki durum çipleri: tıklanınca o duruma göre süzer, tekrar tıklanınca süzgeç kalkar. */
function StatusChips({ counts, value, onChange }) {
  const total = (counts ?? []).reduce((sum, r) => sum + r.count, 0);
  const chip = (key, text, n) => (
    <button key={key ?? 'all'} type="button" onClick={() => onChange(value === key ? undefined : key)} aria-pressed={value === key}
      className={cx('rounded-full border px-3 py-1 text-sm transition-colors',
        value === key ? 'border-brand-500 bg-brand-50 text-brand-700' : 'border-slate-200 bg-surface text-slate-600 hover:bg-slate-50')}>
      {text} <span className="ml-1 font-semibold">{n ?? '…'}</span>
    </button>
  );
  return (
    <div className="mb-4 flex flex-wrap gap-2">
      {chip(undefined, 'Tümü', counts ? total : null)}
      {Object.keys(ASSET_STATUS).map((k) => chip(k, ASSET_STATUS[k][0], counts ? (counts.find((r) => r.status === k)?.count ?? 0) : null))}
    </div>
  );
}

const columns = [
  {
    key: 'assetTag', header: 'Cihaz', sortKey: 'assetTag', render: (a) => (
      <span>
        <span className="block font-medium text-slate-900">{a.assetTag}</span>
        <span className="block text-xs text-slate-500">{a.brand} {a.model}</span>
      </span>
    ),
  },
  { key: 'categoryName', header: 'Kategori', sortKey: 'categoryName' },
  { key: 'status', header: 'Durum', sortKey: 'status', render: (a) => <StatusBadge dict={ASSET_STATUS} value={a.status} /> },
  {
    key: 'holderName', header: 'Kullanan', sortKey: 'holderName',
    render: (a) => a.holderName ?? (a.departmentName ? <span className="text-slate-500">Ortak · {a.departmentName}</span> : <span className="text-slate-400">Depoda</span>),
  },
  { key: 'location', header: 'Konum', render: (a) => a.location ?? <span className="text-slate-400">—</span> },
  {
    key: 'warrantyEndDate', header: 'Garanti', sortKey: 'warrantyEndDate',
    render: (a) => (
      <span className="flex flex-col gap-0.5">
        <StatusBadge dict={WARRANTY_STATE} value={a.warrantyState} />
        {a.warrantyEndDate && <span className="text-xs text-slate-500">{formatDate(a.warrantyEndDate)}</span>}
      </span>
    ),
  },
];

export default function AssetsPage() {
  const [params] = useSearchParams();
  const navigate = useNavigate();
  const [q, setQ] = useState(params.get('q') ?? '');
  const [status, setStatus] = useState(params.get('status') ?? undefined);
  const [categoryId, setCategoryId] = useState();
  const [departmentId, setDepartmentId] = useState();
  const [creating, setCreating] = useState(false);
  const query = useDebounced(q);

  // Üst çubuktaki genel arama /assets?q=... ile gelir (yalnızca URL'deki q değişince uygulanır).
  const urlQ = params.get('q') ?? '';
  useEffect(() => { setQ(urlQ); }, [urlQ]);

  const lookups = useApi(async () => {
    const [c, d] = await Promise.all([api.get('/asset-categories'), api.get('/departments')]);
    return { categories: c.data, departments: d.data };
  }, []);
  const list = usePaged('/assets', { q: query, status, categoryId, departmentId }, { sort: 'assetTag,asc' });
  // Durum çiplerindeki sayılar (GROUP BY assets.status; /reports/overview)
  const counts = useApi(() => api.get('/reports/overview').then((r) => r.data.assetStatus), []);

  // Satıra tıklayınca cihazın detay sayfası açılır.
  const open = (id) => navigate(`/assets/${id}`);

  // Eski bağlantı biçimi (/assets?id=5) yeni sayfaya yönlendirilir.
  if (params.get('id')) return <Navigate to={`/assets/${params.get('id')}`} replace />;

  return (
    <>
      <PageHeader title="Cihazlar" description={list.pagination ? `${list.pagination.totalElements} cihaz` : 'Envanter'}
        actions={<Button onClick={() => setCreating(true)}><Plus className="h-4 w-4" /> Yeni cihaz</Button>} />
      <StatusChips counts={counts.data} value={status} onChange={setStatus} />
      {list.error ? <ErrorState message={list.error} onRetry={list.reload} /> : (
        <DataGrid caption="Cihaz listesi" columns={columns} rows={list.rows} loading={list.loading}
          rowKey={(a) => a.assetId} onRowClick={(a) => open(a.assetId)} sort={list.sort} onSort={list.setSort}
          toolbar={<>
            <SearchInput value={q} onChange={setQ} placeholder="Etiket, marka, model, seri no, kişi…" className="w-full sm:w-72" />
            <FilterSelect value={status} onChange={setStatus} placeholder="Tüm durumlar" options={options(ASSET_STATUS)} />
            <FilterSelect value={categoryId} onChange={setCategoryId} placeholder="Tüm kategoriler"
              options={(lookups.data?.categories ?? []).map((c) => ({ value: c.categoryId, label: c.name }))} />
            <FilterSelect value={departmentId} onChange={setDepartmentId} placeholder="Tüm departmanlar"
              options={(lookups.data?.departments ?? []).map((d) => ({ value: d.departmentId, label: d.name }))} />
          </>}
          empty={<EmptyState icon={Monitor} title="Cihaz bulunamadı" message={q || status || categoryId || departmentId ? 'Filtreleri değiştirmeyi deneyin.' : 'İlk cihazı ekleyin.'} />}
          footer={list.pagination && <Pagination {...list.pagination} />} />
      )}
      <AssetFormModal open={creating} onClose={() => setCreating(false)} onSaved={(a) => { list.reload(); open(a.assetId); }} />
    </>
  );
}
