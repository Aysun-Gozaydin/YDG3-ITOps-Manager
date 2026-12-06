// Zimmetlerim sayfası (çalışan): kendi zimmetleri, "Teslim aldım" dijital onayı ve iade/devir geçmişi.
// Backend yalnızca giriş yapan çalışanın kayıtlarını döndürür (/assignments/my); başkasının verisi gelmez.
import { useState } from 'react';
import { CheckCircle2, ClipboardCheck } from 'lucide-react';
import api, { errorMessage } from '../api/client.js';
import useApi, { formatDate, formatDateTime } from '../lib/useApi.js';
import { ASSET_STATUS, CONDITION, label } from '../lib/labels.js';
import { Badge, Button, Card, PageHeader, Skeleton } from '../components/ui/index.jsx';
import { ConfirmDialog, EmptyState, StatusBadge, Tabs, Timeline, useToast } from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';
import FormLink from '../components/assignments/FormLink.jsx';

/** Üzerimdeki tek bir cihazın kartı: teslim bilgileri ve onay düğmesi. */
function ActiveAssignmentCard({ z, onAcknowledge }) {
  return (
    <Card className="p-5">
      <div className="flex items-start justify-between gap-3">
        <div>
          <p className="text-base font-semibold text-slate-900">{z.assetTag}</p>
          <p className="text-sm text-slate-500">{z.brand} {z.model} · {z.categoryName}</p>
        </div>
        <StatusBadge dict={ASSET_STATUS} value={z.assetStatus} />
      </div>
      <dl className="mt-4 grid grid-cols-2 gap-3 text-sm">
        <div><dt className="text-xs text-slate-500">Teslim tarihi</dt><dd>{formatDateTime(z.assignedAt)}</dd></div>
        <div><dt className="text-xs text-slate-500">Teslim eden</dt><dd>{z.assignedByName}</dd></div>
        <div><dt className="text-xs text-slate-500">Teslim durumu</dt><dd>{label(CONDITION, z.deliveryCondition)}</dd></div>
        <div><dt className="text-xs text-slate-500">Açıklama</dt><dd>{z.notes ?? '—'}</dd></div>
      </dl>
      <div className="mt-4 flex items-center justify-between border-t border-slate-100 pt-4">
        {z.acknowledgedAt
          ? <Badge tone="success"><CheckCircle2 className="mr-1 h-3.5 w-3.5" /> {formatDate(z.acknowledgedAt)} tarihinde onayladınız</Badge>
          : <Badge tone="warning">Teslim onayınız bekleniyor</Badge>}
        <span className="flex items-center gap-3">
          <FormLink assignmentId={z.assignmentId} />
          {!z.acknowledgedAt && <Button size="sm" onClick={() => onAcknowledge(z)}><CheckCircle2 className="h-3.5 w-3.5" /> Teslim aldım</Button>}
        </span>
      </div>
    </Card>
  );
}

export default function MyAssignmentsPage() {
  const toast = useToast();
  const { data, loading, error, reload } = useApi(() => api.get('/assignments/my').then((r) => r.data));
  const [confirm, setConfirm] = useState(null);
  const [tab, setTab] = useState('active');
  const activeRows = (data ?? []).filter((z) => !z.returnedAt);   // iade edilmemiş = aktif zimmet
  const history = (data ?? []).filter((z) => z.returnedAt);

  const acknowledge = async () => {
    try {
      await api.post(`/assignments/${confirm.assignmentId}/acknowledge`);
      toast('Teslim aldığınız onaylandı');
      reload();
    } catch (e) {
      toast(errorMessage(e), 'error');
    } finally {
      setConfirm(null);
    }
  };

  let content;
  if (error) content = <ErrorState message={error} onRetry={reload} />;
  else if (loading) content = <Skeleton className="h-40 w-full rounded-2xl" />;
  else if (tab === 'active') {
    content = activeRows.length === 0
      ? <Card><EmptyState icon={ClipboardCheck} title="Üzerinize zimmetli cihaz yok" /></Card>
      : <div className="grid gap-4 md:grid-cols-2">{activeRows.map((z) => <ActiveAssignmentCard key={z.assignmentId} z={z} onAcknowledge={setConfirm} />)}</div>;
  } else {
    content = (
      <Card className="p-5">
        <Timeline empty="Geçmiş zimmet yok" items={history.map((z) => ({
          key: z.assignmentId,
          tone: 'muted',
          title: `${z.assetTag} · ${z.brand} ${z.model}`,
          meta: `${formatDate(z.assignedAt)} – ${formatDate(z.returnedAt)} · `
            + `${z.returnType === 'TRANSFER' ? 'Devredildi' : 'İade edildi'} (${label(CONDITION, z.returnCondition)})`,
          body: <FormLink assignmentId={z.assignmentId} />,
        }))} />
      </Card>
    );
  }

  return (
    <>
      <PageHeader title="Zimmetlerim" description="Size teslim edilen cihazlar ve geçmişiniz" />
      <Tabs className="mb-4" value={tab} onChange={setTab}
        tabs={[{ key: 'active', label: 'Üzerimdeki cihazlar', count: activeRows.length }, { key: 'history', label: 'Geçmiş', count: history.length }]} />
      {content}
      <ConfirmDialog open={Boolean(confirm)} onClose={() => setConfirm(null)} onConfirm={acknowledge} confirmText="Teslim aldım"
        title="Teslim onayı"
        message={confirm && `${confirm.assetTag} (${confirm.brand} ${confirm.model}) cihazını teslim aldığınızı onaylıyor musunuz? `
          + 'Bu dijital onay hukuki e-imza değildir.'} />
    </>
  );
}
