// Form yardımcıları: useForm (değerler, alan hataları, gönderme durumu) ve boş metni null'a çeviren nn / num.
import { useState } from 'react';
import { errorMessage } from '../api/client.js';

/** Form durumu + backend alan hataları. submit(fn) hata olursa fieldErrors / genel mesaj doldurur. */
export function useForm(initial) {
  const [values, setValues] = useState(initial);
  const [errors, setErrors] = useState({});
  const [formError, setFormError] = useState('');
  const [busy, setBusy] = useState(false);

  const set = (name) => (e) => {
    const v = e?.target ? (e.target.type === 'checkbox' ? e.target.checked : e.target.value) : e;
    setValues((s) => ({ ...s, [name]: v }));
    setErrors((s) => ({ ...s, [name]: undefined }));
  };

  /** fn başarılıysa sonucunu döner; hata olursa null döner (mesaj formda gösterilir). */
  const submit = async (fn) => {
    setBusy(true);
    setFormError('');
    setErrors({});
    try {
      return await fn(values);
    } catch (e) {
      const data = e?.response?.data;
      if (data?.fieldErrors) setErrors(data.fieldErrors);
      setFormError(data?.fieldErrors ? 'Lütfen işaretli alanları düzeltin.' : errorMessage(e));
      return null;
    } finally {
      setBusy(false);
    }
  };

  return { values, setValues, set, errors, setErrors, formError, setFormError, busy, submit };
}

/** '' -> null */
export const nn = (v) => (v === '' || v === undefined ? null : v);
/** '' -> null, aksi halde Number */
export const num = (v) => (v === '' || v === null || v === undefined ? null : Number(v));
