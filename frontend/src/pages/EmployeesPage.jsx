// Çalışanlar sayfası: liste + süzgeçler, çalışan detay çekmecesi (zimmet geçmişi), ekleme/düzenleme, aktif/pasif.
// Yazma işlemleri yalnızca ADMIN'e açıktır. Çalışan silinmez, pasife alınır (bağlı hesap trigger ile DISABLED olur).
import { useMemo, useState } from 'react';
import { Pencil, Power, UserPlus, Users } from 'lucide-react';
import api, { errorMessage } from '../api/client.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { initials, isAdmin } from '../lib/roles.js';
import useApi, { formatDate, formatDateTime } from '../lib/useApi.js';
import { nn, num, useForm } from '../lib/forms.js';
import { CONDITION, label } from '../lib/labels.js';
import { ACTIVE, lower, useLocalPage } from '../lib/organization.js';
import { Alert, Avatar, Button, PageHeader, Skeleton } from '../components/ui/index.jsx';
import {
  ConfirmDialog, DataGrid, DescriptionList, Drawer, EmptyState, FilterSelect, Modal, Pagination, SearchInput, Section,
  SelectField, StatusBadge, TextField, Timeline, useToast,
} from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';

/** Yeni çalışan / düzenleme penceresi. E-posta yalnızca oluştururken girilir (giriş adıdır, sonra değişmez). */
function EmployeeModal({ emp, departments, onClose, onSaved }) {
  const toast = useToast();
  const { values, set, errors, formError, busy, submit } = useForm({
    departmentId: emp?.departmentId ?? '', firstName: emp?.firstName ?? '', lastName: emp?.lastName ?? '', email: emp?.email ?? '',
    phone: emp?.phone ?? '', jobTitle: emp?.jobTitle ?? '', hireDate: emp?.hireDate ?? new Date().toISOString().slice(0, 10),
  });

  const save = async (e) => {
    e.preventDefault();
    const body = {
      departmentId: num(values.departmentId), firstName: values.firstName, lastName: values.lastName,
      phone: nn(values.phone), jobTitle: nn(values.jobTitle), hireDate: nn(values.hireDate),
    };
    const ok = await submit(() => (emp
      ? api.put(`/employees/${emp.employeeId}`, body)
      : api.post('/employees', { ...body, email: values.email })));
    if (ok) {
      toast(emp ? 'Çalışan güncellendi' : 'Çalışan eklendi');
      onSaved();
      onClose();
    }
  };

  // Pasif departmana çalışan eklenemez; düzenlemede mevcut (pasif olsa bile) departman listede kalır.
  const departmentOptions = departments
    .filter((d) => d.active || d.departmentId === emp?.departmentId)
    .map((d) => ({ value: d.departmentId, label: d.name }));

  return (
    <Modal open onClose={onClose} title={emp ? 'Çalışanı düzenle' : 'Yeni çalışan'} description={emp ? 'E-posta değiştirilemez.' : undefined}
      footer={<>
        <Button variant="secondary" onClick={onClose}>Vazgeç</Button>
        <Button type="submit" form="emp-form" loading={busy}>Kaydet</Button>
      </>}>
      <form id="emp-form" onSubmit={save} className="grid gap-4 sm:grid-cols-2" noValidate>
        {formError && <div className="sm:col-span-2"><Alert>{formError}</Alert></div>}
        <TextField label="Ad" required value={values.firstName} onChange={set('firstName')} error={errors.firstName} />
        <TextField label="Soyad" required value={values.lastName} onChange={set('lastName')} error={errors.lastName} />
        <TextField className="sm:col-span-2" label="E-posta" type="email" required disabled={Boolean(emp)}
          value={values.email} onChange={set('email')} error={errors.email} />
        <SelectField label="Departman" required value={values.departmentId} onChange={set('departmentId')} error={errors.departmentId}
          placeholder="Seçin" options={departmentOptions} />
        <TextField label="İşe giriş" type="date" required value={values.hireDate} onChange={set('hireDate')} error={errors.hireDate} />
        <TextField label="Unvan" value={values.jobTitle} onChange={set('jobTitle')} error={errors.jobTitle} />
        <TextField label="Telefon" value={values.phone} onChange={set('phone')} error={errors.phone} />
      </form>
    </Modal>
  );
}

/** Çalışan detayı: bilgiler + zimmet geçmişi (olay modeli: her teslim/iade ayrı satır). */
function EmployeeDrawer({ emp, onClose, onEdit, onToggle, admin }) {
  const { data, loading } = useApi(
    () => (emp ? api.get(`/employees/${emp.employeeId}/assignments`).then((r) => r.data) : Promise.resolve(null)),
    [emp?.employeeId]);

  return (
    <Drawer open={Boolean(emp)} onClose={onClose} title={emp ? `${emp.firstName} ${emp.lastName}` : ''}
      subtitle={emp && (
        <span className="flex items-center gap-2">
          <StatusBadge dict={ACTIVE} value={String(emp.active)} />{emp.jobTitle ?? ''} · {emp.departmentName}
        </span>
      )}
      actions={emp && admin && <>
        <Button size="sm" variant="secondary" onClick={() => onEdit(emp)}><Pencil className="h-3.5 w-3.5" /> Düzenle</Button>
        <Button size="sm" variant="ghost" onClick={() => onToggle(emp)}>
          <Power className="h-3.5 w-3.5" /> {emp.active ? 'Pasifleştir' : 'Aktifleştir'}
        </Button>
      </>}>
      {emp && (
        <>
          <Section title="Bilgiler">
            <DescriptionList items={[
              { label: 'E-posta', value: emp.email },
              { label: 'Telefon', value: emp.phone },
              { label: 'Departman', value: emp.departmentName },
              { label: 'Unvan', value: emp.jobTitle },
              { label: 'İşe giriş', value: formatDate(emp.hireDate) },
              { label: 'Kayıt', value: formatDateTime(emp.createdAt) },
            ]} />
          </Section>
          <Section title="Zimmet geçmişi" className="border-t border-slate-100">
            {loading ? <Skeleton className="h-24 w-full" /> : (
              <Timeline empty="Zimmet kaydı yok" items={(data ?? []).map((z) => ({
                key: z.assignmentId,
                tone: z.returnedAt ? 'muted' : 'brand',
                title: `${z.assetTag} · ${z.brand} ${z.model}`,
                meta: `${formatDate(z.assignedAt)} – ${z.returnedAt ? formatDate(z.returnedAt) : 'üzerinde'}`
                  + (z.returnCondition ? ` · iade: ${label(CONDITION, z.returnCondition)}` : ''),
              }))} />
            )}
          </Section>
        </>
      )}
    </Drawer>
  );
}

