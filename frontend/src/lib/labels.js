// Backend enum değerlerinin Turkce etiketleri ve rozet tonları (tek yerde).
// Ton adları Badge bileşeninin tonlarıdır: neutral, brand, success, warning, danger, info, muted.

export const ASSET_STATUS = {
  AVAILABLE: ['Kullanılabilir', 'success'],
  ASSIGNED: ['Zimmetli', 'brand'],
  IN_MAINTENANCE: ['Bakımda', 'warning'],
  FAULTY: ['Arızalı', 'danger'],
  RETIRED: ['Emekli', 'muted'],
};

export const CONDITION = {
  NEW: ['Yeni', 'success'],
  GOOD: ['İyi', 'success'],
  FAIR: ['Orta', 'info'],
  POOR: ['Kötü', 'warning'],
  DAMAGED: ['Hasarlı', 'danger'],
};

export const WARRANTY_STATE = {
  ACTIVE: ['Garantide', 'success'],
  EXPIRING_SOON: ['Garanti bitiyor', 'warning'],
  EXPIRED: ['Garanti bitti', 'danger'],
  NO_WARRANTY: ['Garanti yok', 'muted'],
};

export const SPEC_TYPE = {
  COMPUTER: 'Bilgisayar', PRINTER: 'Yazıcı', NETWORK: 'Ağ cihazı', MONITOR: 'Monitör', NONE: 'Teknik özellik yok',
};

export const TICKET_STATUS = {
  OPEN: ['Açık', 'info'],
  IN_PROGRESS: ['İşlemde', 'brand'],
  WAITING: ['Beklemede', 'warning'],
  RESOLVED: ['Çözüldü', 'success'],
  CLOSED: ['Kapalı', 'muted'],
};

export const PRIORITY = {
  LOW: ['Düşük', 'muted'],
  MEDIUM: ['Orta', 'info'],
  HIGH: ['Yüksek', 'warning'],
  CRITICAL: ['Kritik', 'danger'],
};

export const TICKET_CATEGORY = { HARDWARE: 'Donanım', SOFTWARE: 'Yazılım', NETWORK: 'Ağ', OTHER: 'Diğer' };
export const TICKET_TYPE = { INCIDENT: 'Arıza / sorun', REQUEST: 'Hizmet talebi' };

export const MAINT_STATUS = {
  PLANNED: ['Planlandı', 'info'],
  IN_PROGRESS: ['Devam ediyor', 'brand'],
  WAITING: ['Beklemede', 'warning'],
  COMPLETED: ['Tamamlandı', 'success'],
  CANCELLED: ['İptal', 'muted'],
};
export const MAINT_TYPE = { PREVENTIVE: 'Önleyici', CORRECTIVE: 'Düzeltici' };

export const FAULT_STATUS = {
  OPEN: ['Açık', 'danger'],
  INVESTIGATING: ['İnceleniyor', 'warning'],
  RESOLVED: ['Giderildi', 'success'],
  UNRESOLVED: ['Giderilemedi', 'muted'],
};
export const FAULT_TYPE = TICKET_CATEGORY;

export const WSR_STATUS = {
  SENT: ['Serviste', 'warning'],
  COMPLETED: ['Tamamlandı', 'success'],
  REJECTED: ['Reddedildi', 'danger'],
};

export const SEVERITY = {
  INFO: ['Bilgi', 'info'],
  WARNING: ['Uyarı', 'warning'],
  CRITICAL: ['Kritik', 'danger'],
};

export const NOTIFICATION_TYPE = {
  WARRANTY_EXPIRING: 'Garanti', MAINTENANCE_UPCOMING: 'Yaklaşan bakım', MAINTENANCE_OVERDUE: 'Geciken bakım',
  TICKET_ASSIGNED: 'Talep ataması', TICKET_STATUS_CHANGED: 'Talep durumu', ASSET_ASSIGNED: 'Zimmet', GENERAL: 'Genel',
};

export const AUDIT_ACTION = {
  CREATE: ['Oluşturma', 'success'], UPDATE: ['Güncelleme', 'info'], DEACTIVATE: ['Pasifleştirme', 'muted'],
  STATUS_CHANGE: ['Durum değişikliği', 'warning'], ASSIGN: ['Zimmet', 'brand'], RETURN: ['İade', 'brand'],
  LOGIN_SUCCESS: ['Giriş', 'success'], LOGIN_FAILED: ['Hatalı giriş', 'danger'],
  PASSWORD_RESET: ['Parola', 'warning'], ROLE_CHANGE: ['Rol değişikliği', 'warning'],
};

/** {KEY: [label, tone]} veya {KEY: label} sözlüğünden etiket. */
/** Cihaz risk seviyesi (backend: InsightQueryRepository; 60+ yüksek, 35-59 orta). */
export const RISK_LEVEL = {
  HIGH: ['Yüksek risk', 'danger'],
  MEDIUM: ['Orta risk', 'warning'],
  LOW: ['Düşük risk', 'success'],
};
/** Seviyeye göre öneri metni (yenileme önerisi listesi). */
export const RISK_ADVICE = {
  HIGH: 'Yenileme önerilir',
  MEDIUM: 'Yakından izlenmeli',
  LOW: 'Sorun yok',
};

export const label = (dict, key) => {
  const v = dict?.[key];
  if (v == null) return key ?? '—';
  return Array.isArray(v) ? v[0] : v;
};

export const options = (dict) => Object.keys(dict).map((k) => ({ value: k, label: label(dict, k) }));

export const formatMoney = (v) =>
  v == null ? '—' : new Intl.NumberFormat('tr-TR', { style: 'currency', currency: 'TRY', maximumFractionDigits: 0 }).format(v);

export const fullName = (p) => (p ? `${p.firstName ?? ''} ${p.lastName ?? ''}`.trim() : '');
