// Cihaz detayının ortak parçaları. Hem tam sayfa (/assets/:id) hem de hızlı bakış çekmecesi bunları kullanır:
//   useAssetDetail  -> veriyi yükler, durumu ve pencereleri (düzenle, konum, durum onayı) yönetir
//   AssetActions    -> zimmet / konum / durum düğmeleri (yalnızca Admin ve BT)
//   AssetTabs       -> sekmeler ve sekme içerikleri
// Yetki backend'de de kontrol edilir; burada yalnızca kullanıcının yapamayacağı düğmeler gizlenir.
import { useState } from 'react';
import { Ban, CheckCircle2, MapPin, Wrench } from 'lucide-react';
import api, { errorMessage } from '../../api/client.js';
import { useAuth } from '../../auth/AuthContext.jsx';
import { isAdmin, isStaff } from '../../lib/roles.js';
import useApi, { formatDate, formatDateTime } from '../../lib/useApi.js';
import { ASSET_STATUS, CONDITION, formatMoney, SPEC_TYPE, WARRANTY_STATE } from '../../lib/labels.js';
import { Button, Skeleton } from '../ui/index.jsx';
import { ConfirmDialog, DescriptionList, EmptyState, Section, StatusBadge, Tabs, Timeline, useToast } from '../ui/kit.jsx';
import AssetFormModal from './AssetFormModal.jsx';
import LocationModal from './LocationModal.jsx';
import { specRows } from './specFields.js';
import AssetAssignmentsTab, { AssignmentActions } from '../assignments/AssetAssignmentsTab.jsx';
import AssetServiceTab from '../maintenance/AssetServiceTab.jsx';

/** Konum nesnesini "Bina / Kat / Oda" metnine çevirir. */
export const place = (l) => (l ? [l.building, l.floor, l.room].filter(Boolean).join(' / ') : null);

/**
 * Cihaz detayının durumu. onChanged: bir işlemden sonra (ör. liste) yenilensin diye çağrılır.
 * Dönen "modals" öğesi sayfanın/çekmecenin içine bir kez yerleştirilmelidir.
 */
export function useAssetDetail(assetId, onChanged) {
  const { user } = useAuth();
  const staff = isStaff(user);
  const toast = useToast();
  const [tab, setTab] = useState('overview');
  const [editing, setEditing] = useState(false);
  const [moving, setMoving] = useState(false);
  const [statusTarget, setStatusTarget] = useState(null);
  const [version, setVersion] = useState(0);   // her işlemden sonra artar -> veriler yeniden yüklenir

  const { data: asset, loading, error, reload } = useApi(
    () => (assetId ? api.get(`/assets/${assetId}`).then((r) => r.data) : Promise.resolve(null)), [assetId, version]);

  const refresh = () => { setVersion((v) => v + 1); onChanged?.(); };

  // Elle durum değişikliği (Arızalı / Kullanılabilir / Emekli). Backend audit log'a yazar.
  const changeStatus = async () => {
    try {
      await api.patch(`/assets/${assetId}/status`, { status: statusTarget });
      toast(`Durum: ${ASSET_STATUS[statusTarget][0]}`);
      refresh();
    } catch (e) {
      toast(errorMessage(e), 'error');
    } finally {
      setStatusTarget(null);
    }
  };

  const modals = asset && (
    <>
      <AssetFormModal open={editing} onClose={() => setEditing(false)} asset={asset} onSaved={refresh} />
      <LocationModal open={moving} onClose={() => setMoving(false)} asset={asset} onSaved={refresh} />
      <ConfirmDialog open={Boolean(statusTarget)} onClose={() => setStatusTarget(null)} onConfirm={changeStatus}
        danger={statusTarget === 'RETIRED'} confirmText={statusTarget === 'RETIRED' ? 'Emekliye ayır' : 'Onayla'}
        title={statusTarget === 'RETIRED' ? 'Cihaz emekliye ayrılsın mı?' : 'Durum değiştirilsin mi?'}
        message={statusTarget === 'RETIRED'
          ? 'Emekli cihaz silinmez ama bir daha zimmetlenemez ve durumu geri alınamaz.'
          : `Cihazın durumu “${statusTarget ? ASSET_STATUS[statusTarget][0] : ''}” olarak değişecek. İşlem denetim kaydına yazılır.`} />
    </>
  );

  return {
    user, staff, asset, loading, error, reload, tab, setTab, version, refresh, modals,
    edit: () => setEditing(true), move: () => setMoving(true), askStatus: setStatusTarget,
  };
}

