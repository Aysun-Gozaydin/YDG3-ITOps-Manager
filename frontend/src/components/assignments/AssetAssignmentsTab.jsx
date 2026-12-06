// Cihaz detayındaki zimmet işlemleri (zimmetle / iade al / devret) ve cihazın zimmet geçmişi sekmesi.
import { useState } from 'react';
import { ArrowLeftRight, ClipboardCheck, Undo2 } from 'lucide-react';
import api from '../../api/client.js';
import useApi, { formatDateTime } from '../../lib/useApi.js';
import { CONDITION, label } from '../../lib/labels.js';
import { Button, Skeleton } from '../ui/index.jsx';
import { Section, Timeline } from '../ui/kit.jsx';
import { AssignModal, ReturnModal, TransferModal } from './AssignmentModals.jsx';
import FormLink from './FormLink.jsx';

/** Cihaz detayındaki zimmet/iade/devir düğmeleri (ADMIN + IT_STAFF). */
export function AssignmentActions({ asset, onDone }) {
  const [mode, setMode] = useState(null);
  const active = asset.activeAssignmentId
    ? { assignmentId: asset.activeAssignmentId, assetTag: asset.assetTag, employeeName: asset.holderName, employeeId: asset.holderEmployeeId }
    : null;
  return (
    <>
      {asset.status === 'AVAILABLE' && !asset.departmentId && (
        <Button size="sm" onClick={() => setMode('assign')}><ClipboardCheck className="h-3.5 w-3.5" /> Zimmetle</Button>
      )}
      {active && <Button size="sm" onClick={() => setMode('return')}><Undo2 className="h-3.5 w-3.5" /> İade al</Button>}
      {active && <Button size="sm" variant="secondary" onClick={() => setMode('transfer')}><ArrowLeftRight className="h-3.5 w-3.5" /> Devret</Button>}
      <AssignModal open={mode === 'assign'} onClose={() => setMode(null)} asset={asset} onDone={onDone} />
      <ReturnModal open={mode === 'return'} onClose={() => setMode(null)} assignment={active} onDone={onDone} />
      <TransferModal open={mode === 'transfer'} onClose={() => setMode(null)} assignment={active} onDone={onDone} />
    </>
  );
}

/** Cihazın zimmet geçmişi (zaman çizelgesi). */
export default function AssetAssignmentsTab({ assetId, version }) {
  const { data, loading } = useApi(() => api.get(`/assets/${assetId}/assignments`).then((r) => r.data), [assetId, version]);
  if (loading) return <div className="p-5"><Skeleton className="h-24 w-full" /></div>;
  return (
    <Section title="Zimmet geçmişi">
      <Timeline empty="Bu cihaz hiç zimmetlenmemiş" items={(data ?? []).map((z) => ({
        key: z.assignmentId,
        tone: z.returnedAt ? 'muted' : 'brand',
        title: `${z.employeeName} · ${z.departmentName}`,
        meta: `${formatDateTime(z.assignedAt)} – ${z.returnedAt ? formatDateTime(z.returnedAt) : 'devam ediyor'} · veren: ${z.assignedByName}`,
        body: (
          <span className="flex flex-col gap-0.5 text-xs">
            <span>Teslim: {label(CONDITION, z.deliveryCondition)}{z.acknowledgedAt ? ` · onaylandı ${formatDateTime(z.acknowledgedAt)}` : ' · onay bekliyor'}</span>
            {z.returnedAt && <span>{z.returnType === 'TRANSFER' ? 'Devredildi' : 'İade'}: {label(CONDITION, z.returnCondition)} · alan: {z.returnedByName}</span>}
            {z.damageDescription && <span className="text-red-600">Hasar: {z.damageDescription}</span>}
            {z.notes && <span className="text-slate-500">Not: {z.notes}</span>}
            <FormLink assignmentId={z.assignmentId} className="mt-1" />
          </span>
        ),
      }))} />
    </Section>
  );
}
