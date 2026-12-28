import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { Link2, Mail, Phone, Plus, Star, Truck } from 'lucide-react';
import { z } from 'zod';
import { ApiError } from '@/api/client';
import type { Supplier } from '@/api/types';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { EmptyState } from '@/components/EmptyState';
import { ErrorBanner } from '@/components/ErrorBanner';
import { TableSkeleton } from '@/components/LoadingSkeleton';
import { Modal } from '@/components/Modal';
import { useToast } from '@/components/Toast';
import { useAuth } from '@/features/auth/AuthContext';
import { useProducts } from '@/features/products/api';
import { formatCurrency } from '@/lib/format';
import {
  useCreateSupplier,
  useLinkProductSupplier,
  useSupplierProducts,
  useSuppliers,
} from './api';

const supplierSchema = z.object({
  code: z
    .string()
    .trim()
    .min(1, 'Code is required')
    .max(32)
    .regex(/^[A-Za-z0-9\-_]+$/, 'Letters, numbers, hyphens, and underscores only'),
  name: z.string().trim().min(1, 'Supplier name is required').max(160),
  contactEmail: z.string().trim().email('Enter a valid email').or(z.literal('')).optional(),
  phone: z.string().trim().max(40).optional(),
  defaultLeadTimeDays: z
    .number({ message: 'Enter a whole number' })
    .int('Must be a whole number')
    .min(0, 'Cannot be negative'),
});

const linkSchema = z.object({
  productId: z.string().min(1, 'Select a product'),
  supplierUnitCost: z.number({ message: 'Enter a valid cost' }).min(0, 'Cannot be negative'),
  leadTimeDays: z
    .number({ message: 'Enter a whole number' })
    .int('Must be a whole number')
    .min(0, 'Cannot be negative'),
  minOrderQty: z
    .number({ message: 'Enter a whole number' })
    .int('Must be a whole number')
    .min(1, 'Minimum 1'),
  preferred: z.boolean(),
});

type SupplierFormValues = z.infer<typeof supplierSchema>;
type LinkFormValues = z.infer<typeof linkSchema>;

