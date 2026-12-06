// Satın alma sayfası: tedarikçiler ve satın alma (fatura) kayıtları. Yazma yalnızca ADMIN (backend de denetler).
// Bir satın almaya birden çok cihaz bağlanabilir (assets.purchase_id); toplam tutar saklanmaz, cihaz fiyatlarından hesaplanır.
// Fatura dosyası yüklenmez, yalnızca fatura numarası tutulur.
import { useState } from 'react';
import { Pencil, Plus, Receipt, Truck } from 'lucide-react';
import api from '../api/client.js';
import { useAuth } from '../auth/AuthContext.jsx';
import { isAdmin } from '../lib/roles.js';
import useApi, { formatDate } from '../lib/useApi.js';
import usePaged from '../lib/usePaged.js';
import { nn, useForm } from '../lib/forms.js';
import { ASSET_STATUS, formatMoney } from '../lib/labels.js';
import { lower } from '../lib/organization.js';
import { Alert, Badge, Button, PageHeader, Skeleton } from '../components/ui/index.jsx';
import {
  Checkbox, DataGrid, DescriptionList, Drawer, EmptyState, FilterSelect, FormFooter, Modal, Pagination, SearchInput, Section,
  SelectField, StatusBadge, Tabs, TextField, useDebounced, useToast,
} from '../components/ui/kit.jsx';
import ErrorState from '../components/ErrorState.jsx';

const FULL = 'sm:col-span-2';

/** Yeni tedarikçi / düzenleme. supplier null ise yeni kayıt. Tedarikçi silinmez, pasife alınır. */
function SupplierModal({ supplier, onClose, onSaved }) {
  const toast = useToast();
  const { values, set, errors, formError, busy, submit } = useForm({
    name: supplier?.name ?? '', contactName: supplier?.contactName ?? '', phone: supplier?.phone ?? '',
    email: supplier?.email ?? '', address: supplier?.address ?? '', active: supplier?.active ?? true,
  });

  const save = async (e) => {
    e.preventDefault();
    const body = {
      name: values.name, contactName: nn(values.contactName), phone: nn(values.phone),
      email: nn(values.email), address: nn(values.address), active: values.active,
    };
    const ok = await submit(() => (supplier ? api.put(`/suppliers/${supplier.supplierId}`, body) : api.post('/suppliers', body)));
    if (ok) {
      toast(supplier ? 'Tedarikçi güncellendi' : 'Tedarikçi eklendi');
      onSaved();
      onClose();
    }
  };

  return (
    <Modal open onClose={onClose} title={supplier ? 'Tedarikçiyi düzenle' : 'Yeni tedarikçi'}
      footer={<FormFooter formId="sup-form" busy={busy} onClose={onClose} />}>
      <form id="sup-form" onSubmit={save} className="grid gap-4 sm:grid-cols-2" noValidate>
        {formError && <div className={FULL}><Alert>{formError}</Alert></div>}
        <TextField className={FULL} label="Firma adı" required value={values.name} onChange={set('name')} error={errors.name} />
        <TextField label="Yetkili" value={values.contactName} onChange={set('contactName')} error={errors.contactName} />
        <TextField label="Telefon" value={values.phone} onChange={set('phone')} error={errors.phone} />
        <TextField className={FULL} label="E-posta" type="email" value={values.email} onChange={set('email')} error={errors.email} />
        <TextField className={FULL} label="Adres" value={values.address} onChange={set('address')} error={errors.address} />
        {supplier && <Checkbox label="Aktif" checked={values.active} onChange={set('active')} />}
      </form>
    </Modal>
  );
}

