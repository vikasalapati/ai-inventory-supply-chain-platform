import { useState } from 'react';
import { Link } from 'react-router-dom';
import { AlertTriangle, BellRing, Check, Eye } from 'lucide-react';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { EmptyState } from '@/components/EmptyState';
import { ErrorBanner } from '@/components/ErrorBanner';
import { TableSkeleton } from '@/components/LoadingSkeleton';
import { Pagination } from '@/components/Pagination';
import { useToast } from '@/components/Toast';
import { useAuth } from '@/features/auth/AuthContext';
import { formatDateTime } from '@/lib/format';
import { useReorderAlerts, useUpdateAlertStatus } from './api';

export function AlertsPage() {
  const { hasAnyRole } = useAuth();
  const { showSuccess } = useToast();
  const canManage = hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT');

  const [status, setStatus] = useState('OPEN');
  const [severity, setSeverity] = useState('');
  const [page, setPage] = useState(0);

  const alertsQuery = useReorderAlerts({
    status: status || undefined,
    severity: severity || undefined,
    page,
    size: 12,
  });
  const updateStatus = useUpdateAlertStatus();

  function severityBadge(sev: string): 'danger' | 'warning' | 'brand' {
    if (sev === 'CRITICAL') return 'danger';
    if (sev === 'HIGH') return 'warning';
    return 'brand';
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Reorder Alerts</h1>
          <p className="mt-1 text-sm text-slate-500">
            Automatically raised when available stock drops below safety stock, and auto-resolved on restock.
          </p>
        </div>
        <Link to="/purchase-orders">
          <Button variant="secondary">Go to Purchase Orders</Button>
        </Link>
      </div>

      <Card>
        <div className="flex flex-wrap gap-3 border-b border-slate-200 px-5 py-4">
          <select
            aria-label="Filter by status"
            value={status}
            onChange={(e) => {
              setStatus(e.target.value);
              setPage(0);
            }}
            className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
          >
            <option value="">All statuses</option>
            <option value="OPEN">OPEN</option>
            <option value="ACKNOWLEDGED">ACKNOWLEDGED</option>
            <option value="RESOLVED">RESOLVED</option>
          </select>

          <select
            aria-label="Filter by severity"
            value={severity}
            onChange={(e) => {
              setSeverity(e.target.value);
              setPage(0);
            }}
            className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
          >
            <option value="">All severities</option>
            <option value="CRITICAL">CRITICAL</option>
            <option value="HIGH">HIGH</option>
            <option value="MEDIUM">MEDIUM</option>
          </select>
        </div>

        {alertsQuery.isError && (
          <div className="p-5">
            <ErrorBanner error={alertsQuery.error} onRetry={() => alertsQuery.refetch()} />
          </div>
        )}
        {alertsQuery.isLoading && <TableSkeleton rows={5} columns={6} />}
        {alertsQuery.data && alertsQuery.data.items.length === 0 && (
          <EmptyState
            icon={<BellRing className="h-6 w-6" />}
            title="No alerts matching this filter"
            description="All filtered SKUs are healthy right now."
          />
        )}

        {alertsQuery.data && alertsQuery.data.items.length > 0 && (
          <>
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                  <tr>
                    <th className="px-5 py-3">Severity</th>
                    <th className="px-5 py-3">SKU / Warehouse</th>
                    <th className="px-5 py-3 text-right">Available / Safety</th>
                    <th className="px-5 py-3 text-right">Suggested Qty</th>
                    <th className="px-5 py-3">Status</th>
                    <th className="px-5 py-3">Created</th>
                    {canManage && <th className="px-5 py-3 text-right">Actions</th>}
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {alertsQuery.data.items.map((alert) => (
                    <tr key={alert.id} className="hover:bg-slate-50/80">
                      <td className="px-5 py-3.5">
                        <Badge variant={severityBadge(alert.severity)}>
                          <AlertTriangle className="h-3 w-3" />
                          {alert.severity}
                        </Badge>
                      </td>
                      <td className="px-5 py-3.5">
                        <p className="font-mono text-xs font-semibold text-slate-900">
                          {alert.sku} · <span className="font-sans font-normal text-slate-600">{alert.warehouseCode}</span>
                        </p>
                        <p className="text-slate-600">{alert.productName}</p>
                      </td>
                      <td className="px-5 py-3.5 text-right font-mono">
                        <strong className="text-slate-900">{alert.currentAvailableQty}</strong>{' '}
                        <span className="text-slate-400">/ {alert.safetyStockQty}</span>
                      </td>
                      <td className="px-5 py-3.5 text-right font-mono font-semibold text-brand-700">
                        {alert.suggestedOrderQty}
                      </td>
                      <td className="px-5 py-3.5">
                        <Badge variant={alert.status === 'RESOLVED' ? 'success' : 'neutral'}>
                          {alert.status}
                        </Badge>
                      </td>
                      <td className="px-5 py-3.5 text-xs whitespace-nowrap text-slate-500">
                        {formatDateTime(alert.createdAt)}
                      </td>
                      {canManage && (
                        <td className="px-5 py-3.5 text-right whitespace-nowrap">
                          {alert.status === 'OPEN' && (
                            <Button
                              variant="ghost"
                              size="sm"
                              disabled={updateStatus.isPending}
                              onClick={async () => {
                                await updateStatus.mutateAsync({ id: alert.id, status: 'ACKNOWLEDGED' });
                                showSuccess(`Acknowledged alert for ${alert.sku}`);
                              }}
                            >
                              <Eye className="h-3.5 w-3.5" />
                              Acknowledge
                            </Button>
                          )}
                          {alert.status !== 'RESOLVED' && (
                            <Button
                              variant="ghost"
                              size="sm"
                              disabled={updateStatus.isPending}
                              onClick={async () => {
                                await updateStatus.mutateAsync({ id: alert.id, status: 'RESOLVED' });
                                showSuccess(`Resolved alert for ${alert.sku}`);
                              }}
                            >
                              <Check className="h-3.5 w-3.5" />
                              Resolve
                            </Button>
                          )}
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination
              page={alertsQuery.data.page}
              totalPages={alertsQuery.data.totalPages}
              totalElements={alertsQuery.data.totalElements}
              hasNext={alertsQuery.data.hasNext}
              onPageChange={setPage}
            />
          </>
        )}
      </Card>
    </div>
  );
}
