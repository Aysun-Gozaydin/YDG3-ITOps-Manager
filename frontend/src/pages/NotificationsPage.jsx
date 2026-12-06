// Bildirimler sayfası (tüm roller): kullanıcının kendi bildirimleri; okunmamış/tümü, önem ve tür süzgeci.
// Bildirime tıklanınca okundu yapılır ve ilgili sayfaya gidilir. ADMIN zamanlı bildirimleri (garanti/bakım)
// beklemeden üretebilir; normalde her gün 07:00'de Spring zamanlanmış görevi üretir.
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Bell, CheckCheck, RefreshCw } from 'lucide-react';
import api, { errorMessage } from '../api/client.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { isAdmin } from '../lib/roles.js';
import { formatDateTime } from '../lib/useApi.js';
import usePaged from '../lib/usePaged.js';
import { label, NOTIFICATION_TYPE, options, SEVERITY } from '../lib/labels.js';
import { Button, cx, PageHeader } from '../components/ui/index.jsx';
import { DataGrid, EmptyState, FilterSelect, Pagination, StatusBadge, Tabs, useToast } from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';
import { notificationLink } from '../components/layout/NotificationBell.jsx';

const columns = [
  { key: 'severity', header: 'Önem', render: (n) => <StatusBadge dict={SEVERITY} value={n.severity} /> },
  { key: 'title', header: 'Bildirim', className: 'max-w-md', render: (n) => (
    <span className="block max-w-md">
      <span className={cx('block truncate', n.read ? 'text-slate-700' : 'font-semibold text-slate-900')}>{n.title}</span>
      <span className="block truncate text-xs text-slate-500">{n.message}</span>
    </span>) },
  { key: 'type', header: 'Tür', render: (n) => label(NOTIFICATION_TYPE, n.notificationType) },
  { key: 'createdAt', header: 'Tarih', sortKey: 'createdAt', render: (n) => formatDateTime(n.createdAt) },
  { key: 'read', header: '', render: (n) => (n.read
    ? <span className="text-xs text-slate-400">okundu</span>
    : <span className="inline-block h-2 w-2 rounded-full bg-brand-500" aria-label="okunmamış" />) },
];

export default function NotificationsPage() {
  const { user } = useAuth();
  const toast = useToast();
  const navigate = useNavigate();
  const [tab, setTab] = useState('unread');
  const [severity, setSeverity] = useState();
  const [type, setType] = useState();
  const list = usePaged('/notifications', { unread: tab === 'unread' ? true : undefined, severity, type });

  const open = async (n) => {
    if (!n.read) await api.patch(`/notifications/${n.notificationId}/read`).catch(() => {});   // okundu yapılamasa da sayfaya git
    navigate(notificationLink(n));
  };

  const readAll = async () => {
    await api.post('/notifications/read-all');
    toast('Tümü okundu olarak işaretlendi');
    list.reload();
  };

  // fn_generate_due_notifications: aynı bildirim ikinci kez üretilmez (dedup_key), bu yüzden tekrar basmak güvenlidir.
  const generate = async () => {
    try {
      const { data } = await api.post('/notifications/generate');
      toast(`${data.created} yeni bildirim üretildi`);
      list.reload();
    } catch (e) {
      toast(errorMessage(e), 'error');
    }
  };

  return (
    <>
      <PageHeader title="Bildirimler" description="Zimmet, talep, garanti ve bakım bildirimleri"
        actions={<>
          {isAdmin(user) && <Button variant="secondary" onClick={generate}><RefreshCw className="h-4 w-4" /> Zamanlı bildirimleri şimdi üret</Button>}
          <Button variant="secondary" onClick={readAll}><CheckCheck className="h-4 w-4" /> Tümünü okundu yap</Button>
        </>} />
      <Tabs className="mb-4" value={tab} onChange={setTab} tabs={[{ key: 'unread', label: 'Okunmamış' }, { key: 'all', label: 'Tümü' }]} />
      {list.error ? <ErrorState message={list.error} onRetry={list.reload} /> : (
        <DataGrid caption="Bildirimler" columns={columns} rows={list.rows} loading={list.loading} rowKey={(n) => n.notificationId}
          sort={list.sort} onSort={list.setSort} onRowClick={open}
          toolbar={<>
            <FilterSelect value={severity} onChange={setSeverity} placeholder="Tüm önem seviyeleri" options={options(SEVERITY)} />
            <FilterSelect value={type} onChange={setType} placeholder="Tüm türler" options={options(NOTIFICATION_TYPE)} />
          </>}
          empty={<EmptyState icon={Bell} title={tab === 'unread' ? 'Okunmamış bildirim yok' : 'Bildirim yok'} />}
          footer={list.pagination && <Pagination {...list.pagination} />} />
      )}
    </>
  );
}
