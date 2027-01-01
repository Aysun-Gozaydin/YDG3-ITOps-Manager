// Veri gösterim bileşenleri: durum rozeti, boş durum, sekmeler, sayfalama, veri tablosu (DataGrid),
// tanım listesi, zaman çizelgesi ve bölüm başlığı.
import {
  ArrowDown, ArrowUp, ArrowUpDown, ChevronLeft, ChevronRight, Inbox,
} from 'lucide-react';
import { Badge, Card, cx, Skeleton } from './index.jsx';
import { label } from '../../lib/labels.js';

/** dict: labels.js sözlüğü ({KEY: [etiket, ton]}). */
export function StatusBadge({ dict, value, className }) {
  if (!value) return <span className="text-slate-400">—</span>;
  const v = dict[value];
  const t = Array.isArray(v) ? v[1] : 'neutral';
  return (
    <Badge tone={t} className={className}>
      <span className={cx('mr-1.5 h-1.5 w-1.5 rounded-full', dotClass[t])} aria-hidden="true" />
      {label(dict, value)}
    </Badge>
  );
}
const dotClass = {
  neutral: 'bg-slate-400', brand: 'bg-brand-500', success: 'bg-emerald-500', warning: 'bg-amber-500',
  danger: 'bg-red-500', info: 'bg-sky-500', muted: 'bg-slate-300',
};

export function EmptyState({ icon: Icon = Inbox, title = 'Kayıt yok', message, action }) {
  return (
    <div className="flex flex-col items-center px-6 py-12 text-center">
      <span className="grid h-12 w-12 place-items-center rounded-full bg-slate-100 text-slate-400">
        <Icon className="h-6 w-6" aria-hidden="true" />
      </span>
      <p className="mt-3 text-sm font-medium text-slate-900">{title}</p>
      {message && <p className="mt-1 max-w-sm text-sm text-slate-500">{message}</p>}
      {action && <div className="mt-4">{action}</div>}
    </div>
  );
}

/** tabs: [{key, label, count?}] */
export function Tabs({ tabs, value, onChange, className }) {
  return (
    <div role="tablist" className={cx('flex gap-1 overflow-x-auto overflow-y-hidden border-b border-slate-200', className)}>
      {tabs.map((t) => (
        <button key={t.key} role="tab" data-testid={`tab-${t.key}`} aria-selected={value === t.key} onClick={() => onChange(t.key)}
          className={cx('-mb-px whitespace-nowrap border-b-2 px-3 py-2.5 text-sm font-medium transition-colors',
            value === t.key ? 'border-brand-600 text-brand-700' : 'border-transparent text-slate-500 hover:text-slate-800')}>
          {t.label}
          {t.count != null && <span className="ml-1.5 rounded-full bg-slate-100 px-1.5 py-0.5 text-xs text-slate-600">{t.count}</span>}
        </button>
      ))}
    </div>
  );
}

export function Pagination({ page, totalPages, totalElements, size, onPage }) {
  if (!totalElements) return null;
  const from = page * size + 1;
  const to = Math.min((page + 1) * size, totalElements);
  return (
    <div className="flex flex-wrap items-center justify-between gap-3 border-t border-slate-100 px-4 py-3 text-sm text-slate-500">
      <span>{totalElements} kayıttan {from}–{to}</span>
      <div className="flex items-center gap-1">
        <button onClick={() => onPage(page - 1)} disabled={page === 0} aria-label="Önceki sayfa"
          className="rounded-lg p-1.5 hover:bg-slate-100 disabled:opacity-40"><ChevronLeft className="h-4 w-4" /></button>
        <span className="px-2 text-slate-700">{page + 1} / {Math.max(totalPages, 1)}</span>
        <button onClick={() => onPage(page + 1)} disabled={page + 1 >= totalPages} aria-label="Sonraki sayfa"
          className="rounded-lg p-1.5 hover:bg-slate-100 disabled:opacity-40"><ChevronRight className="h-4 w-4" /></button>
      </div>
    </div>
  );
}

/**
 * Veri tablosu. columns: [{key, header, render?, sortKey?, className?}]
 * Sunucu taraflı sıralama: sort = "alan,asc|desc", onSort(yeniSort). onRowClick satırı tıklanabilir yapar.
 */
