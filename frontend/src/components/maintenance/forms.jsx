// Bakım ve arıza formları (yeni bakım, bakım ayrıntısı, arıza kaydı, arıza güncelleme) ve seçenek kancaları.
// Kurallar (geçerli durum geçişleri, atananın BT personeli olması, kapanışta sonuç notu) backend/DB'dedir;
// formlar yalnızca bilgiyi toplar ve gönderir, hata gelirse alanın altında gösterir.
import { useEffect } from 'react';
import api from '../../api/client.js';
import useApi from '../../lib/useApi.js';
import { nn, num, useForm } from '../../lib/forms.js';
import { FAULT_STATUS, FAULT_TYPE, MAINT_TYPE, options, PRIORITY } from '../../lib/labels.js';
import { Alert } from '../ui/index.jsx';
import { Checkbox, FormFooter, Modal, SelectField, TextArea, TextField, useToast } from '../ui/kit.jsx';

const today = () => new Date().toISOString().slice(0, 10);
const FULL = 'sm:col-span-2';   // iki sütunlu formda tam genişlik

/** Cihaz seçenekleri (BT için, etikete göre ilk 100 cihaz; emekliler hariç). open false iken istek atılmaz. */
export function useAssetOptions(open) {
  const { data } = useApi(
    () => (open ? api.get('/assets', { params: { size: 100, sort: 'assetTag,asc' } }).then((r) => r.data.content) : Promise.resolve([])),
    [open]);
  return (data ?? [])
    .filter((a) => a.status !== 'RETIRED')
    .map((a) => ({ value: a.assetId, label: `${a.assetTag} · ${a.brand} ${a.model}` }));
}

/** Atanabilir BT personeli seçenekleri (yanında açık bakım sayısı: iş yükünü görerek atamak için). */
export function useStaffOptions(open) {
  const { data } = useApi(() => (open ? api.get('/tickets/workload').then((r) => r.data) : Promise.resolve([])), [open]);
  return (data ?? []).map((s) => ({ value: s.employeeId, label: `${s.staffName} (${s.openMaintenance} açık bakım)` }));
}

/** Yeni bakım planı. assetId verilirse (cihaz detayından) cihaz seçimi gizlenir. */
export function MaintenanceFormModal({ open, onClose, assetId, onSaved }) {
  const toast = useToast();
  const assets = useAssetOptions(open && !assetId);
  const staff = useStaffOptions(open);
  const init = {
    assetId: assetId ?? '', maintenanceType: 'PREVENTIVE', scheduledDate: today(), assignedToId: '', serviceProvider: '', description: '',
  };
  const { values, setValues, set, errors, formError, busy, submit } = useForm(init);
  // Pencere her açıldığında form sıfırlanır
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { if (open) setValues(init); }, [open, assetId]);

  const save = async (e) => {
    e.preventDefault();
    const created = await submit((v) => api.post('/maintenance', {
      assetId: num(v.assetId), maintenanceType: v.maintenanceType, scheduledDate: nn(v.scheduledDate),
      assignedToId: num(v.assignedToId), serviceProvider: nn(v.serviceProvider), description: nn(v.description),
    }).then((r) => r.data));
    if (created) {
      toast('Bakım planlandı');
      onSaved?.(created.maintenance);
      onClose();
    }
  };

  return (
    <Modal open={open} onClose={onClose} title="Bakım planla"
      description="Bakım “Planlandı” olarak açılır; başlatılınca cihaz otomatik “Bakımda” olur."
      footer={<FormFooter formId="maint-form" busy={busy} onClose={onClose} />}>
      <form id="maint-form" onSubmit={save} className="grid gap-4 sm:grid-cols-2" noValidate>
        {formError && <div className={FULL}><Alert>{formError}</Alert></div>}
        {!assetId && (
          <SelectField className={FULL} label="Cihaz" required value={values.assetId} onChange={set('assetId')}
            error={errors.assetId} placeholder="Seçin" options={assets} />
        )}
        <SelectField label="Tür" value={values.maintenanceType} onChange={set('maintenanceType')} options={options(MAINT_TYPE)} />
        <TextField label="Planlanan tarih" type="date" required value={values.scheduledDate} onChange={set('scheduledDate')}
          error={errors.scheduledDate} />
        <SelectField label="Sorumlu BT personeli" value={values.assignedToId} onChange={set('assignedToId')} placeholder="Atanmamış"
          options={staff} hint="Yalnızca BT personeli atanabilir." />
        <TextField label="Servis sağlayıcı" value={values.serviceProvider} onChange={set('serviceProvider')} error={errors.serviceProvider} />
        <TextArea className={FULL} label="Yapılacak işlem" value={values.description} onChange={set('description')} />
      </form>
    </Modal>
  );
}