/** Yeni satın alma (fatura başlığı). Cihazlar sonradan cihaz formundan bu faturaya bağlanır. */
function PurchaseModal({ onClose, onSaved }) {
  const toast = useToast();
  const suppliers = useApi(() => api.get('/suppliers', { params: { active: true } }).then((r) => r.data), []);
  const { values, set, errors, formError, busy, submit } = useForm({
    supplierId: '', invoiceNumber: '', purchaseDate: new Date().toISOString().slice(0, 10), notes: '',
  });

  const save = async (e) => {
    e.preventDefault();
    const ok = await submit((v) => api.post('/purchases', {
      supplierId: Number(v.supplierId) || null, invoiceNumber: v.invoiceNumber, purchaseDate: nn(v.purchaseDate), notes: nn(v.notes),
    }));
    if (ok) {
      toast('Satın alma kaydedildi');
      onSaved();
      onClose();
    }
  };

  return (
    <Modal open onClose={onClose} title="Yeni satın alma"
      description="Fatura dosyası yüklenmez; yalnızca fatura numarası tutulur. Cihazlar cihaz formundan bağlanır."
      footer={<FormFooter formId="pur-form" busy={busy} onClose={onClose} />}>
      <form id="pur-form" onSubmit={save} className="grid gap-4 sm:grid-cols-2" noValidate>
        {formError && <div className={FULL}><Alert>{formError}</Alert></div>}
        <SelectField className={FULL} label="Tedarikçi" required value={values.supplierId} onChange={set('supplierId')}
          error={errors.supplierId} placeholder="Seçin"
          options={(suppliers.data ?? []).map((s) => ({ value: s.supplierId, label: s.name }))} />
        <TextField label="Fatura no" required value={values.invoiceNumber} onChange={set('invoiceNumber')} error={errors.invoiceNumber} />
        <TextField label="Tarih" type="date" required value={values.purchaseDate} onChange={set('purchaseDate')} error={errors.purchaseDate} />
        <TextField className={FULL} label="Not" value={values.notes} onChange={set('notes')} error={errors.notes} />
      </form>
    </Modal>
  );
}

/** Satın alma detayı: fatura özeti ve bu faturaya bağlı cihazlar (fiyatlarıyla). */
function PurchaseDrawer({ id, onClose }) {
  const { data, loading } = useApi(() => (id ? api.get(`/purchases/${id}`).then((r) => r.data) : Promise.resolve(null)), [id]);
  const p = data?.purchase;
  return (
    <Drawer open={Boolean(id)} onClose={onClose} title={p ? `Fatura ${p.invoiceNumber}` : 'Satın alma'} subtitle={p?.supplierName}>
      {loading || !p ? <div className="p-5"><Skeleton className="h-40 w-full" /></div> : (
        <>
          <Section title="Özet">
            <DescriptionList items={[
              { label: 'Tedarikçi', value: p.supplierName },
              { label: 'Tarih', value: formatDate(p.purchaseDate) },
              { label: 'Cihaz sayısı', value: p.assetCount },
              { label: 'Toplam tutar', value: formatMoney(p.totalAmount) },
              { label: 'Kaydeden', value: p.createdByName },
              { label: 'Not', value: p.notes },
            ]} />
          </Section>
          <Section title="Bu faturadaki cihazlar" className="border-t border-slate-100">
            {data.assets.length === 0 ? <EmptyState title="Bağlı cihaz yok" /> : (
              <ul className="divide-y divide-slate-100 rounded-xl border border-slate-200">
                {data.assets.map((a) => (
                  <li key={a.assetId} className="flex items-center justify-between gap-3 px-4 py-3 text-sm">
                    <span><span className="font-medium text-slate-900">{a.assetTag}</span> <span className="text-slate-500">· {a.brand} {a.model}</span></span>
                    <span className="flex items-center gap-3">
                      <StatusBadge dict={ASSET_STATUS} value={a.status} />
                      <span className="text-slate-700">{formatMoney(a.purchasePrice)}</span>
                    </span>
                  </li>
                ))}
              </ul>
            )}
          </Section>
        </>
      )}
    </Drawer>
  );
}

const purchaseColumns = [
  { key: 'invoiceNumber', header: 'Fatura no', sortKey: 'invoiceNumber', render: (p) => <span className="font-medium text-slate-900">{p.invoiceNumber}</span> },
  { key: 'supplierName', header: 'Tedarikçi', sortKey: 'supplierName' },
  { key: 'purchaseDate', header: 'Tarih', sortKey: 'purchaseDate', render: (p) => formatDate(p.purchaseDate) },
  { key: 'assetCount', header: 'Cihaz', className: 'text-right' },
  { key: 'totalAmount', header: 'Tutar', className: 'text-right', render: (p) => formatMoney(p.totalAmount) },
];

