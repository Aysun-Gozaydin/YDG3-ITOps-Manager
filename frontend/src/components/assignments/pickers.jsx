// Aranabilir seçiciler: aktif çalışan seçici ve zimmetlenebilir (AVAILABLE, ortak olmayan) cihaz seçici.
import { useMemo, useState } from 'react';
import { Check } from 'lucide-react';
import api from '../../api/client.js';
import useApi from '../../lib/useApi.js';
import { cx } from '../ui/index.jsx';
import { SearchInput, useDebounced } from '../ui/kit.jsx';

/** Aranabilir seçim listesi: items [{id, title, subtitle}] */
function PickList({ items, value, onChange, loading, empty, placeholder, query, setQuery }) {
  return (
    <div>
      <SearchInput value={query} onChange={setQuery} placeholder={placeholder} />
      <ul role="listbox" className="mt-2 max-h-64 divide-y divide-slate-100 overflow-y-auto rounded-xl border border-slate-200">
        {loading && <li className="px-4 py-3 text-sm text-slate-500">Yükleniyor…</li>}
        {!loading && items.length === 0 && <li className="px-4 py-3 text-sm text-slate-500">{empty}</li>}
        {items.map((i) => (
          <li key={i.id} role="option" aria-selected={value === i.id}>
            <button type="button" onClick={() => onChange(i.id, i)}
              className={cx('flex w-full items-center justify-between gap-3 px-4 py-2.5 text-left text-sm hover:bg-slate-50',
                value === i.id && 'bg-brand-50')}>
              <span className="min-w-0">
                <span className="block truncate font-medium text-slate-900">{i.title}</span>
                {i.subtitle && <span className="block truncate text-xs text-slate-500">{i.subtitle}</span>}
              </span>
              {value === i.id && <Check className="h-4 w-4 shrink-0 text-brand-600" />}
            </button>
          </li>
        ))}
      </ul>
    </div>
  );
}

/** Aktif çalışan seçici (exclude: hariç tutulacak çalışan id). */
export function EmployeePicker({ value, onChange, exclude }) {
  const [query, setQuery] = useState('');
  const { data, loading } = useApi(() => api.get('/employees', { params: { active: true } }).then((r) => r.data), []);
  const items = useMemo(() => {
    const q = query.trim().toLocaleLowerCase('tr-TR');
    return (data ?? [])
      .filter((e) => e.employeeId !== exclude)
      .filter((e) => !q || `${e.firstName} ${e.lastName} ${e.email} ${e.departmentName}`.toLocaleLowerCase('tr-TR').includes(q))
      .slice(0, 50)
      .map((e) => ({ id: e.employeeId, title: `${e.firstName} ${e.lastName}`, subtitle: `${e.departmentName} · ${e.email}` }));
  }, [data, query, exclude]);
  return <PickList items={items} value={value} onChange={onChange} loading={loading} query={query} setQuery={setQuery}
    placeholder="Çalışan ara (ad, e-posta, departman)…" empty="Eşleşen aktif çalışan yok" />;
}

/** Zimmetlenebilir cihaz seçici: yalnızca AVAILABLE ve ortak olmayan cihazlar. */
export function AvailableAssetPicker({ value, onChange }) {
  const [query, setQuery] = useState('');
  const q = useDebounced(query);
  const { data, loading } = useApi(() => api.get('/assets', { params: { status: 'AVAILABLE', q: q || undefined, size: 50 } })
    .then((r) => r.data.content.filter((a) => !a.departmentId)), [q]);
  const items = (data ?? []).map((a) => ({ id: a.assetId, title: `${a.assetTag} · ${a.brand} ${a.model}`, subtitle: `${a.categoryName}${a.location ? ` · ${a.location}` : ''}` }));
  return <PickList items={items} value={value} onChange={onChange} loading={loading} query={query} setQuery={setQuery}
    placeholder="Cihaz ara (etiket, marka, model)…" empty="Zimmetlenebilir cihaz yok" />;
}
