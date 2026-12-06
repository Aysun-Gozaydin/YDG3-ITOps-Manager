// Kullanıcılar sayfası: hesaplar, roller ve başvuru onayları.
// Hesap açma, rol ve durum değişikliği yalnızca ADMIN'e açıktır; hepsi denetim kaydına (audit_logs) yazılır.
// Reddetme = DISABLED (ayrı bir "REJECTED" durumu yok). Kişi kendi hesabını değiştiremez.
import { useState } from 'react';
import { Check, UserPlus, Users, X } from 'lucide-react';
import api, { errorMessage } from '../api/client.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { initials, isAdmin, ROLE_LABELS } from '../lib/roles.js';
import useApi, { formatDateTime } from '../lib/useApi.js';
import { num, useForm } from '../lib/forms.js';
import { ACCOUNT, lower, ROLE_TONE, useLocalPage } from '../lib/organization.js';
import { Alert, Avatar, Button, PageHeader } from '../components/ui/index.jsx';
import {
  ConfirmDialog, DataGrid, EmptyState, FilterSelect, Modal, Pagination, SearchInput, SelectField, StatusBadge, Tabs, TextField, useToast,
} from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';

const ROLE_OPTIONS = Object.keys(ROLE_LABELS).map((r) => ({ value: r, label: ROLE_LABELS[r] }));

/** Hesap açma penceresi. Hesap ACTIVE açılır; kullanıcı ilk girişte parolasını değiştirmek zorundadır. */
function NewUserModal({ onClose, onSaved, users }) {
  const toast = useToast();
  const employees = useApi(() => api.get('/employees', { params: { active: true } }).then((r) => r.data), []);
  const taken = new Set(users.map((u) => u.employeeId));   // her çalışanın en fazla bir hesabı olur
  const { values, set, errors, formError, busy, submit } = useForm({ employeeId: '', role: 'EMPLOYEE', temporaryPassword: '' });

  const save = async (e) => {
    e.preventDefault();
    const ok = await submit((v) => api.post('/users', { employeeId: num(v.employeeId), role: v.role, temporaryPassword: v.temporaryPassword }));
    if (ok) {
      toast('Hesap açıldı; ilk girişte parola değişimi zorunlu');
      onSaved();
      onClose();
    }
  };

  const employeeOptions = (employees.data ?? [])
    .filter((e) => !taken.has(e.employeeId))
    .map((e) => ({ value: e.employeeId, label: `${e.firstName} ${e.lastName} · ${e.email}` }));

  return (
    <Modal open onClose={onClose} title="Kullanıcı hesabı aç"
      description="Hesap aktif açılır; kullanıcı ilk girişte parolasını değiştirmek zorundadır."
      footer={<>
        <Button variant="secondary" onClick={onClose}>Vazgeç</Button>
        <Button type="submit" form="user-form" loading={busy}>Hesabı aç</Button>
      </>}>
      <form id="user-form" onSubmit={save} className="space-y-4" noValidate autoComplete="off">
        {formError && <Alert>{formError}</Alert>}
        <SelectField label="Çalışan" required value={values.employeeId} onChange={set('employeeId')} error={errors.employeeId}
          placeholder="Hesabı olmayan aktif çalışanlar" options={employeeOptions} />
        <SelectField label="Rol" value={values.role} onChange={set('role')} options={ROLE_OPTIONS} />
        <TextField label="Geçici parola" type="password" required autoComplete="new-password" value={values.temporaryPassword}
          onChange={set('temporaryPassword')} error={errors.temporaryPassword}
          hint="En az 8 karakter (en fazla 72 bayt). Kullanıcıya güvenli bir kanaldan iletin." />
      </form>
    </Modal>
  );
}

/** Onay penceresinde gösterilecek açıklama metni. */
function confirmMessage(confirm) {
  if (!confirm) return null;
  const { u, kind, value } = confirm;
  if (kind === 'role') return `${u.firstName} ${u.lastName} kullanıcısının rolü “${ROLE_LABELS[value]}” olacak.`;
  const pending = u.accountStatus === 'PENDING';
  if (value === 'ACTIVE') return pending ? 'Başvuru onaylanacak; kullanıcı giriş yapabilecek.' : 'Hesap yeniden aktifleşecek.';
  return pending ? 'Başvuru reddedilecek (hesap devre dışı).' : 'Kullanıcı giriş yapamayacak; açık oturumu hemen geçersiz olur.';
}

