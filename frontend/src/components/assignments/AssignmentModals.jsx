// Zimmet, iade ve devir pencereleri. Asıl kurallar (tek aktif zimmet, yalnızca AVAILABLE cihaz)
// veritabanındadır; bu pencereler yalnızca bilgiyi toplar ve backend'e gönderir.
import { useEffect, useState } from 'react';
import { ArrowRight } from 'lucide-react';
import api, { errorMessage } from '../../api/client.js';
import { CONDITION, options } from '../../lib/labels.js';
import { Alert, Button } from '../ui/index.jsx';
import { Checkbox, Modal, SelectField, TextArea, useToast } from '../ui/kit.jsx';
import { AvailableAssetPicker, EmployeePicker } from './pickers.jsx';

function Steps({ step, labels }) {
  return (
    <ol className="mb-4 flex items-center gap-2 text-xs font-medium">
      {labels.map((l, i) => (
        <li key={l} className="flex items-center gap-2">
          <span className={`grid h-6 w-6 place-items-center rounded-full ${i <= step ? 'bg-brand-600 text-white' : 'bg-slate-100 text-slate-500'}`}>{i + 1}</span>
          <span className={i === step ? 'text-slate-900' : 'text-slate-500'}>{l}</span>
          {i < labels.length - 1 && <ArrowRight className="h-3.5 w-3.5 text-slate-300" />}
        </li>
      ))}
    </ol>
  );
}

/**
 * Zimmet sihirbazı. asset verilirse cihaz sabittir (cihaz detayından), yoksa önce cihaz seçilir.
 * Kurallar (yalnızca AVAILABLE, ortak olmayan cihaz, aktif çalışan, tek aktif zimmet) backend/DB'dedir.
 */
export function AssignModal({ open, onClose, asset, onDone }) {
  const toast = useToast();
  const [step, setStep] = useState(0);
  const [assetId, setAssetId] = useState(null);
  const [assetLabel, setAssetLabel] = useState('');
  const [employeeId, setEmployeeId] = useState(null);
  const [employeeLabel, setEmployeeLabel] = useState('');
  const [condition, setCondition] = useState('GOOD');
  const [notes, setNotes] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');

  useEffect(() => {
    if (!open) return;
    setStep(asset ? 1 : 0); setAssetId(asset?.assetId ?? null); setAssetLabel(asset ? `${asset.assetTag} · ${asset.brand} ${asset.model}` : '');
    setEmployeeId(null); setEmployeeLabel(''); setCondition(asset?.physicalCondition ?? 'GOOD'); setNotes(''); setError('');
  }, [open, asset]);

  const labels = ['Cihaz', 'Çalışan', 'Teslim'];
  const submit = async () => {
    setBusy(true); setError('');
    try {
      const { data } = await api.post('/assignments', { assetId, employeeId, deliveryCondition: condition, notes: notes || null });
      toast(`${data.assetTag} → ${data.employeeName} zimmetlendi`);
      onDone?.(data);
      onClose();
    } catch (e) { setError(errorMessage(e)); } finally { setBusy(false); }
  };

  return (
    <Modal open={open} onClose={onClose} title="Zimmetle" description="Cihaz çalışana teslim edilir; çalışan uygulamadan teslim aldığını onaylar."
      footer={<>
        {step > (asset ? 1 : 0) && <Button variant="secondary" onClick={() => setStep(step - 1)}>Geri</Button>}
        {step < 2
          ? <Button data-testid="wizard-next" disabled={step === 0 ? !assetId : !employeeId} onClick={() => setStep(step + 1)}>Devam</Button>
          : <Button data-testid="wizard-submit" loading={busy} onClick={submit}>Zimmeti kaydet</Button>}
      </>}>
      <Steps step={step} labels={labels} />
      {error && <div className="mb-3"><Alert>{error}</Alert></div>}
      {step === 0 && <AvailableAssetPicker value={assetId} onChange={(id, i) => { setAssetId(id); setAssetLabel(i.title); }} />}
      {step === 1 && <EmployeePicker value={employeeId} onChange={(id, i) => { setEmployeeId(id); setEmployeeLabel(i.title); }} />}
      {step === 2 && (
        <div className="space-y-4">
          <div className="rounded-xl border border-slate-200 bg-slate-50 p-4 text-sm">
            <p><span className="text-slate-500">Cihaz:</span> <b className="font-medium text-slate-900">{assetLabel}</b></p>
            <p className="mt-1"><span className="text-slate-500">Teslim alan:</span> <b className="font-medium text-slate-900">{employeeLabel}</b></p>
          </div>
          <SelectField label="Teslimdeki fiziksel durum" value={condition} onChange={(e) => setCondition(e.target.value)} options={options(CONDITION)} />
          <TextArea label="Açıklama" value={notes} onChange={(e) => setNotes(e.target.value)} maxLength={255} hint="Örn. şarj aleti ve çanta ile teslim edildi." />
        </div>
      )}
    </Modal>
  );
}

