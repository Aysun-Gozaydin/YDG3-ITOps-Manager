// Temel arayüz parçaları: Button, Input, Alert, Badge, Card, Skeleton, Avatar, StatCard, PageHeader, Logo.
import { useId, useState } from 'react';
import { AlertCircle, Eye, EyeOff, Loader2 } from 'lucide-react';

const cx = (...c) => c.filter(Boolean).join(' ');
export { cx };

const focusRing = 'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-500 focus-visible:ring-offset-2';
export { focusRing };

export function Button({ variant = 'primary', size = 'md', loading = false, className, children, disabled, type = 'button', ...props }) {
  const variants = {
    primary: 'bg-brand-600 text-white shadow-soft hover:bg-brand-500',
    secondary: 'border border-slate-300 bg-surface text-slate-700 shadow-soft hover:bg-slate-50',
    ghost: 'text-slate-600 hover:bg-slate-100 hover:text-slate-900',
    danger: 'bg-red-600 text-white shadow-soft hover:bg-red-500',
  };
  const sizes = { sm: 'px-3 py-1.5 text-xs', md: 'px-4 py-2.5 text-sm' };
  return (
    <button
      type={type}
      {...props}
      disabled={disabled || loading}
      aria-busy={loading || undefined}
      className={cx(
        'inline-flex items-center justify-center gap-2 rounded-lg font-medium transition-colors',
        sizes[size],
        'disabled:cursor-not-allowed disabled:opacity-60',
        focusRing,
        variants[variant],
        className,
      )}
    >
      {loading && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
      {children}
    </button>
  );
}

export function Input({ label, hint, type = 'text', className, ...props }) {
  const id = useId();
  const [visible, setVisible] = useState(false);
  const isPassword = type === 'password';
  return (
    <div className={className}>
      <label htmlFor={id} className="mb-1.5 block text-sm font-medium text-slate-700">
        {label}
      </label>
      <div className="relative">
        <input
          id={id}
          type={isPassword && visible ? 'text' : type}
          aria-describedby={hint ? `${id}-hint` : undefined}
          {...props}
          className={cx(
            'block w-full rounded-lg border border-slate-300 bg-surface px-3.5 py-2.5 text-sm text-slate-900 shadow-soft',
            'placeholder:text-slate-400 transition',
            'focus:border-brand-500 focus:outline-none focus:ring-4 focus:ring-brand-500/15',
            isPassword && 'pr-11',
          )}
        />
        {isPassword && (
          <button
            type="button"
            onClick={() => setVisible((v) => !v)}
            aria-label={visible ? 'Parolayı gizle' : 'Parolayı göster'}
            aria-pressed={visible}
            className={cx(
              'absolute inset-y-0 right-0 flex w-10 items-center justify-center rounded-r-lg text-slate-500 hover:text-slate-700',
              'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-500',
            )}
          >
            {visible ? <EyeOff className="h-4 w-4" /> : <Eye className="h-4 w-4" />}
          </button>
        )}
      </div>
      {hint && (
        <p id={`${id}-hint`} className="mt-1.5 text-xs text-slate-500">
          {hint}
        </p>
      )}
    </div>
  );
}

export function Alert({ title, children }) {
  if (!children) return null;
  return (
    <div role="alert" className="flex gap-3 rounded-lg border border-red-200 bg-red-50 px-3.5 py-3 text-sm text-red-800">
      <AlertCircle className="mt-0.5 h-4 w-4 shrink-0 text-red-600" aria-hidden="true" />
      <div>
        {title && <p className="font-medium">{title}</p>}
        <p className={title ? 'mt-0.5 text-red-700' : undefined}>{children}</p>
      </div>
    </div>
  );
}

export function Badge({ tone = 'neutral', children, className }) {
  const tones = {
    neutral: 'bg-slate-100 text-slate-700 ring-slate-200',
    brand: 'bg-brand-50 text-brand-700 ring-brand-200',
    success: 'bg-emerald-50 text-emerald-700 ring-emerald-200',
    muted: 'bg-slate-100 text-slate-500 ring-slate-200',
    warning: 'bg-amber-50 text-amber-800 ring-amber-200',
    danger: 'bg-red-50 text-red-700 ring-red-200',
    info: 'bg-sky-50 text-sky-700 ring-sky-200',
  };
  return (
    <span className={cx('inline-flex shrink-0 items-center whitespace-nowrap rounded-full px-2 py-0.5 text-xs font-medium ring-1 ring-inset', tones[tone], className)}>
      {children}
    </span>
  );
}

export function Card({ className, children }) {
  return <div className={cx('rounded-2xl border border-slate-200/80 bg-surface shadow-soft', className)}>{children}</div>;
}

export function CardHeader({ title, description, action }) {
  return (
    <div className="flex items-start justify-between gap-4 border-b border-slate-100 px-5 py-4 sm:px-6">
      <div>
        <h2 className="text-base font-semibold text-slate-900">{title}</h2>
        {description && <p className="mt-0.5 text-sm text-slate-500">{description}</p>}
      </div>
      {action}
    </div>
  );
}

export function Skeleton({ className, ...props }) {
  return <div aria-hidden="true" {...props} className={cx('animate-pulse rounded-md bg-slate-200/70', className)} />;
}

export function Avatar({ text, size = 'md' }) {
  const sizes = { sm: 'h-8 w-8 text-xs', md: 'h-9 w-9 text-sm', lg: 'h-14 w-14 text-lg' };
  return (
    <span aria-hidden="true"
      className={cx('inline-flex shrink-0 items-center justify-center rounded-full bg-brand-100 font-semibold text-brand-700 ring-2 ring-surface', sizes[size])}>
      {text}
    </span>
  );
}

export function StatCard({ label, value, icon: Icon, footnote, loading }) {
  return (
    <Card className="p-4 sm:p-5">
      <div className="flex items-start justify-between gap-2">
        <p className="text-sm font-medium text-slate-500">{label}</p>
        <span className="hidden h-9 w-9 shrink-0 place-items-center rounded-lg bg-brand-50 text-brand-600 sm:grid">
          <Icon className="h-[18px] w-[18px]" aria-hidden="true" />
        </span>
      </div>
      {loading ? (
        <>
          <Skeleton className="mt-3 h-8 w-16" />
          <Skeleton className="mt-3 h-3 w-28" />
        </>
      ) : (
        <>
          <p className="mt-2 text-2xl font-semibold sm:text-3xl tracking-tight text-slate-900">{value}</p>
          {footnote && <p className="mt-1 text-xs text-slate-500">{footnote}</p>}
        </>
      )}
    </Card>
  );
}

export function PageHeader({ title, description, actions }) {
  return (
    <div className="mb-6 flex flex-wrap items-end justify-between gap-4">
      <div>
        <h1 className="text-2xl font-semibold tracking-tight text-slate-900">{title}</h1>
        {description && <p className="mt-1 text-sm text-slate-500">{description}</p>}
      </div>
      {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
    </div>
  );
}

export function Logo({ compact = false, inverted = false }) {
  return (
    <span className="flex items-center gap-2.5">
      <span className={cx('grid h-9 w-9 shrink-0 place-items-center rounded-xl text-sm font-bold shadow-soft',
        inverted ? 'bg-white text-indigo-700' : 'bg-brand-600 text-white')}>
        IT
      </span>
      {!compact && (
        <span className={cx('text-[15px] font-semibold tracking-tight', inverted ? 'text-white' : 'text-slate-900')}>
          ITOps Manager
        </span>
      )}
    </span>
  );
}
