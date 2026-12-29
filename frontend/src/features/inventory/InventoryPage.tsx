import { useState } from 'react';
import {
  AlertTriangle,
  ArrowLeftRight,
  Boxes,
  CheckCircle2,
  ClipboardList,
  SlidersHorizontal,
} from 'lucide-react';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { EmptyState } from '@/components/EmptyState';
import { ErrorBanner } from '@/components/ErrorBanner';
import { TableSkeleton } from '@/components/LoadingSkeleton';
import { Modal } from '@/components/Modal';
import { Pagination } from '@/components/Pagination';
import { useToast } from '@/components/Toast';
import { useAuth } from '@/features/auth/AuthContext';
import { useProducts } from '@/features/products/api';
import { useWarehouses } from '@/features/warehouses/api';
import { formatDateTime } from '@/lib/format';
import {
  useAdjustStock,
  useInventoryBalances,
  useStockMovements,
  useTransferStock,
} from './api';

export function InventoryPage() {
  const { hasAnyRole } = useAuth();
  const { showSuccess } = useToast();
  const canMutateStock = hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER');

  const [tab, setTab] = useState<'balances' | 'ledger'>('balances');
  const [warehouseId, setWarehouseId] = useState('');
  const [lowStockOnly, setLowStockOnly] = useState(false);
  const [movementType, setMovementType] = useState('');
  const [balancesPage, setBalancesPage] = useState(0);
  const [ledgerPage, setLedgerPage] = useState(0);

  // Adjust modal state
  const [adjustOpen, setAdjustOpen] = useState(false);
  const [adjustKey, setAdjustKey] = useState('');
  const [adjustProductId, setAdjustProductId] = useState('');
  const [adjustWarehouseId, setAdjustWarehouseId] = useState('');
  const [adjustType, setAdjustType] = useState<'ADJUSTMENT_IN' | 'ADJUSTMENT_OUT'>('ADJUSTMENT_IN');
  const [adjustQty, setAdjustQty] = useState(1);
  const [adjustReason, setAdjustReason] = useState('');
  const [adjustError, setAdjustError] = useState<unknown>(null);

  // Transfer modal state
  const [transferOpen, setTransferOpen] = useState(false);
  const [transferKey, setTransferKey] = useState('');
  const [transferProductId, setTransferProductId] = useState('');
  const [fromWhId, setFromWhId] = useState('');
  const [toWhId, setToWhId] = useState('');
  const [transferQty, setTransferQty] = useState(1);
  const [transferReason, setTransferReason] = useState('');
  const [transferError, setTransferError] = useState<unknown>(null);

  const warehousesQuery = useWarehouses(true);
  const productsQuery = useProducts({ active: true, page: 0, size: 100, sortBy: 'sku', direction: 'asc' });

  const balancesQuery = useInventoryBalances({
    warehouseId: warehouseId || undefined,
    lowStockOnly,
    page: balancesPage,
    size: 10,
  });

  const movementsQuery = useStockMovements({
    warehouseId: warehouseId || undefined,
    movementType: movementType || undefined,
    page: ledgerPage,
    size: 12,
  });

  const adjustMutation = useAdjustStock();
  const transferMutation = useTransferStock();

  function openAdjust() {
    setAdjustError(null);
    setAdjustKey(crypto.randomUUID());
    setAdjustProductId(productsQuery.data?.items[0]?.id ?? '');
    setAdjustWarehouseId(warehousesQuery.data?.[0]?.id ?? '');
    setAdjustType('ADJUSTMENT_IN');
    setAdjustQty(1);
    setAdjustReason('');
    setAdjustOpen(true);
  }

  function openTransfer() {
    setTransferError(null);
    setTransferKey(crypto.randomUUID());
    setTransferProductId(productsQuery.data?.items[0]?.id ?? '');
    setFromWhId(warehousesQuery.data?.[0]?.id ?? '');
    setToWhId(warehousesQuery.data?.[1]?.id ?? warehousesQuery.data?.[0]?.id ?? '');
    setTransferQty(1);
    setTransferReason('');
    setTransferOpen(true);
  }

  async function submitAdjust(e: React.FormEvent) {
    e.preventDefault();
    setAdjustError(null);
    try {
      const res = await adjustMutation.mutateAsync({
        idempotencyKey: adjustKey,
        input: {
          productId: adjustProductId,
          warehouseId: adjustWarehouseId,
          movementType: adjustType,
          quantity: adjustQty,
          reason: adjustReason,
        },
      });
      showSuccess(`Recorded ${res.movementType} (${res.quantityDelta > 0 ? '+' : ''}${res.quantityDelta}) for ${res.sku}`);
      setAdjustOpen(false);
    } catch (err) {
      setAdjustError(err);
    }
  }

  async function submitTransfer(e: React.FormEvent) {
    e.preventDefault();
    setTransferError(null);
    try {
      await transferMutation.mutateAsync({
        idempotencyKey: transferKey,
        input: {
          productId: transferProductId,
          fromWarehouseId: fromWhId,
          toWarehouseId: toWhId,
          quantity: transferQty,
          reason: transferReason || undefined,
        },
      });
      showSuccess(`Transferred ${transferQty} units atomically.`);
      setTransferOpen(false);
    } catch (err) {
      setTransferError(err);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Inventory &amp; Ledger</h1>
          <p className="mt-1 text-sm text-slate-500">
            Every balance update writes an append-only <code className="font-mono">stock_movements</code> entry with optimistic locking.
          </p>
        </div>

        {canMutateStock ? (
          <div className="flex flex-wrap gap-2">
            <Button variant="secondary" onClick={openTransfer}>
              <ArrowLeftRight className="h-4 w-4" />
              Transfer Stock
            </Button>
            <Button onClick={openAdjust}>
              <SlidersHorizontal className="h-4 w-4" />
              Adjust Stock
            </Button>
          </div>
        ) : (
          <Badge variant="neutral">Warehouse Manager or Admin required to adjust</Badge>
        )}
      </div>

      {/* Tab switcher */}
      <div className="inline-flex rounded-lg border border-slate-200 bg-white p-1">
        <button
          type="button"
          onClick={() => setTab('balances')}
          className={`inline-flex cursor-pointer items-center gap-2 rounded-md px-3.5 py-1.5 text-sm font-medium transition-colors ${
            tab === 'balances' ? 'bg-brand-50 text-brand-700' : 'text-slate-600 hover:text-slate-900'
          }`}
        >
          <Boxes className="h-4 w-4" />
          Stock Balances
        </button>
        <button
          type="button"
          onClick={() => setTab('ledger')}
          className={`inline-flex cursor-pointer items-center gap-2 rounded-md px-3.5 py-1.5 text-sm font-medium transition-colors ${
            tab === 'ledger' ? 'bg-brand-50 text-brand-700' : 'text-slate-600 hover:text-slate-900'
          }`}
        >
          <ClipboardList className="h-4 w-4" />
          Movement Ledger
        </button>
      </div>

      <Card>
        <div className="flex flex-wrap items-center gap-3 border-b border-slate-200 px-5 py-4">
          <select
            aria-label="Filter by warehouse"
            value={warehouseId}
            onChange={(e) => {
              setWarehouseId(e.target.value);
              setBalancesPage(0);
              setLedgerPage(0);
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

          {tab === 'balances' ? (
            <label className="inline-flex cursor-pointer items-center gap-2 rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700 select-none">
              <input
                type="checkbox"
                checked={lowStockOnly}
                onChange={(e) => {
                  setLowStockOnly(e.target.checked);
                  setBalancesPage(0);
                }}
                className="h-4 w-4 rounded border-slate-300 accent-amber-600"
              />
              Low stock only
            </label>
          ) : (
            <select
              aria-label="Filter by movement type"
              value={movementType}
              onChange={(e) => {
                setMovementType(e.target.value);
                setLedgerPage(0);
              }}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
            >
              <option value="">All movement types</option>
              <option value="RECEIPT">RECEIPT</option>
              <option value="SALE">SALE</option>
              <option value="TRANSFER_IN">TRANSFER_IN</option>
              <option value="TRANSFER_OUT">TRANSFER_OUT</option>
              <option value="ADJUSTMENT_IN">ADJUSTMENT_IN</option>
              <option value="ADJUSTMENT_OUT">ADJUSTMENT_OUT</option>
            </select>
          )}
        </div>

        {tab === 'balances' && (
          <>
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
                description="Try clearing filters or record an adjustment."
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
                          <td className="px-5 py-3.5 text-right font-mono text-slate-700">{row.onHandQty}</td>
                          <td className="px-5 py-3.5 text-right font-mono text-slate-500">{row.reservedQty}</td>
                          <td className="px-5 py-3.5 text-right font-mono font-semibold text-slate-900">{row.availableQty}</td>
                          <td className="px-5 py-3.5 text-right font-mono text-slate-500">{row.safetyStock}</td>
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
                  onPageChange={setBalancesPage}
                />
              </>
            )}
          </>
        )}

        {tab === 'ledger' && (
          <>
            {movementsQuery.isError && (
              <div className="p-5">
                <ErrorBanner error={movementsQuery.error} onRetry={() => movementsQuery.refetch()} />
              </div>
            )}
            {movementsQuery.isLoading && <TableSkeleton rows={6} columns={6} />}
            {movementsQuery.data && movementsQuery.data.items.length === 0 && (
              <EmptyState
                icon={<ClipboardList className="h-6 w-6" />}
                title="No ledger entries yet"
                description="Adjustments, transfers, PO receipts, and sales appear here permanently."
              />
            )}
            {movementsQuery.data && movementsQuery.data.items.length > 0 && (
              <>
                <div className="overflow-x-auto">
                  <table className="min-w-full divide-y divide-slate-200 text-sm">
                    <thead className="bg-slate-50 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                      <tr>
                        <th className="px-5 py-3">Type</th>
                        <th className="px-5 py-3">SKU / Warehouse</th>
                        <th className="px-5 py-3 text-right">Delta</th>
                        <th className="px-5 py-3 text-right">Balance After</th>
                        <th className="px-5 py-3">Reason / Reference</th>
                        <th className="px-5 py-3">Timestamp</th>
                      </tr>
                    </thead>
                    <tbody className="divide-y divide-slate-100 bg-white">
                      {movementsQuery.data.items.map((m) => (
                        <tr key={m.id} className="hover:bg-slate-50/80">
                          <td className="px-5 py-3.5">
                            <Badge variant={m.quantityDelta > 0 ? 'success' : 'warning'}>
                              {m.movementType}
                            </Badge>
                          </td>
                          <td className="px-5 py-3.5">
                            <p className="font-mono text-xs font-semibold text-slate-900">
                              {m.sku} · <span className="font-sans font-normal text-slate-600">{m.warehouseCode}</span>
                            </p>
                            <p className="text-xs text-slate-500">{m.productName}</p>
                          </td>
                          <td
                            className={`px-5 py-3.5 text-right font-mono font-semibold ${
                              m.quantityDelta > 0 ? 'text-emerald-700' : 'text-rose-700'
                            }`}
                          >
                            {m.quantityDelta > 0 ? `+${m.quantityDelta}` : m.quantityDelta}
                          </td>
                          <td className="px-5 py-3.5 text-right font-mono text-slate-800">
                            {m.balanceAfter}
                          </td>
                          <td className="px-5 py-3.5 text-xs text-slate-600">
                            <p>{m.reason ?? '—'}</p>
                            <p className="font-mono text-[11px] text-slate-400">{m.referenceType}</p>
                          </td>
                          <td className="px-5 py-3.5 text-xs whitespace-nowrap text-slate-500">
                            {formatDateTime(m.createdAt)}
                          </td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
                <Pagination
                  page={movementsQuery.data.page}
                  totalPages={movementsQuery.data.totalPages}
                  totalElements={movementsQuery.data.totalElements}
                  hasNext={movementsQuery.data.hasNext}
                  onPageChange={setLedgerPage}
                />
              </>
            )}
          </>
        )}
      </Card>

      {/* Adjust Stock Modal */}
      <Modal
        open={adjustOpen}
        title="Manual Stock Adjustment"
        description="Posts an immutable ledger entry with an automatic Idempotency-Key."
        onClose={() => setAdjustOpen(false)}
      >
        <form onSubmit={submitAdjust} className="space-y-4">
          {Boolean(adjustError) && <ErrorBanner error={adjustError} />}
          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">Product SKU</label>
            <select
              required
              value={adjustProductId}
              onChange={(e) => setAdjustProductId(e.target.value)}
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
            >
              {productsQuery.data?.items.map((p) => (
                <option key={p.id} value={p.id}>{p.sku} — {p.name}</option>
              ))}
            </select>
          </div>
          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">Warehouse</label>
            <select
              required
              value={adjustWarehouseId}
              onChange={(e) => setAdjustWarehouseId(e.target.value)}
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
            >
              {warehousesQuery.data?.map((w) => (
                <option key={w.id} value={w.id}>{w.code} — {w.name}</option>
              ))}
            </select>
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Adjustment Type</label>
              <select
                value={adjustType}
                onChange={(e) => setAdjustType(e.target.value as 'ADJUSTMENT_IN' | 'ADJUSTMENT_OUT')}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
              >
                <option value="ADJUSTMENT_IN">Add Stock (ADJUSTMENT_IN)</option>
                <option value="ADJUSTMENT_OUT">Remove Stock (ADJUSTMENT_OUT)</option>
              </select>
            </div>
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Quantity</label>
              <input
                type="number"
                min={1}
                required
                value={adjustQty}
                onChange={(e) => setAdjustQty(Math.max(1, Number(e.target.value) || 1))}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm"
              />
            </div>
          </div>
          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">Reason (required for audit)</label>
            <textarea
              required
              rows={2}
              value={adjustReason}
              onChange={(e) => setAdjustReason(e.target.value)}
              placeholder="e.g. Annual cycle count reconciliation or damaged unit write-off"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
          </div>
          <p className="font-mono text-[11px] text-slate-400">Idempotency-Key: {adjustKey}</p>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setAdjustOpen(false)}>Cancel</Button>
            <Button type="submit" disabled={adjustMutation.isPending}>Post Adjustment</Button>
          </div>
        </form>
      </Modal>

      {/* Transfer Stock Modal */}
      <Modal
        open={transferOpen}
        title="Atomic Warehouse Transfer"
        description="Deducts from source and adds to destination inside ONE database transaction."
        onClose={() => setTransferOpen(false)}
      >
        <form onSubmit={submitTransfer} className="space-y-4">
          {Boolean(transferError) && <ErrorBanner error={transferError} />}
          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">Product SKU</label>
            <select
              required
              value={transferProductId}
              onChange={(e) => setTransferProductId(e.target.value)}
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
            >
              {productsQuery.data?.items.map((p) => (
                <option key={p.id} value={p.id}>{p.sku} — {p.name}</option>
              ))}
            </select>
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">From Warehouse</label>
              <select
                required
                value={fromWhId}
                onChange={(e) => setFromWhId(e.target.value)}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
              >
                {warehousesQuery.data?.map((w) => (
                  <option key={w.id} value={w.id}>{w.code}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">To Warehouse</label>
              <select
                required
                value={toWhId}
                onChange={(e) => setToWhId(e.target.value)}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
              >
                {warehousesQuery.data?.map((w) => (
                  <option key={w.id} value={w.id}>{w.code}</option>
                ))}
              </select>
            </div>
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Quantity</label>
              <input
                type="number"
                min={1}
                required
                value={transferQty}
                onChange={(e) => setTransferQty(Math.max(1, Number(e.target.value) || 1))}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm"
              />
            </div>
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Note (optional)</label>
              <input
                value={transferReason}
                onChange={(e) => setTransferReason(e.target.value)}
                placeholder="Rebalance regional stock"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setTransferOpen(false)}>Cancel</Button>
            <Button type="submit" disabled={transferMutation.isPending}>Execute Transfer</Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
