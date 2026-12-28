import { useState } from 'react';
import { ChevronDown, ChevronRight, FileText } from 'lucide-react';
import { Badge } from '@/components/Badge';
import { Card } from '@/components/Card';
import { EmptyState } from '@/components/EmptyState';
import { ErrorBanner } from '@/components/ErrorBanner';
import { TableSkeleton } from '@/components/LoadingSkeleton';
import { Pagination } from '@/components/Pagination';
import { formatDateTime } from '@/lib/format';
import { useDebouncedValue } from '@/lib/useDebouncedValue';
import { useAuditLogs } from './api';

export function AuditLogsPage() {
  const [entityType, setEntityType] = useState('');
  const [actorEmail, setActorEmail] = useState('');
  const debouncedEmail = useDebouncedValue(actorEmail, 300);
  const [page, setPage] = useState(0);
  const [expandedId, setExpandedId] = useState<string | null>(null);

  const logsQuery = useAuditLogs({
    entityType: entityType || undefined,
    actorEmail: debouncedEmail || undefined,
    page,
    size: 12,
  });

  function badgeVariant(action: string): 'success' | 'danger' | 'warning' | 'brand' | 'neutral' {
    if (action.includes('FAILED') || action.includes('REUSE')) return 'danger';
    if (action.includes('CREATED') || action.includes('SUCCEEDED')) return 'success';
    if (action.includes('UPDATED') || action.includes('LINKED')) return 'brand';
    return 'neutral';
  }

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">Audit Logs</h1>
        <p className="mt-1 text-sm text-slate-500">
          Append-only security and mutation history with before/after JSON snapshots and trace IDs.
        </p>
      </div>

      <Card>
        <div className="flex flex-col gap-3 border-b border-slate-200 px-5 py-4 sm:flex-row sm:items-center">
          <select
            aria-label="Filter by entity type"
            value={entityType}
            onChange={(e) => {
              setEntityType(e.target.value);
              setPage(0);
            }}
            className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
          >
            <option value="">All entities</option>
            <option value="USER">USER</option>
            <option value="PRODUCT">PRODUCT</option>
            <option value="CATEGORY">CATEGORY</option>
            <option value="WAREHOUSE">WAREHOUSE</option>
            <option value="SUPPLIER">SUPPLIER</option>
          </select>

          <input
            type="search"
            value={actorEmail}
            onChange={(e) => {
              setActorEmail(e.target.value);
              setPage(0);
            }}
            placeholder="Filter by actor email..."
            className="w-full max-w-xs rounded-lg border border-slate-300 px-3 py-2 text-sm"
          />
        </div>

        {logsQuery.isError && (
          <div className="p-5">
            <ErrorBanner error={logsQuery.error} onRetry={() => logsQuery.refetch()} />
          </div>
        )}

        {logsQuery.isLoading && <TableSkeleton rows={6} columns={5} />}

        {logsQuery.data && logsQuery.data.items.length === 0 && (
          <EmptyState
            icon={<FileText className="h-6 w-6" />}
            title="No audit entries found"
            description="Security events and data changes will appear here automatically."
          />
        )}

        {logsQuery.data && logsQuery.data.items.length > 0 && (
          <>
            <div className="divide-y divide-slate-100">
              {logsQuery.data.items.map((entry) => {
                const isExpanded = expandedId === entry.id;
                const hasDiff = Boolean(entry.beforeState || entry.afterState);
                return (
                  <div key={entry.id}>
                    <button
                      type="button"
                      onClick={() => setExpandedId(isExpanded ? null : entry.id)}
                      className="flex w-full cursor-pointer flex-col gap-2 px-5 py-3.5 text-left hover:bg-slate-50/80 sm:flex-row sm:items-center sm:justify-between"
                    >
                      <div className="flex items-start gap-2.5">
                        {hasDiff ? (
                          isExpanded ? (
                            <ChevronDown className="mt-0.5 h-4 w-4 text-slate-400" />
                          ) : (
                            <ChevronRight className="mt-0.5 h-4 w-4 text-slate-400" />
                          )
                        ) : (
                          <span className="w-4" />
                        )}
                        <div>
                          <div className="flex flex-wrap items-center gap-2">
                            <Badge variant={badgeVariant(entry.action)}>{entry.action}</Badge>
                            <span className="font-mono text-xs text-slate-500">
                              {entry.entityType}
                            </span>
                          </div>
                          <p className="mt-1 text-xs text-slate-600">
                            Actor: <span className="font-medium text-slate-900">{entry.actorEmail ?? 'unknown'}</span>
                            {entry.traceId && (
                              <>
                                {' '}· Trace: <span className="font-mono">{entry.traceId}</span>
                              </>
                            )}
                          </p>
                        </div>
                      </div>
                      <span className="pl-6 text-xs whitespace-nowrap text-slate-500 sm:pl-0">
                        {formatDateTime(entry.createdAt)}
                      </span>
                    </button>

                    {isExpanded && hasDiff && (
                      <div className="grid gap-3 border-t border-slate-100 bg-slate-50 px-8 py-4 sm:grid-cols-2">
                        <div>
                          <p className="mb-1 text-[11px] font-semibold tracking-wide text-slate-500 uppercase">
                            Before State
                          </p>
                          <pre className="max-h-52 overflow-auto rounded-lg border border-slate-200 bg-white p-3 font-mono text-[11px] text-slate-700">
                            {entry.beforeState ? JSON.stringify(entry.beforeState, null, 2) : 'null'}
                          </pre>
                        </div>
                        <div>
                          <p className="mb-1 text-[11px] font-semibold tracking-wide text-slate-500 uppercase">
                            After State
                          </p>
                          <pre className="max-h-52 overflow-auto rounded-lg border border-slate-200 bg-white p-3 font-mono text-[11px] text-slate-700">
                            {entry.afterState ? JSON.stringify(entry.afterState, null, 2) : 'null'}
                          </pre>
                        </div>
                      </div>
                    )}
                  </div>
                );
              })}
            </div>
            <Pagination
              page={logsQuery.data.page}
              totalPages={logsQuery.data.totalPages}
              totalElements={logsQuery.data.totalElements}
              hasNext={logsQuery.data.hasNext}
              onPageChange={setPage}
            />
          </>
        )}
      </Card>
    </div>
  );
}
