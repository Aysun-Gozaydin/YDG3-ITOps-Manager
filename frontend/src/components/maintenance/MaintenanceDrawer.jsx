// Bakım kaydı detay çekmecesi: bilgiler, durum düğmeleri ve durum geçmişi.
import { useState } from 'react';
import { Pencil } from 'lucide-react';
import api, { errorMessage } from '../../api/client.js';
import useApi, { formatDate, formatDateTime } from '../../lib/useApi.js';
import { formatMoney, label, MAINT_STATUS, MAINT_TYPE } from '../../lib/labels.js';
import { Button, Skeleton } from '../ui/index.jsx';
import { ConfirmDialog, DescriptionList, Drawer, Section, StatusBadge, Timeline, useToast } from '../ui/kit.jsx';
import { MaintenanceEditModal } from './forms.jsx';

// Hangi durum düğmeleri gösterilir (asıl kural DB: fn_maintenance_guard).
const NEXT = {
  PLANNED: ['IN_PROGRESS', 'CANCELLED'], IN_PROGRESS: ['WAITING', 'COMPLETED', 'CANCELLED'],
  WAITING: ['IN_PROGRESS', 'COMPLETED', 'CANCELLED'], COMPLETED: [], CANCELLED: [],
};
const ACTION = { IN_PROGRESS: 'Başlat', WAITING: 'Beklemeye al', COMPLETED: 'Tamamla', CANCELLED: 'İptal et' };

export default function MaintenanceDrawer({ id, onClose, onChanged }) {
  const toast = useToast();
  const [version, setVersion] = useState(0);
  const [editing, setEditing] = useState(false);
  const [confirm, setConfirm] = useState(null);
  const { data, loading } = useApi(() => (id ? api.get(`/maintenance/${id}`).then((r) => r.data) : Promise.resolve(null)), [id, version]);
  const m = data?.maintenance;
  const refresh = () => { setVersion((v) => v + 1); onChanged?.(); };
  const change = async (status) => {
    try { await api.patch(`/maintenance/${id}/status`, { status }); toast(`Durum: ${label(MAINT_STATUS, status)}`); refresh(); }
    catch (e) { toast(errorMessage(e), 'error'); } finally { setConfirm(null); }
  };
  const closed = m && ['COMPLETED', 'CANCELLED'].includes(m.status);
  return (
    <Drawer open={Boolean(id)} onClose={onClose} title={m ? `Bakım #${m.maintenanceId} · ${m.assetTag}` : 'Bakım'}
      subtitle={m && <span className="flex flex-wrap items-center gap-2"><StatusBadge dict={MAINT_STATUS} value={m.status} /><span>{label(MAINT_TYPE, m.maintenanceType)} · {m.assetModel}</span></span>}
      actions={m && !closed && <Button size="sm" variant="secondary" onClick={() => setEditing(true)}><Pencil className="h-3.5 w-3.5" /> Düzenle</Button>}>
      {loading || !m ? <div className="p-5"><Skeleton className="h-40 w-full" /></div> : (
        <>
          {!closed && (
            <div className="flex flex-wrap gap-2 border-b border-slate-100 px-5 py-3">
              {NEXT[m.status].map((s) => (
                <Button key={s} size="sm" variant={s === 'CANCELLED' ? 'secondary' : 'primary'}
                  onClick={() => (s === 'CANCELLED' || s === 'COMPLETED' ? setConfirm(s) : change(s))}>{ACTION[s]}</Button>
              ))}
            </div>
          )}
          <Section title="Ayrıntılar">
            <DescriptionList items={[
              { label: 'Planlanan', value: formatDate(m.scheduledDate) },
              { label: 'Sorumlu', value: m.assigneeName ?? 'Atanmamış' },
              { label: 'Başlangıç', value: formatDate(m.startedDate) },
              { label: 'Bitiş', value: formatDate(m.completedDate) },
              { label: 'Maliyet', value: formatMoney(m.cost) },
              { label: 'Garanti kapsamında', value: m.coveredByWarranty ? 'Evet' : 'Hayır' },
              { label: 'Servis sağlayıcı', value: m.serviceProvider },
              { label: 'Değişen parçalar', value: m.partsReplaced },
              m.ticketId && { label: 'Bağlı talep', value: `#${m.ticketId}` },
              m.faultId && { label: 'Bağlı arıza', value: `#${m.faultId}` },
            ]} />
            {m.description && <p className="mt-4 whitespace-pre-wrap text-sm text-slate-700">{m.description}</p>}
          </Section>
          <Section title="Durum geçmişi" className="border-t border-slate-100">
            <Timeline items={data.history.map((h) => ({
              key: h.historyId, title: h.oldStatus ? `${label(MAINT_STATUS, h.oldStatus)} → ${label(MAINT_STATUS, h.newStatus)}` : 'Planlandı',
              meta: `${formatDateTime(h.changedAt)} · ${h.changedByName}`, tone: MAINT_STATUS[h.newStatus]?.[1] === 'muted' ? 'muted' : 'brand',
            }))} />
          </Section>
        </>
      )}
      <MaintenanceEditModal open={editing} onClose={() => setEditing(false)} item={m} onSaved={refresh} />
      <ConfirmDialog open={Boolean(confirm)} onClose={() => setConfirm(null)} onConfirm={() => change(confirm)} danger={confirm === 'CANCELLED'}
        title={confirm === 'CANCELLED' ? 'Bakım iptal edilsin mi?' : 'Bakım tamamlansın mı?'}
        confirmText={confirm === 'CANCELLED' ? 'İptal et' : 'Tamamla'}
        message="Kapanan bakım kaydı bir daha değiştirilemez. Cihazın durumu otomatik güncellenir." />
    </Drawer>
  );
}
