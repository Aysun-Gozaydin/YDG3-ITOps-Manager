// Profilim sayfası: kullanıcının kendi bilgileri; yalnızca telefonunu değiştirebilir.
import { Briefcase, Building2, CalendarClock, Mail, Phone, ShieldCheck } from 'lucide-react';
import api from '../api/client.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { initials, ROLE_LABELS } from '../lib/roles.js';
import useApi, { formatDate, formatDateTime } from '../lib/useApi.js';
import { Avatar, Badge, Card, CardHeader, PageHeader, Skeleton } from '../components/ui/index.jsx';

const STATUS = { ACTIVE: ['Aktif', 'success'], PENDING: ['Onay bekliyor', 'neutral'], DISABLED: ['Devre dışı', 'muted'] };

export default function ProfilePage() {
  const { user } = useAuth();
  // Departman adı /auth/me'de yok; çalışan kendi kaydını okuyabilir (GET /employees/{kendi id}).
  const { data: emp, loading } = useApi(() => api.get(`/employees/${user.employeeId}`).then((r) => r.data), [user.employeeId]);
  const [statusLabel, statusTone] = STATUS[user.accountStatus] ?? [user.accountStatus, 'neutral'];

  const rows = [
    { icon: Mail, label: 'E-posta', value: user.email },
    { icon: Phone, label: 'Telefon', value: user.phone || '—' },
    { icon: Briefcase, label: 'Unvan', value: user.jobTitle || '—' },
    { icon: Building2, label: 'Departman', value: emp?.departmentName ?? '—', pending: loading },
    { icon: CalendarClock, label: 'İşe giriş', value: formatDate(emp?.hireDate), pending: loading },
    { icon: ShieldCheck, label: 'Son giriş', value: formatDateTime(user.lastLoginAt) },
  ];

  return (
    <>
      <PageHeader title="Profilim" description="Hesap ve çalışan bilgileriniz" />
      <Card className="max-w-3xl overflow-hidden">
        <div className="h-24 bg-gradient-to-r from-brand-600 to-brand-400" aria-hidden="true" />
        <div className="px-5 pb-6 sm:px-6">
          <div className="-mt-7 flex flex-wrap items-start gap-4">
            <Avatar text={initials(user)} size="lg" />
            <div className="pt-9">
              <p className="text-lg font-semibold text-slate-900">{user.firstName} {user.lastName}</p>
              <div className="mt-1 flex flex-wrap gap-2">
                <Badge tone="brand">{ROLE_LABELS[user.role] ?? user.role}</Badge>
                <Badge tone={statusTone}>{statusLabel}</Badge>
              </div>
            </div>
          </div>
        </div>
        <CardHeader title="Bilgiler" />
        <dl className="grid gap-x-6 sm:grid-cols-2">
          {rows.map(({ icon: Icon, label, value, pending }) => (
            <div key={label} className="flex items-start gap-3 border-b border-slate-100 px-5 py-4 sm:px-6">
              <Icon className="mt-0.5 h-4 w-4 shrink-0 text-slate-400" aria-hidden="true" />
              <div className="min-w-0">
                <dt className="text-xs font-medium uppercase tracking-wide text-slate-500">{label}</dt>
                <dd className="mt-0.5 truncate text-sm text-slate-900">{pending ? <Skeleton className="mt-1 h-3.5 w-28" /> : value}</dd>
              </div>
            </div>
          ))}
        </dl>
      </Card>
    </>
  );
}
