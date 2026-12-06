// Ana sayfa: 3 rol için ayrı dashboard (ADMIN, IT_STAFF, EMPLOYEE). Sayılar /reports uçlarından gelir;
// her kartın arkasında bir VIEW veya SQL sorgusu vardır (ör. v_open_tickets, v_warranty_status).
import { Link } from 'react-router-dom';
import {
  AlertTriangle, Bell, CalendarClock, CheckCircle2, ClipboardCheck, LifeBuoy, Monitor, Plus, ShieldAlert, ShieldCheck, Wrench,
} from 'lucide-react';
import api from '../api/client.js';
import { useAuth } from '../auth/AuthContext.jsx';
import useApi, { formatDate, formatDateTime } from '../lib/useApi.js';
import {
  ASSET_STATUS, AUDIT_ACTION, label, MAINT_STATUS, MAINT_TYPE, PRIORITY, TICKET_STATUS, WARRANTY_STATE,
} from '../lib/labels.js';
import { Button, Card, CardHeader, PageHeader, Skeleton, StatCard } from '../components/ui/index.jsx';
import { EmptyState, StatusBadge } from '../components/ui/kit.jsx';
import { HBar, StackedBar, STATUS_COLOR, TrendLines } from '../components/charts.jsx';
import ErrorState from '../components/ErrorState.jsx';

const USAGE = [
  { key: 'PERSONAL', name: 'Kişisel zimmet' },
  { key: 'SHARED', name: 'Ortak kullanım' },
  { key: 'UNASSIGNED', name: 'Depoda / atanmamış' },
];

function pivotDepartments(rows) {
  const map = new Map();
  rows.forEach((r) => {
    const o = map.get(r.departmentName) ?? { name: r.departmentName, PERSONAL: 0, SHARED: 0, UNASSIGNED: 0 };
    o[r.usageType] = r.assetCount;
    map.set(r.departmentName, o);
  });
  const total = (o) => o.PERSONAL + o.SHARED + o.UNASSIGNED;
  return [...map.values()].sort((a, b) =>
    (a.name === 'Atanmamış') - (b.name === 'Atanmamış') || total(b) - total(a));
}

const monthLabel = (m) => new Intl.DateTimeFormat('tr-TR', { month: 'short' }).format(new Date(`${m}-01T00:00:00`));

function Panel({ title, description, to, children, className }) {
  return (
    <Card className={className}>
      <CardHeader title={title} description={description}
        action={to && <Link to={to} className="text-sm font-medium text-brand-600 hover:text-brand-700">Tümü</Link>} />
      <div className="p-4 sm:p-5">{children}</div>
    </Card>
  );
}

function RowList({ rows, empty, render }) {
  if (!rows?.length) return <p className="py-6 text-center text-sm text-slate-500">{empty}</p>;
  return <ul className="-my-2 divide-y divide-slate-100">{rows.map(render)}</ul>;
}

function TicketRows({ rows, empty = 'Açık talep yok' }) {
  return (
    <RowList rows={rows} empty={empty} render={(t) => (
      <li key={t.ticketId} className="py-2.5">
        <Link to={`/tickets?id=${t.ticketId}`} className="flex items-center justify-between gap-3 hover:text-brand-700">
          <span className="min-w-0">
            <span className="block truncate text-sm font-medium text-slate-900">#{t.ticketId} {t.title}</span>
            <span className="block truncate text-xs text-slate-500">{t.requesterName}{t.assigneeName ? ` → ${t.assigneeName}` : ' · atanmamış'}</span>
          </span>
          <span className="flex shrink-0 gap-1.5"><StatusBadge dict={PRIORITY} value={t.priority} /><StatusBadge dict={TICKET_STATUS} value={t.status} /></span>
        </Link>
      </li>
    )} />
  );
}

