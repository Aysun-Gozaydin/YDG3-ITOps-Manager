// Form alanları: etiketli metin/seçim/çok satırlı alan, onay kutusu, tablo arama kutusu ve süzgeç seçimi.
// Her alan kendi etiketini, zorunluluk yıldızını ve hata mesajını gösterir (erişilebilirlik için id bağlantılı).
import { useEffect, useId, useRef, useState } from 'react';
import { Search } from 'lucide-react';
import { cx } from './index.jsx';

const controlClass = cx(
  'block w-full rounded-lg border bg-surface px-3 py-2 text-sm text-slate-900 shadow-soft transition placeholder:text-slate-400',
  'focus:outline-none focus:ring-4 disabled:bg-slate-50 disabled:text-slate-500',
);

/** Etiket + kontrol + alan hatası. children(id, invalid) kontrolü çizer. */
export function Field({ label: text, error, hint, required, className, children }) {
  const id = useId();
  return (
    <div className={className}>
      {text && (
        <label htmlFor={id} className="mb-1.5 block text-sm font-medium text-slate-700">
          {text}{required && <span className="ml-0.5 text-red-500" aria-hidden="true">*</span>}
        </label>
      )}
      {children(id, Boolean(error))}
      {error ? <p id={`${id}-err`} className="mt-1 text-xs text-red-600">{error}</p>
        : hint && <p className="mt-1 text-xs text-slate-500">{hint}</p>}
    </div>
  );
}

const tone = (invalid) => (invalid ? 'border-red-400 focus:border-red-500 focus:ring-red-500/15' : 'border-slate-300 focus:border-brand-500 focus:ring-brand-500/15');

export function TextField({ label: text, error, hint, required, className, ...props }) {
  return (
    <Field label={text} error={error} hint={hint} required={required} className={className}>
      {(id, invalid) => <input id={id} aria-invalid={invalid || undefined} {...props} className={cx(controlClass, tone(invalid))} />}
    </Field>
  );
}

export function TextArea({ label: text, error, hint, required, className, rows = 3, ...props }) {
  return (
    <Field label={text} error={error} hint={hint} required={required} className={className}>
      {(id, invalid) => <textarea id={id} rows={rows} aria-invalid={invalid || undefined} {...props} className={cx(controlClass, tone(invalid))} />}
    </Field>
  );
}

/** options: [{value, label}] */
export function SelectField({ label: text, error, hint, required, className, options = [], placeholder, ...props }) {
  return (
    <Field label={text} error={error} hint={hint} required={required} className={className}>
      {(id, invalid) => (
        <select id={id} aria-invalid={invalid || undefined} {...props} className={cx(controlClass, tone(invalid), 'pr-8')}>
          {placeholder !== undefined && <option value="">{placeholder}</option>}
          {options.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
        </select>
      )}
    </Field>
  );
}

export function Checkbox({ label: text, className, ...props }) {
  return (
    <label className={cx('flex items-center gap-2 text-sm text-slate-700', className)}>
      <input type="checkbox" {...props} className="h-4 w-4 rounded border-slate-300 text-brand-600 focus:ring-brand-500" />
      {text}
    </label>
  );
}

/** Tablolarin üstündeki arama kutusu. */
export function SearchInput({ value, onChange, placeholder = 'Ara…', className, testId }) {
  return (
    <label className={cx('relative block', className)}>
      <span className="sr-only">{placeholder}</span>
      <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" aria-hidden="true" />
      <input type="search" data-testid={testId} value={value} onChange={(e) => onChange(e.target.value)} placeholder={placeholder}
        className="w-full rounded-lg border border-slate-300 bg-surface py-2 pl-9 pr-3 text-sm shadow-soft placeholder:text-slate-400 focus:border-brand-500 focus:outline-none focus:ring-4 focus:ring-brand-500/15" />
    </label>
  );
}

/** Filtre çubuğundaki küçük select. */
export function FilterSelect({ value, onChange, options, placeholder, className, ...props }) {
  return (
    <select value={value ?? ''} onChange={(e) => onChange(e.target.value || undefined)} aria-label={placeholder} {...props}
      className={cx('rounded-lg border border-slate-300 bg-surface py-2 pl-3 pr-8 text-sm text-slate-700 shadow-soft focus:border-brand-500 focus:outline-none focus:ring-4 focus:ring-brand-500/15', className)}>
      <option value="">{placeholder}</option>
      {options.map((o) => <option key={o.value} value={o.value}>{o.label}</option>)}
    </select>
  );
}

/** Basit debounce kancası (arama kutuları için). */
export function useDebounced(value, delay = 300) {
  const [v, setV] = useState(value);
  const t = useRef();
  useEffect(() => {
    clearTimeout(t.current);
    t.current = setTimeout(() => setV(value), delay);
    return () => clearTimeout(t.current);
  }, [value, delay]);
  return v;
}
