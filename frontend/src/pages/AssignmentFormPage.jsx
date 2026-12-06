// Yazdırılabilir zimmet teslim tutanağı (/assignments/:assignmentId/form). Tarayıcının "Yazdır" penceresinden
// kâğıda veya PDF'e alınır (ayrı PDF kütüphanesi yok). Veri: GET /assignments/{id}; çalışan yalnızca kendi
// zimmetini açabilir (backend 403). Renkler temadan bağımsızdır (gray/white/black), koyu temada da düzgün basılır.
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, Printer } from 'lucide-react';
import api from '../api/client.js';
import useApi, { formatDateTime } from '../lib/useApi.js';
import { CONDITION, label } from '../lib/labels.js';
import ErrorState from '../components/ErrorState.jsx';

/** Etiket + değer satırı. */
function Row({ title, children }) {
  return (
    <div className="grid grid-cols-[11rem_1fr] gap-3 border-b border-gray-200 py-1.5 text-sm">
      <span className="text-gray-500">{title}</span>
      <span className="font-medium text-gray-900">{children ?? '—'}</span>
    </div>
  );
}

function Block({ title, children }) {
  return (
    <section className="mt-6 break-inside-avoid">
      <h2 className="mb-2 text-xs font-bold uppercase tracking-wider text-gray-700">{title}</h2>
      {children}
    </section>
  );
}

/** İmza alanı (kâğıt üzerinde ıslak imza için boş çizgi). */
function Signature({ title, name }) {
  return (
    <div className="text-sm">
      <p className="text-gray-500">{title}</p>
      <p className="mt-1 font-medium text-gray-900">{name}</p>
      <div className="mt-12 border-t border-gray-400 pt-1 text-xs text-gray-500">İmza</div>
    </div>
  );
}

export default function AssignmentFormPage() {
  const { assignmentId } = useParams();
  const { data: z, loading, error, reload } = useApi(() => api.get(`/assignments/${assignmentId}`).then((r) => r.data), [assignmentId]);

  if (error) return <div className="mx-auto max-w-3xl p-6"><ErrorState message={error} onRetry={reload} /></div>;
  if (loading || !z) return <div className="p-6 text-sm text-gray-500" role="status">Yükleniyor…</div>;

  const returned = Boolean(z.returnedAt);
  return (
    <div className="min-h-full bg-gray-100 py-6 print:bg-white print:py-0">
      {/* Ekranda görünen, kâğıda basılmayan araç çubuğu */}
      <div className="mx-auto mb-4 flex max-w-[210mm] items-center justify-between px-4 print:hidden">
        <Link to={-1} onClick={(e) => { e.preventDefault(); window.history.back(); }}
          className="inline-flex items-center gap-1.5 text-sm text-gray-600 hover:text-gray-900">
          <ArrowLeft className="h-4 w-4" /> Geri
        </Link>
        <button onClick={() => window.print()}
          className="inline-flex items-center gap-2 rounded-lg bg-indigo-600 px-4 py-2 text-sm font-medium text-white hover:bg-indigo-500">
          <Printer className="h-4 w-4" /> Yazdır / PDF
        </button>
      </div>

      {/* A4 sayfa */}
      <article className="mx-auto max-w-[210mm] bg-white px-12 py-10 text-gray-900 shadow-sm print:max-w-none print:px-0 print:py-0 print:shadow-none">
        <header className="flex items-start justify-between border-b-2 border-gray-900 pb-4">
          <div>
            <p className="text-xs font-semibold uppercase tracking-widest text-gray-500">ITOps Manager · Bilgi Teknolojileri</p>
            <h1 className="mt-1 text-2xl font-bold">Zimmet Teslim Tutanağı</h1>
          </div>
          <div className="text-right text-sm">
            <p>Tutanak no: <b>Z-{String(z.assignmentId).padStart(6, '0')}</b></p>
            <p className="text-gray-500">Düzenlenme: {formatDateTime(new Date().toISOString())}</p>
          </div>
        </header>

        <Block title="1. Teslim alan çalışan">
          <Row title="Ad soyad">{z.employeeName}</Row>
          <Row title="Departman">{z.departmentName}</Row>
          <Row title="Unvan">{z.employeeTitle}</Row>
        </Block>

        <Block title="2. Cihaz bilgileri">
          <Row title="Demirbaş etiketi">{z.assetTag}</Row>
          <Row title="Kategori">{z.categoryName}</Row>
          <Row title="Marka / model">{z.brand} {z.model}</Row>
          <Row title="Seri numarası">{z.serialNumber}</Row>
        </Block>

        <Block title="3. Teslim">
          <Row title="Teslim tarihi">{formatDateTime(z.assignedAt)}</Row>
          <Row title="Teslim eden (BT)">{z.assignedByName}</Row>
          <Row title="Teslimdeki fiziksel durum">{label(CONDITION, z.deliveryCondition)}</Row>
          <Row title="Açıklama">{z.notes}</Row>
          <Row title="Sistemde dijital onay">{z.acknowledgedAt ? `${formatDateTime(z.acknowledgedAt)} tarihinde onaylandı` : 'Henüz onaylanmadı'}</Row>
        </Block>

        {returned && (
          <Block title="4. İade">
            <Row title="İade tarihi">{formatDateTime(z.returnedAt)}</Row>
            <Row title="İadeyi alan (BT)">{z.returnedByName}</Row>
            <Row title="İade türü">{z.returnType === 'TRANSFER' ? 'Başka çalışana devir' : 'Depoya iade'}</Row>
            <Row title="İadedeki fiziksel durum">{label(CONDITION, z.returnCondition)}</Row>
            <Row title="Hasar açıklaması">{z.damageDescription}</Row>
          </Block>
        )}

        <p className="mt-6 text-sm leading-relaxed text-gray-700">
          Yukarıda bilgileri yer alan cihazı çalışır ve belirtilen fiziksel durumda teslim aldığımı; kurum kurallarına uygun
          kullanacağımı, kaybolma veya arıza durumunda Bilgi Teknolojileri birimine bildireceğimi kabul ederim.
        </p>

        <div className="mt-10 grid grid-cols-2 gap-12 break-inside-avoid">
          <Signature title="Teslim eden" name={z.assignedByName} />
          <Signature title="Teslim alan" name={z.employeeName} />
        </div>

        <footer className="mt-10 border-t border-gray-200 pt-3 text-[11px] leading-snug text-gray-500">
          Bu belge ITOps Manager zimmet kaydından (#{z.assignmentId}) üretilmiştir. Sistemdeki dijital teslim onayı
          hukuki anlamda elektronik imza değildir; ıslak imzalı nüsha kurum arşivinde saklanır.
        </footer>
      </article>
    </div>
  );
}