/** İşlem düğmeleri. Emekli cihazda ve çalışan rolünde hiç görünmez. */
export function AssetActions({ ctl, className }) {
  const { asset: a, staff, user } = ctl;
  if (!a || !staff || a.status === 'RETIRED') return null;
  // Elle durum değişikliği yalnızca boştaki veya arızalı cihazda anlamlıdır (diğerlerini trigger yönetir).
  const canManual = ['AVAILABLE', 'FAULTY'].includes(a.status);
  return (
    <div className={className ?? 'flex flex-wrap gap-2'}>
      <AssignmentActions asset={a} onDone={ctl.refresh} />
      {isAdmin(user) && <Button size="sm" variant="secondary" onClick={ctl.move}><MapPin className="h-3.5 w-3.5" /> Konum değiştir</Button>}
      {canManual && a.status === 'AVAILABLE' && <Button size="sm" variant="secondary" onClick={() => ctl.askStatus('FAULTY')}><Wrench className="h-3.5 w-3.5" /> Arızalı işaretle</Button>}
      {canManual && a.status === 'FAULTY' && <Button size="sm" variant="secondary" onClick={() => ctl.askStatus('AVAILABLE')}><CheckCircle2 className="h-3.5 w-3.5" /> Kullanılabilir yap</Button>}
      {canManual && <Button size="sm" variant="ghost" className="text-red-600 hover:bg-red-50" onClick={() => ctl.askStatus('RETIRED')}><Ban className="h-3.5 w-3.5" /> Emekliye ayır</Button>}
    </div>
  );
}

/** Konum geçmişi sekmesi (yalnızca sekme açılınca yüklenir). */
function LocationTab({ ctl }) {
  const { asset: a, user } = ctl;
  const locations = useApi(() => api.get(`/assets/${a.assetId}/locations`).then((r) => r.data), [a.assetId, ctl.version]);
  return (
    <Section title="Konum geçmişi"
      action={isAdmin(user) && a.status !== 'RETIRED' && <Button size="sm" variant="secondary" onClick={ctl.move}><MapPin className="h-3.5 w-3.5" /> Yeni konum</Button>}>
      {locations.loading ? <Skeleton className="h-24 w-full" /> : (
        <Timeline empty="Konum kaydı yok" items={(locations.data ?? []).map((l) => ({
          key: l.locationId,
          title: place(l),
          tone: l.validTo ? 'muted' : 'brand',
          meta: `${formatDateTime(l.validFrom)} – ${l.validTo ? formatDateTime(l.validTo) : 'şu an'} · ${l.changedByName}`,
          body: l.note,
        }))} />
      )}
    </Section>
  );
}

