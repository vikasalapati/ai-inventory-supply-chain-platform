import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { Archive, ArchiveRestore, Package, Pencil, Plus, Search } from 'lucide-react';
import { z } from 'zod';
import { ApiError } from '@/api/client';
import type { Product } from '@/api/types';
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
import { formatCurrency } from '@/lib/format';
import { useDebouncedValue } from '@/lib/useDebouncedValue';
import { useCategories, useCreateProduct, useProducts, useUpdateProduct } from './api';

const productSchema = z.object({
  sku: z
    .string()
    .trim()
    .min(1, 'SKU is required')
    .max(64)
    .regex(/^[A-Za-z0-9\-_]+$/, 'Letters, numbers, hyphens, and underscores only'),
  name: z.string().trim().min(1, 'Product name is required').max(200),
  description: z.string().trim().max(2000).optional(),
  categoryId: z.string().min(1, 'Please select a category'),
  unitOfMeasure: z.string().trim().min(1, 'Unit is required').max(32),
  unitCost: z.number({ message: 'Enter a valid cost' }).min(0, 'Cannot be negative'),
  sellingPrice: z.number({ message: 'Enter a valid price' }).min(0, 'Cannot be negative'),
  safetyStock: z
    .number({ message: 'Enter a whole number' })
    .int('Must be a whole number')
    .min(0, 'Cannot be negative'),
  defaultReorderQty: z
    .number({ message: 'Enter a whole number' })
    .int('Must be a whole number')
    .min(0, 'Cannot be negative'),
});

type ProductFormValues = z.infer<typeof productSchema>;

