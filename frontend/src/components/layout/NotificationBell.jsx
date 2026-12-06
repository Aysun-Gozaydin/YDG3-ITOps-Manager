// Üst çubuktaki bildirim zili: okunmamış sayısı ve son bildirimler; bildirimden ilgili sayfaya bağlantı.
import { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useLocation, useNavigate } from 'react-router-dom';
import { Bell, CheckCheck } from 'lucide-react';
import api from '../../api/client.js';
import { formatDateTime } from '../../lib/useApi.js';
import { cx } from '../ui/index.jsx';

const DOT = { INFO: 'bg-sky-500', WARNING: 'bg-amber-500', CRITICAL: 'bg-red-500' };

/** Bildirimin ilgili sayfaya bağlantısı. */
export function notificationLink(n) {
  if (n.ticketId) return `/tickets?id=${n.ticketId}`;
  if (n.notificationType === 'ASSET_ASSIGNED') return '/my/assignments';
  if (n.maintenanceId) return '/maintenance';
  if (n.assetId) return `/assets/${n.assetId}`;
  return '/notifications';
}

/** Üst çubuk bildirim zili: okunmamış rozeti + son 8 bildirim. 60 sn'de bir sayı yenilenir. */
export default function NotificationBell() {
  const [open, setOpen] = useState(false);
  const [count, setCount] = useState(0);
  const [items, setItems] = useState(null);
  const ref = useRef(null);
  const navigate = useNavigate();
  const location = useLocation();

  const refreshCount = useCallback(() => {
    api.get('/notifications/unread-count').then((r) => setCount(r.data.unread)).catch(() => {});
  }, []);
  useEffect(() => {
    refreshCount();
    const t = setInterval(refreshCount, 60000);
    return () => clearInterval(t);
  }, [refreshCount, location.pathname]);

  useEffect(() => {
    if (!open) return undefined;
    api.get('/notifications', { params: { size: 8 } }).then((r) => setItems(r.data.content)).catch(() => setItems([]));
    const onClick = (e) => ref.current && !ref.current.contains(e.target) && setOpen(false);
    const onKey = (e) => e.key === 'Escape' && setOpen(false);
    document.addEventListener('mousedown', onClick);
    document.addEventListener('keydown', onKey);
    return () => { document.removeEventListener('mousedown', onClick); document.removeEventListener('keydown', onKey); };
  }, [open]);

  const openItem = async (n) => {
    if (!n.read) {
      const { data } = await api.patch(`/notifications/${n.notificationId}/read`).catch(() => ({ data: { unread: count } }));
      setCount(data.unread);
    }
    setOpen(false);
    navigate(notificationLink(n));
  };
  const readAll = async () => {
    await api.post('/notifications/read-all').catch(() => {});
    setCount(0);
    setItems((l) => l?.map((n) => ({ ...n, read: true })));
  };

  return (
    <div ref={ref} className="relative">
      <button onClick={() => setOpen((o) => !o)} aria-haspopup="menu" aria-expanded={open}
        aria-label={count ? `Bildirimler, ${count} okunmamış` : 'Bildirimler'}
        className="relative rounded-lg p-2 text-slate-600 hover:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-500">
        <Bell className="h-5 w-5" />
        {count > 0 && (
          <span className="absolute -right-0.5 -top-0.5 grid h-[18px] min-w-[18px] place-items-center rounded-full bg-red-500 px-1 text-[10px] font-semibold text-white ring-2 ring-white">
            {count > 99 ? '99+' : count}
          </span>
        )}
      </button>
      {open && (
        <div role="menu" className="absolute right-0 mt-2 w-[22rem] max-w-[calc(100vw-2rem)] overflow-hidden rounded-xl border border-slate-200 bg-surface shadow-raised">
          <div className="flex items-center justify-between border-b border-slate-100 px-4 py-3">
            <p className="text-sm font-semibold text-slate-900">Bildirimler</p>
            {count > 0 && (
              <button onClick={readAll} className="flex items-center gap-1 text-xs font-medium text-brand-600 hover:text-brand-700">
                <CheckCheck className="h-3.5 w-3.5" /> Tümünü okundu yap
              </button>
            )}
          </div>
          <ul className="max-h-96 divide-y divide-slate-100 overflow-y-auto">
            {items === null && <li className="px-4 py-6 text-center text-sm text-slate-500">Yükleniyor…</li>}
            {items?.length === 0 && <li className="px-4 py-6 text-center text-sm text-slate-500">Bildirim yok</li>}
            {items?.map((n) => (
              <li key={n.notificationId}>
                <button role="menuitem" onClick={() => openItem(n)} className={cx('flex w-full gap-3 px-4 py-3 text-left hover:bg-slate-50', !n.read && 'bg-brand-50/40')}>
                  <span className={cx('mt-1.5 h-2 w-2 shrink-0 rounded-full', DOT[n.severity])} aria-hidden="true" />
                  <span className="min-w-0">
                    <span className={cx('block text-sm', n.read ? 'text-slate-700' : 'font-semibold text-slate-900')}>{n.title}</span>
                    {n.message && <span className="line-clamp-2 block text-xs text-slate-500">{n.message}</span>}
                    <span className="mt-0.5 block text-[11px] text-slate-400">{formatDateTime(n.createdAt)}</span>
                  </span>
                </button>
              </li>
            ))}
          </ul>
          <Link to="/notifications" onClick={() => setOpen(false)} className="block border-t border-slate-100 px-4 py-2.5 text-center text-sm font-medium text-brand-600 hover:bg-slate-50">
            Tüm bildirimler
          </Link>
        </div>
      )}
    </div>
  );
}
