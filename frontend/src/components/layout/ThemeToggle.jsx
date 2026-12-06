// Üst çubuktaki açık/koyu tema düğmesi.
import { Moon, Sun } from 'lucide-react';
import { useTheme } from '../../lib/theme.js';
import { cx } from '../ui/index.jsx';

export default function ThemeToggle({ className }) {
  const { theme, toggle } = useTheme();
  const dark = theme === 'dark';
  return (
    <button type="button" onClick={toggle} aria-label={dark ? 'Açık temaya geç' : 'Koyu temaya geç'}
      title={dark ? 'Açık tema' : 'Koyu tema'}
      className={cx('rounded-lg p-2 text-slate-500 hover:bg-slate-100 hover:text-slate-800',
        'focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-brand-500', className)}>
      {dark ? <Sun className="h-5 w-5" aria-hidden="true" /> : <Moon className="h-5 w-5" aria-hidden="true" />}
    </button>
  );
}
