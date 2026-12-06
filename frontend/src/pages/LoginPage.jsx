// Giriş sayfası: solda tanıtım paneli, sağda e-posta + parola formu. Parola yalnızca bellekte tutulur.
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { ClipboardCheck, LifeBuoy, ShieldCheck } from 'lucide-react';
import { useAuth } from '../auth/AuthContext.jsx';
import { errorMessage } from '../api/client.js';
import { Alert, Button, Input, Logo } from '../components/ui/index.jsx';
import ThemeToggle from '../components/layout/ThemeToggle.jsx';

const FEATURES = [
  { icon: ClipboardCheck, title: 'Envanter ve zimmet', text: 'Cihazların kimde, nerede ve hangi durumda olduğunu tek yerden izleyin.' },
  { icon: LifeBuoy, title: 'Destek talepleri', text: 'Talepleri önceliklendirin, atayın ve çözüm geçmişini kaybetmeyin.' },
  { icon: ShieldCheck, title: 'Rol bazlı güvenlik', text: 'Yönetici, BT personeli ve çalışan yalnızca yetkili olduğu veriyi görür.' },
];

export default function LoginPage() {
  const { login } = useAuth();
  const navigate = useNavigate();
  const [email, setEmail] = useState('');
  const [password, setPassword] = useState(''); // yalnızca bellekte; her denemeden sonra temizlenir
  const [error, setError] = useState('');
  const [submitting, setSubmitting] = useState(false);

  async function handleSubmit(e) {
    e.preventDefault();
    setError('');
    setSubmitting(true);
    try {
      const me = await login(email.trim(), password);
      navigate(me.mustChangePassword ? '/change-password' : '/', { replace: true });
    } catch (err) {
      setError(errorMessage(err, 'Giriş yapılamadı.'));
    } finally {
      setPassword('');
      setSubmitting(false);
    }
  }

  return (
    <div className="grid min-h-full lg:grid-cols-2">
      {/* Markali panel */}
      <section className="relative hidden overflow-hidden bg-indigo-950 lg:flex lg:flex-col lg:justify-between lg:p-12">
        <div aria-hidden="true" className="absolute inset-0 bg-[radial-gradient(ellipse_at_top_left,var(--color-indigo-600)_0%,transparent_55%),radial-gradient(ellipse_at_bottom_right,var(--color-indigo-800)_0%,transparent_60%)] opacity-90" />
        <div aria-hidden="true" className="absolute inset-0 bg-[linear-gradient(to_right,rgb(255_255_255/0.05)_1px,transparent_1px),linear-gradient(to_bottom,rgb(255_255_255/0.05)_1px,transparent_1px)] bg-[size:48px_48px] [mask-image:radial-gradient(ellipse_at_center,black_30%,transparent_75%)]" />
        <div className="relative"><Logo inverted /></div>
        <div className="relative max-w-md">
          <h1 className="text-4xl font-semibold leading-tight tracking-tight text-white">
            BT varlıklarınızı tek panelden yönetin.
          </h1>
          <p className="mt-4 text-base text-indigo-100/80">
            Envanter, zimmet, destek ve bakım süreçleri için kurumsal IT operasyon platformu.
          </p>
          <ul className="mt-10 space-y-5">
            {FEATURES.map(({ icon: Icon, title, text }) => (
              <li key={title} className="flex gap-4">
                <span className="grid h-10 w-10 shrink-0 place-items-center rounded-xl bg-white/10 text-white ring-1 ring-inset ring-white/15">
                  <Icon className="h-5 w-5" aria-hidden="true" />
                </span>
                <div>
                  <p className="font-medium text-white">{title}</p>
                  <p className="mt-0.5 text-sm text-indigo-100/75">{text}</p>
                </div>
              </li>
            ))}
          </ul>
        </div>
        <p className="relative text-xs text-indigo-100/60">© {new Date().getFullYear()} ITOps Manager</p>
      </section>

      {/* Giriş formu */}
      <section className="relative flex items-center justify-center px-4 py-12 sm:px-8">
        <ThemeToggle className="absolute right-4 top-4" />
        <div className="w-full max-w-sm">
          <div className="mb-8 lg:hidden"><Logo /></div>
          <h2 className="text-2xl font-semibold tracking-tight text-slate-900">Tekrar hoş geldiniz</h2>
          <p className="mt-1.5 text-sm text-slate-500">Devam etmek için kurumsal e-posta adresinizle giriş yapın.</p>

          <form onSubmit={handleSubmit} className="mt-8 space-y-5" noValidate={false}>
            <Input label="E-posta" type="email" name="email" autoComplete="username" required
              placeholder="ad.soyad@kurum.local" value={email} onChange={(e) => setEmail(e.target.value)} />
            <Input label="Parola" type="password" name="password" autoComplete="current-password" required
              placeholder="••••••••" value={password} onChange={(e) => setPassword(e.target.value)} />
            <Alert title="Giriş başarısız">{error}</Alert>
            <Button type="submit" loading={submitting} className="w-full">
              {submitting ? 'Giriş yapılıyor…' : 'Giriş yap'}
            </Button>
          </form>
          <p className="mt-8 text-center text-xs text-slate-500">
            Hesabınız yoksa veya erişiminiz kilitlendiyse BT birimine başvurun.
          </p>
        </div>
      </section>
    </div>
  );
}
