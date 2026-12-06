// Sol menü: masaüstünde daraltılabilir, mobilde soldan açılan çekmece.
import { NavLink } from 'react-router-dom';
import { PanelLeftClose, PanelLeftOpen, X } from 'lucide-react';
import { cx, Logo } from '../ui/index.jsx';

function NavItem({ item, collapsed }) {
  const Icon = item.icon;
  return (
    <NavLink
      to={item.to}
      end={item.end}
      title={collapsed ? item.label : undefined}
      className={({ isActive }) =>
        cx('group flex items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium transition-colors',
          'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-500',
          isActive ? 'bg-brand-50 text-brand-700' : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900',
          collapsed && 'lg:justify-center lg:px-0')
      }
    >
      {({ isActive }) => (
        <>
          <Icon className={cx('h-[18px] w-[18px] shrink-0', isActive ? 'text-brand-600' : 'text-slate-400 group-hover:text-slate-600')}
            aria-hidden="true" />
          <span className={cx('truncate', collapsed && 'lg:sr-only')}>{item.label}</span>
          {item.badge > 0 && (
            <span className={cx('ml-auto rounded-full bg-red-500 px-1.5 text-[11px] font-semibold text-white', collapsed && 'lg:hidden')}>
              {item.badge > 99 ? '99+' : item.badge}
            </span>
          )}
        </>
      )}
    </NavLink>
  );
}

function SidebarBody({ groups, collapsed, onToggleCollapse, onClose }) {
  return (
    <div className="flex h-full flex-col">
      <div className={cx('flex h-16 items-center border-b border-slate-100 px-4', collapsed ? 'lg:justify-center lg:px-0' : 'justify-between')}>
        <Logo compact={collapsed} />
        {onClose && (
          <button onClick={onClose} aria-label="Menüyü kapat"
            className="rounded-lg p-2 text-slate-500 hover:bg-slate-100 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-500">
            <X className="h-5 w-5" />
          </button>
        )}
      </div>
      <nav aria-label="Ana menü" className="flex-1 overflow-y-auto px-3 py-4">
        {groups.map((g, gi) => (
          <div key={g.title ?? gi} className={gi > 0 ? 'mt-5' : undefined}>
            {g.title && (
              <p className={cx('mb-1.5 px-3 text-[11px] font-semibold uppercase tracking-wider text-slate-400', collapsed && 'lg:sr-only')}>
                {g.title}
              </p>
            )}
            {g.title && collapsed && <div className="mb-2 hidden border-t border-slate-100 lg:block" />}
            <ul className="space-y-0.5">
              {g.items.map((item) => <li key={item.to + item.label}><NavItem item={item} collapsed={collapsed} /></li>)}
            </ul>
          </div>
        ))}
      </nav>
      {onToggleCollapse && (
        <div className="border-t border-slate-100 p-3">
          <button onClick={onToggleCollapse}
            aria-label={collapsed ? 'Menüyü genişlet' : 'Menüyü daralt'}
            className={cx('flex w-full items-center gap-3 rounded-lg px-3 py-2 text-sm font-medium text-slate-500 hover:bg-slate-100 hover:text-slate-800',
              'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-500', collapsed && 'justify-center px-0')}>
            {collapsed ? <PanelLeftOpen className="h-[18px] w-[18px]" /> : <PanelLeftClose className="h-[18px] w-[18px]" />}
            {!collapsed && <span>Daralt</span>}
          </button>
        </div>
      )}
    </div>
  );
}

export default function Sidebar({ groups, collapsed, onToggleCollapse, mobileOpen, onCloseMobile }) {
  return (
    <>
      {/* Masaustu: sabit, daraltılabilir */}
      <aside className={cx('fixed inset-y-0 left-0 z-30 hidden border-r border-slate-200 bg-surface transition-[width] duration-200 lg:block',
        collapsed ? 'w-[72px]' : 'w-64')}>
        <SidebarBody groups={groups} collapsed={collapsed} onToggleCollapse={onToggleCollapse} />
      </aside>

      {/* Mobil: açılır çekmece */}
      <div className={cx('fixed inset-0 z-40 lg:hidden', mobileOpen ? '' : 'pointer-events-none')} aria-hidden={!mobileOpen}>
        <div onClick={onCloseMobile}
          className={cx('absolute inset-0 bg-black/50 backdrop-blur-[2px] transition-opacity', mobileOpen ? 'opacity-100' : 'opacity-0')} />
        <aside role="dialog" aria-modal="true" aria-label="Menü" inert={!mobileOpen || undefined}
          className={cx('absolute inset-y-0 left-0 w-72 bg-surface shadow-raised transition-transform duration-200',
            mobileOpen ? 'translate-x-0' : '-translate-x-full')}>
          <SidebarBody groups={groups} collapsed={false} onClose={onCloseMobile} />
        </aside>
      </div>
    </>
  );
}
