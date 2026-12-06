// Raporlar sayfası (Admin/BT): envanter, talep, bakım/arıza ve maliyet raporları (sekmeli).
// Maliyet sekmesi yalnızca ADMIN'e görünür; veriler VIEW'lardan ve fonksiyonlardan anlık üretilir.
import { useState } from 'react';
import { Link } from 'react-router-dom';
import api from '../api/client.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { isAdmin } from '../lib/roles.js';
import useApi, { formatDate } from '../lib/useApi.js';
import {
  ASSET_STATUS, formatMoney, label, MAINT_STATUS, MAINT_TYPE, PRIORITY, TICKET_CATEGORY, TICKET_STATUS, WARRANTY_STATE,
} from '../lib/labels.js';
import { Card, CardHeader, PageHeader, Skeleton } from '../components/ui/index.jsx';
import { DataGrid, StatusBadge, Tabs } from '../components/ui/kit.jsx';
import { HBar, STATUS_COLOR } from '../components/charts.jsx';
import ErrorState from '../components/ErrorState.jsx';

const USAGE = { PERSONAL: 'Kişisel zimmet', SHARED: 'Ortak kullanım', UNASSIGNED: 'Depoda' };

function Block({ title, description, children }) {
  return (
    <Card className="overflow-hidden">
      <CardHeader title={title} description={description} />
      <div className="p-4 sm:p-5">{children}</div>
    </Card>
  );
}

function Table({ columns, rows, keyOf }) {
  return <DataGrid columns={columns} rows={rows} rowKey={keyOf} />;
}

function Inventory() {
  const { data, loading, error, reload } = useApi(() => api.get('/reports/inventory').then((r) => r.data));
  if (error) return <ErrorState message={error} onRetry={reload} />;
  if (loading) return <Skeleton className="h-96 rounded-2xl" />;
  return (
    <div className="grid gap-6 lg:grid-cols-2">
      <Block title="Durum dağılımı" description="GROUP BY assets.status">
        <HBar rows={data.assetStatus.map((r) => ({ name: label(ASSET_STATUS, r.status), value: r.count, color: STATUS_COLOR[r.status] }))} />
      </Block>
      <Block title="Kategori dağılımı" description="Emekliler hariç">
        <HBar rows={data.categories.map((r) => ({ name: r.category, value: r.count }))} />
      </Block>
      <div className="lg:col-span-2">
        <Table keyOf={(r) => r.departmentName + r.usageType} rows={data.departmentDistribution} columns={[
          { key: 'departmentName', header: 'Departman (v_department_asset_distribution)' },
          { key: 'usageType', header: 'Kullanım', render: (r) => USAGE[r.usageType] },
          { key: 'assetCount', header: 'Cihaz', className: 'text-right' },
        ]} />
      </div>
      <div className="lg:col-span-2">
        <Table keyOf={(r) => r.assetId} rows={data.warranty} columns={[
          { key: 'assetTag', header: 'Garanti uyarıları (v_warranty_status)', render: (r) => <Link className="font-medium text-brand-700" to={`/assets/${r.assetId}`}>{r.assetTag}</Link> },
          { key: 'model', header: 'Cihaz', render: (r) => `${r.brand} ${r.model}` },
          { key: 'warrantyEndDate', header: 'Bitiş', render: (r) => formatDate(r.warrantyEndDate) },
          { key: 'daysLeft', header: 'Kalan gün', className: 'text-right' },
          { key: 'warrantyState', header: 'Durum', render: (r) => <StatusBadge dict={WARRANTY_STATE} value={r.warrantyState} /> },
        ]} />
      </div>
    </div>
  );
}