/** Bakım ayrıntıları (tarih, sorumlu, maliyet, parça, garanti kapsamı). */
export function MaintenanceEditModal({ open, onClose, item, onSaved }) {
  const toast = useToast();
  const staff = useStaffOptions(open);
  const { values, setValues, set, errors, formError, busy, submit } = useForm({});
  useEffect(() => {
    if (!open || !item) return;
    setValues({
      scheduledDate: item.scheduledDate, assignedToId: item.assignedToId ?? '', cost: item.cost ?? '',
      coveredByWarranty: item.coveredByWarranty, serviceProvider: item.serviceProvider ?? '',
      description: item.description ?? '', partsReplaced: item.partsReplaced ?? '',
    });
  }, [open, item, setValues]);

  const save = async (e) => {
    e.preventDefault();
    const ok = await submit((v) => api.put(`/maintenance/${item.maintenanceId}`, {
      scheduledDate: v.scheduledDate, assignedToId: num(v.assignedToId), cost: num(v.cost),
      coveredByWarranty: Boolean(v.coveredByWarranty), serviceProvider: nn(v.serviceProvider),
      description: nn(v.description), partsReplaced: nn(v.partsReplaced),
    }));
    if (ok) {
      toast('Bakım kaydı güncellendi');
      onSaved?.();
      onClose();
    }
  };

  return (
    <Modal open={open} onClose={onClose} title="Bakım ayrıntıları" footer={<FormFooter formId="maint-edit" busy={busy} onClose={onClose} />}>
      <form id="maint-edit" onSubmit={save} className="grid gap-4 sm:grid-cols-2" noValidate>
        {formError && <div className={FULL}><Alert>{formError}</Alert></div>}
        <TextField label="Planlanan tarih" type="date" value={values.scheduledDate ?? ''} onChange={set('scheduledDate')}
          error={errors.scheduledDate} />
        <SelectField label="Sorumlu" value={values.assignedToId ?? ''} onChange={set('assignedToId')} placeholder="Atanmamış" options={staff} />
        <TextField label="Maliyet (₺)" type="number" min="0" step="0.01" value={values.cost ?? ''} onChange={set('cost')} error={errors.cost} />
        <TextField label="Servis sağlayıcı" value={values.serviceProvider ?? ''} onChange={set('serviceProvider')} />
        {/* Garanti kapsamındaki bakımın maliyeti fn_asset_total_maintenance_cost toplamına girmez */}
        <Checkbox className={FULL} label="Garanti kapsamında (maliyet toplam bakım maliyetine eklenmez)"
          checked={Boolean(values.coveredByWarranty)} onChange={set('coveredByWarranty')} />
        <TextField className={FULL} label="Değişen parçalar" value={values.partsReplaced ?? ''} onChange={set('partsReplaced')} />
        <TextArea className={FULL} label="Yapılan işlem" value={values.description ?? ''} onChange={set('description')} />
      </form>
    </Modal>
  );
}