export function ProductsPage() {
  const { hasAnyRole } = useAuth();
  const { showSuccess } = useToast();
  const canEdit = hasAnyRole('ADMIN', 'PROCUREMENT');

  const [searchInput, setSearchInput] = useState('');
  const debouncedSearch = useDebouncedValue(searchInput, 300);
  const [categoryId, setCategoryId] = useState('');
  const [statusFilter, setStatusFilter] = useState<'all' | 'active' | 'archived'>('all');
  const [sortBy, setSortBy] = useState('updatedAt');
  const [direction, setDirection] = useState<'asc' | 'desc'>('desc');
  const [page, setPage] = useState(0);

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<Product | null>(null);
  const [submitError, setSubmitError] = useState<unknown>(null);

  const categoriesQuery = useCategories();
  const productsQuery = useProducts({
    search: debouncedSearch || undefined,
    categoryId: categoryId || undefined,
    active: statusFilter === 'all' ? undefined : statusFilter === 'active',
    page,
    size: 8,
    sortBy,
    direction,
  });

  const createMutation = useCreateProduct();
  const updateMutation = useUpdateProduct();

  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<ProductFormValues>({
    resolver: zodResolver(productSchema),
    defaultValues: {
      sku: '',
      name: '',
      description: '',
      categoryId: '',
      unitOfMeasure: 'UNIT',
      unitCost: 0,
      sellingPrice: 0,
      safetyStock: 10,
      defaultReorderQty: 50,
    },
  });

  function openCreate() {
    setEditing(null);
    setSubmitError(null);
    reset({
      sku: '',
      name: '',
      description: '',
      categoryId: categoriesQuery.data?.[0]?.id ?? '',
      unitOfMeasure: 'UNIT',
      unitCost: 0,
      sellingPrice: 0,
      safetyStock: 10,
      defaultReorderQty: 50,
    });
    setModalOpen(true);
  }

  function openEdit(product: Product) {
    setEditing(product);
    setSubmitError(null);
    reset({
      sku: product.sku,
      name: product.name,
      description: product.description ?? '',
      categoryId: product.categoryId,
      unitOfMeasure: product.unitOfMeasure,
      unitCost: product.unitCost,
      sellingPrice: product.sellingPrice,
      safetyStock: product.safetyStock,
      defaultReorderQty: product.defaultReorderQty,
    });
    setModalOpen(true);
  }

  async function onSubmit(values: ProductFormValues) {
    setSubmitError(null);
    try {
      if (editing) {
        const updated = await updateMutation.mutateAsync({
          id: editing.id,
          input: {
            name: values.name,
            description: values.description || null,
            categoryId: values.categoryId,
            unitOfMeasure: values.unitOfMeasure,
            unitCost: values.unitCost,
            sellingPrice: values.sellingPrice,
            safetyStock: values.safetyStock,
            defaultReorderQty: values.defaultReorderQty,
          },
        });
        showSuccess(`Updated ${updated.sku}`);
      } else {
        const created = await createMutation.mutateAsync({
          ...values,
          description: values.description || null,
        });
        // Jump to page 1 sorted by recently updated so the new SKU is immediately visible!
        setSearchInput('');
        setCategoryId('');
        setStatusFilter('all');
        setSortBy('updatedAt');
        setDirection('desc');
        setPage(0);
        showSuccess(`Created ${created.sku} — ${created.name}`);
      }
      setModalOpen(false);
    } catch (err) {
      if (err instanceof ApiError) {
        for (const [field, msg] of Object.entries(err.fieldErrors)) {
          if (field in values) setError(field as keyof ProductFormValues, { message: msg });
        }
      }
      setSubmitError(err);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Products (SKUs)</h1>
          <p className="mt-1 text-sm text-slate-500">
            Manage catalog pricing, safety stock thresholds, and soft archiving.
          </p>
        </div>
        {canEdit ? (
          <Button onClick={openCreate}>
            <Plus className="h-4 w-4" />
            Add Product
          </Button>
        ) : (
          <Badge variant="neutral">Read-only role</Badge>
        )}
      </div>

      <Card>
        <div className="flex flex-col gap-3 border-b border-slate-200 px-5 py-4 lg:flex-row lg:items-center lg:justify-between">
          <div className="relative flex-1 max-w-md">
            <Search className="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-slate-400" />
            <input
              type="search"
              value={searchInput}
              onChange={(e) => {
                setSearchInput(e.target.value);
                setPage(0);
              }}
              placeholder="Search by SKU or product name..."
              className="w-full rounded-lg border border-slate-300 bg-white py-2 pr-3 pl-9 text-sm text-slate-800 placeholder:text-slate-400"
            />
          </div>

          <div className="flex flex-wrap items-center gap-2">
            <select
              aria-label="Filter by category"
              value={categoryId}
              onChange={(e) => {
                setCategoryId(e.target.value);
                setPage(0);
              }}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
            >
              <option value="">All categories</option>
              {categoriesQuery.data?.map((cat) => (
                <option key={cat.id} value={cat.id}>
                  {cat.name}
                </option>
              ))}
            </select>

            <select
              aria-label="Filter by status"
              value={statusFilter}
              onChange={(e) => {
                setStatusFilter(e.target.value as 'all' | 'active' | 'archived');
                setPage(0);
              }}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
            >
              <option value="all">All statuses</option>
              <option value="active">Active only</option>
              <option value="archived">Archived only</option>
            </select>

            <select
              aria-label="Sort products"
              value={`${sortBy}:${direction}`}
              onChange={(e) => {
                const [field, dir] = e.target.value.split(':');
                setSortBy(field);
                setDirection(dir as 'asc' | 'desc');
                setPage(0);
              }}
              className="rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-700"
            >
              <option value="updatedAt:desc">Recently updated</option>
              <option value="sku:asc">SKU (A–Z)</option>
              <option value="name:asc">Name (A–Z)</option>
              <option value="sellingPrice:desc">Price (High–Low)</option>
              <option value="sellingPrice:asc">Price (Low–High)</option>
            </select>
          </div>
        </div>

        {productsQuery.isError && (
          <div className="p-5">
            <ErrorBanner error={productsQuery.error} onRetry={() => productsQuery.refetch()} />
          </div>
        )}

        {productsQuery.isLoading && <TableSkeleton rows={6} columns={7} />}

        {productsQuery.data && productsQuery.data.items.length === 0 && (
          <EmptyState
            icon={<Package className="h-6 w-6" />}
            title="No matching products"
            description="Adjust your search/filters or add a new SKU to the catalog."
            action={canEdit ? <Button onClick={openCreate}>Add Product</Button> : undefined}
          />
        )}

        {productsQuery.data && productsQuery.data.items.length > 0 && (
          <>
            <div className="overflow-x-auto">
              <table className="min-w-full divide-y divide-slate-200 text-sm">
                <thead className="bg-slate-50 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                  <tr>
                    <th className="px-5 py-3">SKU / Product</th>
                    <th className="px-5 py-3">Category</th>
                    <th className="px-5 py-3 text-right">Unit Cost</th>
                    <th className="px-5 py-3 text-right">Selling Price</th>
                    <th className="px-5 py-3 text-right">Safety Stock</th>
                    <th className="px-5 py-3">Status</th>
                    {canEdit && <th className="px-5 py-3 text-right">Actions</th>}
                  </tr>
                </thead>
                <tbody className="divide-y divide-slate-100 bg-white">
                  {productsQuery.data.items.map((product) => (
                    <tr key={product.id} className="hover:bg-slate-50/80">
                      <td className="px-5 py-3.5">
                        <p className="font-mono text-xs font-semibold text-slate-900">
                          {product.sku}
                        </p>
                        <p className="font-medium text-slate-800">{product.name}</p>
                      </td>
                      <td className="px-5 py-3.5 text-slate-600">
                        <Badge variant="brand">{product.categoryName}</Badge>
                      </td>
                      <td className="px-5 py-3.5 text-right font-mono text-slate-600">
                        {formatCurrency(product.unitCost)}
                      </td>
                      <td className="px-5 py-3.5 text-right font-mono font-medium text-slate-900">
                        {formatCurrency(product.sellingPrice)}
                      </td>
                      <td className="px-5 py-3.5 text-right font-mono text-slate-600">
                        {product.safetyStock}{' '}
                        <span className="text-[11px] text-slate-400">{product.unitOfMeasure}</span>
                      </td>
                      <td className="px-5 py-3.5">
                        <Badge variant={product.active ? 'success' : 'neutral'}>
                          {product.active ? 'Active' : 'Archived'}
                        </Badge>
                      </td>
                      {canEdit && (
                        <td className="px-5 py-3.5 text-right whitespace-nowrap">
                          <Button variant="ghost" size="sm" onClick={() => openEdit(product)}>
                            <Pencil className="h-3.5 w-3.5" />
                            Edit
                          </Button>
                          <Button
                            variant="ghost"
                            size="sm"
                            disabled={updateMutation.isPending}
                            onClick={async () => {
                              const updated = await updateMutation.mutateAsync({
                                id: product.id,
                                input: { active: !product.active },
                              });
                              showSuccess(
                                `${updated.active ? 'Restored' : 'Archived'} ${updated.sku}`,
                              );
                            }}
                          >
                            {product.active ? (
                              <>
                                <Archive className="h-3.5 w-3.5" />
                                Archive
                              </>
                            ) : (
                              <>
                                <ArchiveRestore className="h-3.5 w-3.5" />
                                Restore
                              </>
                            )}
                          </Button>
                        </td>
                      )}
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
            <Pagination
              page={productsQuery.data.page}
              totalPages={productsQuery.data.totalPages}
              totalElements={productsQuery.data.totalElements}
              hasNext={productsQuery.data.hasNext}
              onPageChange={setPage}
            />
          </>
        )}
      </Card>

      <Modal
        open={modalOpen}
        title={editing ? `Edit ${editing.sku}` : 'Add Product SKU'}
        description="Validation matches the Spring Boot backend rules (Zod + Bean Validation)."
        onClose={() => setModalOpen(false)}
      >
        <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
          {Boolean(submitError) && <ErrorBanner error={submitError} />}

          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">SKU</label>
              <input
                {...register('sku')}
                disabled={Boolean(editing)}
                placeholder="e.g. SKU-EL-1009"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm uppercase disabled:bg-slate-100 disabled:text-slate-500"
              />
              {errors.sku && <p className="mt-1 text-xs text-rose-600">{errors.sku.message}</p>}
            </div>

            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Category</label>
              <select
                {...register('categoryId')}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
              >
                <option value="">Select category</option>
                {categoriesQuery.data?.map((cat) => (
                  <option key={cat.id} value={cat.id}>
                    {cat.name}
                  </option>
                ))}
              </select>
              {errors.categoryId && (
                <p className="mt-1 text-xs text-rose-600">{errors.categoryId.message}</p>
              )}
            </div>
          </div>

          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">Product Name</label>
            <input
              {...register('name')}
              placeholder="Wireless Ergonomic Mouse"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {errors.name && <p className="mt-1 text-xs text-rose-600">{errors.name.message}</p>}
          </div>

          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">
              Description <span className="text-slate-400">(optional)</span>
            </label>
            <textarea
              {...register('description')}
              rows={2}
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
          </div>

          <div className="grid gap-4 sm:grid-cols-3">
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Unit Cost (₹)</label>
              <input
                type="number"
                step="0.01"
                {...register('unitCost', { valueAsNumber: true })}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm"
              />
              {errors.unitCost && (
                <p className="mt-1 text-xs text-rose-600">{errors.unitCost.message}</p>
              )}
            </div>
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">
                Selling Price (₹)
              </label>
              <input
                type="number"
                step="0.01"
                {...register('sellingPrice', { valueAsNumber: true })}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm"
              />
              {errors.sellingPrice && (
                <p className="mt-1 text-xs text-rose-600">{errors.sellingPrice.message}</p>
              )}
            </div>
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Unit</label>
              <input
                {...register('unitOfMeasure')}
                placeholder="UNIT"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm uppercase"
              />
              {errors.unitOfMeasure && (
                <p className="mt-1 text-xs text-rose-600">{errors.unitOfMeasure.message}</p>
              )}
            </div>
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Safety Stock</label>
              <input
                type="number"
                {...register('safetyStock', { valueAsNumber: true })}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm"
              />
              {errors.safetyStock && (
                <p className="mt-1 text-xs text-rose-600">{errors.safetyStock.message}</p>
              )}
            </div>
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">
                Default Reorder Qty
              </label>
              <input
                type="number"
                {...register('defaultReorderQty', { valueAsNumber: true })}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm"
              />
              {errors.defaultReorderQty && (
                <p className="mt-1 text-xs text-rose-600">{errors.defaultReorderQty.message}</p>
              )}
            </div>
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setModalOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={isSubmitting}>
              {editing ? 'Save Changes' : 'Create Product'}
            </Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