function Tickets() {
  const { data, loading, error, reload } = useApi(() => api.get('/reports/tickets').then((r) => r.data));
  if (error) return <ErrorState message={error} onRetry={reload} />;
  if (loading) return <Skeleton className="h-96 rounded-2xl" />;
  return (
    <div className="grid gap-6">
      <Table keyOf={(r) => r.category} rows={data.byCategory} columns={[
        { key: 'category', header: 'Kategori', render: (r) => label(TICKET_CATEGORY, r.category) },
        { key: 'total', header: 'Toplam', className: 'text-right' },
        { key: 'open', header: 'Açık', className: 'text-right' },
        { key: 'resolved', header: 'Çözülen', className: 'text-right' },
        { key: 'avgResolutionHours', header: 'Ort. çözüm süresi (fn_ticket_resolution_time)', className: 'text-right', render: (r) => (r.avgResolutionHours != null ? `${r.avgResolutionHours} sa` : '—') },
      ]} />
      <Table keyOf={(r) => r.employeeId} rows={data.workload} columns={[
        { key: 'staffName', header: 'BT personeli (v_it_staff_workload)' },
        { key: 'activeTickets', header: 'Aktif talep', className: 'text-right' },
        { key: 'highPriorityTickets', header: 'Yüksek/kritik', className: 'text-right' },
        { key: 'openMaintenance', header: 'Açık bakım', className: 'text-right' },
      ]} />
      <Table keyOf={(r) => r.ticketId} rows={data.open} columns={[
        { key: 'ticketId', header: 'Açık talepler (v_open_tickets)', render: (r) => <Link className="font-medium text-brand-700" to={`/tickets?id=${r.ticketId}`}>#{r.ticketId} {r.title}</Link> },
        { key: 'priority', header: 'Öncelik', render: (r) => <StatusBadge dict={PRIORITY} value={r.priority} /> },
        { key: 'status', header: 'Durum', render: (r) => <StatusBadge dict={TICKET_STATUS} value={r.status} /> },
        { key: 'assigneeName', header: 'Atanan', render: (r) => r.assigneeName ?? '—' },
        { key: 'ageHours', header: 'Yaş', className: 'text-right', render: (r) => `${r.ageHours} sa` },
      ]} />
    </div>
  );
}

function Maintenance() {
  const { data, loading, error, reload } = useApi(() => api.get('/reports/maintenance').then((r) => r.data));
  if (error) return <ErrorState message={error} onRetry={reload} />;
  if (loading) return <Skeleton className="h-96 rounded-2xl" />;
  return (
    <div className="grid gap-6">
      <Table keyOf={(r) => r.maintenanceId} rows={data.schedule} columns={[
        { key: 'assetTag', header: 'Bakım takvimi (v_maintenance_schedule)' },
        { key: 'maintenanceType', header: 'Tür', render: (r) => label(MAINT_TYPE, r.maintenanceType) },
        { key: 'scheduledDate', header: 'Planlanan', render: (r) => formatDate(r.scheduledDate) },
        { key: 'status', header: 'Durum', render: (r) => (r.overdue ? <StatusBadge dict={{ X: ['Gecikti', 'danger'] }} value="X" /> : <StatusBadge dict={MAINT_STATUS} value={r.status} />) },
        { key: 'assigneeName', header: 'Atanan', render: (r) => r.assigneeName ?? '—' },
      ]} />
      <Table keyOf={(r) => r.assetId} rows={data.due} columns={[
        { key: 'assetTag', header: 'Periyodik bakım zamanı (v_maintenance_due_by_interval)' },
        { key: 'categoryName', header: 'Kategori' },
        { key: 'maintenanceIntervalDays', header: 'Periyot', render: (r) => `${r.maintenanceIntervalDays} gün` },
        { key: 'nextDueDate', header: 'Sonraki bakım', render: (r) => formatDate(r.nextDueDate) },
        { key: 'daysOverdue', header: 'Durum', render: (r) => (r.daysOverdue > 0 ? <span className="text-red-600">{r.daysOverdue} gün gecikti</span> : `${-r.daysOverdue} gün var`) },
        { key: 'hasPendingPlan', header: 'Plan', render: (r) => (r.hasPendingPlan ? 'Var' : 'Yok') },
      ]} />
      <Table keyOf={(r) => r.assetId} rows={data.repeatedFaults} columns={[
        { key: 'assetTag', header: 'Tekrarlayan arızalar (v_repeated_faults, HAVING ≥ 2)' },
        { key: 'model', header: 'Cihaz', render: (r) => `${r.brand} ${r.model}` },
        { key: 'faultCount', header: 'Arıza (180 gün)', className: 'text-right' },
        { key: 'lastFaultAt', header: 'Son arıza', render: (r) => formatDate(r.lastFaultAt) },
      ]} />
    </div>
  );
}

/**
 * Departman maliyet analizi: departman başına toplam bakım/servis maliyeti ve cihaz başına ortalama.
 * Kişisel cihaz şu an kimdeyse onun departmanına sayılır; ortak cihaz kendi departmanına (backend SQL).
 */
function DepartmentCosts({ rows }) {
  const chart = rows.filter((r) => Number(r.maintenanceCost) > 0)
    .map((r) => ({ name: r.department, value: Number(r.maintenanceCost) }));
  return (
    <>
      <Block title="Departman bazında bakım maliyeti" description="fn_asset_total_maintenance_cost toplamı (garanti dışı bakım + ücretli servis)">
        <HBar rows={chart} formatter={formatMoney} />
      </Block>
      <Block title="Cihaz başına ortalama bakım maliyeti" description="Toplam bakım maliyeti / departmandaki cihaz sayısı">
        <HBar rows={rows.filter((r) => Number(r.costPerAsset) > 0).map((r) => ({ name: r.department, value: Number(r.costPerAsset) }))
          .sort((a, b) => b.value - a.value)} formatter={formatMoney} />
      </Block>
      <div className="lg:col-span-2">
        <Table keyOf={(r) => r.department} rows={rows} columns={[
          { key: 'department', header: 'Departman (şu anki kullanım)' },
          { key: 'assetCount', header: 'Cihaz', className: 'text-right' },
          { key: 'purchaseValue', header: 'Cihaz değeri', className: 'text-right', render: (r) => formatMoney(r.purchaseValue) },
          { key: 'maintenanceCost', header: 'Bakım/servis maliyeti', className: 'text-right', render: (r) => formatMoney(r.maintenanceCost) },
          { key: 'costPerAsset', header: 'Cihaz başına', className: 'text-right', render: (r) => formatMoney(r.costPerAsset) },
          { key: 'maintenanceRatio', header: 'Değere oranı', className: 'text-right',
            render: (r) => (r.maintenanceRatio == null ? '—' : `%${Number(r.maintenanceRatio).toLocaleString('tr-TR')}`) },
        ]} />
      </div>
    </>
  );
}

function Costs() {
  const { data, loading, error, reload } = useApi(async () => {
    const [costs, departments] = await Promise.all([api.get('/reports/costs'), api.get('/reports/department-costs')]);
    return { ...costs.data, departmentCosts: departments.data };
  });
  if (error) return <ErrorState message={error} onRetry={reload} />;
  if (loading) return <Skeleton className="h-96 rounded-2xl" />;
  return (
    <div className="grid gap-6 lg:grid-cols-2">
      <DepartmentCosts rows={data.departmentCosts} />
      <Block title="Kategori bazında satın alma değeri" description="Cihaz alış fiyatları toplamı">
        <HBar rows={data.byCategory.map((r) => ({ name: r.category, value: Number(r.purchaseValue) }))} formatter={formatMoney} />
      </Block>
      <Block title="Departman bazında zimmetli cihaz değeri" description="Aktif zimmetler">
        <HBar rows={data.departmentAssetValue.map((r) => ({ name: r.department, value: Number(r.assetValue) }))} formatter={formatMoney} />
      </Block>
      <div className="lg:col-span-2">
        <Table keyOf={(r) => r.category} rows={data.byCategory} columns={[
          { key: 'category', header: 'Kategori' },
          { key: 'assetCount', header: 'Cihaz', className: 'text-right' },
          { key: 'purchaseValue', header: 'Satın alma değeri', className: 'text-right', render: (r) => formatMoney(r.purchaseValue) },
          { key: 'maintenanceCost', header: 'Bakım/servis (fn_asset_total_maintenance_cost)', className: 'text-right', render: (r) => formatMoney(r.maintenanceCost) },
        ]} />
      </div>
      <div className="lg:col-span-2">
        <Table keyOf={(r) => r.assetId} rows={data.topMaintenanceCost} columns={[
          { key: 'assetTag', header: 'En yüksek bakım maliyeti', render: (r) => <Link className="font-medium text-brand-700" to={`/assets/${r.assetId}`}>{r.assetTag}</Link> },
          { key: 'model', header: 'Cihaz', render: (r) => `${r.brand} ${r.model}` },
          { key: 'purchasePrice', header: 'Alış', className: 'text-right', render: (r) => formatMoney(r.purchasePrice) },
          { key: 'maintenanceCost', header: 'Bakım/servis', className: 'text-right', render: (r) => formatMoney(r.maintenanceCost) },
        ]} />
      </div>
    </div>
  );
}

export default function ReportsPage() {
  const { user } = useAuth();
  const [tab, setTab] = useState('inventory');
  const tabs = [
    { key: 'inventory', label: 'Envanter ve garanti' },
    { key: 'tickets', label: 'Destek talepleri' },
    { key: 'maintenance', label: 'Bakım ve arıza' },
    isAdmin(user) && { key: 'costs', label: 'Maliyet' },
  ].filter(Boolean);
  return (
    <>
      <PageHeader title="Raporlar" description="Veritabanı view'ları ve fonksiyonlarından anlık üretilir" />
      <Tabs className="mb-6" value={tab} onChange={setTab} tabs={tabs} />
      {tab === 'inventory' && <Inventory />}
      {tab === 'tickets' && <Tickets />}
      {tab === 'maintenance' && <Maintenance />}
      {tab === 'costs' && <Costs />}
    </>
  );
}
