// Parola değiştirme sayfası (ilk girişte zorunlu: mustChangePassword).
import { useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { ArrowLeft, KeyRound } from 'lucide-react';
import { useAuth } from '../auth/AuthContext.jsx';
import { errorMessage } from '../api/client.js';
import { Alert, Button, Card, Input, Logo } from '../components/ui/index.jsx';

export default function ChangePasswordPage() {
  const { user, changePassword, logout } = useAuth();
  const navigate = useNavigate();
  const forced = Boolean(user?.mustChangePassword);
  const [form, setForm] = useState({ current: '', next: '', confirm: '' });
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  const set = (key) => (e) => setForm((f) => ({ ...f, [key]: e.target.value }));

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    if (form.next !== form.confirm) {
      setError('Yeni parola ve tekrarı eşleşmiyor.');
      return;
    }
    setSubmitting(true);
    try {
      await changePassword(form.current, form.next);
      navigate('/', { replace: true });
    } catch (err) {
      setError(errorMessage(err, 'Parola değiştirilemedi.'));
    } finally {
      setForm({ current: '', next: '', confirm: '' });
      setSubmitting(false);
    }
  }

  return (
    <div className="flex min-h-full items-center justify-center px-4 py-12">
      <div className="w-full max-w-md">
        <div className="mb-8 flex justify-center"><Logo /></div>
        <Card className="p-6 sm:p-8">
          <span className="grid h-11 w-11 place-items-center rounded-xl bg-brand-50 text-brand-600">
            <KeyRound className="h-5 w-5" aria-hidden="true" />
          </span>
          <h1 className="mt-4 text-xl font-semibold tracking-tight text-slate-900">Parola değiştir</h1>
          <p className="mt-1 text-sm text-slate-500">
            {forced
              ? 'Hesabınız için geçici bir parola tanımlanmış. Devam etmeden önce yeni bir parola belirleyin.'
              : 'Mevcut parolanızı doğrulayıp yeni parolanızı belirleyin.'}
          </p>
          <form onSubmit={handleSubmit} className="mt-6 space-y-5">
            <Input label="Mevcut parola" type="password" autoComplete="current-password" required
              value={form.current} onChange={set('current')} />
            <Input label="Yeni parola" type="password" autoComplete="new-password" required minLength={8}
              hint="En az 8 karakter." value={form.next} onChange={set('next')} />
            <Input label="Yeni parola (tekrar)" type="password" autoComplete="new-password" required minLength={8}
              value={form.confirm} onChange={set('confirm')} />
            <Alert title="Parola değiştirilemedi">{error}</Alert>
            <Button type="submit" loading={submitting} className="w-full">
              {submitting ? 'Kaydediliyor…' : 'Parolayı değiştir'}
            </Button>
          </form>
        </Card>
        <div className="mt-6 text-center text-sm">
          {forced ? (
            <button onClick={logout} className="rounded text-slate-500 hover:text-slate-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-500">
              Çıkış yap
            </button>
          ) : (
            <Link to="/" className="inline-flex items-center gap-1.5 rounded text-slate-500 hover:text-slate-800 focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-500">
              <ArrowLeft className="h-4 w-4" aria-hidden="true" /> Panele dön
            </Link>
          )}
        </div>
      </div>
    </div>
  );
}
