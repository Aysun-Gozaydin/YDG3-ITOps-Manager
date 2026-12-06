// Zimmet teslim tutanağına (yazdırılabilir sayfa) bağlantı. Satır tıklamasını tetiklemesin diye olay durdurulur.
import { Link } from 'react-router-dom';
import { FileText } from 'lucide-react';

export default function FormLink({ assignmentId, className = '' }) {
  return (
    <Link to={`/assignments/${assignmentId}/form`} onClick={(e) => e.stopPropagation()}
      className={`inline-flex items-center gap-1 text-xs font-medium text-brand-700 hover:underline ${className}`}>
      <FileText className="h-3.5 w-3.5" aria-hidden="true" /> Tutanak
    </Link>
  );
}