export default function EmployeesPage() {
  const { user } = useAuth();
  const admin = isAdmin(user);
  const toast = useToast();
  const { data, loading, error, reload } = useApi(async () => {
    const [e, d] = await Promise.all([api.get('/employees'), api.get('/departments')]);
    return { employees: e.data, departments: d.data };
  });
  const [q, setQ] = useState('');
  const [dept, setDept] = useState();
  const [status, setStatus] = useState('true');   // varsayılan: yalnızca aktif çalışanlar
  const [editing, setEditing] = useState(null);
  const [selected, setSelected] = useState(null);
  const [toggle, setToggle] = useState(null);

  // Arama + departman + durum süzgeci (tarayıcıda)
  const filtered = useMemo(() => (data?.employees ?? []).filter((e) =>
    (!q || lower(`${e.firstName} ${e.lastName} ${e.email} ${e.jobTitle}`).includes(lower(q)))
    && (!dept || String(e.departmentId) === String(dept))
    && (!status || String(e.active) === status)), [data, q, dept, status]);
  const pg = useLocalPage(filtered);

  // Zimmetli cihazı olan çalışan pasife alınamaz (DB trigger'ı engeller, mesaj burada gösterilir).
  const doToggle = async () => {
    try {
      await api.patch(`/employees/${toggle.employeeId}/status`, { active: !toggle.active });
      toast('Çalışan durumu güncellendi');
      setSelected(null);
      reload();
    } catch (e) {
      toast(errorMessage(e), 'error');
    } finally {
      setToggle(null);
    }
  };

  const columns = [
    { key: 'name', header: 'Çalışan', render: (e) => (
      <span className="flex items-center gap-3"><Avatar text={initials(e)} size="sm" />
        <span>
          <span className="block font-medium text-slate-900">{e.firstName} {e.lastName}</span>
          <span className="block text-xs text-slate-500">{e.email}</span>
        </span>
      </span>) },
    { key: 'departmentName', header: 'Departman' },
    { key: 'jobTitle', header: 'Unvan', render: (e) => e.jobTitle ?? '—' },
    { key: 'phone', header: 'Telefon', render: (e) => e.phone ?? '—' },
    { key: 'active', header: 'Durum', render: (e) => <StatusBadge dict={ACTIVE} value={String(e.active)} /> },
  ];

  return (
    <>
      <PageHeader title="Çalışanlar" description={data ? `${data.employees.length} çalışan` : 'Kurumdaki çalışanlar'}
        actions={admin && <Button onClick={() => setEditing({})}><UserPlus className="h-4 w-4" /> Yeni çalışan</Button>} />
      {error ? <ErrorState message={error} onRetry={reload} /> : (
        <DataGrid caption="Çalışanlar" columns={columns} rows={pg.rows} loading={loading} rowKey={(e) => e.employeeId} onRowClick={setSelected}
          toolbar={<>
            <SearchInput value={q} onChange={setQ} placeholder="Ad, e-posta, unvan…" className="w-full sm:w-72" />
            <FilterSelect value={dept} onChange={setDept} placeholder="Tüm departmanlar"
              options={(data?.departments ?? []).map((d) => ({ value: d.departmentId, label: d.name }))} />
            <FilterSelect value={status} onChange={setStatus} placeholder="Tümü"
              options={[{ value: 'true', label: 'Aktif' }, { value: 'false', label: 'Pasif' }]} />
          </>}
          empty={<EmptyState icon={Users} title="Çalışan bulunamadı" />} footer={<Pagination {...pg.pagination} />} />
      )}
      <EmployeeDrawer emp={selected} onClose={() => setSelected(null)} admin={admin} onEdit={setEditing} onToggle={setToggle} />
      {editing && (
        <EmployeeModal emp={editing.employeeId ? editing : null} departments={data?.departments ?? []}
          onClose={() => setEditing(null)} onSaved={() => { setSelected(null); reload(); }} />
      )}
      <ConfirmDialog open={Boolean(toggle)} onClose={() => setToggle(null)} onConfirm={doToggle} danger={toggle?.active}
        title={toggle?.active ? 'Çalışan pasifleştirilsin mi?' : 'Çalışan aktifleştirilsin mi?'}
        confirmText={toggle?.active ? 'Pasifleştir' : 'Aktifleştir'}
        message={toggle?.active
          ? 'Zimmetli cihazı olan çalışan pasifleştirilemez (önce iade). Kullanıcı hesabı otomatik devre dışı kalır. Kayıt silinmez.'
          : 'Hesabı ayrıca Kullanıcılar sayfasından açılmalıdır.'} />
    </>
  );
}