/** Yeni arıza kaydı. Arıza kaydı cihazın durumunu değiştirmez. */
export function FaultFormModal({ open, onClose, assetId, onSaved }) {
  const toast = useToast();
  const assets = useAssetOptions(open && !assetId);
  const init = { assetId: assetId ?? '', faultType: 'HARDWARE', severity: 'MEDIUM', description: '', cause: '' };
  const { values, setValues, set, errors, formError, busy, submit } = useForm(init);
  // eslint-disable-next-line react-hooks/exhaustive-deps
  useEffect(() => { if (open) setValues(init); }, [open, assetId]);

  const save = async (e) => {
    e.preventDefault();
    const created = await submit((v) => api.post('/faults', {
      assetId: num(v.assetId), faultType: v.faultType, severity: v.severity, description: v.description, cause: nn(v.cause),
    }).then((r) => r.data));
    if (created) {
      toast('Arıza kaydı oluşturuldu');
      onSaved?.(created);
      onClose();
    }
  };

  return (
    <Modal open={open} onClose={onClose} title="Arıza kaydı"
      description="Arıza kaydı cihazı otomatik “Arızalı” yapmaz; gerekirse cihazdan ayrıca işaretleyin."
      footer={<FormFooter formId="fault-form" busy={busy} onClose={onClose} />}>
      <form id="fault-form" onSubmit={save} className="grid gap-4 sm:grid-cols-2" noValidate>
        {formError && <div className={FULL}><Alert>{formError}</Alert></div>}
        {!assetId && (
          <SelectField className={FULL} label="Cihaz" required value={values.assetId} onChange={set('assetId')}
            error={errors.assetId} placeholder="Seçin" options={assets} />
        )}
        <SelectField label="Tür" value={values.faultType} onChange={set('faultType')} options={options(FAULT_TYPE)} />
        <SelectField label="Önem" value={values.severity} onChange={set('severity')} options={options(PRIORITY)} />
        <TextArea className={FULL} label="Açıklama" required value={values.description} onChange={set('description')} error={errors.description} />
        <TextField className={FULL} label="Tahmini neden" value={values.cause} onChange={set('cause')} />
      </form>
    </Modal>
  );
}

/** Arıza tespit / yapılan işlem / sonuç güncellemesi. Kapatılırken (RESOLVED/UNRESOLVED) sonuç notu zorunlu. */
export function FaultUpdateModal({ open, onClose, fault, onSaved }) {
  const toast = useToast();
  const { values, setValues, set, errors, formError, busy, submit } = useForm({});
  useEffect(() => {
    if (!open || !fault) return;
    setValues({
      status: fault.status, severity: fault.severity, cause: fault.cause ?? '',
      actionTaken: fault.actionTaken ?? '', resolutionNote: fault.resolutionNote ?? '',
    });
  }, [open, fault, setValues]);
  const closing = values.status === 'RESOLVED' || values.status === 'UNRESOLVED';

  const save = async (e) => {
    e.preventDefault();
    const ok = await submit((v) => api.put(`/faults/${fault.faultId}`, {
      status: v.status, severity: v.severity, cause: nn(v.cause), actionTaken: nn(v.actionTaken), resolutionNote: nn(v.resolutionNote),
    }));
    if (ok) {
      toast('Arıza kaydı güncellendi');
      onSaved?.();
      onClose();
    }
  };

  return (
    <Modal open={open} onClose={onClose} title={fault ? `Arıza #${fault.faultId} · ${fault.assetTag}` : ''}
      footer={<FormFooter formId="fault-upd" busy={busy} onClose={onClose} />}>
      <form id="fault-upd" onSubmit={save} className="grid gap-4 sm:grid-cols-2" noValidate>
        {formError && <div className={FULL}><Alert>{formError}</Alert></div>}
        <SelectField label="Durum" value={values.status ?? ''} onChange={set('status')} options={options(FAULT_STATUS)}
          hint={closing ? 'Kapatılan arıza bir daha değiştirilemez.' : undefined} />
        <SelectField label="Önem" value={values.severity ?? ''} onChange={set('severity')} options={options(PRIORITY)} />
        <TextField className={FULL} label="Neden" value={values.cause ?? ''} onChange={set('cause')} />
        <TextField className={FULL} label="Yapılan işlem" value={values.actionTaken ?? ''} onChange={set('actionTaken')} />
        <TextArea className={FULL} label="Sonuç" required={closing} value={values.resolutionNote ?? ''} onChange={set('resolutionNote')}
          error={errors.resolutionNote} hint={closing ? 'Kapatırken zorunlu.' : undefined} />
      </form>
    </Modal>
  );
}