export default function UsersPage() {
  const { user } = useAuth();
  const admin = isAdmin(user);
  const toast = useToast();
  const { data, loading, error, reload } = useApi(() => api.get('/users').then((r) => r.data));
  const [tab, setTab] = useState('all');
  const [q, setQ] = useState('');
  const [role, setRole] = useState();
  const [creating, setCreating] = useState(false);
  const [confirm, setConfirm] = useState(null);   // { u, kind: 'role' | 'status', value }

  const pending = (data ?? []).filter((u) => u.accountStatus === 'PENDING');
  const filtered = (data ?? []).filter((u) => (tab === 'pending' ? u.accountStatus === 'PENDING' : true)
    && (!role || u.role === role)
    && (!q || lower(`${u.firstName} ${u.lastName} ${u.email}`).includes(lower(q))));
  const pg = useLocalPage(filtered);

  // Onaylanan rol veya durum değişikliğini uygular. "Son aktif ADMIN" korumasını backend yapar.
  const run = async () => {
    const { u, kind, value } = confirm;
    try {
      if (kind === 'role') await api.patch(`/users/${u.userId}/role`, { role: value });
      else await api.patch(`/users/${u.userId}/status`, { status: value });
      toast('Hesap güncellendi');
      reload();
    } catch (e) {
      toast(errorMessage(e), 'error');
    } finally {
      setConfirm(null);
    }
  };

  const ask = (u, kind, value) => setConfirm({ u, kind, value });
  const isSelf = (u) => u.userId === user.userId;

  const columns = [
    { key: 'name', header: 'Kullanıcı', render: (u) => (
      <span className="flex items-center gap-3"><Avatar text={initials(u)} size="sm" />
        <span>
          <span className="block font-medium text-slate-900">{u.firstName} {u.lastName}{isSelf(u) ? ' (siz)' : ''}</span>
          <span className="block text-xs text-slate-500">{u.email}</span>
        </span>
      </span>) },
    // Rol: Admin başkasının aktif/pasif hesabında açılır listeden değiştirir; diğer durumlarda yalnızca rozet.
    { key: 'role', header: 'Rol', render: (u) => (admin && !isSelf(u) && u.accountStatus !== 'PENDING'
      ? <FilterSelect value={u.role} placeholder="—" options={ROLE_OPTIONS} onChange={(v) => v && v !== u.role && ask(u, 'role', v)} />
      : <StatusBadge dict={ROLE_TONE} value={u.role} />) },
    { key: 'accountStatus', header: 'Hesap', render: (u) => <StatusBadge dict={ACCOUNT} value={u.accountStatus} /> },
    { key: 'lastLoginAt', header: 'Son giriş', render: (u) => formatDateTime(u.lastLoginAt) },
    admin && { key: 'actions', header: '', className: 'text-right', render: (u) => (isSelf(u) ? null : (
      <span className="inline-flex gap-1">
        {u.accountStatus === 'PENDING' && <>
          <Button size="sm" onClick={() => ask(u, 'status', 'ACTIVE')}><Check className="h-3.5 w-3.5" /> Onayla</Button>
          <Button size="sm" variant="secondary" onClick={() => ask(u, 'status', 'DISABLED')}><X className="h-3.5 w-3.5" /> Reddet</Button>
        </>}
        {u.accountStatus === 'ACTIVE' && <Button size="sm" variant="ghost" onClick={() => ask(u, 'status', 'DISABLED')}>Devre dışı bırak</Button>}
        {u.accountStatus === 'DISABLED' && <Button size="sm" variant="ghost" onClick={() => ask(u, 'status', 'ACTIVE')}>Aktifleştir</Button>}
      </span>)) },
  ].filter(Boolean);

  return (
    <>
      <PageHeader title="Kullanıcılar" description="Hesaplar, roller ve başvuru onayları. Tüm değişiklikler denetim kaydına yazılır."
        actions={admin && <Button onClick={() => setCreating(true)}><UserPlus className="h-4 w-4" /> Hesap aç</Button>} />
      <Tabs className="mb-4" value={tab} onChange={setTab}
        tabs={[{ key: 'all', label: 'Tüm hesaplar', count: data?.length }, { key: 'pending', label: 'Onay bekleyen', count: pending.length }]} />
      {error ? <ErrorState message={error} onRetry={reload} /> : (
        <DataGrid caption="Kullanıcılar" columns={columns} rows={pg.rows} loading={loading} rowKey={(u) => u.userId}
          toolbar={<>
            <SearchInput value={q} onChange={setQ} placeholder="Ad veya e-posta…" className="w-full sm:w-72" />
            <FilterSelect value={role} onChange={setRole} placeholder="Tüm roller" options={ROLE_OPTIONS} />
          </>}
          empty={<EmptyState icon={Users} title={tab === 'pending' ? 'Onay bekleyen başvuru yok' : 'Kullanıcı yok'} />}
          footer={<Pagination {...pg.pagination} />} />
      )}
      {creating && <NewUserModal users={data ?? []} onClose={() => setCreating(false)} onSaved={reload} />}
      <ConfirmDialog open={Boolean(confirm)} onClose={() => setConfirm(null)} onConfirm={run} danger={confirm?.value === 'DISABLED'}
        title={confirm?.kind === 'role' ? 'Rol değiştirilsin mi?' : 'Hesap durumu değiştirilsin mi?'} message={confirmMessage(confirm)} />
    </>
  );
}
