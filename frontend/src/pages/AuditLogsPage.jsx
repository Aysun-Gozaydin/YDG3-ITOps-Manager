// Denetim kayıtları sayfası (yalnızca ADMIN): audit_logs tablosu.
// Kim, ne zaman, hangi tablodaki hangi kayıtta ne değiştirdi (önceki/yeni değer JSON olarak).
// Kayıtlar değiştirilemez ve silinemez: UPDATE/DELETE/TRUNCATE'i bir DB trigger'ı herkese kapatır.
import { useState } from 'react';
import { ScrollText } from 'lucide-react';
import api from '../api/client.js';
import useApi, { formatDateTime } from '../lib/useApi.js';
import usePaged from '../lib/usePaged.js';
import { AUDIT_ACTION, options } from '../lib/labels.js';
import { PageHeader } from '../components/ui/index.jsx';
import { DataGrid, Drawer, EmptyState, FilterSelect, Pagination, Section, StatusBadge } from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';

const entityLabel = (a) => `${a.entityType}${a.entityId != null ? ` #${a.entityId}` : ''}`;
const dateInputClass = 'rounded-lg border border-slate-300 bg-surface px-2 py-1.5 text-sm shadow-soft';

/** Önceki / yeni değer kutusu (JSON, okunaklı girintili). */
function JsonBlock({ title, value }) {
  return (
    <div>
      <p className="mb-1 text-xs font-semibold uppercase tracking-wide text-slate-500">{title}</p>
      <pre className="max-h-72 overflow-auto rounded-lg bg-slate-900 p-3 text-xs leading-relaxed text-slate-100">
        {value ? JSON.stringify(value, null, 2) : '—'}
      </pre>
    </div>
  );
}

const columns = [
  { key: 'createdAt', header: 'Zaman', sortKey: 'createdAt', render: (a) => formatDateTime(a.createdAt) },
  { key: 'actorName', header: 'Kullanıcı', render: (a) => a.actorName ?? <span className="text-slate-400">Sistem</span> },
  { key: 'action', header: 'İşlem', render: (a) => <StatusBadge dict={AUDIT_ACTION} value={a.action} /> },
  { key: 'entityType', header: 'Kayıt', render: (a) => <span className="font-mono text-xs">{entityLabel(a)}</span> },
  { key: 'change', header: 'Değişiklik', className: 'max-w-sm', render: (a) => (
    <span className="block max-w-sm truncate text-xs text-slate-500">{a.newValues ? JSON.stringify(a.newValues) : '—'}</span>) },
];

export default function AuditLogsPage() {
  const [action, setAction] = useState();
  const [entityType, setEntityType] = useState();
  const [from, setFrom] = useState('');
  const [to, setTo] = useState('');
  const [actorUserId, setActor] = useState();
  const [selected, setSelected] = useState(null);
  const users = useApi(() => api.get('/users').then((r) => r.data), []);
  const types = useApi(() => api.get('/audit-logs/entity-types').then((r) => r.data), []);
  const list = usePaged('/audit-logs', { action, entityType, from, to, actorUserId }, { size: 25 });

  return (
    <>
      <PageHeader title="Denetim kayıtları"
        description="Kim, ne zaman, hangi kayıtta ne değiştirdi. Kayıtlar değiştirilemez ve silinemez (veritabanı trigger'ı)." />
      {list.error ? <ErrorState message={list.error} onRetry={list.reload} /> : (
        <DataGrid caption="Denetim kayıtları" columns={columns} rows={list.rows} loading={list.loading} rowKey={(a) => a.auditId}
          sort={list.sort} onSort={list.setSort} onRowClick={setSelected}
          toolbar={<>
            <FilterSelect value={actorUserId} onChange={setActor} placeholder="Tüm kullanıcılar"
              options={(users.data ?? []).map((u) => ({ value: u.userId, label: `${u.firstName} ${u.lastName}` }))} />
            <FilterSelect value={action} onChange={setAction} placeholder="Tüm işlemler" options={options(AUDIT_ACTION)} />
            <FilterSelect value={entityType} onChange={setEntityType} placeholder="Tüm tablolar"
              options={(types.data ?? []).map((t) => ({ value: t, label: t }))} />
            <label className="flex items-center gap-1 text-sm text-slate-500">
              <span className="sr-only">Başlangıç</span>
              <input type="date" value={from} onChange={(e) => setFrom(e.target.value)} className={dateInputClass} />
              –
              <span className="sr-only">Bitiş</span>
              <input type="date" value={to} onChange={(e) => setTo(e.target.value)} className={dateInputClass} />
            </label>
          </>}
          empty={<EmptyState icon={ScrollText} title="Kayıt yok" />}
          footer={list.pagination && <Pagination {...list.pagination} />} />
      )}
      <Drawer open={Boolean(selected)} onClose={() => setSelected(null)} title={selected ? `Denetim kaydı #${selected.auditId}` : ''}
        subtitle={selected && `${selected.actorName ?? 'Sistem'} · ${formatDateTime(selected.createdAt)}`}>
        {selected && (
          <Section>
            <div className="mb-4 flex flex-wrap items-center gap-2 text-sm">
              <StatusBadge dict={AUDIT_ACTION} value={selected.action} />
              <span className="font-mono text-xs text-slate-600">{entityLabel(selected)}</span>
            </div>
            <div className="grid gap-4 md:grid-cols-2">
              <JsonBlock title="Önceki değer" value={selected.oldValues} />
              <JsonBlock title="Yeni değer" value={selected.newValues} />
            </div>
          </Section>
        )}
      </Drawer>
    </>
  );
}
