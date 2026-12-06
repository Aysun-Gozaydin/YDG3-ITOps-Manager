// Sol menünün içeriği (rol bazlı) ve sayfa başlıkları (breadcrumb için).
import {
  Activity, BarChart3, Bell, Building2, ClipboardCheck, LayoutDashboard, LifeBuoy, Monitor, ScrollText, ShieldAlert,
  ShieldCheck, ShoppingCart, Tags, UserRound, Users, Wrench,
} from 'lucide-react';

// Rol bazlı menü: gruplar [{ title, items: [{to, label, icon, end?, roles}] }].
// roles verilmezse herkes görür. Gerçek yetki backend'dedir; menü yalnızca yönlendirmedir.
const ALL = ['ADMIN', 'IT_STAFF', 'EMPLOYEE'];
const STAFF = ['ADMIN', 'IT_STAFF'];

const GROUPS = [
  {
    title: null,
    items: [
      { to: '/', label: 'Dashboard', icon: LayoutDashboard, end: true, roles: ALL },
      { to: '/my/assets', label: 'Cihazlarım', icon: Monitor, roles: ['EMPLOYEE'] },
      { to: '/my/assignments', label: 'Zimmetlerim', icon: ClipboardCheck, roles: ['EMPLOYEE'] },
      { to: '/tickets', label: 'Taleplerim', icon: LifeBuoy, roles: ['EMPLOYEE'] },
      { to: '/notifications', label: 'Bildirimler', icon: Bell, roles: ['EMPLOYEE'] },
      { to: '/profile', label: 'Profilim', icon: UserRound, roles: ['EMPLOYEE'] },
    ],
  },
  {
    title: 'Envanter',
    items: [
      { to: '/assets', label: 'Cihazlar', icon: Monitor, roles: STAFF },
      { to: '/assignments', label: 'Zimmetler', icon: ClipboardCheck, roles: STAFF },
      { to: '/categories', label: 'Kategoriler', icon: Tags, roles: STAFF },
      { to: '/procurement', label: 'Satın alma', icon: ShoppingCart, roles: STAFF },
    ],
  },
  {
    title: 'Destek ve bakım',
    items: [
      { to: '/tickets', label: 'Talepler', icon: LifeBuoy, roles: STAFF },
      { to: '/maintenance', label: 'Bakım', icon: Wrench, roles: STAFF },
      { to: '/faults', label: 'Arızalar', icon: ShieldAlert, roles: STAFF },
      { to: '/warranty', label: 'Garanti', icon: ShieldCheck, roles: STAFF },
    ],
  },
  {
    title: 'Organizasyon',
    items: [
      { to: '/employees', label: 'Çalışanlar', icon: Users, roles: STAFF },
      { to: '/departments', label: 'Departmanlar', icon: Building2, roles: STAFF },
      { to: '/users', label: 'Kullanıcılar', icon: UserRound, roles: STAFF },
    ],
  },
  {
    title: 'Analiz',
    items: [
      { to: '/reports', label: 'Raporlar', icon: BarChart3, roles: STAFF },
      { to: '/risk', label: 'Risk ve yenileme', icon: Activity, roles: STAFF },
      { to: '/notifications', label: 'Bildirimler', icon: Bell, roles: STAFF },
      { to: '/audit-logs', label: 'Denetim kayıtları', icon: ScrollText, roles: ['ADMIN'] },
    ],
  },
];

/** Kullanıcının rolüne göre filtrelenmiş gruplar. available: hangi yollarin var olduğunu sınırlar. */
export function navigationFor(user, available) {
  return GROUPS.map((g) => ({
    ...g,
    items: g.items.filter((i) => i.roles.includes(user?.role) && (!available || available.has(i.to))),
  })).filter((g) => g.items.length);
}

// Breadcrumb için yol -> başlık.
export const TITLES = {
  '/': 'Dashboard', '/assets': 'Cihazlar', '/assignments': 'Zimmetler', '/categories': 'Kategoriler',
  '/procurement': 'Satın alma', '/tickets': 'Talepler', '/maintenance': 'Bakım', '/faults': 'Arızalar',
  '/warranty': 'Garanti', '/employees': 'Çalışanlar', '/departments': 'Departmanlar', '/users': 'Kullanıcılar',
  '/reports': 'Raporlar', '/risk': 'Risk ve yenileme', '/notifications': 'Bildirimler', '/audit-logs': 'Denetim kayıtları', '/profile': 'Profilim',
  '/my/assets': 'Cihazlarım', '/my/assignments': 'Zimmetlerim', '/change-password': 'Parola değiştir',
};

// Şu an gerçekten var olan sayfalar (menüde yalnızca bunlar görünür; "yakında" maddesi yok).
export const READY = new Set(['/', '/assets', '/categories', '/procurement', '/employees', '/departments', '/profile',
  '/assignments', '/my/assignments', '/my/assets', '/tickets', '/reports', '/maintenance', '/faults', '/warranty',
  '/notifications', '/audit-logs', '/users', '/risk']);
