// Garanti sayfası (Admin/BT): iki sekme.
//   1) Garanti durumu: v_warranty_status view'ından (bitmiş / 60 gün içinde bitecek cihazlar)
//   2) Servis kayıtları: garanti kapsamında üreticiye/servise gönderilen cihazlar
// "Garanti kapsamında" işaretli kaydın gönderim tarihi garanti süresi içinde olmalıdır: bunu DB trigger'ı denetler.
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { Plus, ShieldCheck } from 'lucide-react';
import api from '../api/client.js';
import useApi, { formatDate } from '../lib/useApi.js';
import usePaged from '../lib/usePaged.js';
import { nn, num, useForm } from '../lib/forms.js';
import { formatMoney, label, WARRANTY_STATE, WSR_STATUS } from '../lib/labels.js';
import { Alert, Button, PageHeader } from '../components/ui/index.jsx';
import {
  Checkbox, DataGrid, EmptyState, FilterSelect, Modal, Pagination, SelectField, StatusBadge, Tabs, TextArea, TextField, useToast,
} from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';
import { useAssetOptions } from '../components/maintenance/forms.jsx';

const today = () => new Date().toISOString().slice(0, 10);

/** Cihazı garanti servisine gönderme penceresi. assetId verilirse cihaz seçimi gizlenir. */
function WarrantyServiceModal({ open, onClose, onSaved, assetId }) {
  const toast = useToast();
  const assets = useAssetOptions(open && !assetId);
  const suppliers = useApi(
    () => (open ? api.get('/suppliers', { params: { active: true } }).then((r) => r.data) : Promise.resolve([])), [open]);
  const { values, set, errors, formError, busy, submit } = useForm({
    assetId: assetId ?? '', supplierId: '', sentDate: today(), coveredByWarranty: true, cost: '', issueDescription: '',
  });

  const save = async (e) => {
    e.preventDefault();
    const ok = await submit((v) => api.post('/warranty-services', {
      assetId: num(v.assetId), supplierId: num(v.supplierId), sentDate: nn(v.sentDate),
      coveredByWarranty: v.coveredByWarranty, cost: num(v.cost), issueDescription: v.issueDescription,
    }));
    if (ok) {
      toast('Servis kaydı oluşturuldu');
      onSaved?.();
      onClose();
    }
  };

  return (
    <Modal open={open} onClose={onClose} title="Garanti servisine gönder"
      description="Garanti kapsamı işaretliyse gönderim tarihi garanti süresi içinde olmalıdır (veritabanı kontrol eder)."
      footer={<>
        <Button variant="secondary" onClick={onClose}>Vazgeç</Button>
        <Button type="submit" form="wsr-form" loading={busy}>Kaydet</Button>
      </>}>
      <form id="wsr-form" onSubmit={save} className="grid gap-4 sm:grid-cols-2" noValidate>
        {formError && <div className="sm:col-span-2"><Alert>{formError}</Alert></div>}
        {!assetId && (
          <SelectField className="sm:col-span-2" label="Cihaz" required value={values.assetId} onChange={set('assetId')}
            error={errors.assetId} placeholder="Seçin" options={assets} />
        )}
        <SelectField label="Servis / tedarikçi" value={values.supplierId} onChange={set('supplierId')} placeholder="—"
          options={(suppliers.data ?? []).map((s) => ({ value: s.supplierId, label: s.name }))} />
        <TextField label="Gönderim tarihi" type="date" required value={values.sentDate} onChange={set('sentDate')} error={errors.sentDate} />
        <Checkbox label="Garanti kapsamında" checked={values.coveredByWarranty} onChange={set('coveredByWarranty')} />
        {!values.coveredByWarranty && <TextField label="Ücret (₺)" type="number" min="0" value={values.cost} onChange={set('cost')} />}
        <TextArea className="sm:col-span-2" label="Sorun" required value={values.issueDescription} onChange={set('issueDescription')}
          error={errors.issueDescription} />
      </form>
    </Modal>
  );
}

/** Servisten dönen cihazın sonucunu kaydeder (Tamamlandı / Garanti reddedildi). Sonuçlanmış kayıt değişmez. */
function CompleteModal({ item, onClose, onSaved }) {
  const toast = useToast();
  const { values, set, formError, busy, submit } = useForm({ status: 'COMPLETED', returnedDate: today(), cost: '', resultNote: '' });

  const save = async (e) => {
    e.preventDefault();
    const ok = await submit((v) => api.patch(`/warranty-services/${item.warrantyServiceId}/complete`, {
      status: v.status, returnedDate: nn(v.returnedDate), cost: num(v.cost), resultNote: nn(v.resultNote),
    }));
    if (ok) {
      toast('Servis kaydı sonuçlandı');
      onSaved();
      onClose();
    }
  };

  return (
    <Modal open onClose={onClose} size="sm" title={`Servis sonucu · ${item.assetTag}`}
      footer={<>
        <Button variant="secondary" onClick={onClose}>Vazgeç</Button>
        <Button type="submit" form="wsr-done" loading={busy}>Kaydet</Button>
      </>}>
      <form id="wsr-done" onSubmit={save} className="space-y-4" noValidate>
        {formError && <Alert>{formError}</Alert>}
        <SelectField label="Sonuç" value={values.status} onChange={set('status')}
          options={[{ value: 'COMPLETED', label: 'Tamamlandı' }, { value: 'REJECTED', label: 'Garanti reddedildi' }]} />
        <TextField label="Dönüş tarihi" type="date" value={values.returnedDate} onChange={set('returnedDate')} />
        {!item.coveredByWarranty && <TextField label="Ücret (₺)" type="number" min="0" value={values.cost} onChange={set('cost')} />}
        <TextArea label="Sonuç notu" value={values.resultNote} onChange={set('resultNote')} />
      </form>
    </Modal>
  );
}