export function SuppliersPage() {
  const { hasAnyRole } = useAuth();
  const { showSuccess } = useToast();
  const canEdit = hasAnyRole('ADMIN', 'PROCUREMENT');

  const [selectedSupplierId, setSelectedSupplierId] = useState<string | null>(null);
  const [createOpen, setCreateOpen] = useState(false);
  const [linkOpen, setLinkOpen] = useState(false);
  const [formError, setFormError] = useState<unknown>(null);

  const suppliersQuery = useSuppliers();
  const activeSupplier: Supplier | null =
    suppliersQuery.data?.find((s) => s.id === selectedSupplierId) ??
    suppliersQuery.data?.[0] ??
    null;

  const supplierProductsQuery = useSupplierProducts(activeSupplier?.id ?? null);
  const allProductsQuery = useProducts({ page: 0, size: 100, sortBy: 'sku', direction: 'asc' });

  const createSupplier = useCreateSupplier();
  const linkProduct = useLinkProductSupplier();

  const supplierForm = useForm<SupplierFormValues>({
    resolver: zodResolver(supplierSchema),
    defaultValues: { code: '', name: '', contactEmail: '', phone: '', defaultLeadTimeDays: 7 },
  });

  const linkForm = useForm<LinkFormValues>({
    resolver: zodResolver(linkSchema),
    defaultValues: {
      productId: '',
      supplierUnitCost: 0,
      leadTimeDays: 7,
      minOrderQty: 10,
      preferred: true,
    },
  });

  async function submitSupplier(values: SupplierFormValues) {
    setFormError(null);
    try {
      const created = await createSupplier.mutateAsync({
        ...values,
        contactEmail: values.contactEmail || null,
        phone: values.phone || null,
      });
      setSelectedSupplierId(created.id);
      setCreateOpen(false);
      supplierForm.reset();
      showSuccess(`Created supplier ${created.code}`);
    } catch (err) {
      if (err instanceof ApiError) {
        for (const [field, msg] of Object.entries(err.fieldErrors)) {
          if (field in values) {
            supplierForm.setError(field as keyof SupplierFormValues, { message: msg });
          }
        }
      }
      setFormError(err);
    }
  }

  async function submitLink(values: LinkFormValues) {
    if (!activeSupplier) return;
    setFormError(null);
    try {
      const linked = await linkProduct.mutateAsync({ supplierId: activeSupplier.id, input: values });
      setLinkOpen(false);
      showSuccess(`Saved terms for ${linked.sku} → ${linked.supplierCode}`);
    } catch (err) {
      setFormError(err);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Suppliers</h1>
          <p className="mt-1 text-sm text-slate-500">
            Manage vendor directory, lead times, and SKU purchasing terms.
          </p>
        </div>
        {canEdit ? (
          <Button
            onClick={() => {
              setFormError(null);
              supplierForm.reset({
                code: '',
                name: '',
                contactEmail: '',
                phone: '',
                defaultLeadTimeDays: 7,
              });
              setCreateOpen(true);
            }}
          >
            <Plus className="h-4 w-4" />
            Add Supplier
          </Button>
        ) : (
          <Badge variant="neutral">Read-only role</Badge>
        )}
      </div>

      {suppliersQuery.isError && (
        <ErrorBanner error={suppliersQuery.error} onRetry={() => suppliersQuery.refetch()} />
      )}

      {suppliersQuery.isLoading && (
        <Card>
          <TableSkeleton rows={4} columns={4} />
        </Card>
      )}

      {suppliersQuery.data && suppliersQuery.data.length === 0 && (
        <Card>
          <EmptyState
            icon={<Truck className="h-6 w-6" />}
            title="No suppliers yet"
            description="Add a supplier to track lead times and link products."
          />
        </Card>
      )}

      {suppliersQuery.data && suppliersQuery.data.length > 0 && (
        <div className="grid gap-6 lg:grid-cols-12">
          {/* Left: supplier directory */}
          <div className="space-y-3 lg:col-span-5">
            {suppliersQuery.data.map((supplier) => {
              const isSelected = activeSupplier?.id === supplier.id;
              return (
                <button
                  key={supplier.id}
                  type="button"
                  onClick={() => setSelectedSupplierId(supplier.id)}
                  className={`w-full cursor-pointer rounded-xl border p-4 text-left transition-colors ${
                    isSelected
                      ? 'border-brand-500 bg-brand-50/50 ring-1 ring-brand-500'
                      : 'border-slate-200 bg-white hover:border-slate-300'
                  }`}
                >
                  <div className="flex items-start justify-between gap-2">
                    <span className="font-mono text-xs font-semibold text-slate-600">
                      {supplier.code}
                    </span>
                    <Badge variant={supplier.active ? 'success' : 'neutral'}>
                      {supplier.defaultLeadTimeDays}d lead
                    </Badge>
                  </div>
                  <p className="mt-1.5 text-sm font-semibold text-slate-900">{supplier.name}</p>
                  <div className="mt-2 space-y-1 text-xs text-slate-500">
                    {supplier.contactEmail && (
                      <p className="flex items-center gap-1.5">
                        <Mail className="h-3.5 w-3.5" />
                        {supplier.contactEmail}
                      </p>
                    )}
                    {supplier.phone && (
                      <p className="flex items-center gap-1.5">
                        <Phone className="h-3.5 w-3.5" />
                        {supplier.phone}
                      </p>
                    )}
                  </div>
                </button>
              );
            })}
          </div>

          {/* Right: linked SKUs panel */}
          <Card className="lg:col-span-7">
            <div className="flex flex-col gap-3 border-b border-slate-200 px-5 py-4 sm:flex-row sm:items-center sm:justify-between">
              <div>
                <h2 className="text-base font-semibold text-slate-900">
                  {activeSupplier?.name} — Supplied SKUs
                </h2>
                <p className="text-xs text-slate-500">
                  Lead time and unit cost per linked product (`PUT /api/v1/suppliers/&#123;id&#125;/products`).
                </p>
              </div>
              {canEdit && (
                <Button
                  variant="secondary"
                  size="sm"
                  onClick={() => {
                    setFormError(null);
                    linkForm.reset({
                      productId: allProductsQuery.data?.items[0]?.id ?? '',
                      supplierUnitCost: allProductsQuery.data?.items[0]?.unitCost ?? 0,
                      leadTimeDays: activeSupplier?.defaultLeadTimeDays ?? 7,
                      minOrderQty: 10,
                      preferred: true,
                    });
                    setLinkOpen(true);
                  }}
                >
                  <Link2 className="h-3.5 w-3.5" />
                  Link SKU
                </Button>
              )}
            </div>

            {supplierProductsQuery.isLoading && <TableSkeleton rows={3} columns={4} />}
            {supplierProductsQuery.isError && (
              <div className="p-5">
                <ErrorBanner
                  error={supplierProductsQuery.error}
                  onRetry={() => supplierProductsQuery.refetch()}
                />
              </div>
            )}

            {supplierProductsQuery.data && supplierProductsQuery.data.length === 0 && (
              <EmptyState
                icon={<Link2 className="h-6 w-6" />}
                title="No SKUs linked yet"
                description="Link a product to define unit cost, lead time, and MOQ."
              />
            )}

            {supplierProductsQuery.data && supplierProductsQuery.data.length > 0 && (
              <div className="overflow-x-auto">
                <table className="min-w-full divide-y divide-slate-200 text-sm">
                  <thead className="bg-slate-50 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                    <tr>
                      <th className="px-5 py-3">SKU / Product</th>
                      <th className="px-5 py-3 text-right">Unit Cost</th>
                      <th className="px-5 py-3 text-right">Lead Time</th>
                      <th className="px-5 py-3 text-right">MOQ</th>
                      <th className="px-5 py-3">Tier</th>
                    </tr>
                  </thead>
                  <tbody className="divide-y divide-slate-100 bg-white">
                    {supplierProductsQuery.data.map((ps) => (
                      <tr key={ps.id}>
                        <td className="px-5 py-3.5">
                          <p className="font-mono text-xs font-semibold text-slate-900">{ps.sku}</p>
                          <p className="text-slate-600">{ps.productName}</p>
                        </td>
                        <td className="px-5 py-3.5 text-right font-mono text-slate-700">
                          {formatCurrency(ps.supplierUnitCost)}
                        </td>
                        <td className="px-5 py-3.5 text-right font-mono text-slate-600">
                          {ps.leadTimeDays}d
                        </td>
                        <td className="px-5 py-3.5 text-right font-mono text-slate-600">
                          {ps.minOrderQty}
                        </td>
                        <td className="px-5 py-3.5">
                          {ps.preferred ? (
                            <Badge variant="brand">
                              <Star className="h-3 w-3" />
                              Preferred
                            </Badge>
                          ) : (
                            <Badge variant="neutral">Backup</Badge>
                          )}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
          </Card>
        </div>
      )}

      {/* Create Supplier Modal */}
      <Modal
        open={createOpen}
        title="Add Supplier"
        onClose={() => setCreateOpen(false)}
      >
        <form onSubmit={supplierForm.handleSubmit(submitSupplier)} className="space-y-4">
          {Boolean(formError) && <ErrorBanner error={formError} />}
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Supplier Code</label>
              <input
                {...supplierForm.register('code')}
                placeholder="SUP-VECTOR"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm uppercase"
              />
              {supplierForm.formState.errors.code && (
                <p className="mt-1 text-xs text-rose-600">
                  {supplierForm.formState.errors.code.message}
                </p>
              )}
            </div>
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">
                Default Lead Time (days)
              </label>
              <input
                type="number"
                {...supplierForm.register('defaultLeadTimeDays', { valueAsNumber: true })}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm"
              />
            </div>
          </div>
          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">Supplier Name</label>
            <input
              {...supplierForm.register('name')}
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {supplierForm.formState.errors.name && (
              <p className="mt-1 text-xs text-rose-600">
                {supplierForm.formState.errors.name.message}
              </p>
            )}
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Contact Email</label>
              <input
                type="email"
                {...supplierForm.register('contactEmail')}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Phone</label>
              <input
                {...supplierForm.register('phone')}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
            </div>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setCreateOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={supplierForm.formState.isSubmitting}>
              Create Supplier
            </Button>
          </div>
        </form>
      </Modal>

      {/* Link SKU Modal */}
      <Modal
        open={linkOpen}
        title={`Link SKU to ${activeSupplier?.code ?? ''}`}
        description="Creates or updates purchasing terms idempotently."
        onClose={() => setLinkOpen(false)}
      >
        <form onSubmit={linkForm.handleSubmit(submitLink)} className="space-y-4">
          {Boolean(formError) && <ErrorBanner error={formError} />}
          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">Product SKU</label>
            <select
              {...linkForm.register('productId')}
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
            >
              {allProductsQuery.data?.items.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.sku} — {p.name}
                </option>
              ))}
            </select>
          </div>
          <div className="grid gap-4 sm:grid-cols-3">
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Unit Cost (₹)</label>
              <input
                type="number"
                step="0.01"
                {...linkForm.register('supplierUnitCost', { valueAsNumber: true })}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm"
              />
            </div>
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Lead Days</label>
              <input
                type="number"
                {...linkForm.register('leadTimeDays', { valueAsNumber: true })}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm"
              />
            </div>
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">MOQ</label>
              <input
                type="number"
                {...linkForm.register('minOrderQty', { valueAsNumber: true })}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm"
              />
            </div>
          </div>
          <label className="inline-flex cursor-pointer items-center gap-2 text-sm text-slate-700">
            <input type="checkbox" {...linkForm.register('preferred')} className="h-4 w-4 accent-brand-600" />
            Mark as preferred supplier for this SKU
          </label>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setLinkOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={linkForm.formState.isSubmitting}>
              Save Terms
            </Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
