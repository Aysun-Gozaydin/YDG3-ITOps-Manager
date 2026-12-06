// Rol yardımcıları (isAdmin, isStaff, rol etiketleri, baş harfler). Yalnızca arayüz içindir; asıl yetki backend'de.
export const ROLE_LABELS = { ADMIN: 'Yönetici', IT_STAFF: 'BT Personeli', EMPLOYEE: 'Çalışan' };

// Kurumsal verileri (envanter, talepler, raporlar) görebilen roller.
// Gerçek yetki kontrolü backend'dedir; burası yalnızca menü ve yönlendirme içindir.
export const isStaff = (user) => user?.role === 'ADMIN' || user?.role === 'IT_STAFF';
export const isAdmin = (user) => user?.role === 'ADMIN';

export const initials = (user) =>
  `${user?.firstName?.[0] ?? ''}${user?.lastName?.[0] ?? ''}`.toLocaleUpperCase('tr-TR') || '?';
