// Cihaz detayındaki "Bakım ve arıza" sekmesi: bakım, arıza ve garanti servis geçmişi.
import { useState } from 'react';
import { Plus } from 'lucide-react';
import api from '../../api/client.js';
import useApi, { formatDate } from '../../lib/useApi.js';
import { FAULT_STATUS, formatMoney, label, MAINT_STATUS, MAINT_TYPE, WSR_STATUS } from '../../lib/labels.js';
import { Button, Skeleton } from '../ui/index.jsx';
import { Section, StatusBadge } from '../ui/kit.jsx';
import MaintenanceDrawer from './MaintenanceDrawer.jsx';
import { FaultFormModal, FaultUpdateModal, MaintenanceFormModal } from './forms.jsx';

/** Cihaz detayında bakım, arıza ve garanti servis geçmişi. */
export default function AssetServiceTab({ asset, onChanged }) {
  const [version, setVersion] = useState(0);
  const [planning, setPlanning] = useState(false);
  const [reporting, setReporting] = useState(false);
  const [openM, setOpenM] = useState(null);
  const [fault, setFault] = useState(null);
  const { data, loading } = useApi(async () => {
    const p = { assetId: asset.assetId, size: 50 };
    const [m, f, w] = await Promise.all([api.get('/maintenance', { params: p }), api.get('/faults', { params: p }), api.get('/warranty-services', { params: p })]);
    return { m: m.data.content, f: f.data.content, w: w.data.content };
  }, [asset.assetId, version]);
  const refresh = () => { setVersion((v) => v + 1); onChanged?.(); };
  const retired = asset.status === 'RETIRED';
  if (loading || !data) return <div className="p-5"><Skeleton className="h-32 w-full" /></div>;
  const row = 'flex items-center justify-between gap-3 px-3 py-2.5 text-sm';
  return (
    <>
      <Section title={`Bakım (${data.m.length}) · toplam maliyet ${formatMoney(asset.totalMaintenanceCost)}`}
        action={!retired && <Button size="sm" variant="secondary" onClick={() => setPlanning(true)}><Plus className="h-3.5 w-3.5" /> Bakım planla</Button>}>
        {data.m.length === 0 ? <p className="text-sm text-slate-500">Bakım kaydı yok.</p> : (
          <ul className="divide-y divide-slate-100 rounded-xl border border-slate-200">
            {data.m.map((m) => (
              <li key={m.maintenanceId}><button className={`${row} w-full text-left hover:bg-slate-50`} onClick={() => setOpenM(m.maintenanceId)}>
                <span>{label(MAINT_TYPE, m.maintenanceType)} · {formatDate(m.scheduledDate)}<span className="block text-xs text-slate-500">{m.assigneeName ?? 'atanmamış'}{m.cost != null ? ` · ${formatMoney(m.cost)}` : ''}</span></span>
                <StatusBadge dict={MAINT_STATUS} value={m.status} />
              </button></li>
            ))}
          </ul>
        )}
      </Section>
      <Section title={`Arıza kayıtları (${data.f.length})`} className="border-t border-slate-100"
        action={<Button size="sm" variant="secondary" onClick={() => setReporting(true)}><Plus className="h-3.5 w-3.5" /> Arıza kaydı</Button>}>
        {data.f.length === 0 ? <p className="text-sm text-slate-500">Arıza kaydı yok.</p> : (
          <ul className="divide-y divide-slate-100 rounded-xl border border-slate-200">
            {data.f.map((f) => (
              <li key={f.faultId}><button className={`${row} w-full text-left hover:bg-slate-50`} onClick={() => !['RESOLVED', 'UNRESOLVED'].includes(f.status) && setFault(f)}>
                <span className="min-w-0"><span className="block truncate">{f.description}</span><span className="block text-xs text-slate-500">{formatDate(f.reportedAt)}{f.resolutionNote ? ` · ${f.resolutionNote}` : ''}</span></span>
                <StatusBadge dict={FAULT_STATUS} value={f.status} />
              </button></li>
            ))}
          </ul>
        )}
      </Section>
      <Section title={`Garanti servis (${data.w.length})`} className="border-t border-slate-100">
        {data.w.length === 0 ? <p className="text-sm text-slate-500">Servis kaydı yok.</p> : (
          <ul className="divide-y divide-slate-100 rounded-xl border border-slate-200">
            {data.w.map((w) => (
              <li key={w.warrantyServiceId} className={row}>
                <span>{w.issueDescription}<span className="block text-xs text-slate-500">{w.supplierName ?? '—'} · {formatDate(w.sentDate)}</span></span>
                <StatusBadge dict={WSR_STATUS} value={w.status} />
              </li>
            ))}
          </ul>
        )}
      </Section>
      <MaintenanceFormModal open={planning} onClose={() => setPlanning(false)} assetId={asset.assetId} onSaved={refresh} />
      <FaultFormModal open={reporting} onClose={() => setReporting(false)} assetId={asset.assetId} onSaved={refresh} />
      <FaultUpdateModal open={Boolean(fault)} onClose={() => setFault(null)} fault={fault} onSaved={refresh} />
      <MaintenanceDrawer id={openM} onClose={() => setOpenM(null)} onChanged={refresh} />
    </>
  );
}
