// Tema (açık / koyu) yönetimi.
// Seçim tarayıcıda (localStorage) hatırlanır; hiç seçilmediyse işletim sisteminin tercihi kullanılır.
// Tema, <html> etiketine "dark" sınıfı eklenerek uygulanır; renklerin karşılığı index.css içindedir.
import { useCallback, useEffect, useState } from 'react';

const STORAGE_KEY = 'itops.theme';

function readStored() {
  try {
    const value = localStorage.getItem(STORAGE_KEY);
    return value === 'dark' || value === 'light' ? value : null;
  } catch {
    return null; // gizli pencere vb.: depolama kapalı olabilir
  }
}

function systemTheme() {
  return window.matchMedia?.('(prefers-color-scheme: dark)').matches ? 'dark' : 'light';
}

function apply(theme) {
  document.documentElement.classList.toggle('dark', theme === 'dark');
}

/** Bileşenlerde: const { theme, toggle } = useTheme(); */
export function useTheme() {
  const [theme, setTheme] = useState(() => readStored() ?? systemTheme());

  useEffect(() => apply(theme), [theme]);

  const toggle = useCallback(() => {
    setTheme((current) => {
      const next = current === 'dark' ? 'light' : 'dark';
      try { localStorage.setItem(STORAGE_KEY, next); } catch { /* depolama kapalıysa yalnızca bu sekmede geçerli */ }
      return next;
    });
  }, []);

  return { theme, toggle };
}
