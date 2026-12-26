// Destek talebi detay çekmecesi: durum düğmeleri, atama, yorumlar ve durum geçmişi.
// Kapatırken / çözerken açıklama zorunludur (DB CHECK ile de korunur).
import { useState } from 'react';
import { Clock, Send } from 'lucide-react';
import api, { errorMessage } from '../../api/client.js';
import { useAuth } from '../../auth/AuthContext.jsx';
import { isStaff } from '../../lib/roles.js';
import useApi, { formatDateTime } from '../../lib/useApi.js';
import { label, options, PRIORITY, TICKET_CATEGORY, TICKET_STATUS, TICKET_TYPE } from '../../lib/labels.js';
import { Alert, Avatar, Badge, Button, cx, Skeleton } from '../ui/index.jsx';
import { DescriptionList, Drawer, FilterSelect, Modal, Section, StatusBadge, TextArea, Timeline, useToast } from '../ui/kit.jsx';
import ErrorState from '../ErrorState.jsx';

// Arayuzde hangi durum düğmelerinin gösterileceği (asıl kural DB trigger'inda: fn_tickets_guard).
const NEXT = {
  OPEN: ['IN_PROGRESS', 'CLOSED'],
  IN_PROGRESS: ['WAITING', 'RESOLVED', 'CLOSED'],
  WAITING: ['IN_PROGRESS', 'CLOSED'],
  RESOLVED: ['CLOSED'],
  CLOSED: [],
};
const ACTION_LABEL = { IN_PROGRESS: 'İşleme al', WAITING: 'Beklemeye al', RESOLVED: 'Çözüldü', CLOSED: 'Kapat' };

export const duration = (minutes) => {
  if (minutes == null) return '—';
  if (minutes < 60) return `${minutes} dk`;
  const h = Math.floor(minutes / 60);
  if (h < 48) return `${h} sa ${minutes % 60} dk`;
  return `${Math.floor(h / 24)} gün ${h % 24} sa`;
};

function NoteModal({ target, onClose, onSubmit }) {
  const [note, setNote] = useState('');
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState('');
  const run = async () => {
    setBusy(true); setError('');
    try { await onSubmit(note); setNote(''); } catch (e) { setError(errorMessage(e)); } finally { setBusy(false); }
  };
  return (
    <Modal open={Boolean(target)} onClose={onClose} size="sm" title={target === 'CLOSED' ? 'Talebi kapat' : 'Çözüldü olarak işaretle'}
      description={target === 'CLOSED' ? 'Kapatılan talep yeniden açılamaz.' : 'Talep sahibine bildirim gider.'}
      footer={<><Button variant="secondary" onClick={onClose}>Vazgeç</Button><Button data-testid="close-confirm" loading={busy} onClick={run}>{target === 'CLOSED' ? 'Kapat' : 'Kaydet'}</Button></>}>
      {error && <div className="mb-3"><Alert>{error}</Alert></div>}
      <TextArea data-testid="close-note" label={target === 'CLOSED' ? 'Kapanış açıklaması' : 'Çözüm açıklaması'} required rows={4} value={note}
        onChange={(e) => setNote(e.target.value)} maxLength={900} hint="Zorunlu alan." />
    </Modal>
  );
}