export default function ProcurementPage() {
  const { user } = useAuth();
  const admin = isAdmin(user);
  const [tab, setTab] = useState('purchases');
  const [q, setQ] = useState('');
  const query = useDebounced(q);
  const [supplierId, setSupplierId] = useState();
  const [editSupplier, setEditSupplier] = useState(null);   // {} = yeni, tedarikçi nesnesi = düzenle
  const [newPurchase, setNewPurchase] = useState(false);
  const [openPurchase, setOpenPurchase] = useState(null);

  const suppliers = useApi(() => api.get('/suppliers').then((r) => r.data), []);
  const purchases = usePaged('/purchases', { q: tab === 'purchases' ? query : undefined, supplierId });
  // Tedarikçi listesi küçük olduğu için arama tarayıcıda yapılır
  const supplierRows = (suppliers.data ?? []).filter((s) => !query || [s.name, s.contactName, s.email].some((v) => lower(v).includes(lower(query))));

  const supplierColumns = [
    { key: 'name', header: 'Firma', render: (s) => (
      <span><span className="block font-medium text-slate-900">{s.name}</span><span className="text-xs text-slate-500">{s.email ?? ''}</span></span>) },
    { key: 'contactName', header: 'Yetkili' },
    { key: 'phone', header: 'Telefon' },
    { key: 'purchaseCount', header: 'Satın alma', className: 'text-right' },
    { key: 'active', header: 'Durum', render: (s) => <Badge tone={s.active ? 'success' : 'muted'}>{s.active ? 'Aktif' : 'Pasif'}</Badge> },
    admin && { key: 'edit', header: '', className: 'text-right', render: (s) => (
      <Button size="sm" variant="ghost" aria-label="Düzenle" onClick={(e) => { e.stopPropagation(); setEditSupplier(s); }}>
        <Pencil className="h-3.5 w-3.5" />
      </Button>) },
  ].filter(Boolean);

  const purchasesTab = purchases.error ? <ErrorState message={purchases.error} onRetry={purchases.reload} /> : (
    <DataGrid caption="Satın almalar" columns={purchaseColumns} rows={purchases.rows} loading={purchases.loading} rowKey={(p) => p.purchaseId}
      sort={purchases.sort} onSort={purchases.setSort} onRowClick={(p) => setOpenPurchase(p.purchaseId)}
      toolbar={<>
        <SearchInput value={q} onChange={setQ} placeholder="Fatura no veya tedarikçi…" className="w-full sm:w-72" />
        <FilterSelect value={supplierId} onChange={setSupplierId} placeholder="Tüm tedarikçiler"
          options={(suppliers.data ?? []).map((s) => ({ value: s.supplierId, label: s.name }))} />
      </>}
      empty={<EmptyState icon={Receipt} title="Satın alma kaydı yok" />}
      footer={purchases.pagination && <Pagination {...purchases.pagination} />} />
  );

  const suppliersTab = suppliers.error ? <ErrorState message={suppliers.error} onRetry={suppliers.reload} /> : (
    <DataGrid caption="Tedarikçiler" columns={supplierColumns} rows={supplierRows} loading={suppliers.loading} rowKey={(s) => s.supplierId}
      toolbar={<SearchInput value={q} onChange={setQ} placeholder="Firma, yetkili, e-posta…" className="w-full sm:w-72" />}
      empty={<EmptyState icon={Truck} title="Tedarikçi yok" />} />
  );

  return (
    <>
      <PageHeader title="Satın alma" description="Tedarikçiler ve faturalar"
        actions={admin && (tab === 'purchases'
          ? <Button onClick={() => setNewPurchase(true)}><Plus className="h-4 w-4" /> Yeni satın alma</Button>
          : <Button onClick={() => setEditSupplier({})}><Plus className="h-4 w-4" /> Yeni tedarikçi</Button>)} />
      <Tabs className="mb-4" value={tab} onChange={setTab} tabs={[
        { key: 'purchases', label: 'Satın almalar', count: purchases.pagination?.totalElements },
        { key: 'suppliers', label: 'Tedarikçiler', count: suppliers.data?.length },
      ]} />
      {tab === 'purchases' ? purchasesTab : suppliersTab}
      {editSupplier && (
        <SupplierModal supplier={editSupplier.supplierId ? editSupplier : null} onClose={() => setEditSupplier(null)} onSaved={suppliers.reload} />
      )}
      {newPurchase && <PurchaseModal onClose={() => setNewPurchase(false)} onSaved={() => { purchases.reload(); suppliers.reload(); }} />}
      <PurchaseDrawer id={openPurchase} onClose={() => setOpenPurchase(null)} />
    </>
  );
}
