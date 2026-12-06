// Cihaza yeni konum (bina / kat / oda) ekleme penceresi. Yalnızca ADMIN (backend de denetler).
import { useEffect } from 'react';
import api from '../../api/client.js';
import { useForm, nn } from '../../lib/forms.js';
import { Alert, Button } from '../ui/index.jsx';
import { Modal, TextField, useToast } from '../ui/kit.jsx';

/** Yeni konum (yalnızca ADMIN). Önceki konum veritabanında otomatik kapanır. */
export default function LocationModal({ open, onClose, asset, onSaved }) {
  const toast = useToast();
  const { values, setValues, set, errors, formError, busy, submit } = useForm({ building: '', floor: '', room: '', note: '' });
  useEffect(() => {
    if (open) setValues({ building: '', floor: '', room: '', note: '' });
  }, [open, setValues]);

  const save = async (e) => {
    e.preventDefault();
    const ok = await submit((v) => api.post(`/assets/${asset.assetId}/locations`, {
      building: v.building, floor: nn(v.floor), room: nn(v.room), note: nn(v.note),
    }));
    if (ok) {
      toast('Konum güncellendi');
      onSaved?.();
      onClose();
    }
  };

  const current = asset?.currentLocation;
  return (
    <Modal open={open} onClose={onClose} title="Konum değiştir" size="sm"
      description={current ? `Şu an: ${[current.building, current.floor, current.room].filter(Boolean).join(' / ')}` : 'Cihazın kayıtlı konumu yok.'}
      footer={<>
        <Button variant="secondary" onClick={onClose}>Vazgeç</Button>
        <Button type="submit" form="location-form" loading={busy}>Kaydet</Button>
      </>}>
      <form id="location-form" onSubmit={save} className="grid gap-4 sm:grid-cols-2" noValidate>
        {formError && <div className="sm:col-span-2"><Alert>{formError}</Alert></div>}
        <TextField className="sm:col-span-2" label="Bina" required value={values.building} onChange={set('building')} error={errors.building} placeholder="Merkez Bina" />
        <TextField label="Kat" value={values.floor} onChange={set('floor')} error={errors.floor} placeholder="2" />
        <TextField label="Oda / bölüm" value={values.room} onChange={set('room')} error={errors.room} placeholder="201" />
        <TextField className="sm:col-span-2" label="Not" value={values.note} onChange={set('note')} error={errors.note} />
      </form>
    </Modal>
  );
}
