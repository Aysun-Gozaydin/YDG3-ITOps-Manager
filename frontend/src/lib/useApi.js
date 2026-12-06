// Veri yükleme kancası (useApi) ve tarih biçimlendiricileri (formatDate, formatDateTime, formatRelative).
import { useCallback, useEffect, useState } from 'react';
import { errorMessage } from '../api/client.js';

// Basit veri yükleme kancası: { data, loading, error, reload }.
export default function useApi(loader, deps = []) {
  const [state, setState] = useState({ data: null, loading: true, error: '' });
  // eslint-disable-next-line react-hooks/exhaustive-deps
  const run = useCallback(loader, deps);

  const load = useCallback(() => {
    let cancelled = false;
    setState((s) => ({ ...s, loading: true, error: '' }));
    run()
      .then((data) => !cancelled && setState({ data, loading: false, error: '' }))
      .catch((err) => !cancelled && setState({ data: null, loading: false, error: errorMessage(err, 'Veriler yüklenemedi.') }));
    return () => { cancelled = true; };
  }, [run]);

  useEffect(() => load(), [load]);
  return { ...state, reload: load };
}

export const formatDate = (value) =>
  value ? new Intl.DateTimeFormat('tr-TR', { day: '2-digit', month: 'short', year: 'numeric' }).format(new Date(value)) : '—';

export const formatDateTime = (value) =>
  value ? new Intl.DateTimeFormat('tr-TR', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value)) : '—';

/** "5 dk önce", "3 sa önce", "12 gün önce" gibi göreli zaman (talep yaşı için). */
export const formatRelative = (value) => {
  if (!value) return '—';
  const minutes = Math.max(0, Math.round((Date.now() - new Date(value).getTime()) / 60000));
  if (minutes < 60) return `${minutes} dk önce`;
  const hours = Math.round(minutes / 60);
  if (hours < 48) return `${hours} sa önce`;
  const days = Math.round(hours / 24);
  return days < 60 ? `${days} gün önce` : `${Math.round(days / 30)} ay önce`;
};
