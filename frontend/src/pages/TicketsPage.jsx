// Destek talepleri sayfası: sekmeler (bana atanan / açık / atanmamış / tümü), süzgeçler ve talep çekmecesi.
// Çalışan yalnızca kendi taleplerini görür (backend süzer).
import { useState } from 'react';
import { useSearchParams } from 'react-router-dom';
import { LifeBuoy, Plus } from 'lucide-react';
import { useAuth } from '../auth/AuthContext.jsx';
import { isStaff } from '../lib/roles.js';
import api from '../api/client.js';
import useApi, { formatDateTime, formatRelative } from '../lib/useApi.js';
import usePaged from '../lib/usePaged.js';
import { label, options, PRIORITY, TICKET_CATEGORY, TICKET_STATUS } from '../lib/labels.js';
import { Button, PageHeader } from '../components/ui/index.jsx';
import { DataGrid, EmptyState, FilterSelect, Pagination, SearchInput, StatusBadge, Tabs, useDebounced } from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';
import TicketDrawer from '../components/tickets/TicketDrawer.jsx';
import NewTicketModal from '../components/tickets/NewTicketModal.jsx';

export default function TicketsPage() {
  const { user } = useAuth();
  const staff = isStaff(user);
  const [params, setParams] = useSearchParams();
  const [tab, setTab] = useState(staff ? (user.role === 'IT_STAFF' ? 'mine' : 'open') : 'all');
  const [q, setQ] = useState('');
  const query = useDebounced(q);
  const [status, setStatus] = useState();
  const [priority, setPriority] = useState();
  const [category, setCategory] = useState();
  const [creating, setCreating] = useState(false);
  const selected = params.get('id') ? Number(params.get('id')) : null;
  const open = (id) => { const p = new URLSearchParams(params); if (id) p.set('id', id); else p.delete('id'); setParams(p, { replace: true }); };

  const filter = {
    q: query, status, priority, category,
    open: tab === 'open' || tab === 'mine' || tab === 'unassigned' ? true : undefined,
    mine: tab === 'mine' ? true : undefined,
    unassigned: tab === 'unassigned' ? true : undefined,
  };
  const list = usePaged('/tickets', filter);
  // Sekmelerdeki sayılar (yalnızca Admin/BT; özet backend'deki /reports/overview ucundan gelir)
  const summary = useApi(() => (staff ? api.get('/reports/overview').then((r) => r.data.summary) : Promise.resolve(null)), [staff]);

  const columns = [
    { key: 'ticketId', header: '#', sortKey: 'ticketId', render: (t) => <span className="font-mono text-xs text-slate-500">#{t.ticketId}</span> },
    { key: 'title', header: 'Talep', sortKey: 'title', className: 'max-w-xs', render: (t) => (
      <span className="block max-w-xs truncate"><span className="font-medium text-slate-900">{t.title}</span>
        <span className="block truncate text-xs text-slate-500">{label(TICKET_CATEGORY, t.category)}{t.assetTag ? ` · ${t.assetTag}` : ''}</span></span>) },
    { key: 'priority', header: 'Öncelik', sortKey: 'priority', render: (t) => <StatusBadge dict={PRIORITY} value={t.priority} /> },
    { key: 'status', header: 'Durum', sortKey: 'status', render: (t) => <StatusBadge dict={TICKET_STATUS} value={t.status} /> },
    staff && { key: 'requesterName', header: 'Talep eden', render: (t) => <span><span className="block">{t.requesterName}</span><span className="text-xs text-slate-500">{t.requesterDepartment}</span></span> },
    { key: 'assigneeName', header: 'Atanan', render: (t) => t.assigneeName ?? <span className="text-slate-400">Atanmamış</span> },
    { key: 'createdAt', header: 'Açılış', sortKey: 'createdAt', render: (t) => (
      <span><span className="block">{formatDateTime(t.createdAt)}</span>
        <span className="text-xs text-slate-500">{formatRelative(t.createdAt)}</span></span>) },
  ].filter(Boolean);

  const tabs = staff
    ? [user.role === 'IT_STAFF' && { key: 'mine', label: 'Bana atanan' },
      { key: 'open', label: 'Açık talepler', count: summary.data?.openTickets },
      { key: 'unassigned', label: 'Atanmamış', count: summary.data?.unassignedTickets },
      { key: 'all', label: 'Tümü' }].filter(Boolean)
    : [{ key: 'all', label: 'Tüm taleplerim' }, { key: 'open', label: 'Açık' }];

  return (
    <>
      <PageHeader title={staff ? 'Destek talepleri' : 'Taleplerim'}
        description={staff ? 'Kurum genelindeki talepler, atama ve çözüm takibi' : 'Açtığınız talepler ve durumları'}
        actions={<Button data-testid="new-ticket" onClick={() => setCreating(true)}><Plus className="h-4 w-4" /> Yeni talep</Button>} />
      <Tabs className="mb-4" value={tab} onChange={setTab} tabs={tabs} />
      {list.error ? <ErrorState message={list.error} onRetry={list.reload} /> : (
        <DataGrid caption="Talepler" columns={columns} rows={list.rows} loading={list.loading} rowKey={(t) => t.ticketId}
          sort={list.sort} onSort={list.setSort} onRowClick={(t) => open(t.ticketId)}
          toolbar={<>
            <SearchInput testId="ticket-search" value={q} onChange={setQ} placeholder={staff ? 'Başlık, #no, kişi, cihaz…' : 'Başlık veya #no…'} className="w-full sm:w-72" />
            <FilterSelect value={status} onChange={setStatus} placeholder="Tüm durumlar" options={options(TICKET_STATUS)} />
            <FilterSelect value={priority} onChange={setPriority} placeholder="Tüm öncelikler" options={options(PRIORITY)} />
            <FilterSelect value={category} onChange={setCategory} placeholder="Tüm kategoriler" options={options(TICKET_CATEGORY)} />
          </>}
          empty={<EmptyState icon={LifeBuoy} title="Talep bulunamadı" message={staff ? undefined : 'Bir sorun yaşıyorsanız yeni talep oluşturun.'} />}
          footer={list.pagination && <Pagination {...list.pagination} />} />
      )}
      <TicketDrawer ticketId={selected} onClose={() => open(null)} onChanged={list.reload} />
      <NewTicketModal open={creating} onClose={() => setCreating(false)} onCreated={(t) => { list.reload(); open(t.ticketId); }} />
    </>
  );
}
