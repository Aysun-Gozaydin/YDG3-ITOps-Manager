// Organizasyon sayfalarının (Departmanlar, Çalışanlar, Kullanıcılar) ortak yardımcıları.
import { useState } from 'react';

/** Rozet sözlükleri: değer -> [Türkçe etiket, renk tonu]. */
export const ACTIVE = { true: ['Aktif', 'success'], false: ['Pasif', 'muted'] };
export const ACCOUNT = { ACTIVE: ['Aktif', 'success'], PENDING: ['Onay bekliyor', 'warning'], DISABLED: ['Devre dışı', 'muted'] };
export const ROLE_TONE = { ADMIN: ['Yönetici', 'brand'], IT_STAFF: ['BT Personeli', 'info'], EMPLOYEE: ['Çalışan', 'neutral'] };

/** Türkçe kurallarıyla küçük harf (İ -> i, I -> ı): arama karşılaştırmaları için. */
export const lower = (s) => (s ?? '').toLocaleLowerCase('tr-TR');

/**
 * İstemci tarafında sayfalama. Bu uçlar (departman, çalışan, kullanıcı) tam listeyi döndürdüğü için
 * süzme ve sayfalara bölme tarayıcıda yapılır. Dönen pagination nesnesi <Pagination> bileşenine verilir.
 */
export function useLocalPage(rows, size = 15) {
  const [page, setPage] = useState(0);
  const total = rows.length;
  const pages = Math.max(1, Math.ceil(total / size));
  const current = Math.min(page, pages - 1);   // süzgeç değişince sayfa sayısı azalabilir
  return {
    rows: rows.slice(current * size, current * size + size),
    pagination: { page: current, totalPages: pages, totalElements: total, size, onPage: setPage },
  };
}