/** Yorumlar listesi + yeni yorum formu. Kapatılmış talebe yorum yazılamaz (backend de reddeder). */
function CommentsSection({ comments, closed, onSend }) {
  const [comment, setComment] = useState('');
  const [sending, setSending] = useState(false);

  const send = async (e) => {
    e.preventDefault();
    if (!comment.trim()) return;
    setSending(true);
    try {
      await onSend(comment);
      setComment('');
    } finally {
      setSending(false);
    }
  };

  return (
    <Section title={`Yorumlar (${comments.length})`} className="border-t border-slate-100">
      <ul className="space-y-3">
        {comments.length === 0 && <li className="text-sm text-slate-500">Henüz yorum yok.</li>}
        {comments.map((c) => {
          const fromIt = c.authorRole === 'IT_STAFF' || c.authorRole === 'ADMIN';   // BT yorumları farklı renkte
          return (
            <li key={c.commentId} className="flex gap-3">
              <Avatar size="sm" text={c.authorName.split(' ').map((p) => p[0]).join('').slice(0, 2)} />
              <div className={cx('min-w-0 flex-1 rounded-xl px-3 py-2', fromIt ? 'bg-brand-50' : 'bg-slate-100')}>
                <p className="text-xs text-slate-500">
                  <b className="font-medium text-slate-800">{c.authorName}</b>{fromIt && ' · BT'} · {formatDateTime(c.createdAt)}
                </p>
                <p className="mt-0.5 whitespace-pre-wrap text-sm text-slate-800">{c.body}</p>
              </div>
            </li>
          );
        })}
      </ul>
      {!closed && (
        <form onSubmit={send} className="mt-4 flex items-end gap-2">
          <label className="flex-1">
            <span className="sr-only">Yorum</span>
            <textarea rows={2} value={comment} onChange={(e) => setComment(e.target.value)} maxLength={2000} placeholder="Yorum yazın…"
              className="block w-full rounded-lg border border-slate-300 bg-surface px-3 py-2 text-sm shadow-soft focus:border-brand-500 focus:outline-none focus:ring-4 focus:ring-brand-500/15" />
          </label>
          <Button type="submit" loading={sending} disabled={!comment.trim()}><Send className="h-4 w-4" /> Gönder</Button>
        </form>
      )}
    </Section>
  );
}

/** Sağ panel: atama/öncelik/kategori (Admin/BT için düzenlenebilir), bilgiler ve durum geçmişi. */
function TicketSidebar({ data, staff, staffList, onPatch }) {
  const t = data.ticket;
  const closed = t.status === 'CLOSED';
  const resolution = data.resolutionMinutes != null ? duration(data.resolutionMinutes) : `açık · ${t.ageHours} sa`;
  const fieldLabel = (text) => <span className="mb-1 block text-xs font-medium text-slate-500">{text}</span>;

  return (
    <aside className="space-y-1 bg-slate-50/50">
      <Section title="Bilgiler">
        <div className="space-y-3 text-sm">
          {staff ? (
            <>
              <label className="block">{fieldLabel('Atanan BT personeli')}
                <FilterSelect className="w-full" value={t.assignedToId ?? ''} placeholder="Atanmamış" disabled={closed}
                  options={staffList.map((s) => ({ value: s.employeeId, label: `${s.staffName} (${s.activeTickets} aktif)` }))}
                  onChange={(v) => onPatch('assign', { assigneeId: v ? Number(v) : null }, 'Atama güncellendi')} />
              </label>
              <label className="block">{fieldLabel('Öncelik')}
                <FilterSelect className="w-full" value={t.priority} placeholder="—" options={options(PRIORITY)} disabled={closed}
                  onChange={(v) => v && onPatch('', { priority: v }, 'Öncelik güncellendi')} />
              </label>
              <label className="block">{fieldLabel('Kategori')}
                <FilterSelect className="w-full" value={t.category} placeholder="—" options={options(TICKET_CATEGORY)} disabled={closed}
                  onChange={(v) => v && onPatch('', { category: v }, 'Kategori güncellendi')} />
              </label>
            </>
          ) : (
            <DescriptionList cols={1} items={[{ label: 'Atanan', value: t.assigneeName ?? 'Henüz atanmadı' }]} />
          )}
          <DescriptionList cols={1} items={[
            { label: 'Tür', value: label(TICKET_TYPE, t.ticketType) },
            { label: 'Talep eden', value: `${t.requesterName} · ${t.requesterDepartment}` },
            { label: 'Cihaz', value: t.assetTag },
            { label: 'Çözüm süresi', value: <span className="inline-flex items-center gap-1"><Clock className="h-3.5 w-3.5 text-slate-400" />{resolution}</span> },
          ]} />
        </div>
      </Section>
      <Section title="Durum geçmişi" className="border-t border-slate-100">
        <Timeline items={data.history.map((h) => ({
          key: h.historyId,
          tone: TICKET_STATUS[h.newStatus]?.[1] === 'muted' ? 'muted' : 'brand',
          title: h.oldStatus ? `${label(TICKET_STATUS, h.oldStatus)} → ${label(TICKET_STATUS, h.newStatus)}` : 'Talep açıldı',
          meta: `${formatDateTime(h.changedAt)} · ${h.changedByName}`,
        }))} />
      </Section>
    </aside>
  );
}

