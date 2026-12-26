// Yeni destek talebi penceresi.
import { useEffect } from 'react';
import api from '../../api/client.js';
import { useAuth } from '../../auth/AuthContext.jsx';
import { isStaff } from '../../lib/roles.js';
import useApi from '../../lib/useApi.js';
import { useForm, nn, num } from '../../lib/forms.js';
import { options, PRIORITY, TICKET_CATEGORY, TICKET_TYPE } from '../../lib/labels.js';
import { Alert, Button } from '../ui/index.jsx';
import { Modal, SelectField, TextArea, TextField, useToast } from '../ui/kit.jsx';

const initial = { title: '', description: '', category: 'HARDWARE', ticketType: 'INCIDENT', priority: 'MEDIUM', assetId: '' };

/**
 * Yeni destek talebi. EMPLOYEE öncelik seçemez (alan gösterilmez; backend de reddeder) ve
 * yalnızca kendine zimmetli cihazları bağlayabilir.
 */
export default function NewTicketModal({ open, onClose, onCreated, assetId }) {
  const { user } = useAuth();
  const staff = isStaff(user);
  const toast = useToast();
  const { values, setValues, set, errors, formError, busy, submit } = useForm(initial);
  useEffect(() => { if (open) setValues({ ...initial, assetId: assetId ?? '' }); }, [open, assetId, setValues]);
  const assets = useApi(() => (!open ? Promise.resolve([])
    : staff ? api.get('/assets', { params: { size: 100, sort: 'assetTag,asc' } }).then((r) => r.data.content)
      : api.get('/assets/my').then((r) => r.data)), [open, staff]);

  const save = async (e) => {
    e.preventDefault();
    const body = {
      title: values.title, description: nn(values.description), category: values.category, ticketType: values.ticketType,
      assetId: num(values.assetId), ...(staff ? { priority: values.priority } : {}),
    };
    const d = await submit(() => api.post('/tickets', body).then((r) => r.data));
    if (d) { toast(`Talep #${d.ticket.ticketId} oluşturuldu`); onCreated?.(d.ticket); onClose(); }
  };

  return (
    <Modal open={open} onClose={onClose} title="Yeni destek talebi" description={staff ? undefined : 'Öncelik BT ekibi tarafından belirlenir.'}
      footer={<><Button variant="secondary" onClick={onClose}>Vazgeç</Button><Button type="submit" form="ticket-form" loading={busy}>Talebi oluştur</Button></>}>
      <form id="ticket-form" onSubmit={save} className="grid gap-4 sm:grid-cols-2" noValidate>
        {formError && <div className="sm:col-span-2"><Alert>{formError}</Alert></div>}
        <TextField data-testid="ticket-title" className="sm:col-span-2" label="Başlık" required value={values.title} onChange={set('title')} error={errors.title} maxLength={200}
          placeholder="Örn. Dizüstü bilgisayar açılmıyor" />
        <SelectField label="Kategori" value={values.category} onChange={set('category')} options={options(TICKET_CATEGORY)} />
        <SelectField label="Tür" value={values.ticketType} onChange={set('ticketType')} options={options(TICKET_TYPE)} />
        {staff && <SelectField label="Öncelik" value={values.priority} onChange={set('priority')} options={options(PRIORITY)} />}
        <SelectField className={staff ? '' : 'sm:col-span-2'} label="İlgili cihaz" value={values.assetId} onChange={set('assetId')}
          placeholder="Cihazla ilgili değil" hint={staff ? undefined : 'Yalnızca size zimmetli cihazlar listelenir.'}
          options={(assets.data ?? []).map((a) => ({ value: a.assetId, label: `${a.assetTag} · ${a.brand} ${a.model}` }))} />
        <TextArea className="sm:col-span-2" label="Açıklama" rows={5} value={values.description} onChange={set('description')} error={errors.description}
          placeholder="Sorunu, ne zaman başladığını ve denediklerinizi yazın." />
      </form>
    </Modal>
  );
}
