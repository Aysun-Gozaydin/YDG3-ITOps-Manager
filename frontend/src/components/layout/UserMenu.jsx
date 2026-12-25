// Üst çubuktaki kullanıcı menüsü: profil, parola değiştirme ve çıkış.
import { useEffect, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { ChevronDown, KeyRound, LogOut } from 'lucide-react';
import { useAuth } from '../../auth/AuthContext.jsx';
import { initials, ROLE_LABELS } from '../../lib/roles.js';
import { Avatar, Badge, cx } from '../ui/index.jsx';

export default function UserMenu() {
  const { user, logout } = useAuth();
  const [open, setOpen] = useState(false);
  const ref = useRef(null);

  useEffect(() => {
    if (!open) return;
    const onClick = (e) => ref.current && !ref.current.contains(e.target) && setOpen(false);
    const onKey = (e) => e.key === 'Escape' && setOpen(false);
    document.addEventListener('mousedown', onClick);
    document.addEventListener('keydown', onKey);
    return () => {
      document.removeEventListener('mousedown', onClick);
      document.removeEventListener('keydown', onKey);
    };
  }, [open]);

  const itemClass = 'flex w-full items-center gap-2.5 rounded-md px-2.5 py-2 text-sm text-slate-700 hover:bg-slate-100 focus-visible:outline-none focus-visible:bg-slate-100';

  return (
    <div ref={ref} className="relative">
      <button data-testid="user-menu" onClick={() => setOpen((o) => !o)} aria-haspopup="menu" aria-expanded={open}
        className="flex items-center gap-3 rounded-lg py-1 pl-1 pr-2 hover:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-500">
        <Avatar text={initials(user)} />
        <span className="hidden text-left leading-tight sm:block">
          <span className="block text-sm font-medium text-slate-900">{user.firstName} {user.lastName}</span>
          <span className="block text-xs text-slate-500">{user.email}</span>
        </span>
        <Badge tone="brand" className="hidden md:inline-flex">{ROLE_LABELS[user.role] ?? user.role}</Badge>
        <ChevronDown className={cx('h-4 w-4 text-slate-400 transition-transform', open && 'rotate-180')} aria-hidden="true" />
      </button>

      {open && (
        <div role="menu" className="absolute right-0 mt-2 w-60 rounded-xl border border-slate-200 bg-surface p-1.5 shadow-raised">
          <div className="border-b border-slate-100 px-2.5 pb-2.5 pt-1.5">
            <p className="truncate text-sm font-medium text-slate-900">{user.firstName} {user.lastName}</p>
            <p className="truncate text-xs text-slate-500">{user.email}</p>
            <Badge tone="brand" className="mt-2 md:hidden">{ROLE_LABELS[user.role] ?? user.role}</Badge>
          </div>
          <div className="pt-1.5">
            <Link role="menuitem" to="/change-password" className={itemClass} onClick={() => setOpen(false)}>
              <KeyRound className="h-4 w-4 text-slate-400" aria-hidden="true" /> Parola değiştir
            </Link>
            <button role="menuitem" data-testid="logout" onClick={logout} className={cx(itemClass, 'text-red-600 hover:bg-red-50')}>
              <LogOut className="h-4 w-4" aria-hidden="true" /> Çıkış yap
            </button>
          </div>
        </div>
      )}
    </div>
  );
}
