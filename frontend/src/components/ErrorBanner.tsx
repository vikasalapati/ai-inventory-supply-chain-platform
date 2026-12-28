import { AlertTriangle, RotateCcw } from 'lucide-react';
import { ApiError } from '@/api/client';
import { Button } from './Button';

export function ErrorBanner({ error, onRetry }: { error: unknown; onRetry?: () => void }) {
  const isApi = error instanceof ApiError;
  const title = isApi ? error.title : 'Something went wrong';
  const message =
    error instanceof Error ? error.message : 'Unable to reach the backend API. Is Spring Boot running?';

  return (
    <div
      role="alert"
      className="flex flex-col gap-3 rounded-xl border border-rose-200 bg-rose-50 p-4 text-rose-900 sm:flex-row sm:items-center sm:justify-between"
    >
      <div className="flex items-start gap-3">
        <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-rose-600" />
        <div>
          <p className="text-sm font-semibold">{title}</p>
          <p className="mt-0.5 text-sm text-rose-800">{message}</p>
          {isApi && error.traceId && (
            <p className="mt-1 font-mono text-xs text-rose-700">Trace ID: {error.traceId}</p>
          )}
        </div>
      </div>
      {onRetry && (
        <Button variant="secondary" size="sm" onClick={onRetry} className="shrink-0">
          <RotateCcw className="h-3.5 w-3.5" />
          Retry
        </Button>
      )}
    </div>
  );
}