function MaintenanceRows({ rows }) {
  return (
    <RowList rows={rows} empty="Planlı bakım yok" render={(m) => (
      <li key={m.maintenanceId} className="flex items-center justify-between gap-3 py-2.5 text-sm">
        <span className="min-w-0">
          <span className="block font-medium text-slate-900">{m.assetTag} · {label(MAINT_TYPE, m.maintenanceType)}</span>
          <span className="block text-xs text-slate-500">{formatDate(m.scheduledDate)} · {m.assigneeName ?? 'atanmamış'}</span>
        </span>
        {m.overdue ? <StatusBadge dict={{ X: ['Gecikti', 'danger'] }} value="X" /> : <StatusBadge dict={MAINT_STATUS} value={m.status} />}
      </li>
    )} />
  );
}

function DashboardSkeleton() {
  return (
    <div className="space-y-6">
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">{[1, 2, 3, 4].map((i) => <Skeleton key={i} className="h-28 rounded-2xl" />)}</div>
      <div className="grid gap-6 lg:grid-cols-2"><Skeleton className="h-72 rounded-2xl" /><Skeleton className="h-72 rounded-2xl" /></div>
    </div>
  );
}

// ---------------------------------------------------------------- ADMIN + IT_STAFF

function StaffDashboard({ admin }) {
  const { user } = useAuth();
  const { data, loading, error, reload } = useApi(async () => {
    const reqs = [api.get('/reports/overview'), api.get('/reports/me')];
    if (admin) reqs.push(api.get('/reports/recent-activity', { params: { limit: 8 } }));
    else reqs.push(api.get('/tickets', { params: { mine: true, open: true, size: 6 } }));
    const [o, me, third] = await Promise.all(reqs);
    return { o: o.data, me: me.data, activity: admin ? third.data : null, myTickets: admin ? null : third.data.content };
  }, [admin]);

  if (error) return <ErrorState message={error} onRetry={reload} />;
  if (loading || !data) return <DashboardSkeleton />;
  const { o, me } = data;
  const s = o.summary;
  const statusRows = Object.keys(ASSET_STATUS).map((k) => ({
    name: label(ASSET_STATUS, k), value: o.assetStatus.find((r) => r.status === k)?.count ?? 0, color: STATUS_COLOR[k],
  }));

  const cards = admin ? [
    { label: 'Toplam cihaz', value: s.totalAssets, icon: Monitor, footnote: `${s.assignedAssets} zimmetli · ${s.availableAssets} depoda` },
    { label: 'Açık talep', value: s.openTickets, icon: LifeBuoy, footnote: `${s.urgentOpenTickets} yüksek/kritik · ${s.unassignedTickets} atanmamış` },
    { label: 'Garantisi biten/yaklaşan', value: s.warrantyExpiring + s.warrantyExpired, icon: ShieldCheck, footnote: `${s.warrantyExpiring} cihazın 60 günden az kaldı` },
    { label: 'Bakım', value: s.upcomingMaintenance, icon: Wrench, footnote: `${s.overdueMaintenance} gecikmiş · 30 gün içinde planlı` },
  ] : [
    { label: 'Bana atanan açık talep', value: me.assignedOpenTickets, icon: LifeBuoy, footnote: `Toplam açık: ${s.openTickets}` },
    { label: 'Atanmamış talep', value: s.unassignedTickets, icon: AlertTriangle, footnote: `${s.urgentOpenTickets} yüksek/kritik öncelikli` },
    { label: 'Bakımlarım', value: me.assignedMaintenance, icon: Wrench, footnote: `${s.overdueMaintenance} gecikmiş bakım (genel)` },
    { label: 'Tekrarlayan arıza', value: s.repeatedFaultAssets, icon: ShieldAlert, footnote: `${s.openFaults} açık arıza kaydı` },
  ];

  return (
    <>
      <PageHeader title={`Merhaba, ${user.firstName}`}
        description={admin ? 'Kurum genelinde envanter, destek ve bakım özeti' : 'Teknik iş listeniz ve envanter durumu'}
        actions={admin ? <Link to="/reports"><Button variant="secondary">Raporlar</Button></Link>
          : <Link to="/tickets"><Button>Taleplerime git</Button></Link>} />
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        {cards.map((c) => <StatCard key={c.label} {...c} />)}
      </div>

      <div className="mt-6 grid gap-6 lg:grid-cols-2">
        <Panel title="Cihaz durum dağılımı" description="Tüm envanter (emekliler dahil)" to="/assets">
          <HBar rows={statusRows} />
        </Panel>
        {admin ? (
          <Panel title="Departmana göre cihazlar" description="Aktif zimmet ve ortak kullanım (emekliler hariç)">
            <StackedBar data={pivotDepartments(o.departmentDistribution)} xKey="name" series={USAGE} horizontal />
          </Panel>
        ) : (
          <Panel title="Bana atanan talepler" to="/tickets"><TicketRows rows={data.myTickets} empty="Size atanmış açık talep yok" /></Panel>
        )}
      </div>

      <div className="mt-6 grid gap-6 lg:grid-cols-3">
        <Panel title="Açık talepler" description="Öncelik sırasıyla (v_open_tickets)" to="/tickets" className="lg:col-span-2">
          <TicketRows rows={o.openTickets} />
        </Panel>
        <Panel title="Bakım takvimi" description="Planlı ve devam eden" to={admin ? undefined : undefined}>
          <MaintenanceRows rows={o.maintenanceSchedule} />
        </Panel>
      </div>

      <div className="mt-6 grid gap-6 lg:grid-cols-3">
        <Panel title="Garanti uyarıları" description="Bitmiş veya 60 günden az kalan">
          <RowList rows={o.warranty} empty="Garanti uyarısı yok" render={(w) => (
            <li key={w.assetId} className="flex items-center justify-between gap-3 py-2.5 text-sm">
              <Link to={`/assets/${w.assetId}`} className="min-w-0 hover:text-brand-700">
                <span className="block font-medium text-slate-900">{w.assetTag}</span>
                <span className="block truncate text-xs text-slate-500">{w.brand} {w.model} · {formatDate(w.warrantyEndDate)}</span>
              </Link>
              <StatusBadge dict={WARRANTY_STATE} value={w.warrantyState} />
            </li>
          )} />
        </Panel>
        <Panel title="Talep eğilimi" description="Son 6 ay: açılan ve çözülen" className="lg:col-span-2">
          <TrendLines data={o.ticketTrend.map((t) => ({ ...t, month: monthLabel(t.month) }))} xKey="month"
            series={[{ key: 'opened', name: 'Açılan' }, { key: 'resolved', name: 'Çözülen' }]} />
        </Panel>
      </div>

      <div className="mt-6 grid gap-6 lg:grid-cols-2">
        {admin ? (
          <Panel title="Son hareketler" description="Denetim kaydından son işlemler">
            <RowList rows={data.activity} empty="Kayıt yok" render={(a) => (
              <li key={a.auditId} className="flex items-center justify-between gap-3 py-2.5 text-sm">
                <span className="min-w-0">
                  <span className="block text-slate-900">{a.actorName ?? 'Sistem'} · <span className="text-slate-500">{a.entityType} #{a.entityId ?? '—'}</span></span>
                  <span className="block text-xs text-slate-500">{formatDateTime(a.createdAt)}</span>
                </span>
                <StatusBadge dict={AUDIT_ACTION} value={a.action} />
              </li>
            )} />
          </Panel>
        ) : (
          <Panel title="Tekrarlayan arızalar" description="Son 180 günde 2+ arıza (v_repeated_faults)">
            <RowList rows={o.repeatedFaults} empty="Tekrarlayan arıza yok" render={(f) => (
              <li key={f.assetId} className="flex items-center justify-between py-2.5 text-sm">
                <Link to={`/assets/${f.assetId}`} className="hover:text-brand-700"><b className="font-medium text-slate-900">{f.assetTag}</b> <span className="text-slate-500">{f.brand} {f.model}</span></Link>
                <span className="text-slate-700">{f.faultCount} arıza</span>
              </li>
            )} />
          </Panel>
        )}
        <Panel title="BT personeli iş yükü" description="Aktif talep ve açık bakım (v_it_staff_workload)">
          <RowList rows={o.workload} empty="Aktif BT personeli yok" render={(w) => (
            <li key={w.employeeId} className="flex items-center justify-between gap-3 py-2.5 text-sm">
              <span className="font-medium text-slate-900">{w.staffName}</span>
              <span className="text-slate-600">{w.activeTickets} talep · {w.highPriorityTickets} acil · {w.openMaintenance} bakım</span>
            </li>
          )} />
        </Panel>
      </div>
    </>
  );
}