/** "Kalan" sütunu: pozitifse kalan gün, negatifse kaç gün önce bittiği. */
const daysLeftText = (d) => (d == null ? '—' : d < 0 ? `${-d} gün önce bitti` : `${d} gün`);

const statusColumns = [
  { key: 'assetTag', header: 'Cihaz', render: (w) => <Link className="font-medium text-brand-700" to={`/assets/${w.assetId}`}>{w.assetTag}</Link> },
  { key: 'model', header: 'Model', render: (w) => `${w.brand} ${w.model}` },
  { key: 'warrantyStartDate', header: 'Başlangıç', render: (w) => formatDate(w.warrantyStartDate) },
  { key: 'warrantyEndDate', header: 'Bitiş', render: (w) => formatDate(w.warrantyEndDate) },
  { key: 'daysLeft', header: 'Kalan', className: 'text-right', render: (w) => daysLeftText(w.daysLeft) },
  { key: 'warrantyState', header: 'Durum', render: (w) => <StatusBadge dict={WARRANTY_STATE} value={w.warrantyState} /> },
];

const serviceColumns = [
  { key: 'assetTag', header: 'Cihaz', render: (w) => (
    <span><span className="block font-medium text-slate-900">{w.assetTag}</span><span className="text-xs text-slate-500">{w.assetModel}</span></span>) },
  { key: 'supplierName', header: 'Servis', render: (w) => w.supplierName ?? '—' },
  { key: 'issueDescription', header: 'Sorun', className: 'max-w-xs', render: (w) => <span className="block max-w-xs truncate">{w.issueDescription}</span> },
  { key: 'sentDate', header: 'Gönderim / dönüş', render: (w) => `${formatDate(w.sentDate)} → ${w.returnedDate ? formatDate(w.returnedDate) : '…'}` },
  { key: 'coveredByWarranty', header: 'Kapsam', render: (w) => (w.coveredByWarranty ? 'Garanti' : formatMoney(w.cost)) },
  { key: 'status', header: 'Durum', render: (w) => <StatusBadge dict={WSR_STATUS} value={w.status} /> },
];

export default function WarrantyPage() {
  const [tab, setTab] = useState('status');
  const [state, setState] = useState();   // boş = biten + bitmek üzere
  const warranty = useApi(() => api.get('/reports/warranty', { params: { state } }).then((r) => r.data), [state]);
  const services = usePaged('/warranty-services', {});
  const [creating, setCreating] = useState(false);
  const [completing, setCompleting] = useState(null);

  const statusTab = warranty.error ? <ErrorState message={warranty.error} onRetry={warranty.reload} /> : (
    <DataGrid caption="Garanti durumu" rows={warranty.data} loading={warranty.loading} rowKey={(w) => w.assetId} columns={statusColumns}
      toolbar={<FilterSelect value={state} onChange={setState} placeholder="Biten + bitmek üzere"
        options={Object.keys(WARRANTY_STATE).map((k) => ({ value: k, label: label(WARRANTY_STATE, k) }))} />}
      empty={<EmptyState icon={ShieldCheck} title="Bu durumda cihaz yok" />} />
  );

  const servicesTab = services.error ? <ErrorState message={services.error} onRetry={services.reload} /> : (
    <DataGrid caption="Servis kayıtları" rows={services.rows} loading={services.loading} rowKey={(w) => w.warrantyServiceId}
      columns={serviceColumns} onRowClick={(w) => w.status === 'SENT' && setCompleting(w)}
      empty={<EmptyState icon={ShieldCheck} title="Servis kaydı yok" />}
      footer={services.pagination && <Pagination {...services.pagination} />} />
  );

  return (
    <>
      <PageHeader title="Garanti" description="Garanti süreleri (60/30 gün uyarısı) ve garanti servis kayıtları"
        actions={<Button onClick={() => setCreating(true)}><Plus className="h-4 w-4" /> Servise gönder</Button>} />
      <Tabs className="mb-4" value={tab} onChange={setTab}
        tabs={[{ key: 'status', label: 'Garanti durumu' }, { key: 'services', label: 'Servis kayıtları', count: services.pagination?.totalElements }]} />
      {tab === 'status' ? statusTab : servicesTab}
      <WarrantyServiceModal open={creating} onClose={() => setCreating(false)} onSaved={() => { services.reload(); setTab('services'); }} />
      {completing && <CompleteModal item={completing} onClose={() => setCompleting(null)} onSaved={services.reload} />}
    </>
  );
}