export function DataGrid({ columns, rows, loading, rowKey, onRowClick, sort, onSort, empty, toolbar, footer, caption }) {
  const [sortField, sortDir] = (sort ?? '').split(',');
  const toggle = (key) => onSort?.(sortField === key && sortDir === 'asc' ? `${key},desc` : `${key},asc`);
  return (
    <Card className="overflow-hidden">
      {toolbar && <div className="flex flex-wrap items-center gap-2 border-b border-slate-100 px-4 py-3">{toolbar}</div>}
      <div className="overflow-x-auto">
        <table className="min-w-full text-left text-sm">
          {caption && <caption className="sr-only">{caption}</caption>}
          <thead className="bg-slate-50/80 text-xs font-semibold uppercase tracking-wide text-slate-500">
            <tr>
              {columns.map((c) => (
                <th key={c.key} scope="col" className={cx('whitespace-nowrap px-4 py-3', c.className)}
                  aria-sort={c.sortKey && sortField === c.sortKey ? (sortDir === 'asc' ? 'ascending' : 'descending') : undefined}>
                  {c.sortKey && onSort ? (
                    <button onClick={() => toggle(c.sortKey)} className="inline-flex items-center gap-1 uppercase hover:text-slate-800">
                      {c.header}
                      {sortField === c.sortKey ? (sortDir === 'asc' ? <ArrowUp className="h-3 w-3" /> : <ArrowDown className="h-3 w-3" />)
                        : <ArrowUpDown className="h-3 w-3 opacity-40" />}
                    </button>
                  ) : c.header}
                </th>
              ))}
            </tr>
          </thead>
          <tbody className="divide-y divide-slate-100">
            {loading && !rows?.length
              ? [1, 2, 3, 4, 5, 6].map((i) => (
                <tr key={i}>{columns.map((c) => <td key={c.key} className="px-4 py-3.5"><Skeleton className="h-3.5 w-24" /></td>)}</tr>
              ))
              : !rows?.length
                ? <tr><td colSpan={columns.length}>{empty ?? <EmptyState />}</td></tr>
                : rows.map((r) => (
                  <tr key={rowKey(r)} onClick={onRowClick ? () => onRowClick(r) : undefined}
                    tabIndex={onRowClick ? 0 : undefined}
                    onKeyDown={onRowClick ? (e) => e.key === 'Enter' && onRowClick(r) : undefined}
                    className={cx('transition-colors', onRowClick && 'cursor-pointer hover:bg-brand-50/40 focus:bg-brand-50/60 focus:outline-none',
                      loading && 'opacity-60')}>
                    {columns.map((c) => (
                      <td key={c.key} className={cx('whitespace-nowrap px-4 py-3 text-slate-700', c.className)}>
                        {c.render ? c.render(r) : r[c.key] ?? '—'}
                      </td>
                    ))}
                  </tr>
                ))}
          </tbody>
        </table>
      </div>
      {footer}
    </Card>
  );
}

/** Detay listesi: items [{label, value}] */
export function DescriptionList({ items, cols = 2 }) {
  return (
    <dl className={cx('grid gap-x-6 gap-y-4', { 1: '', 2: 'sm:grid-cols-2', 3: 'sm:grid-cols-3' }[cols])}>
      {items.filter(Boolean).map((i) => (
        <div key={i.label} className="min-w-0">
          <dt className="text-xs font-medium uppercase tracking-wide text-slate-500">{i.label}</dt>
          <dd className="mt-1 break-words text-sm text-slate-900">{i.value ?? '—'}</dd>
        </div>
      ))}
    </dl>
  );
}

/** Dikey zaman çizelgesi: items [{key, title, meta, body?, tone?}] */
export function Timeline({ items, empty = 'Kayıt yok' }) {
  if (!items?.length) return <p className="py-6 text-center text-sm text-slate-500">{empty}</p>;
  const dot = { brand: 'bg-brand-500', success: 'bg-emerald-500', warning: 'bg-amber-500', danger: 'bg-red-500', muted: 'bg-slate-300', info: 'bg-sky-500' };
  return (
    <ol className="relative ml-2 border-l border-slate-200">
      {items.map((i) => (
        <li key={i.key} className="mb-5 ml-5 last:mb-0">
          <span className={cx('absolute -left-[5px] mt-1.5 h-2.5 w-2.5 rounded-full ring-4 ring-surface', dot[i.tone ?? 'brand'])} />
          <p className="text-sm font-medium text-slate-900">{i.title}</p>
          <p className="text-xs text-slate-500">{i.meta}</p>
          {i.body && <div className="mt-1 text-sm text-slate-600">{i.body}</div>}
        </li>
      ))}
    </ol>
  );
}

export function Section({ title, action, children, className }) {
  return (
    <section className={cx('px-5 py-4', className)}>
      {(title || action) && (
        <div className="mb-3 flex items-center justify-between gap-2">
          <h3 className="text-sm font-semibold text-slate-900">{title}</h3>
          {action}
        </div>
      )}
      {children}
    </section>
  );
}