// ---------------------------------------------------------------- EMPLOYEE

function EmployeeDashboard() {
  const { user } = useAuth();
  const { data, loading, error, reload } = useApi(async () => {
    const [me, assets, tickets] = await Promise.all([
      api.get('/reports/me'), api.get('/assets/my'), api.get('/tickets', { params: { open: true, size: 5 } }),
    ]);
    return { me: me.data, assets: assets.data, tickets: tickets.data.content };
  });
  if (error) return <ErrorState message={error} onRetry={reload} />;
  if (loading || !data) return <DashboardSkeleton />;
  const { me } = data;
  return (
    <>
      <PageHeader title={`Merhaba, ${user.firstName}`} description="Cihazlarınız, talepleriniz ve bildirimleriniz"
        actions={<Link to="/tickets"><Button><Plus className="h-4 w-4" /> Destek talebi aç</Button></Link>} />
      {me.pendingAcknowledgements > 0 && (
        <Link to="/my/assignments" className="mb-6 flex items-center gap-3 rounded-2xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900 hover:bg-amber-100">
          <ClipboardCheck className="h-5 w-5 shrink-0 text-amber-600" />
          <span><b className="font-semibold">{me.pendingAcknowledgements} cihaz</b> için teslim onayınız bekleniyor. Onaylamak için tıklayın.</span>
        </Link>
      )}
      <div className="grid grid-cols-2 gap-4 lg:grid-cols-4">
        <StatCard label="Cihazlarım" value={me.myAssets} icon={Monitor} footnote="Üzerinize zimmetli" />
        <StatCard label="Açık taleplerim" value={me.myOpenTickets} icon={LifeBuoy} footnote={`Toplam ${me.myTotalTickets} talep`} />
        <StatCard label="Okunmamış bildirim" value={me.unreadNotifications} icon={Bell} />
        <StatCard label="Onay bekleyen" value={me.pendingAcknowledgements} icon={CheckCircle2} footnote="Teslim onayı" />
      </div>
      <div className="mt-6 grid gap-6 lg:grid-cols-2">
        <Panel title="Cihazlarım" to="/my/assets">
          <RowList rows={data.assets} empty="Size zimmetli cihaz yok" render={(a) => (
            <li key={a.assetId} className="flex items-center justify-between gap-3 py-2.5 text-sm">
              <span><b className="font-medium text-slate-900">{a.assetTag}</b> <span className="text-slate-500">· {a.brand} {a.model}</span></span>
              <StatusBadge dict={ASSET_STATUS} value={a.status} />
            </li>
          )} />
        </Panel>
        <Panel title="Açık taleplerim" to="/tickets">
          {data.tickets.length ? <TicketRows rows={data.tickets} /> : (
            <EmptyState icon={CalendarClock} title="Açık talebiniz yok" action={<Link to="/tickets"><Button size="sm" variant="secondary">Talep aç</Button></Link>} />
          )}
        </Panel>
      </div>
    </>
  );
}

export default function DashboardPage() {
  const { user } = useAuth();
  if (user.role === 'EMPLOYEE') return <EmployeeDashboard />;
  return <StaffDashboard admin={user.role === 'ADMIN'} />;
}
