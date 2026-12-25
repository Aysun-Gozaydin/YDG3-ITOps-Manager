// Zimmetler sayfası (Admin/BT): aktif zimmetler ve geçmiş; yeni zimmet sihirbazı.
import { useState } from 'react';
import { ArrowLeftRight, ClipboardCheck, Plus, Undo2 } from 'lucide-react';
import { formatDateTime } from '../lib/useApi.js';
import usePaged from '../lib/usePaged.js';
import { CONDITION, label } from '../lib/labels.js';
import { Badge, Button, PageHeader } from '../components/ui/index.jsx';
import { DataGrid, EmptyState, Pagination, SearchInput, StatusBadge, Tabs, useDebounced } from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';
import AssetDrawer from '../components/assets/AssetDrawer.jsx';
import FormLink from '../components/assignments/FormLink.jsx';
import { AssignModal, ReturnModal, TransferModal } from '../components/assignments/AssignmentModals.jsx';

export default function AssignmentsPage() {
  const [tab, setTab] = useState('active');
  const [q, setQ] = useState('');
  const query = useDebounced(q);
  const [assetId, setAssetId] = useState(null);
  const [mode, setMode] = useState(null);
  const [target, setTarget] = useState(null);
  const active = tab === 'active' ? true : tab === 'history' ? false : undefined;
  const list = usePaged('/assignments', { active, q: query }, { sort: 'assignedAt,desc' });

  const act = (m, row) => (e) => { e.stopPropagation(); setTarget(row); setMode(m); };
  const columns = [
    { key: 'assetTag', header: 'Cihaz', sortKey: 'assetTag', render: (z) => <span><span className="block font-medium text-slate-900">{z.assetTag}</span><span className="text-xs text-slate-500">{z.brand} {z.model}</span></span> },
    { key: 'employeeName', header: 'Çalışan', sortKey: 'employeeName', render: (z) => <span><span className="block text-slate-900">{z.employeeName}</span><span className="text-xs text-slate-500">{z.departmentName}</span></span> },
    { key: 'assignedAt', header: 'Zimmet', sortKey: 'assignedAt', render: (z) => <span><span className="block">{formatDateTime(z.assignedAt)}</span><span className="text-xs text-slate-500">veren: {z.assignedByName}</span></span> },
    { key: 'ack', header: 'Teslim onayı', render: (z) => (z.acknowledgedAt ? <Badge tone="success">Onaylandı</Badge> : z.returnedAt ? <span className="text-slate-400">—</span> : <Badge tone="warning">Bekliyor</Badge>) },
    tab !== 'active' && { key: 'returnedAt', header: 'İade', sortKey: 'returnedAt', render: (z) => (z.returnedAt ? <span><span className="block">{formatDateTime(z.returnedAt)}</span><span className="text-xs text-slate-500">{z.returnType === 'TRANSFER' ? 'Devir' : 'İade'} · {label(CONDITION, z.returnCondition)}</span></span> : <Badge tone="brand">Aktif</Badge>) },
    tab === 'active' && { key: 'cond', header: 'Teslim durumu', render: (z) => <StatusBadge dict={CONDITION} value={z.deliveryCondition} /> },
    {
      key: 'actions', header: '', className: 'text-right', render: (z) => (
        <span className="inline-flex items-center gap-2">
          <FormLink assignmentId={z.assignmentId} />
          {!z.returnedAt && <>
            <Button size="sm" variant="secondary" onClick={act('return', z)}><Undo2 className="h-3.5 w-3.5" /> İade</Button>
            <Button size="sm" variant="ghost" onClick={act('transfer', z)} aria-label="Devret"><ArrowLeftRight className="h-3.5 w-3.5" /></Button>
          </>}
        </span>
      ),
    },
  ].filter(Boolean);

  return (
    <>
      <PageHeader title="Zimmetler" description="Cihaz teslim, iade ve devir kayıtları"
        actions={<Button data-testid="new-assignment" onClick={() => setMode('assign')}><Plus className="h-4 w-4" /> Yeni zimmet</Button>} />
      <Tabs className="mb-4" value={tab} onChange={setTab}
        tabs={[{ key: 'active', label: 'Aktif zimmetler' }, { key: 'history', label: 'İade / devir geçmişi' }, { key: 'all', label: 'Tümü' }]} />
      {list.error ? <ErrorState message={list.error} onRetry={list.reload} /> : (
        <DataGrid caption="Zimmetler" columns={columns} rows={list.rows} loading={list.loading} rowKey={(z) => z.assignmentId}
          sort={list.sort} onSort={list.setSort} onRowClick={(z) => setAssetId(z.assetId)}
          toolbar={<SearchInput value={q} onChange={setQ} placeholder="Cihaz etiketi, model veya çalışan…" className="w-full sm:w-80" />}
          empty={<EmptyState icon={ClipboardCheck} title={tab === 'active' ? 'Aktif zimmet yok' : 'Kayıt yok'} />}
          footer={list.pagination && <Pagination {...list.pagination} />} />
      )}
      <AssetDrawer assetId={assetId} onClose={() => setAssetId(null)} onChanged={list.reload} />
      <AssignModal open={mode === 'assign'} onClose={() => setMode(null)} onDone={list.reload} />
      <ReturnModal open={mode === 'return'} onClose={() => setMode(null)} assignment={target} onDone={list.reload} />
      <TransferModal open={mode === 'transfer'} onClose={() => setMode(null)} assignment={target} onDone={list.reload} />
    </>
  );
}
