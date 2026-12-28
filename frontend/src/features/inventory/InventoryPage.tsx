import { useState } from 'react';
import { AlertTriangle, Boxes, CheckCircle2, Info } from 'lucide-react';
import { Badge } from '@/components/Badge';
import { Card } from '@/components/Card';
import { EmptyState } from '@/components/EmptyState';
import { ErrorBanner } from '@/components/ErrorBanner';
import { TableSkeleton } from '@/components/LoadingSkeleton';
import { Pagination } from '@/components/Pagination';
import { useWarehouses } from '@/features/warehouses/api';
import { formatDateTime } from '@/lib/format';
import { useInventoryBalances } from './api';

export function InventoryPage() {
  const [warehouseId, setWarehouseId] = useState('');
  const [lowStockOnly, setLowStockOnly] = useState(false);
  const [page, setPage] = useState(0);

  const warehousesQuery = useWarehouses(true);
  const balancesQuery = useInventoryBalances({
    warehouseId: warehouseId || undefined,
    lowStockOnly,
    page,
    size: 10,
  });

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">Stock Balances</h1>
        <p className="mt-1 text-sm text-slate-500">
          Real-time snapshot per SKU and warehouse. Available stock equals on-hand minus reserved.
        </p>
      </div>

      <div className="flex items-start gap-2.5 rounded-xl border border-brand-100 bg-brand-50/70 px-4 py-3 text-xs text-brand-700">
        <Info className="mt-0.5 h-4 w-4 shrink-0" />
        <p>
          <strong>Read-only in Milestone 2:</strong> Manual stock adjustments, transfers, and PO
          receiving arrive in <strong>Milestone 4</strong> through our append-only{' '}
          <code className="font-mono">stock_movements</code> ledger so counts can never be silently
          overwritten.
        </p>
      </div>

      <Card>
        <div className="flex flex-col gap-3 border-b border-slate-200 px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
          <div className="flex flex-wrap items-center gap-3">
            <select
              aria-label="Filter by warehouse"
              value={warehouseId}
              onChange={(e) => {
                setWarehouseId(e.target.value);
                setPage(0);
              }}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
            >
              <option value="">All active warehouses</option>
              {warehousesQuery.data?.map((wh) => (
                <option key={wh.id} value={wh.id}>
                  {wh.code} — {wh.name}
                </option>
              ))}
            </select>

            <label className="inline-flex cursor-pointer items-center gap-2 rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 select-none">
              <input
                type="checkbox"
                checked={lowStockOnly}
                onChange={(e) => {
                  setLowStockOnly(e.target.checked);
                  setPage(0);
                }}
                className="h-4 w-4 rounded border-slate-300 accent-amber-600"
              />
              Low stock only
            </label>
          </div>
          {balancesQuery.data && (
            <span className="text-xs font-medium text-slate-500">
              {balancesQuery.data.totalElements} balance records
            </span>
          )}
        </div>

        {balancesQuery.isError && (
          <div className="p-5">
            <ErrorBanner error={balancesQuery.error} onRetry={() => balancesQuery.refetch()} />
          </div>
        )}

        {balancesQuery.isLoading && <TableSkeleton rows={6} columns={7} />}

        {balancesQuery.data && balancesQuery.data.items.length === 0 && (
          <EmptyState
            icon={<Boxes className="h-6 w-6" />}
            title="No stock balances match your filter"
            description="Try clearing the warehouse filter or turning off the low-stock toggle."
          />
        )}

        {balancesQuery.data && balancesQuery.data.items.length > 0 && (
          <>
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                  <tr>
                    <th className="px-5 py-3">SKU / Product</th>
                    <th className="px-5 py-3">Warehouse</th>
                    <th className="px-5 py-3 text-right">On Hand</th>
                    <th className="px-5 py-3 text-right">Reserved</th>
                    <th className="px-5 py-3 text-right">Available</th>
                    <th className="px-5 py-3 text-right">Safety Stock</th>
                    <th className="px-5 py-3">Health</th>
                    <th className="px-5 py-3">Updated</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {balancesQuery.data.items.map((row) => (
                    <tr key={row.id} className="hover:bg-slate-50/80">
                      <td className="px-5 py-3.5">
                        <p className="font-mono text-xs font-semibold text-slate-900">{row.sku}</p>
                        <p className="text-slate-600">{row.productName}</p>
                      </td>
                      <td className="px-5 py-3.5">
                        <p className="font-medium text-slate-900">{row.warehouseCode}</p>
                        <p className="text-xs text-slate-500">{row.warehouseName}</p>
                      </td>
                      <td className="px-5 py-3.5 text-right font-mono text-slate-700">
                        {row.onHandQty}
                      </td>
                      <td className="px-5 py-3.5 text-right font-mono text-slate-500">
                        {row.reservedQty}
                      </td>
                      <td className="px-5 py-3.5 text-right font-mono font-semibold text-slate-900">
                        {row.availableQty}
                      </td>
                      <td className="px-5 py-3.5 text-right font-mono text-slate-500">
                        {row.safetyStock}
                      </td>
                      <td className="px-5 py-3.5">
                        {row.belowSafetyStock ? (
                          <Badge variant="warning">
                            <AlertTriangle className="h-3 w-3" />
                            Low stock
                          </Badge>
                        ) : (
                          <Badge variant="success">
                            <CheckCircle2 className="h-3 w-3" />
                            Healthy
                          </Badge>
                        )}
                      </td>
                      <td className="px-5 py-3.5 text-xs whitespace-nowrap text-slate-500">
                        {formatDateTime(row.updatedAt)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination
              page={balancesQuery.data.page}
              totalPages={balancesQuery.data.totalPages}
              totalElements={balancesQuery.data.totalElements}
              hasNext={balancesQuery.data.hasNext}
              onPageChange={setPage}
            />
          </>
        )}
      </Card>
    </div>
  );
}
