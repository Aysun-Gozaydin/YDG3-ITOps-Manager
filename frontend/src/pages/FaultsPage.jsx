// Arızalar sayfası (Admin/BT): talepten bağımsız arıza kayıtları (tespit, neden, yapılan işlem, sonuç).
// Kapanmış arıza (RESOLVED / UNRESOLVED) değiştirilemez; bu yüzden yalnızca açık kayıtlara tıklanınca güncelleme açılır.
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { Plus, ShieldAlert } from 'lucide-react';
import { formatDateTime } from '../lib/useApi.js';
import usePaged from '../lib/usePaged.js';
import { FAULT_STATUS, FAULT_TYPE, label, options, PRIORITY } from '../lib/labels.js';
import { Button, PageHeader } from '../components/ui/index.jsx';
import { DataGrid, EmptyState, FilterSelect, Pagination, SearchInput, StatusBadge, Tabs, useDebounced } from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';
import { FaultFormModal, FaultUpdateModal } from '../components/maintenance/forms.jsx';

const CLOSED = ['RESOLVED', 'UNRESOLVED'];

const columns = [
  { key: 'faultId', header: '#', render: (f) => <span className="font-mono text-xs text-slate-500">#{f.faultId}</span> },
  { key: 'assetTag', header: 'Cihaz', sortKey: 'assetTag', render: (f) => (
    // Satır tıklaması güncelleme penceresini açar; bağlantıya tıklanınca satır olayı tetiklenmesin.
    <Link onClick={(e) => e.stopPropagation()} className="font-medium text-brand-700" to={`/assets/${f.assetId}`}>{f.assetTag}</Link>) },
  { key: 'description', header: 'Arıza', className: 'max-w-xs', render: (f) => (
    <span className="block max-w-xs truncate">{f.description}
      <span className="block text-xs text-slate-500">{label(FAULT_TYPE, f.faultType)}{f.ticketId ? ` · talep #${f.ticketId}` : ''}</span>
    </span>) },
  { key: 'severity', header: 'Önem', render: (f) => <StatusBadge dict={PRIORITY} value={f.severity} /> },
  { key: 'status', header: 'Durum', sortKey: 'status', render: (f) => <StatusBadge dict={FAULT_STATUS} value={f.status} /> },
  { key: 'reportedAt', header: 'Tespit', sortKey: 'reportedAt', render: (f) => (
    <span><span className="block">{formatDateTime(f.reportedAt)}</span><span className="text-xs text-slate-500">{f.reportedByName}</span></span>) },
  { key: 'resolutionNote', header: 'Sonuç', className: 'max-w-[14rem]',
    render: (f) => <span className="block max-w-[14rem] truncate text-slate-600">{f.resolutionNote ?? '—'}</span> },
];

export default function FaultsPage() {
  const [tab, setTab] = useState('open');
  const [q, setQ] = useState('');
  const query = useDebounced(q);
  const [severity, setSeverity] = useState();
  const [creating, setCreating] = useState(false);
  const [editing, setEditing] = useState(null);
  const list = usePaged('/faults', { q: query, severity, open: tab === 'open' ? true : undefined });

  return (
    <>
      <PageHeader title="Arızalar" description="Talepten bağımsız arıza kayıtları: tespit, neden, işlem, sonuç"
        actions={<Button onClick={() => setCreating(true)}><Plus className="h-4 w-4" /> Arıza kaydı</Button>} />
      <Tabs className="mb-4" value={tab} onChange={setTab} tabs={[{ key: 'open', label: 'Açık / inceleniyor' }, { key: 'all', label: 'Tümü' }]} />
      {list.error ? <ErrorState message={list.error} onRetry={list.reload} /> : (
        <DataGrid caption="Arızalar" columns={columns} rows={list.rows} loading={list.loading} rowKey={(f) => f.faultId}
          sort={list.sort} onSort={list.setSort} onRowClick={(f) => !CLOSED.includes(f.status) && setEditing(f)}
          toolbar={<>
            <SearchInput value={q} onChange={setQ} placeholder="Cihaz, açıklama, neden…" className="w-full sm:w-72" />
            <FilterSelect value={severity} onChange={setSeverity} placeholder="Tüm önem dereceleri" options={options(PRIORITY)} />
          </>}
          empty={<EmptyState icon={ShieldAlert} title="Arıza kaydı yok" />}
          footer={list.pagination && <Pagination {...list.pagination} />} />
      )}
      <FaultFormModal open={creating} onClose={() => setCreating(false)} onSaved={list.reload} />
      <FaultUpdateModal open={Boolean(editing)} onClose={() => setEditing(null)} fault={editing} onSaved={list.reload} />
    </>
  );
}
