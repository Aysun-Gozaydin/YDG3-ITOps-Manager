// Cihaz kategorileri sayfası: kategori adı, teknik özellik türü ve periyodik bakım aralığı.
import { useState } from 'react';
import { Pencil, Plus, Tags } from 'lucide-react';
import api from '../api/client.js';
import useApi from '../lib/useApi.js';
import { useForm, num } from '../lib/forms.js';
import { options, SPEC_TYPE } from '../lib/labels.js';
import { Alert, Badge, Button, PageHeader } from '../components/ui/index.jsx';
import { DataGrid, EmptyState, Modal, SelectField, TextField, useToast } from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';

function CategoryModal({ open, onClose, category, onSaved }) {
  const toast = useToast();
  const { values, set, errors, formError, busy, submit } = useForm({
    name: category?.name ?? '', specType: category?.specType ?? 'NONE', maintenanceIntervalDays: category?.maintenanceIntervalDays ?? '',
  });
  const save = async (e) => {
    e.preventDefault();
    const body = { name: values.name, specType: values.specType, maintenanceIntervalDays: num(values.maintenanceIntervalDays) };
    const ok = await submit(() => (category ? api.put(`/asset-categories/${category.categoryId}`, body) : api.post('/asset-categories', body)));
    if (ok) { toast(category ? 'Kategori güncellendi' : 'Kategori eklendi'); onSaved(); onClose(); }
  };
  return (
    <Modal open={open} onClose={onClose} size="sm" title={category ? 'Kategoriyi düzenle' : 'Yeni kategori'}
      footer={<><Button variant="secondary" onClick={onClose}>Vazgeç</Button><Button type="submit" form="cat-form" loading={busy}>Kaydet</Button></>}>
      <form id="cat-form" onSubmit={save} className="space-y-4" noValidate>
        {formError && <Alert>{formError}</Alert>}
        <TextField label="Ad" required value={values.name} onChange={set('name')} error={errors.name} />
        <SelectField label="Teknik özellik türü" value={values.specType} onChange={set('specType')} options={options(SPEC_TYPE)}
          hint={category?.assetCount ? 'Kategoride cihaz varken tür değiştirilemez.' : 'Cihaz formunda hangi teknik alanların çıkacağını belirler.'} />
        <TextField label="Periyodik bakım aralığı (gün)" type="number" min="1" value={values.maintenanceIntervalDays} onChange={set('maintenanceIntervalDays')}
          error={errors.maintenanceIntervalDays} hint="Boş bırakılırsa periyodik bakım yok." />
      </form>
    </Modal>
  );
}

export default function CategoriesPage() {
  const { data, loading, error, reload } = useApi(() => api.get('/asset-categories').then((r) => r.data));
  const [editing, setEditing] = useState(null);
  const columns = [
    { key: 'name', header: 'Kategori', render: (c) => <span className="font-medium text-slate-900">{c.name}</span> },
    { key: 'specType', header: 'Teknik özellik', render: (c) => <Badge tone={c.specType === 'NONE' ? 'muted' : 'brand'}>{SPEC_TYPE[c.specType]}</Badge> },
    { key: 'maintenanceIntervalDays', header: 'Bakım aralığı', render: (c) => (c.maintenanceIntervalDays ? `${c.maintenanceIntervalDays} gün` : '—') },
    { key: 'assetCount', header: 'Cihaz sayısı', className: 'text-right' },
    { key: 'actions', header: '', className: 'text-right', render: (c) => <Button size="sm" variant="ghost" onClick={() => setEditing(c)} aria-label={`${c.name} düzenle`}><Pencil className="h-3.5 w-3.5" /></Button> },
  ];
  return (
    <>
      <PageHeader title="Kategoriler" description="Cihaz türleri, teknik özellik şablonu ve bakım periyodu"
        actions={<Button onClick={() => setEditing({})}><Plus className="h-4 w-4" /> Yeni kategori</Button>} />
      {error ? <ErrorState message={error} onRetry={reload} /> : (
        <DataGrid caption="Kategoriler" columns={columns} rows={data} loading={loading} rowKey={(c) => c.categoryId}
          empty={<EmptyState icon={Tags} title="Kategori yok" />} />
      )}
      {editing && <CategoryModal open onClose={() => setEditing(null)} category={editing.categoryId ? editing : null} onSaved={reload} />}
    </>
  );
}
