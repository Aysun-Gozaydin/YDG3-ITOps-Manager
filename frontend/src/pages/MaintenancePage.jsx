// Bakım sayfası (Admin/BT): gecikme uyarıları, liste ve aylık takvim görünümü, yeni bakım planı.
//   - Geciken bakımlar: PLANNED durumda ve planlanan tarihi geçmiş kayıtlar (v_maintenance_schedule.is_overdue).
//   - Periyodik bakımı gelen cihazlar: kategori bakım aralığına göre (v_maintenance_due_by_interval view'ı).
// Aynı gecikmeler için her sabah 07:00'de MAINTENANCE_OVERDUE bildirimi de üretilir.
import { useState } from 'react';
import { AlertTriangle, CalendarClock, CalendarDays, List, Plus, Wrench } from 'lucide-react';
import api from '../api/client.js';
import { useAuth } from '../auth/AuthContext.jsx';
import useApi, { formatDate } from '../lib/useApi.js';
import usePaged from '../lib/usePaged.js';
import { formatMoney, label, MAINT_STATUS, MAINT_TYPE, options } from '../lib/labels.js';
import { Button, Card, CardHeader, cx, PageHeader } from '../components/ui/index.jsx';
import { DataGrid, EmptyState, FilterSelect, Pagination, SearchInput, StatusBadge, Tabs, useDebounced } from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';
import MaintenanceDrawer from '../components/maintenance/MaintenanceDrawer.jsx';
import MaintenanceCalendar, { isoDate } from '../components/maintenance/MaintenanceCalendar.jsx';
import { MaintenanceFormModal } from '../components/maintenance/forms.jsx';

const daysBetween = (from, to) => Math.round((new Date(to) - new Date(from)) / 86400000);

const columns = [
  { key: 'assetTag', header: 'Cihaz', sortKey: 'assetTag', render: (m) => (
    <span><span className="block font-medium text-slate-900">{m.assetTag}</span><span className="text-xs text-slate-500">{m.assetModel}</span></span>) },
  { key: 'maintenanceType', header: 'Tür', render: (m) => label(MAINT_TYPE, m.maintenanceType) },
  { key: 'scheduledDate', header: 'Planlanan', sortKey: 'scheduledDate', render: (m) => (
    <span className={m.overdue ? 'font-medium text-red-600' : undefined}>{formatDate(m.scheduledDate)}{m.overdue ? ' · gecikti' : ''}</span>) },
  { key: 'status', header: 'Durum', sortKey: 'status', render: (m) => <StatusBadge dict={MAINT_STATUS} value={m.status} /> },
  { key: 'assigneeName', header: 'Sorumlu', render: (m) => m.assigneeName ?? <span className="text-slate-400">Atanmamış</span> },
  { key: 'cost', header: 'Maliyet', sortKey: 'cost', className: 'text-right',
    render: (m) => (m.coveredByWarranty ? <span className="text-xs text-slate-500">garanti</span> : formatMoney(m.cost)) },
];

/** Üstteki iki uyarı paneli: geciken bakımlar ve periyodik bakımı gelen cihazlar. */
function MaintenanceAlerts({ version, onOpen, onPlan }) {
  const today = isoDate(new Date());
  const { data } = useApi(async () => {
    const [overdue, report] = await Promise.all([
      // Planlanan tarihi bugünden önce olan PLANNED kayıtlar
      api.get('/maintenance', { params: { status: 'PLANNED', to: today, size: 50, sort: 'scheduledDate,asc' } }),
      api.get('/reports/maintenance'),
    ]);
    return {
      overdue: overdue.data.content.filter((m) => m.overdue),
      // Zamanı geçmiş ve henüz planı olmayan cihazlar (has_pending_plan: view'ın sütunu)
      due: report.data.due.filter((d) => d.daysOverdue > 0 && !d.hasPendingPlan),
    };
  }, [version]);
  if (!data) return null;

  return (
    <div className="mb-6 grid gap-6 lg:grid-cols-2">
      <Card className={cx(data.overdue.length > 0 && 'border-red-200')}>
        <CardHeader title={`Geciken bakımlar (${data.overdue.length})`} description="Planlanan tarihi geçti, henüz başlamadı" />
        {data.overdue.length === 0 ? <EmptyState icon={CalendarClock} title="Geciken bakım yok" /> : (
          <ul className="max-h-72 divide-y divide-slate-100 overflow-y-auto">
            {data.overdue.map((m) => (
              <li key={m.maintenanceId}>
                <button onClick={() => onOpen(m.maintenanceId)} className="flex w-full items-center justify-between gap-3 px-5 py-2.5 text-left text-sm hover:bg-slate-50">
                  <span className="min-w-0">
                    <span className="block font-medium text-slate-900">{m.assetTag} · {label(MAINT_TYPE, m.maintenanceType)}</span>
                    <span className="block truncate text-xs text-slate-500">{formatDate(m.scheduledDate)} · {m.assigneeName ?? 'atanmamış'}</span>
                  </span>
                  <span className="flex shrink-0 items-center gap-1 text-xs font-semibold text-red-600">
                    <AlertTriangle className="h-3.5 w-3.5" /> {daysBetween(m.scheduledDate, today)} gün gecikti
                  </span>
                </button>
              </li>
            ))}
          </ul>
        )}
      </Card>
      <Card>
        <CardHeader title={`Periyodik bakımı gelen cihazlar (${data.due.length})`}
          description="Kategori bakım aralığına göre (v_maintenance_due_by_interval)" />
        {data.due.length === 0 ? <EmptyState icon={CalendarClock} title="Zamanı gelen periyodik bakım yok" /> : (
          <ul className="max-h-72 divide-y divide-slate-100 overflow-y-auto">
            {data.due.slice(0, 30).map((d) => (
              <li key={d.assetId} className="flex items-center justify-between gap-3 px-5 py-2.5 text-sm">
                <span className="min-w-0">
                  <span className="block font-medium text-slate-900">{d.assetTag} · {d.categoryName}</span>
                  <span className="block truncate text-xs text-slate-500">
                    Her {d.maintenanceIntervalDays} günde bir · son: {formatDate(d.baseDate)} · {d.daysOverdue} gün geçti
                  </span>
                </span>
                <Button size="sm" variant="secondary" onClick={() => onPlan(d.assetId)}>Planla</Button>
              </li>
            ))}
          </ul>
        )}
      </Card>
    </div>
  );
}

