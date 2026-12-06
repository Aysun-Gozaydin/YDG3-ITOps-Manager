// Cihaz detayındaki "Yaşam döngüsü" sekmesi: satın alma -> zimmetler -> arızalar -> bakımlar -> konumlar -> servis
// -> talepler tek zaman çizelgesinde (yeniden eskiye). Veri: GET /assets/{id}/timeline (backend UNION ALL sorgusu).
// SQL yalnızca veriyi (olay türü, kişi, eski/yeni değer) verir; Türkçe cümleyi burada kuruyoruz.
import api from '../../api/client.js';
import useApi, { formatDateTime } from '../../lib/useApi.js';
import { CONDITION, FAULT_STATUS, label, MAINT_STATUS, MAINT_TYPE, PRIORITY, TICKET_STATUS, WSR_STATUS } from '../../lib/labels.js';
import { Skeleton } from '../ui/index.jsx';
import { Section, Timeline } from '../ui/kit.jsx';

/** Olay türü -> [başlık üreten fonksiyon, nokta rengi]. e: backend satırı. */
const EVENTS = {
  CREATED: [(e) => `Envantere eklendi${e.subject ? ` · ${e.subject}` : ''}`, 'brand'],
  ASSIGNED: [(e) => `Zimmetlendi: ${e.subject} (teslim: ${label(CONDITION, e.toValue)})`, 'brand'],
  RETURNED: [(e) => `İade alındı: ${e.subject} (durum: ${label(CONDITION, e.toValue)})`, 'muted'],
  TRANSFERRED: [(e) => `Devredildi: ${e.subject} üzerinden`, 'muted'],
  LOCATION: [(e) => `Konum: ${e.subject}`, 'info'],
  FAULT: [(e) => `Arıza kaydı (${label(PRIORITY, e.toValue)}): ${e.subject}`, 'danger'],
  FAULT_CLOSED: [(e) => `Arıza kapandı (${label(FAULT_STATUS, e.toValue)}): ${e.subject}`, 'success'],
  MAINTENANCE: [(e) => `${label(MAINT_TYPE, e.subject)} bakım: ${e.fromValue ? `${label(MAINT_STATUS, e.fromValue)} → ` : ''}`
    + label(MAINT_STATUS, e.toValue), 'warning'],
  WARRANTY_SENT: [(e) => `Garanti servisine gönderildi${e.subject ? ` · ${e.subject}` : ''}`, 'info'],
  WARRANTY_RETURNED: [(e) => `Servisten döndü (${label(WSR_STATUS, e.toValue)})`, 'success'],
  TICKET: [(e) => `Destek talebi ${e.subject} (${label(TICKET_STATUS, e.toValue)})`, 'brand'],
};

export default function AssetLifecycleTab({ assetId, version }) {
  const { data, loading } = useApi(() => api.get(`/assets/${assetId}/timeline`).then((r) => r.data), [assetId, version]);
  if (loading) return <div className="p-5"><Skeleton className="h-40 w-full" /></div>;
  return (
    <Section title={`Yaşam döngüsü (${data?.length ?? 0} olay)`}>
      <Timeline empty="Kayıtlı olay yok" items={(data ?? []).map((e, i) => {
        const [title, tone] = EVENTS[e.eventType] ?? [() => e.eventType, 'muted'];
        return {
          key: `${e.eventType}-${e.eventTime}-${i}`,
          tone,
          title: title(e),
          meta: [formatDateTime(e.eventTime), e.actorName].filter(Boolean).join(' · '),
          body: e.note,
        };
      })} />
    </Section>
  );
}
