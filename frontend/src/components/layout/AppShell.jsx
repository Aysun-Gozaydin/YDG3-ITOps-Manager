// Uygulama kabuğu: sol menü, üst çubuk (arama, tema, bildirim, kullanıcı menüsü) ve sayfa alanı.
import { Suspense, useEffect, useState } from 'react';
import { Link, Outlet, useLocation, useNavigate } from 'react-router-dom';
import { ChevronRight, Home, Menu, Search } from 'lucide-react';
import { useAuth } from '../../auth/AuthContext.jsx';
import { isStaff } from '../../lib/roles.js';
import { cx, Logo, Skeleton } from '../ui/index.jsx';
import { navigationFor, READY, TITLES } from './navigation.js';
import NotificationBell from './NotificationBell.jsx';
import ThemeToggle from './ThemeToggle.jsx';
import Sidebar from './Sidebar.jsx';
import UserMenu from './UserMenu.jsx';

function Breadcrumbs() {
  const { pathname } = useLocation();
  if (pathname === '/') return null;
  const parts = pathname.split('/').filter(Boolean);
  const crumbs = parts.map((_, i) => '/' + parts.slice(0, i + 1).join('/')).filter((p) => TITLES[p]);
  return (
    <nav aria-label="Konum" className="mb-3 flex items-center gap-1 text-xs text-slate-500">
      <Link to="/" className="flex items-center gap-1 hover:text-slate-800"><Home className="h-3.5 w-3.5" /> Ana sayfa</Link>
      {crumbs.map((c, i) => (
        <span key={c} className="flex items-center gap-1">
          <ChevronRight className="h-3 w-3 text-slate-300" aria-hidden="true" />
          {i === crumbs.length - 1 ? <span aria-current="page" className="text-slate-700">{TITLES[c]}</span>
            : <Link to={c} className="hover:text-slate-800">{TITLES[c]}</Link>}
        </span>
      ))}
    </nav>
  );
}

/** Üst çubuk genel araması: Enter ile cihaz listesinde arar (etiket, seri no, kişi). */
function GlobalSearch() {
  const navigate = useNavigate();
  const [q, setQ] = useState('');
  return (
    <form role="search" className="relative hidden w-full max-w-md md:block"
      onSubmit={(e) => { e.preventDefault(); if (q.trim()) navigate(`/assets?q=${encodeURIComponent(q.trim())}`); }}>
      <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" aria-hidden="true" />
      <input type="search" value={q} onChange={(e) => setQ(e.target.value)} aria-label="Cihaz ara"
        placeholder="Cihaz ara: etiket, seri no, çalışan…  (Enter)"
        className="w-full rounded-lg border border-slate-200 bg-slate-50 py-2 pl-9 pr-3 text-sm placeholder:text-slate-400 focus:border-brand-500 focus:bg-surface focus:outline-none focus:ring-4 focus:ring-brand-500/15" />
    </form>
  );
}

export default function AppShell() {
  const { user } = useAuth();
  const location = useLocation();
  const [collapsed, setCollapsed] = useState(false);
  const [mobileOpen, setMobileOpen] = useState(false);
  const groups = navigationFor(user, READY);

  // Sayfa değişince mobil çekmece kapanır.
  useEffect(() => setMobileOpen(false), [location.pathname]);
  useEffect(() => {
    if (!mobileOpen) return undefined;
    const onKey = (e) => e.key === 'Escape' && setMobileOpen(false);
    document.addEventListener('keydown', onKey);
    return () => document.removeEventListener('keydown', onKey);
  }, [mobileOpen]);

  return (
    <div className="min-h-full">
      <Sidebar groups={groups} collapsed={collapsed} onToggleCollapse={() => setCollapsed((c) => !c)}
        mobileOpen={mobileOpen} onCloseMobile={() => setMobileOpen(false)} />

      <div className={cx('transition-[padding] duration-200', collapsed ? 'lg:pl-[72px]' : 'lg:pl-64')}>
        <header className="sticky top-0 z-20 flex h-16 items-center gap-3 border-b border-slate-200 bg-surface/80 px-4 backdrop-blur sm:px-6">
          <button onClick={() => setMobileOpen(true)} aria-label="Menüyü aç"
            className="rounded-lg p-2 text-slate-600 hover:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-500 lg:hidden">
            <Menu className="h-5 w-5" />
          </button>
          <span className="lg:hidden"><Logo compact /></span>
          {isStaff(user) ? <GlobalSearch /> : null}
          <div className="flex-1" />
          <ThemeToggle />
          <NotificationBell />
          <UserMenu />
        </header>
        <main className="mx-auto max-w-7xl px-4 py-6 sm:px-6 lg:px-8 lg:py-8">
          <Breadcrumbs />
          <Suspense fallback={<div className="space-y-4" role="status" aria-label="Yükleniyor"><Skeleton className="h-8 w-48" /><Skeleton className="h-64 w-full rounded-2xl" /></div>}>
            <Outlet />
          </Suspense>
        </main>
      </div>
    </div>
  );
}