/** Liste / Takvim seçici. */
function ViewSwitch({ view, onChange }) {
  const item = (key, Icon, text) => (
    <button onClick={() => onChange(key)} aria-pressed={view === key}
      className={cx('flex items-center gap-1.5 rounded-md px-3 py-1.5 text-sm', view === key ? 'bg-brand-50 text-brand-700' : 'text-slate-600')}>
      <Icon className="h-4 w-4" /> {text}
    </button>
  );
  return (
    <div className="flex rounded-lg border border-slate-300 bg-surface p-0.5 shadow-soft">
      {item('list', List, 'Liste')}
      {item('calendar', CalendarDays, 'Takvim')}
    </div>
  );
}

export default function MaintenancePage() {
  const { user } = useAuth();
  const [view, setView] = useState('list');
  const [tab, setTab] = useState('open');
  const [q, setQ] = useState('');
  const query = useDebounced(q);
  const [type, setType] = useState();
  const [status, setStatus] = useState();
  const [selected, setSelected] = useState(null);
  const [creating, setCreating] = useState(null);   // null = kapalı, {} = yeni, { assetId } = belirli cihaz için
  const [version, setVersion] = useState(0);        // her değişiklikte artar -> takvim ve uyarılar yenilenir
  const list = usePaged('/maintenance', {
    q: query, type, status, open: tab === 'open' ? true : undefined, mine: tab === 'mine' ? true : undefined,
  }, { sort: 'scheduledDate,asc' });
  const reload = () => { setVersion((v) => v + 1); list.reload(); };

  const tabs = [
    { key: 'open', label: 'Açık (planlı / devam eden)' },
    user.role === 'IT_STAFF' && { key: 'mine', label: 'Bana atanan' },
    { key: 'all', label: 'Tümü' },
  ].filter(Boolean);

  const listView = (
    <>
      <Tabs className="mb-4" value={tab} onChange={setTab} tabs={tabs} />
      {list.error ? <ErrorState message={list.error} onRetry={list.reload} /> : (
        <DataGrid caption="Bakım kayıtları" columns={columns} rows={list.rows} loading={list.loading} rowKey={(m) => m.maintenanceId}
          sort={list.sort} onSort={list.setSort} onRowClick={(m) => setSelected(m.maintenanceId)}
          toolbar={<>
            <SearchInput value={q} onChange={setQ} placeholder="Cihaz, açıklama, servis…" className="w-full sm:w-72" />
            <FilterSelect value={type} onChange={setType} placeholder="Tüm türler" options={options(MAINT_TYPE)} />
            <FilterSelect value={status} onChange={setStatus} placeholder="Tüm durumlar" options={options(MAINT_STATUS)} />
          </>}
          empty={<EmptyState icon={Wrench} title="Bakım kaydı yok" />}
          footer={list.pagination && <Pagination {...list.pagination} />} />
      )}
    </>
  );

  return (
    <>
      <PageHeader title="Bakım" description="Önleyici ve düzeltici bakım planlaması, takvim ve gecikme uyarıları"
        actions={<>
          <ViewSwitch view={view} onChange={setView} />
          <Button onClick={() => setCreating({})}><Plus className="h-4 w-4" /> Bakım planla</Button>
        </>} />
      <MaintenanceAlerts version={version} onOpen={setSelected} onPlan={(assetId) => setCreating({ assetId })} />
      {view === 'calendar' ? <MaintenanceCalendar onOpen={setSelected} version={version} /> : listView}
      <MaintenanceDrawer id={selected} onClose={() => setSelected(null)} onChanged={reload} />
      <MaintenanceFormModal open={Boolean(creating)} assetId={creating?.assetId} onClose={() => setCreating(null)}
        onSaved={(m) => { reload(); setSelected(m.maintenanceId); }} />
    </>
  );
}
