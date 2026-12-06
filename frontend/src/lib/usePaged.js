// Sunucu taraflı sayfalı liste kancası: sayfa, sıralama ve süzgeçleri backend'e gönderir.
import { useCallback, useEffect, useState } from 'react';
import api, { errorMessage } from '../api/client.js';

/**
 * Sunucu taraflı sayfalı liste: GET url?params&page&size&sort -> PageResponse.
 * Boş/undefined parametreler gönderilmez. params değişince sayfa 0'a döner.
 */
export default function usePaged(url, params = {}, { size = 20, sort: initialSort } = {}) {
  const [page, setPage] = useState(0);
  const [sort, setSort] = useState(initialSort);
  const [state, setState] = useState({ data: null, loading: true, error: '' });
  const [tick, setTick] = useState(0);
  const key = JSON.stringify(params);

  useEffect(() => setPage(0), [key]);

  useEffect(() => {
    let cancelled = false;
    const clean = Object.fromEntries(Object.entries(JSON.parse(key)).filter(([, v]) => v !== undefined && v !== null && v !== ''));
    setState((s) => ({ ...s, loading: true, error: '' }));
    api.get(url, { params: { ...clean, page, size, sort } })
      .then((r) => !cancelled && setState({ data: r.data, loading: false, error: '' }))
      .catch((e) => !cancelled && setState({ data: null, loading: false, error: errorMessage(e, 'Veriler yüklenemedi.') }));
    return () => { cancelled = true; };
  }, [url, key, page, size, sort, tick]);

  const reload = useCallback(() => setTick((t) => t + 1), []);
  const d = state.data;
  return {
    rows: d?.content ?? [],
    loading: state.loading,
    error: state.error,
    reload,
    sort,
    setSort,
    pagination: d ? { page: d.page, totalPages: d.totalPages, totalElements: d.totalElements, size: d.size, onPage: setPage } : null,
  };
}