export default function TicketDrawer({ ticketId, onClose, onChanged }) {
  const { user } = useAuth();
  const staff = isStaff(user);
  const toast = useToast();
  const [version, setVersion] = useState(0);   // her işlemden sonra artar -> talep yeniden yüklenir
  const [noteFor, setNoteFor] = useState(null); // RESOLVED / CLOSED için açıklama penceresi
  const { data, loading, error, reload } = useApi(
    () => (ticketId ? api.get(`/tickets/${ticketId}`).then((r) => r.data) : Promise.resolve(null)), [ticketId, version]);
  const staffList = useApi(
    () => (staff && ticketId ? api.get('/tickets/workload').then((r) => r.data) : Promise.resolve([])), [staff, ticketId]);

  const done = (msg) => { toast(msg); setVersion((v) => v + 1); onChanged?.(); };
  const call = async (fn, msg) => {
    try {
      await fn();
      done(msg);
    } catch (e) {
      toast(errorMessage(e), 'error');
    }
  };
  const setStatus = (status, note) => api.patch(`/tickets/${ticketId}/status`, { status, note });
  // Çözme ve kapatma açıklama ister; diğer geçişler doğrudan uygulanır.
  const onAction = (s) => (s === 'RESOLVED' || s === 'CLOSED' ? setNoteFor(s) : call(() => setStatus(s), `Durum: ${label(TICKET_STATUS, s)}`));
  const patch = (path, body, msg) => call(() => api.patch(`/tickets/${ticketId}${path ? `/${path}` : ''}`, body), msg);
  const sendComment = async (body) => {
    try {
      await api.post(`/tickets/${ticketId}/comments`, { body });
      done('Yorum eklendi');
    } catch (err) {
      toast(errorMessage(err), 'error');
      throw err;   // metin kutusu temizlenmesin
    }
  };

  const t = data?.ticket;
  let body;
  if (error) body = <div className="p-5"><ErrorState message={error} onRetry={reload} /></div>;
  else if (!data || loading) body = <div className="space-y-3 p-5"><Skeleton className="h-6 w-1/2" /><Skeleton className="h-40 w-full" /></div>;
  else {
    body = (
      <div className="grid lg:grid-cols-[1fr_260px]">
        <div className="min-w-0 border-slate-100 lg:border-r">
          {staff && NEXT[t.status].length > 0 && (
            <div className="flex flex-wrap gap-2 border-b border-slate-100 px-5 py-3">
              {NEXT[t.status].map((s) => (
                <Button key={s} data-testid={`ticket-action-${s}`} size="sm" variant={s === 'CLOSED' ? 'secondary' : 'primary'} onClick={() => onAction(s)}>{ACTION_LABEL[s]}</Button>
              ))}
            </div>
          )}
          <Section title="Açıklama">
            <p className="whitespace-pre-wrap text-sm text-slate-700">{data.description || <span className="text-slate-400">Açıklama yok</span>}</p>
            {data.resolutionNote && (
              <div className="mt-4 rounded-xl border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-900">
                <p className="mb-1 text-xs font-semibold uppercase tracking-wide text-emerald-700">Çözüm / kapanış</p>
                <p data-testid="resolution-note" className="whitespace-pre-wrap">{data.resolutionNote}</p>
              </div>
            )}
          </Section>
          <CommentsSection comments={data.comments} closed={t.status === 'CLOSED'} onSend={sendComment} />
        </div>
        <TicketSidebar data={data} staff={staff} staffList={staffList.data ?? []} onPatch={patch} />
      </div>
    );
  }

  return (
    <Drawer open={Boolean(ticketId)} onClose={onClose} width="max-w-3xl"
      title={t ? `#${t.ticketId} · ${t.title}` : 'Talep'}
      subtitle={t && (
        <span className="flex flex-wrap items-center gap-2">
          <StatusBadge dict={TICKET_STATUS} value={t.status} />
          <StatusBadge dict={PRIORITY} value={t.priority} />
          <Badge>{label(TICKET_CATEGORY, t.category)}</Badge>
          <span>{t.requesterName} · {formatDateTime(t.createdAt)}</span>
        </span>
      )}>
      {body}
      <NoteModal target={noteFor} onClose={() => setNoteFor(null)}
        onSubmit={async (note) => { await setStatus(noteFor, note); setNoteFor(null); done(`Durum: ${label(TICKET_STATUS, noteFor)}`); }} />
    </Drawer>
  );
}
