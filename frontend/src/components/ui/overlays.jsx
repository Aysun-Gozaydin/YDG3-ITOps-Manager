// Üst katman bileşenleri: Modal (ortada pencere), Drawer (sağdan açılan çekmece), ConfirmDialog (onay) ve
// Toast (köşede kısa bildirim). Pencereler document.body'ye "portal" ile çizilir; Esc tuşu kapatır.
import { createContext, useCallback, useContext, useEffect, useId, useState } from 'react';
import { createPortal } from 'react-dom';
import { AlertTriangle, CheckCircle2, Info, X, XCircle } from 'lucide-react';
import { Button, cx } from './index.jsx';

/** Pencere açıkken Esc ile kapatma ve arka sayfanın kaymasını engelleme. */
function useEscape(open, onClose) {
  useEffect(() => {
    if (!open) return undefined;
    const onKey = (e) => e.key === 'Escape' && onClose?.();
    document.addEventListener('keydown', onKey);
    const prev = document.body.style.overflow;
    document.body.style.overflow = 'hidden';
    return () => { document.removeEventListener('keydown', onKey); document.body.style.overflow = prev; };
  }, [open, onClose]);
}

export function Modal({ open, onClose, title, description, children, footer, size = 'md' }) {
  useEscape(open, onClose);
  const titleId = useId();
  if (!open) return null;
  const widths = { sm: 'max-w-md', md: 'max-w-xl', lg: 'max-w-3xl' };
  return createPortal(
    <div className="fixed inset-0 z-50 flex items-end justify-center p-0 sm:items-center sm:p-4">
      <div className="absolute inset-0 bg-black/50 backdrop-blur-[2px]" onClick={onClose} />
      <div role="dialog" aria-modal="true" aria-labelledby={titleId}
        className={cx('relative flex max-h-[92vh] w-full flex-col rounded-t-2xl bg-surface shadow-raised sm:rounded-2xl', widths[size])}>
        <div className="flex items-start justify-between gap-4 border-b border-slate-100 px-5 py-4">
          <div>
            <h2 id={titleId} className="text-base font-semibold text-slate-900">{title}</h2>
            {description && <p className="mt-0.5 text-sm text-slate-500">{description}</p>}
          </div>
          <button onClick={onClose} aria-label="Kapat" className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700">
            <X className="h-5 w-5" />
          </button>
        </div>
        <div className="overflow-y-auto px-5 py-4">{children}</div>
        {footer && <div className="flex flex-wrap justify-end gap-2 border-t border-slate-100 px-5 py-3">{footer}</div>}
      </div>
    </div>,
    document.body,
  );
}

export function Drawer({ open, onClose, title, subtitle, actions, children, width = 'max-w-2xl' }) {
  useEscape(open, onClose);
  const titleId = useId();
  if (!open) return null;
  return createPortal(
    <div className="fixed inset-0 z-40">
      <div className="absolute inset-0 bg-black/40 backdrop-blur-[1px]" onClick={onClose} />
      <aside role="dialog" aria-modal="true" aria-labelledby={titleId}
        className={cx('absolute inset-y-0 right-0 flex w-full flex-col bg-surface shadow-raised', width)}>
        <div className="flex items-start justify-between gap-3 border-b border-slate-200 px-5 py-4">
          <div className="min-w-0">
            <h2 id={titleId} className="truncate text-lg font-semibold text-slate-900">{title}</h2>
            {subtitle && <div className="mt-1 text-sm text-slate-500">{subtitle}</div>}
          </div>
          <div className="flex shrink-0 items-center gap-2">
            {actions}
            <button onClick={onClose} aria-label="Kapat" className="rounded-lg p-1.5 text-slate-400 hover:bg-slate-100 hover:text-slate-700">
              <X className="h-5 w-5" />
            </button>
          </div>
        </div>
        <div className="flex-1 overflow-y-auto">{children}</div>
      </aside>
    </div>,
    document.body,
  );
}

/** Form penceresinin alt satırı: "Vazgeç" + formu gönderen "Kaydet" düğmesi (form id'si ile bağlanır). */
export function FormFooter({ formId, busy, onClose, submitText = 'Kaydet' }) {
  return (
    <>
      <Button variant="secondary" onClick={onClose}>Vazgeç</Button>
      <Button type="submit" form={formId} loading={busy}>{submitText}</Button>
    </>
  );
}

/** Tehlikeli işlem onayı. onConfirm Promise dönerse beklenir. */
export function ConfirmDialog({ open, onClose, onConfirm, title, message, confirmText = 'Onayla', danger = false, children }) {
  const [busy, setBusy] = useState(false);
  const run = async () => {
    setBusy(true);
    try { await onConfirm(); } finally { setBusy(false); }
  };
  return (
    <Modal open={open} onClose={busy ? undefined : onClose} title={title} size="sm"
      footer={<>
        <Button variant="secondary" onClick={onClose} disabled={busy}>Vazgeç</Button>
        <Button variant={danger ? 'danger' : 'primary'} onClick={run} loading={busy}>{confirmText}</Button>
      </>}>
      <div className="flex gap-3">
        <span className={cx('grid h-10 w-10 shrink-0 place-items-center rounded-full', danger ? 'bg-red-50 text-red-600' : 'bg-amber-50 text-amber-600')}>
          <AlertTriangle className="h-5 w-5" aria-hidden="true" />
        </span>
        <div className="text-sm text-slate-600">{message}{children}</div>
      </div>
    </Modal>
  );
}

// ---------------------------------------------------------------- toast

const ToastContext = createContext(() => {});

export function ToastProvider({ children }) {
  const [items, setItems] = useState([]);
  const push = useCallback((message, type = 'success') => {
    const id = Math.random().toString(36).slice(2);
    setItems((l) => [...l, { id, message, type }]);
    setTimeout(() => setItems((l) => l.filter((t) => t.id !== id)), 4500);
  }, []);
  const icons = { success: CheckCircle2, error: XCircle, info: Info };
  const colors = { success: 'text-emerald-600', error: 'text-red-600', info: 'text-sky-600' };
  return (
    <ToastContext.Provider value={push}>
      {children}
      <div aria-live="polite" className="pointer-events-none fixed bottom-4 right-4 z-[60] flex w-[calc(100%-2rem)] max-w-sm flex-col gap-2">
        {items.map((t) => {
          const Icon = icons[t.type] ?? Info;
          return (
            <div key={t.id} role={t.type === 'error' ? 'alert' : 'status'}
              className="pointer-events-auto flex items-start gap-3 rounded-xl border border-slate-200 bg-surface px-4 py-3 text-sm text-slate-700 shadow-raised">
              <Icon className={cx('mt-0.5 h-5 w-5 shrink-0', colors[t.type])} aria-hidden="true" />
              <p className="flex-1">{t.message}</p>
              <button onClick={() => setItems((l) => l.filter((x) => x.id !== t.id))} aria-label="Kapat" className="text-slate-400 hover:text-slate-600">
                <X className="h-4 w-4" />
              </button>
            </div>
          );
        })}
      </div>
    </ToastContext.Provider>
  );
}

/** const toast = useToast(); toast('Kaydedildi'); toast('Hata', 'error') */
export const useToast = () => useContext(ToastContext);