/** Genel bilgiler sekmesi. */
function OverviewTab({ ctl, cols }) {
  const { asset: a, staff } = ctl;
  return (
    <>
      <Section title="Genel bilgiler">
        <DescriptionList cols={cols} items={[
          { label: 'Demirbaş etiketi', value: a.assetTag },
          { label: 'Kategori', value: `${a.categoryName} (${SPEC_TYPE[a.specType]})` },
          { label: 'Marka / model', value: `${a.brand} ${a.model}` },
          { label: 'Seri numarası', value: a.serialNumber },
          { label: 'Fiziksel durum', value: <StatusBadge dict={CONDITION} value={a.physicalCondition} /> },
          { label: 'Güncel konum', value: place(a.currentLocation) },
          { label: 'Zimmetli çalışan', value: a.holderName },
          a.activeAssignmentId && { label: 'Zimmet tarihi', value: formatDateTime(a.assignedAt) },
          a.activeAssignmentId && { label: 'Teslim onayı', value: a.acknowledgedAt ? formatDateTime(a.acknowledgedAt) : 'Bekliyor' },
          { label: 'Ortak kullanım', value: a.departmentName ?? 'Hayır' },
        ]} />
      </Section>
      {staff && (
        <Section title="Satın alma ve maliyet" className="border-t border-slate-100">
          <DescriptionList cols={cols} items={[
            { label: 'Tedarikçi', value: a.supplierName },
            { label: 'Fatura no', value: a.invoiceNumber },
            { label: 'Satın alma tarihi', value: formatDate(a.purchaseDate) },
            { label: 'Alış fiyatı', value: formatMoney(a.purchasePrice) },
            { label: 'Toplam bakım/servis maliyeti', value: formatMoney(a.totalMaintenanceCost) },
          ]} />
        </Section>
      )}
      {a.notes && <Section title="Notlar" className="border-t border-slate-100"><p className="whitespace-pre-wrap text-sm text-slate-600">{a.notes}</p></Section>}
      <p className="px-5 pb-5 text-xs text-slate-400">Kayıt: {formatDateTime(a.createdAt)} · Son güncelleme: {formatDateTime(a.updatedAt)}</p>
    </>
  );
}

/** Sekmeler + seçili sekmenin içeriği. extraTabs: sayfaya özel ek sekmeler [{key, label, render}]. */
export function AssetTabs({ ctl, cols = 2, extraTabs = [], tabsClassName = 'px-3' }) {
  const { asset: a, staff, tab, setTab } = ctl;
  const tabs = [
    { key: 'overview', label: 'Genel' },
    ...extraTabs,
    { key: 'specs', label: 'Teknik özellik' },
    staff && { key: 'location', label: 'Konum geçmişi' },
    staff && { key: 'assignments', label: 'Zimmet geçmişi' },
    staff && { key: 'service', label: 'Bakım ve arıza' },
    { key: 'warranty', label: 'Garanti' },
  ].filter(Boolean);
  const extra = extraTabs.find((t) => t.key === tab);

  return (
    <>
      <Tabs tabs={tabs} value={tab} onChange={setTab} className={tabsClassName} />
      {tab === 'overview' && <OverviewTab ctl={ctl} cols={cols} />}
      {extra && extra.render()}
      {tab === 'specs' && (
        <Section title={`Teknik özellikler · ${SPEC_TYPE[a.specType]}`}>
          {a.specType === 'NONE' ? <EmptyState title="Bu kategori teknik özellik taşımaz" />
            : Object.keys(a.specs ?? {}).length === 0
              ? <EmptyState title="Teknik özellik girilmemiş" action={staff && <Button size="sm" onClick={ctl.edit}>Özellik ekle</Button>} />
              : <DescriptionList cols={cols} items={specRows(a.specType, a.specs)} />}
        </Section>
      )}
      {tab === 'location' && <LocationTab ctl={ctl} />}
      {tab === 'assignments' && <AssetAssignmentsTab assetId={a.assetId} version={ctl.version} />}
      {tab === 'service' && <AssetServiceTab asset={a} onChanged={ctl.refresh} />}
      {tab === 'warranty' && (
        <Section title="Garanti">
          <DescriptionList cols={cols} items={[
            { label: 'Durum', value: <StatusBadge dict={WARRANTY_STATE} value={a.warrantyState} /> },
            { label: 'Kalan gün', value: a.warrantyDaysLeft != null && a.warrantyDaysLeft >= 0 ? `${a.warrantyDaysLeft} gün` : '—' },
            { label: 'Başlangıç', value: formatDate(a.warrantyStartDate) },
            { label: 'Bitiş', value: formatDate(a.warrantyEndDate) },
          ]} />
        </Section>
      )}
    </>
  );
}
