// Departmanlar sayfası: liste, arama, ekleme/düzenleme ve aktif/pasif yapma.
// Yazma işlemleri yalnızca ADMIN'e açıktır (backend de kontrol eder). Departman silinmez, pasife alınır.
import { useState } from 'react';
import { Building2, Pencil, Plus, Power } from 'lucide-react';
import api, { errorMessage } from '../api/client.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { isAdmin } from '../lib/roles.js';
import useApi, { formatDate } from '../lib/useApi.js';
import { nn, useForm } from '../lib/forms.js';
import { ACTIVE, lower, useLocalPage } from '../lib/organization.js';
import { Alert, Button, PageHeader } from '../components/ui/index.jsx';
import {
  ConfirmDialog, DataGrid, EmptyState, Modal, Pagination, SearchInput, StatusBadge, TextArea, TextField, useToast,
} from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';

/** Yeni departman / düzenleme penceresi. dept null ise yeni kayıt. */
function DepartmentModal({ dept, onClose, onSaved }) {
  const toast = useToast();
  const { values, set, errors, formError, busy, submit } = useForm({ name: dept?.name ?? '', description: dept?.description ?? '' });

  const save = async (e) => {
    e.preventDefault();
    const body = { name: values.name, description: nn(values.description) };
    const ok = await submit(() => (dept ? api.put(`/departments/${dept.departmentId}`, body) : api.post('/departments', body)));
    if (ok) {
      toast(dept ? 'Departman güncellendi' : 'Departman eklendi');
      onSaved();
      onClose();
    }
  };

  return (
    <Modal open onClose={onClose} size="sm" title={dept ? 'Departmanı düzenle' : 'Yeni departman'}
      footer={<>
        <Button variant="secondary" onClick={onClose}>Vazgeç</Button>
        <Button type="submit" form="dept-form" loading={busy}>Kaydet</Button>
      </>}>
      <form id="dept-form" onSubmit={save} className="space-y-4" noValidate>
        {formError && <Alert>{formError}</Alert>}
        <TextField label="Ad" required value={values.name} onChange={set('name')} error={errors.name} />
        <TextArea label="Açıklama" value={values.description} onChange={set('description')} error={errors.description} />
      </form>
    </Modal>
  );
}

export default function DepartmentsPage() {
  const { user } = useAuth();
  const admin = isAdmin(user);
  const toast = useToast();
  const { data, loading, error, reload } = useApi(() => api.get('/departments').then((r) => r.data));
  const [q, setQ] = useState('');
  const [editing, setEditing] = useState(null);   // {} = yeni, departman nesnesi = düzenle
  const [toggle, setToggle] = useState(null);     // aktif/pasif onayı bekleyen departman

  const filtered = (data ?? []).filter((d) => !q || lower(d.name + d.description).includes(lower(q)));
  const pg = useLocalPage(filtered);

  // Aktif çalışanı olan departman pasife alınamaz: bu kuralı backend uygular, hata mesajı burada gösterilir.
  const doToggle = async () => {
    try {
      await api.patch(`/departments/${toggle.departmentId}/status`, { active: !toggle.active });
      toast('Departman durumu güncellendi');
      reload();
    } catch (e) {
      toast(errorMessage(e), 'error');
    } finally {
      setToggle(null);
    }
  };

  const columns = [
    { key: 'name', header: 'Departman', render: (d) => <span className="font-medium text-slate-900">{d.name}</span> },
    { key: 'description', header: 'Açıklama', className: 'max-w-md',
      render: (d) => <span className="block max-w-md truncate">{d.description ?? '—'}</span> },
    { key: 'active', header: 'Durum', render: (d) => <StatusBadge dict={ACTIVE} value={String(d.active)} /> },
    { key: 'createdAt', header: 'Oluşturulma', render: (d) => formatDate(d.createdAt) },
    admin && { key: 'actions', header: '', className: 'text-right', render: (d) => (
      <span className="inline-flex gap-1">
        <Button size="sm" variant="ghost" aria-label="Düzenle" onClick={() => setEditing(d)}><Pencil className="h-3.5 w-3.5" /></Button>
        <Button size="sm" variant="ghost" aria-label={d.active ? 'Pasifleştir' : 'Aktifleştir'} onClick={() => setToggle(d)}>
          <Power className="h-3.5 w-3.5" />
        </Button>
      </span>) },
  ].filter(Boolean);

  return (
    <>
      <PageHeader title="Departmanlar" description={data ? `${data.length} departman` : 'Kurumdaki departmanlar'}
        actions={admin && <Button onClick={() => setEditing({})}><Plus className="h-4 w-4" /> Yeni departman</Button>} />
      {error ? <ErrorState message={error} onRetry={reload} /> : (
        <DataGrid caption="Departmanlar" columns={columns} rows={pg.rows} loading={loading} rowKey={(d) => d.departmentId}
          toolbar={<SearchInput value={q} onChange={setQ} placeholder="Departman ara…" className="w-full sm:w-72" />}
          empty={<EmptyState icon={Building2} title="Departman yok" />} footer={<Pagination {...pg.pagination} />} />
      )}
      {editing && <DepartmentModal dept={editing.departmentId ? editing : null} onClose={() => setEditing(null)} onSaved={reload} />}
      <ConfirmDialog open={Boolean(toggle)} onClose={() => setToggle(null)} onConfirm={doToggle} danger={toggle?.active}
        title={toggle?.active ? 'Departman pasifleştirilsin mi?' : 'Departman aktifleştirilsin mi?'}
        confirmText={toggle?.active ? 'Pasifleştir' : 'Aktifleştir'}
        message={toggle?.active ? 'Aktif çalışanı olan departman pasifleştirilemez. Kayıt silinmez.' : 'Departman yeniden kullanılabilir olur.'} />
    </>
  );
}
