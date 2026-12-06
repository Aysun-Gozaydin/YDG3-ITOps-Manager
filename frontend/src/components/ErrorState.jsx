// Veri yüklenemediğinde gösterilen hata kutusu ("Tekrar dene" düğmesiyle).
import { RefreshCw, ServerCrash } from 'lucide-react';
import { Button, Card } from './ui/index.jsx';

export default function ErrorState({ message, onRetry }) {
  return (
    <Card className="flex flex-col items-center px-6 py-12 text-center" >
      <span className="grid h-12 w-12 place-items-center rounded-full bg-red-50 text-red-600">
        <ServerCrash className="h-6 w-6" aria-hidden="true" />
      </span>
      <h2 className="mt-4 text-base font-semibold text-slate-900">Veriler yüklenemedi</h2>
      <p role="alert" className="mt-1 max-w-md text-sm text-slate-500">{message}</p>
      {onRetry && (
        <Button variant="secondary" className="mt-5" onClick={onRetry}>
          <RefreshCw className="h-4 w-4" aria-hidden="true" /> Tekrar dene
        </Button>
      )}
    </Card>
  );
}
