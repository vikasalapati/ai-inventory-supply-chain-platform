import { useRef, useState } from 'react';
import { Download, Plus, Receipt, Upload } from 'lucide-react';
import type { CsvImportResult } from '@/api/types';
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
import { formatCurrency } from '@/lib/format';
import { useCreateSalesOrder, useImportSalesCsv, useSalesOrders } from './api';

export function SalesPage() {
  const { hasAnyRole } = useAuth();
  const { showSuccess } = useToast();
  const canRecordSale = hasAnyRole('ADMIN', 'WAREHOUSE_MANAGER');
  const canImportCsv = hasAnyRole('ADMIN', 'PROCUREMENT');

  const [sourceFilter, setSourceFilter] = useState('');
  const [page, setPage] = useState(0);
  const [createOpen, setCreateOpen] = useState(false);
  const [idempKey, setIdempKey] = useState('');
  const [warehouseId, setWarehouseId] = useState('');
  const [productId, setProductId] = useState('');
  const [quantity, setQuantity] = useState(1);
  const [notes, setNotes] = useState('');
  const [formError, setFormError] = useState<unknown>(null);

  const [importResult, setImportResult] = useState<CsvImportResult | null>(null);
  const [importError, setImportError] = useState<unknown>(null);
  const fileInputRef = useRef<HTMLInputElement | null>(null);

  const salesQuery = useSalesOrders({ source: sourceFilter || undefined, page, size: 12 });
  const warehousesQuery = useWarehouses(true);
  const productsQuery = useProducts({ active: true, page: 0, size: 100, sortBy: 'sku', direction: 'asc' });

  const createSale = useCreateSalesOrder();
  const importCsv = useImportSalesCsv();

  function openSaleModal() {
    setFormError(null);
    setIdempKey(crypto.randomUUID());
    setWarehouseId(warehousesQuery.data?.[0]?.id ?? '');
    setProductId(productsQuery.data?.items[0]?.id ?? '');
    setQuantity(1);
    setNotes('');
    setCreateOpen(true);
  }

  async function handleCreateSale(e: React.FormEvent) {
    e.preventDefault();
    setFormError(null);
    try {
      const created = await createSale.mutateAsync({
        idempotencyKey: idempKey,
        input: {
          warehouseId,
          notes: notes || null,
          items: [{ productId, quantity }],
        },
      });
      showSuccess(`Recorded sale ${created.orderNumber} (stock deducted)`);
      setCreateOpen(false);
    } catch (err) {
      setFormError(err);
    }
  }

  async function handleCsvSelected(e: React.ChangeEvent<HTMLInputElement>) {
    const file = e.target.files?.[0];
    if (!file) return;
    setImportError(null);
    setImportResult(null);
    try {
      const result = await importCsv.mutateAsync(file);
      setImportResult(result);
      showSuccess(`Imported ${result.importedRows} historical sales rows.`);
    } catch (err) {
      setImportError(err);
    } finally {
      e.target.value = '';
    }
  }

  function downloadTemplate() {
    const csv = [
      'order_date,sku,warehouse_code,quantity,unit_price',
      '2026-12-01,SKU-EL-1001,WH-BLR-01,4,5499.00',
      '2026-12-02,SKU-EL-1002,WH-BLR-01,7,2199.00',
    ].join('\n');
    const blob = new Blob([csv], { type: 'text/csv;charset=utf-8;' });
    const url = URL.createObjectURL(blob);
    const link = document.createElement('a');
    link.href = url;
    link.download = 'sales-history-template.csv';
    link.click();
    URL.revokeObjectURL(url);
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Sales &amp; Demand History</h1>
          <p className="mt-1 text-sm text-slate-500">
            Live orders deduct stock via the ledger; CSV imports feed clean demand series for AI forecasting in Milestone 6.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <Button variant="ghost" size="sm" onClick={downloadTemplate}>
            <Download className="h-4 w-4" />
            CSV Template
          </Button>
          {canImportCsv && (
            <>
              <input
                ref={fileInputRef}
                type="file"
                accept=".csv"
                className="hidden"
                onChange={handleCsvSelected}
              />
              <Button
                variant="secondary"
                disabled={importCsv.isPending}
                onClick={() => fileInputRef.current?.click()}
              >
                <Upload className="h-4 w-4" />
                {importCsv.isPending ? 'Importing...' : 'Import CSV History'}
              </Button>
            </>
          )}
          {canRecordSale && (
            <Button onClick={openSaleModal}>
              <Plus className="h-4 w-4" />
              Record Sale
            </Button>
          )}
        </div>
      </div>

      {Boolean(importError) && <ErrorBanner error={importError} />}
      {importResult && (
        <Card className="border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-900">
          <p className="font-semibold">
            CSV Import Complete: {importResult.importedRows} imported, {importResult.skippedRows} skipped.
          </p>
          {importResult.errors.length > 0 && (
            <ul className="mt-2 list-disc pl-5 text-xs text-rose-800">
              {importResult.errors.map((err, i) => (
                <li key={i}>{err}</li>
              ))}
            </ul>
          )}
        </Card>
      )}

      <Card>
        <div className="flex items-center gap-3 border-b border-slate-200 px-5 py-4">
          <select
            aria-label="Filter by source"
            value={sourceFilter}
            onChange={(e) => {
              setSourceFilter(e.target.value);
              setPage(0);
            }}
            className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
          >
            <option value="">All sources</option>
            <option value="LIVE">LIVE (deducted stock)</option>
            <option value="HISTORICAL_IMPORT">HISTORICAL_IMPORT (AI history)</option>
          </select>
        </div>

        {salesQuery.isError && (
          <div className="p-5">
            <ErrorBanner error={salesQuery.error} onRetry={() => salesQuery.refetch()} />
          </div>
        )}
        {salesQuery.isLoading && <TableSkeleton rows={5} columns={5} />}
        {salesQuery.data && salesQuery.data.items.length === 0 && (
          <EmptyState
            icon={<Receipt className="h-6 w-6" />}
            title="No sales recorded yet"
            description="Record a live outbound sale or upload the sample CSV template."
          />
        )}

        {salesQuery.data && salesQuery.data.items.length > 0 && (
          <>
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                  <tr>
                    <th className="px-5 py-3">Order #</th>
                    <th className="px-5 py-3">Date</th>
                    <th className="px-5 py-3">Warehouse</th>
                    <th className="px-5 py-3">Source</th>
                    <th className="px-5 py-3">Items</th>
                    <th className="px-5 py-3 text-right">Total</th>
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {salesQuery.data.items.map((so) => (
                    <tr key={so.id} className="hover:bg-slate-50/80">
                      <td className="px-5 py-3.5 font-mono text-xs font-semibold text-slate-900">
                        {so.orderNumber}
                      </td>
                      <td className="px-5 py-3.5 text-slate-600">{so.orderDate}</td>
                      <td className="px-5 py-3.5 font-mono text-xs text-slate-700">{so.warehouseCode}</td>
                      <td className="px-5 py-3.5">
                        <Badge variant={so.source === 'LIVE' ? 'success' : 'brand'}>
                          {so.source}
                        </Badge>
                      </td>
                      <td className="px-5 py-3.5 text-xs text-slate-600">
                        {so.items.map((i) => `${i.sku} ×${i.quantity}`).join(', ')}
                      </td>
                      <td className="px-5 py-3.5 text-right font-mono font-medium text-slate-900">
                        {formatCurrency(so.totalAmount)}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination
              page={salesQuery.data.page}
              totalPages={salesQuery.data.totalPages}
              totalElements={salesQuery.data.totalElements}
              hasNext={salesQuery.data.hasNext}
              onPageChange={setPage}
            />
          </>
        )}
      </Card>

      <Modal
        open={createOpen}
        title="Record Live Outbound Sale"
        description="Deducts stock from the selected warehouse and triggers low-stock alerts automatically."
        onClose={() => setCreateOpen(false)}
      >
        <form onSubmit={handleCreateSale} className="space-y-4">
          {Boolean(formError) && <ErrorBanner error={formError} />}
          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">Warehouse</label>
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
          <div className="grid gap-4 sm:grid-cols-3">
            <div className="sm:col-span-2">
              <label className="mb-1 block text-sm font-medium text-slate-700">Product SKU</label>
              <select
                required
                value={productId}
                onChange={(e) => setProductId(e.target.value)}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
              >
                {productsQuery.data?.items.map((p) => (
                  <option key={p.id} value={p.id}>{p.sku} — {p.name}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Qty</label>
              <input
                type="number"
                min={1}
                required
                value={quantity}
                onChange={(e) => setQuantity(Math.max(1, Number(e.target.value) || 1))}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm"
              />
            </div>
          </div>
          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">Notes (optional)</label>
            <input
              value={notes}
              onChange={(e) => setNotes(e.target.value)}
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setCreateOpen(false)}>Cancel</Button>
            <Button type="submit" disabled={createSale.isPending}>Confirm Sale</Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
