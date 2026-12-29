import { useState } from 'react';
import { PackageCheck, Plus, Send, ShoppingCart, Trash2, XCircle } from 'lucide-react';
import type { PurchaseOrder } from '@/api/types';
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
import { useSuppliers } from '@/features/suppliers/api';
import { useWarehouses } from '@/features/warehouses/api';
import { formatCurrency, formatDateTime } from '@/lib/format';
import {
  useCancelPurchaseOrder,
  useCreatePurchaseOrder,
  usePurchaseOrders,
  useReceivePurchaseOrder,
  useSubmitPurchaseOrder,
} from './api';

interface DraftLine {
  productId: string;
  orderedQty: number;
  unitCost: number;
}

export function PurchaseOrdersPage() {
  const { hasAnyRole } = useAuth();
  const { showSuccess } = useToast();
  const canProcure = hasAnyRole('ADMIN', 'PROCUREMENT');
  const canReceive = hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER');

  const [statusFilter, setStatusFilter] = useState('');
  const [page, setPage] = useState(0);

  // Create modal
  const [createOpen, setCreateOpen] = useState(false);
  const [supplierId, setSupplierId] = useState('');
  const [warehouseId, setWarehouseId] = useState('');
  const [expectedDate, setExpectedDate] = useState('');
  const [notes, setNotes] = useState('');
  const [lines, setLines] = useState<DraftLine[]>([]);
  const [formError, setFormError] = useState<unknown>(null);

  // Receive modal
  const [receivePo, setReceivePo] = useState<PurchaseOrder | null>(null);
  const [receiveKey, setReceiveKey] = useState('');
  const [receiveQtys, setReceiveQtys] = useState<Record<string, number>>({});
  const [receiveNotes, setReceiveNotes] = useState('');
  const [receiveError, setReceiveError] = useState<unknown>(null);

  const poQuery = usePurchaseOrders({ status: statusFilter || undefined, page, size: 10 });
  const suppliersQuery = useSuppliers(true);
  const warehousesQuery = useWarehouses(true);
  const productsQuery = useProducts({ active: true, page: 0, size: 100, sortBy: 'sku', direction: 'asc' });

  const createPo = useCreatePurchaseOrder();
  const submitPo = useSubmitPurchaseOrder();
  const cancelPo = useCancelPurchaseOrder();
  const receivePoMutation = useReceivePurchaseOrder();

  function openCreate() {
    setFormError(null);
    setSupplierId(suppliersQuery.data?.[0]?.id ?? '');
    setWarehouseId(warehousesQuery.data?.[0]?.id ?? '');
    setExpectedDate('');
    setNotes('');
    const first = productsQuery.data?.items[0];
    setLines(first ? [{ productId: first.id, orderedQty: 20, unitCost: first.unitCost }] : []);
    setCreateOpen(true);
  }

  function openReceive(po: PurchaseOrder) {
    setReceivePo(po);
    setReceiveKey(crypto.randomUUID());
    setReceiveError(null);
    setReceiveNotes('');
    const defaults: Record<string, number> = {};
    for (const item of po.items) {
      defaults[item.productId] = item.remainingQty;
    }
    setReceiveQtys(defaults);
  }

  async function handleCreate(e: React.FormEvent) {
    e.preventDefault();
    setFormError(null);
    try {
      const created = await createPo.mutateAsync({
        supplierId,
        warehouseId,
        expectedDeliveryDate: expectedDate || null,
        notes: notes || null,
        items: lines,
      });
      showSuccess(`Created draft ${created.poNumber}`);
      setCreateOpen(false);
    } catch (err) {
      setFormError(err);
    }
  }

  async function handleReceive(e: React.FormEvent) {
    e.preventDefault();
    if (!receivePo) return;
    setReceiveError(null);
    const items = Object.entries(receiveQtys)
      .filter(([, qty]) => qty > 0)
      .map(([productId, quantity]) => ({ productId, quantity }));
    try {
      const updated = await receivePoMutation.mutateAsync({
        id: receivePo.id,
        idempotencyKey: receiveKey,
        input: { items, notes: receiveNotes || null },
      });
      showSuccess(`${updated.poNumber} status is now ${updated.status}`);
      setReceivePo(null);
    } catch (err) {
      setReceiveError(err);
    }
  }

  function statusVariant(status: string): 'neutral' | 'brand' | 'warning' | 'success' | 'danger' {
    if (status === 'RECEIVED') return 'success';
    if (status === 'PARTIALLY_RECEIVED') return 'warning';
    if (status === 'SUBMITTED') return 'brand';
    if (status === 'CANCELLED') return 'danger';
    return 'neutral';
  }

  const draftTotal = lines.reduce((sum, l) => sum + l.orderedQty * l.unitCost, 0);

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Purchase Orders</h1>
          <p className="mt-1 text-sm text-slate-500">
            Lifecycle: <code className="font-mono">DRAFT → SUBMITTED → PARTIALLY_RECEIVED → RECEIVED</code>.
          </p>
        </div>
        {canProcure ? (
          <Button onClick={openCreate}>
            <Plus className="h-4 w-4" />
            New Draft PO
          </Button>
        ) : (
          <Badge variant="neutral">Procurement or Admin to create</Badge>
        )}
      </div>

      <Card>
        <div className="flex flex-wrap gap-3 border-b border-slate-200 px-5 py-4">
          <select
            aria-label="Filter by PO status"
            value={statusFilter}
            onChange={(e) => {
              setStatusFilter(e.target.value);
              setPage(0);
            }}
            className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
          >
            <option value="">All statuses</option>
            <option value="DRAFT">DRAFT</option>
            <option value="SUBMITTED">SUBMITTED</option>
            <option value="PARTIALLY_RECEIVED">PARTIALLY_RECEIVED</option>
            <option value="RECEIVED">RECEIVED</option>
            <option value="CANCELLED">CANCELLED</option>
          </select>
        </div>

        {poQuery.isError && (
          <div className="p-5">
            <ErrorBanner error={poQuery.error} onRetry={() => poQuery.refetch()} />
          </div>
        )}
        {poQuery.isLoading && <TableSkeleton rows={4} columns={6} />}
        {poQuery.data && poQuery.data.items.length === 0 && (
          <EmptyState
            icon={<ShoppingCart className="h-6 w-6" />}
            title="No purchase orders yet"
            description="Create a draft PO to replenish low-stock SKUs from suppliers."
            action={canProcure ? <Button onClick={openCreate}>New Draft PO</Button> : undefined}
          />
        )}

        {poQuery.data && poQuery.data.items.length > 0 && (
          <>
            <div className="divide-y divide-slate-100">
              {poQuery.data.items.map((po) => (
                <div key={po.id} className="p-5">
                  <div className="flex flex-col gap-3 sm:flex-row sm:items-start sm:justify-between">
                    <div>
                      <div className="flex flex-wrap items-center gap-2">
                        <span className="font-mono text-sm font-bold text-slate-900">{po.poNumber}</span>
                        <Badge variant={statusVariant(po.status)}>{po.status}</Badge>
                      </div>
                      <p className="mt-1 text-sm text-slate-600">
                        {po.supplierName} → <strong>{po.warehouseCode}</strong> ({po.warehouseName})
                      </p>
                      <p className="mt-0.5 text-xs text-slate-400">
                        Created {formatDateTime(po.createdAt)} · Total:{' '}
                        <span className="font-mono font-medium text-slate-700">
                          {formatCurrency(po.totalAmount)}
                        </span>
                      </p>
                    </div>

                    <div className="flex flex-wrap gap-2">
                      {canProcure && po.status === 'DRAFT' && (
                        <Button
                          size="sm"
                          disabled={submitPo.isPending}
                          onClick={async () => {
                            await submitPo.mutateAsync(po.id);
                            showSuccess(`Submitted ${po.poNumber}`);
                          }}
                        >
                          <Send className="h-3.5 w-3.5" />
                          Submit
                        </Button>
                      )}
                      {canReceive &&
                        (po.status === 'SUBMITTED' || po.status === 'PARTIALLY_RECEIVED') && (
                          <Button size="sm" onClick={() => openReceive(po)}>
                            <PackageCheck className="h-3.5 w-3.5" />
                            Receive Stock
                          </Button>
                        )}
                      {canProcure && (po.status === 'DRAFT' || po.status === 'SUBMITTED') && (
                        <Button
                          variant="ghost"
                          size="sm"
                          disabled={cancelPo.isPending}
                          onClick={async () => {
                            await cancelPo.mutateAsync(po.id);
                            showSuccess(`Cancelled ${po.poNumber}`);
                          }}
                        >
                          <XCircle className="h-3.5 w-3.5" />
                          Cancel
                        </Button>
                      )}
                    </div>
                  </div>

                  <div className="mt-3 overflow-x-auto rounded-lg border border-slate-200">
                    <table className="min-w-full divide-y divide-slate-200 text-xs">
                      <thead className="bg-slate-50 text-left font-semibold text-slate-500">
                        <tr>
                          <th className="px-3 py-2">SKU</th>
                          <th className="px-3 py-2 text-right">Ordered</th>
                          <th className="px-3 py-2 text-right">Received</th>
                          <th className="px-3 py-2 text-right">Remaining</th>
                          <th className="px-3 py-2 text-right">Unit Cost</th>
                        </tr>
                      </thead>
                      <tbody className="divide-y divide-slate-100 bg-white">
                        {po.items.map((item) => (
                          <tr key={item.id}>
                            <td className="px-3 py-2">
                              <span className="font-mono font-semibold text-slate-900">{item.sku}</span>{' '}
                              <span className="text-slate-500">{item.productName}</span>
                            </td>
                            <td className="px-3 py-2 text-right font-mono">{item.orderedQty}</td>
                            <td className="px-3 py-2 text-right font-mono text-emerald-700">{item.receivedQty}</td>
                            <td className="px-3 py-2 text-right font-mono text-amber-700">{item.remainingQty}</td>
                            <td className="px-3 py-2 text-right font-mono">{formatCurrency(item.unitCost)}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                </div>
              ))}
            </div>
            <Pagination
              page={poQuery.data.page}
              totalPages={poQuery.data.totalPages}
              totalElements={poQuery.data.totalElements}
              hasNext={poQuery.data.hasNext}
              onPageChange={setPage}
            />
          </>
        )}
      </Card>

      {/* Create PO Modal */}
      <Modal
        open={createOpen}
        title="New Draft Purchase Order"
        description="Total is calculated automatically using unit costs."
        onClose={() => setCreateOpen(false)}
      >
        <form onSubmit={handleCreate} className="space-y-4">
          {Boolean(formError) && <ErrorBanner error={formError} />}
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Supplier</label>
              <select
                required
                value={supplierId}
                onChange={(e) => setSupplierId(e.target.value)}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
              >
                {suppliersQuery.data?.map((s) => (
                  <option key={s.id} value={s.id}>{s.code} — {s.name}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Deliver to Warehouse</label>
              <select
                required
                value={warehouseId}
                onChange={(e) => setWarehouseId(e.target.value)}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
              >
                {warehousesQuery.data?.map((w) => (
                  <option key={w.id} value={w.id}>{w.code} — {w.name}</option>
                ))}
              </select>
            </div>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Expected Delivery</label>
              <input
                type="date"
                value={expectedDate}
                onChange={(e) => setExpectedDate(e.target.value)}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Notes</label>
              <input
                value={notes}
                onChange={(e) => setNotes(e.target.value)}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
          </div>

          <div className="space-y-2">
            <div className="flex items-center justify-between">
              <label className="text-sm font-medium text-slate-700">Line Items</label>
              <Button
                variant="ghost"
                size="sm"
                onClick={() => {
                  const first = productsQuery.data?.items[0];
                  if (first) {
                    setLines((prev) => [...prev, { productId: first.id, orderedQty: 10, unitCost: first.unitCost }]);
                  }
                }}
              >
                <Plus className="h-3.5 w-3.5" /> Add line
              </Button>
            </div>

            {lines.map((line, idx) => (
              <div key={idx} className="grid grid-cols-12 items-center gap-2">
                <select
                  value={line.productId}
                  onChange={(e) => {
                    const p = productsQuery.data?.items.find((x) => x.id === e.target.value);
                    setLines((prev) =>
                      prev.map((item, i) =>
                        i === idx
                          ? { ...item, productId: e.target.value, unitCost: p?.unitCost ?? item.unitCost }
                          : item,
                      ),
                    );
                  }}
                  className="col-span-6 rounded-lg border border-slate-300 bg-white px-2 py-1.5 text-xs"
                >
                  {productsQuery.data?.items.map((p) => (
                    <option key={p.id} value={p.id}>{p.sku} — {p.name}</option>
                  ))}
                </select>
                <input
                  type="number"
                  min={1}
                  value={line.orderedQty}
                  onChange={(e) =>
                    setLines((prev) =>
                      prev.map((item, i) => (i === idx ? { ...item, orderedQty: Math.max(1, Number(e.target.value) || 1) } : item)),
                    )
                  }
                  className="col-span-2 rounded-lg border border-slate-300 px-2 py-1.5 font-mono text-xs"
                  aria-label="Ordered quantity"
                />
                <input
                  type="number"
                  step="0.01"
                  min={0}
                  value={line.unitCost}
                  onChange={(e) =>
                    setLines((prev) =>
                      prev.map((item, i) => (i === idx ? { ...item, unitCost: Math.max(0, Number(e.target.value) || 0) } : item)),
                    )
                  }
                  className="col-span-3 rounded-lg border border-slate-300 px-2 py-1.5 font-mono text-xs"
                  aria-label="Unit cost"
                />
                <button
                  type="button"
                  disabled={lines.length === 1}
                  onClick={() => setLines((prev) => prev.filter((_, i) => i !== idx))}
                  className="col-span-1 flex justify-center text-slate-400 hover:text-rose-600 disabled:opacity-30 cursor-pointer"
                  aria-label="Remove line"
                >
                  <Trash2 className="h-4 w-4" />
                </button>
              </div>
            ))}
            <p className="pt-1 text-right text-sm font-semibold text-slate-900">
              Estimated Total: <span className="font-mono">{formatCurrency(draftTotal)}</span>
            </p>
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setCreateOpen(false)}>Cancel</Button>
            <Button type="submit" disabled={createPo.isPending || lines.length === 0}>Create Draft PO</Button>
          </div>
        </form>
      </Modal>

      {/* Receive Shipment Modal */}
      <Modal
        open={Boolean(receivePo)}
        title={`Receive ${receivePo?.poNumber ?? ''}`}
        description="Atomically updates PO status, stock balance, movement ledger, and reorder alerts."
        onClose={() => setReceivePo(null)}
      >
        <form onSubmit={handleReceive} className="space-y-4">
          {Boolean(receiveError) && <ErrorBanner error={receiveError} />}
          {receivePo?.items
            .filter((item) => item.remainingQty > 0)
            .map((item) => (
              <div key={item.id} className="flex items-center justify-between gap-4 rounded-lg border border-slate-200 p-3">
                <div>
                  <p className="font-mono text-xs font-semibold text-slate-900">{item.sku}</p>
                  <p className="text-xs text-slate-500">
                    {item.productName} · Remaining: {item.remainingQty}
                  </p>
                </div>
                <input
                  type="number"
                  min={0}
                  max={item.remainingQty}
                  value={receiveQtys[item.productId] ?? 0}
                  onChange={(e) =>
                    setReceiveQtys((prev) => ({
                      ...prev,
                      [item.productId]: Math.max(0, Number(e.target.value) || 0),
                    }))
                  }
                  className="w-24 rounded-lg border border-slate-300 px-3 py-1.5 text-right font-mono text-sm"
                />
              </div>
            ))}
          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">Receiving Note</label>
            <input
              value={receiveNotes}
              onChange={(e) => setReceiveNotes(e.target.value)}
              placeholder="e.g. Verified pallet #12 intact"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
          </div>
          <p className="font-mono text-[11px] text-slate-400">Idempotency-Key: {receiveKey}</p>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setReceivePo(null)}>Cancel</Button>
            <Button type="submit" disabled={receivePoMutation.isPending}>Confirm Receipt</Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