/** Iade: cihaz otomatik AVAILABLE olur; istenirse ayrıca Arizali işaretlenir. */
export function ReturnModal({ open, onClose, assignment, onDone }) {
  const toast = useToast();
  const [condition, setCondition] = useState('GOOD');
  const [damage, setDamage] = useState('');
  const [faulty, setFaulty] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  useEffect(() => { if (open) { setCondition('GOOD'); setDamage(''); setFaulty(false); setError(''); } }, [open]);

  const submit = async () => {
    setBusy(true); setError('');
    try {
      const { data } = await api.post(`/assignments/${assignment.assignmentId}/return`,
        { returnCondition: condition, damageDescription: damage || null, markFaulty: faulty });
      toast(`${data.assetTag} iade alındı`);
      onDone?.(data);
      onClose();
    } catch (e) { setError(errorMessage(e)); } finally { setBusy(false); }
  };
  if (!assignment) return null;
  return (
    <Modal open={open} onClose={onClose} title="İade al" size="sm"
      description={`${assignment.assetTag} · ${assignment.employeeName}`}
      footer={<><Button variant="secondary" onClick={onClose}>Vazgeç</Button><Button loading={busy} onClick={submit}>İadeyi kaydet</Button></>}>
      <div className="space-y-4">
        {error && <Alert>{error}</Alert>}
        <SelectField label="İadedeki fiziksel durum" value={condition} onChange={(e) => setCondition(e.target.value)} options={options(CONDITION)} />
        <TextArea label="Hasar açıklaması" required={condition === 'DAMAGED'} value={damage} onChange={(e) => setDamage(e.target.value)}
          maxLength={500} hint={condition === 'DAMAGED' ? 'Hasarlı iadede zorunludur.' : 'Varsa belirtin.'} />
        <Checkbox label="Cihazı ayrıca “Arızalı” olarak işaretle" checked={faulty} onChange={(e) => setFaulty(e.target.checked)} />
        <p className="text-xs text-slate-500">Sistem kuralı: iade tamamlanınca cihaz “Kullanılabilir” olur. Arızalı işareti ayrı bir karardır ve denetim kaydına ayrıca yazılır.</p>
      </div>
    </Modal>
  );
}

/** Devir: iade + yeni zimmet tek transaction (fn_transfer_asset). */
export function TransferModal({ open, onClose, assignment, onDone }) {
  const toast = useToast();
  const [employeeId, setEmployeeId] = useState(null);
  const [condition, setCondition] = useState('GOOD');
  const [damage, setDamage] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  useEffect(() => { if (open) { setEmployeeId(null); setCondition('GOOD'); setDamage(''); setError(''); } }, [open]);

  const submit = async () => {
    setBusy(true); setError('');
    try {
      const { data } = await api.post(`/assignments/${assignment.assignmentId}/transfer`,
        { newEmployeeId: employeeId, condition, damageDescription: damage || null });
      toast(`${data.assetTag} → ${data.employeeName} devredildi`);
      onDone?.(data);
      onClose();
    } catch (e) { setError(errorMessage(e)); } finally { setBusy(false); }
  };
  if (!assignment) return null;
  return (
    <Modal open={open} onClose={onClose} title="Devret" description={`${assignment.assetTag}: ${assignment.employeeName} → yeni çalışan (iade ve yeni zimmet tek işlemde)`}
      footer={<><Button variant="secondary" onClick={onClose}>Vazgeç</Button><Button disabled={!employeeId} loading={busy} onClick={submit}>Devri kaydet</Button></>}>
      <div className="space-y-4">
        {error && <Alert>{error}</Alert>}
        <EmployeePicker value={employeeId} onChange={setEmployeeId} exclude={assignment.employeeId} />
        <div className="grid gap-4 sm:grid-cols-2">
          <SelectField label="Devirdeki fiziksel durum" value={condition} onChange={(e) => setCondition(e.target.value)} options={options(CONDITION)} />
          <TextArea label="Hasar açıklaması" rows={2} value={damage} onChange={(e) => setDamage(e.target.value)} hint={condition === 'DAMAGED' ? 'Zorunlu' : undefined} />
        </div>
      </div>
    </Modal>
  );
}
