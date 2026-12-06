// Cihaz ekleme / düzenleme penceresi (kategoriye göre teknik özellik alanlarıyla).
import { useEffect, useMemo } from 'react';
import api from '../../api/client.js';
import useApi from '../../lib/useApi.js';
import { useForm, nn, num } from '../../lib/forms.js';
import { CONDITION, options, SPEC_TYPE } from '../../lib/labels.js';
import { Alert, Button } from '../ui/index.jsx';
import { Checkbox, Modal, SelectField, TextArea, TextField, useToast } from '../ui/kit.jsx';
import { SPEC_FIELDS, specPayload } from './specFields.js';

const empty = {
  assetTag: '', categoryId: '', departmentId: '', purchaseId: '', brand: '', model: '', serialNumber: '',
  purchasePrice: '', warrantyStartDate: '', warrantyEndDate: '', physicalCondition: 'GOOD', notes: '', specs: {},
};

/** Cihaz ekle / düzenle. asset verilirse düzenleme (kategori değişmez). onSaved(detail). */
export default function AssetFormModal({ open, onClose, asset, onSaved }) {
  const toast = useToast();
  const editing = Boolean(asset);
  const { values, setValues, set, errors, formError, busy, submit } = useForm(empty);
  const lookups = useApi(async () => {
    const [c, d, p] = await Promise.all([
      api.get('/asset-categories'), api.get('/departments'), api.get('/purchases', { params: { size: 100 } }),
    ]);
    return { categories: c.data, departments: d.data.filter((x) => x.active), purchases: p.data.content };
  }, []);

  useEffect(() => {
    if (!open) return;
    setValues(asset ? {
      ...empty,
      ...Object.fromEntries(Object.keys(empty).map((k) => [k, asset[k] ?? empty[k]])),
      specs: asset.specs ?? {},
    } : empty);
  }, [open, asset, setValues]);

  const category = useMemo(
    () => lookups.data?.categories.find((c) => String(c.categoryId) === String(values.categoryId)),
    [lookups.data, values.categoryId],
  );
  const specType = editing ? asset.specType : category?.specType ?? 'NONE';
  const setSpec = (name) => (e) => {
    const v = e.target.type === 'checkbox' ? e.target.checked : e.target.value;
    setValues((s) => ({ ...s, specs: { ...s.specs, [name]: v } }));
  };

  const save = async (e) => {
    e.preventDefault();
    const body = {
      assetTag: values.assetTag, departmentId: num(values.departmentId), purchaseId: num(values.purchaseId),
      brand: values.brand, model: values.model, serialNumber: nn(values.serialNumber), purchasePrice: num(values.purchasePrice),
      warrantyStartDate: nn(values.warrantyStartDate), warrantyEndDate: nn(values.warrantyEndDate),
      physicalCondition: values.physicalCondition, notes: nn(values.notes), specs: specPayload(specType, values.specs),
    };
    const result = await submit(() => (editing
      ? api.put(`/assets/${asset.assetId}`, body)
      : api.post('/assets', { ...body, categoryId: num(values.categoryId) })).then((r) => r.data));
    if (result) {
      toast(editing ? 'Cihaz güncellendi' : `${result.assetTag} eklendi`);
      onSaved?.(result);
      onClose();
    }
  };

  const L = lookups.data;
  return (
    <Modal open={open} onClose={onClose} size="lg" title={editing ? `Cihazı düzenle: ${asset.assetTag}` : 'Yeni cihaz'}
      description={editing ? 'Kategori ve durum burada değişmez.' : 'Cihaz “Kullanılabilir” durumunda kaydedilir.'}
      footer={<>
        <Button variant="secondary" onClick={onClose}>Vazgeç</Button>
        <Button type="submit" form="asset-form" loading={busy}>{editing ? 'Kaydet' : 'Cihazı ekle'}</Button>
      </>}>
      <form id="asset-form" onSubmit={save} className="space-y-5" noValidate>
        {formError && <Alert>{formError}</Alert>}
        <fieldset className="grid gap-4 sm:grid-cols-2">
          <legend className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">Genel bilgiler</legend>
          <TextField label="Demirbaş etiketi" required value={values.assetTag} onChange={set('assetTag')} error={errors.assetTag} placeholder="A-0100" />
          {editing
            ? <TextField label="Kategori" value={asset.categoryName} disabled />
            : <SelectField label="Kategori" required value={values.categoryId} onChange={set('categoryId')} error={errors.categoryId}
              placeholder="Seçin" options={(L?.categories ?? []).map((c) => ({ value: c.categoryId, label: c.name }))} />}
          <TextField label="Marka" required value={values.brand} onChange={set('brand')} error={errors.brand} />
          <TextField label="Model" required value={values.model} onChange={set('model')} error={errors.model} />
          <TextField label="Seri numarası" value={values.serialNumber ?? ''} onChange={set('serialNumber')} error={errors.serialNumber} />
          <SelectField label="Fiziksel durum" value={values.physicalCondition} onChange={set('physicalCondition')} options={options(CONDITION)} />
          <SelectField label="Ortak kullanım (departman)" value={values.departmentId ?? ''} onChange={set('departmentId')}
            placeholder="Kişisel / depoda" hint="Departman seçilirse cihaz kişiye zimmetlenemez."
            options={(L?.departments ?? []).map((d) => ({ value: d.departmentId, label: d.name }))} />
          <SelectField label="Satın alma (fatura)" value={values.purchaseId ?? ''} onChange={set('purchaseId')} placeholder="Bağlı değil"
            options={(L?.purchases ?? []).map((p) => ({ value: p.purchaseId, label: `${p.invoiceNumber} · ${p.supplierName}` }))} />
        </fieldset>

        <fieldset className="grid gap-4 sm:grid-cols-3">
          <legend className="mb-2 text-xs font-semibold uppercase tracking-wide text-slate-500">Maliyet ve garanti</legend>
          <TextField label="Alış fiyatı (₺)" type="number" min="0" step="0.01" value={values.purchasePrice ?? ''} onChange={set('purchasePrice')} error={errors.purchasePrice} />
          <TextField label="Garanti başlangıç" type="date" value={values.warrantyStartDate ?? ''} onChange={set('warrantyStartDate')} />
          <TextField label="Garanti bitiş" type="date" value={values.warrantyEndDate ?? ''} onChange={set('warrantyEndDate')} />
        </fieldset>

        {SPEC_FIELDS[specType]?.length > 0 && (
          <fieldset className="grid gap-4 rounded-xl border border-slate-200 bg-slate-50/60 p-4 sm:grid-cols-2">
            <legend className="px-1 text-xs font-semibold uppercase tracking-wide text-slate-500">
              Teknik özellikler · {SPEC_TYPE[specType]}
            </legend>
            {SPEC_FIELDS[specType].map((f) => {
              const v = values.specs?.[f.name];
              if (f.type === 'checkbox') return <Checkbox key={f.name} label={f.label} checked={Boolean(v)} onChange={setSpec(f.name)} className="sm:mt-6" />;
              if (f.type === 'select') {
                return <SelectField key={f.name} label={f.label} required={f.required} value={v ?? ''} onChange={setSpec(f.name)}
                  placeholder="—" options={f.options} error={errors[`specs.${f.name}`]} />;
              }
              return <TextField key={f.name} label={f.label} required={f.required} type={f.type} step={f.step} value={v ?? ''}
                onChange={setSpec(f.name)} placeholder={f.placeholder} error={errors[`specs.${f.name}`]} />;
            })}
          </fieldset>
        )}
        <TextArea label="Notlar" value={values.notes ?? ''} onChange={set('notes')} />
      </form>
    </Modal>
  );
}
