import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { Building2, Clock, MapPin, Pencil, Plus } from 'lucide-react';
import { z } from 'zod';
import { ApiError } from '@/api/client';
import type { Warehouse } from '@/api/types';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { EmptyState } from '@/components/EmptyState';
import { ErrorBanner } from '@/components/ErrorBanner';
import { TableSkeleton } from '@/components/LoadingSkeleton';
import { Modal } from '@/components/Modal';
import { useToast } from '@/components/Toast';
import { useAuth } from '@/features/auth/AuthContext';
import { useCreateWarehouse, useUpdateWarehouse, useWarehouses } from './api';

const warehouseSchema = z.object({
  code: z
    .string()
    .trim()
    .min(1, 'Warehouse code is required')
    .max(32)
    .regex(/^[A-Za-z0-9\-_]+$/, 'Letters, numbers, hyphens, and underscores only'),
  name: z.string().trim().min(1, 'Name is required').max(160),
  city: z.string().trim().min(1, 'City is required').max(100),
  country: z.string().trim().min(1, 'Country is required').max(100),
  timezone: z.string().trim().min(1, 'Timezone is required').max(64),
});

type WarehouseFormValues = z.infer<typeof warehouseSchema>;

export function WarehousesPage() {
  const { hasAnyRole } = useAuth();
  const { showSuccess } = useToast();
  const canEdit = hasAnyRole('ADMIN');

  const [modalOpen, setModalOpen] = useState(false);
  const [editing, setEditing] = useState<Warehouse | null>(null);
  const [submitError, setSubmitError] = useState<unknown>(null);

  const warehousesQuery = useWarehouses();
  const createMutation = useCreateWarehouse();
  const updateMutation = useUpdateWarehouse();

  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<WarehouseFormValues>({
    resolver: zodResolver(warehouseSchema),
    defaultValues: { code: '', name: '', city: '', country: 'India', timezone: 'Asia/Kolkata' },
  });

  function openCreate() {
    setEditing(null);
    setSubmitError(null);
    reset({ code: '', name: '', city: '', country: 'India', timezone: 'Asia/Kolkata' });
    setModalOpen(true);
  }

  function openEdit(wh: Warehouse) {
    setEditing(wh);
    setSubmitError(null);
    reset({
      code: wh.code,
      name: wh.name,
      city: wh.city,
      country: wh.country,
      timezone: wh.timezone,
    });
    setModalOpen(true);
  }

  async function onSubmit(values: WarehouseFormValues) {
    setSubmitError(null);
    try {
      if (editing) {
        const updated = await updateMutation.mutateAsync({
          id: editing.id,
          input: {
            name: values.name,
            city: values.city,
            country: values.country,
            timezone: values.timezone,
          },
        });
        showSuccess(`Updated ${updated.code}`);
      } else {
        const created = await createMutation.mutateAsync(values);
        showSuccess(`Created ${created.code} — ${created.name}`);
      }
      setModalOpen(false);
    } catch (err) {
      if (err instanceof ApiError) {
        for (const [field, msg] of Object.entries(err.fieldErrors)) {
          if (field in values) setError(field as keyof WarehouseFormValues, { message: msg });
        }
      }
      setSubmitError(err);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Warehouses</h1>
          <p className="mt-1 text-sm text-slate-500">
            Manage fulfillment centers and regional depots with IANA timezones.
          </p>
        </div>
        {canEdit ? (
          <Button onClick={openCreate}>
            <Plus className="h-4 w-4" />
            Add Warehouse
          </Button>
        ) : (
          <Badge variant="neutral">Admin required to edit</Badge>
        )}
      </div>

      {warehousesQuery.isError && (
        <ErrorBanner error={warehousesQuery.error} onRetry={() => warehousesQuery.refetch()} />
      )}

      {warehousesQuery.isLoading && (
        <Card>
          <TableSkeleton rows={4} columns={4} />
        </Card>
      )}

      {warehousesQuery.data && warehousesQuery.data.length === 0 && (
        <Card>
          <EmptyState
            icon={<Building2 className="h-6 w-6" />}
            title="No warehouses yet"
            description="Create your first fulfillment center to track inventory balances."
            action={<Button onClick={openCreate}>Add Warehouse</Button>}
          />
        </Card>
      )}

      {warehousesQuery.data && warehousesQuery.data.length > 0 && (
        <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
          {warehousesQuery.data.map((wh) => (
            <Card key={wh.id} className="flex flex-col justify-between p-5">
              <div>
                <div className="flex items-start justify-between gap-2">
                  <span className="rounded-md bg-slate-100 px-2 py-1 font-mono text-xs font-semibold text-slate-700">
                    {wh.code}
                  </span>
                  <Badge variant={wh.active ? 'success' : 'neutral'}>
                    {wh.active ? 'Active' : 'Inactive'}
                  </Badge>
                </div>
                <h2 className="mt-3 text-base font-semibold text-slate-900">{wh.name}</h2>
                <div className="mt-3 space-y-1.5 text-sm text-slate-600">
                  <p className="flex items-center gap-2">
                    <MapPin className="h-4 w-4 text-slate-400" />
                    {wh.city}, {wh.country}
                  </p>
                  <p className="flex items-center gap-2">
                    <Clock className="h-4 w-4 text-slate-400" />
                    <span className="font-mono text-xs">{wh.timezone}</span>
                  </p>
                </div>
              </div>

              {canEdit && (
                <div className="mt-5 flex items-center justify-between border-t border-slate-100 pt-3">
                  <Button variant="ghost" size="sm" onClick={() => openEdit(wh)}>
                    <Pencil className="h-3.5 w-3.5" />
                    Edit
                  </Button>
                  <Button
                    variant="ghost"
                    size="sm"
                    disabled={updateMutation.isPending}
                    onClick={async () => {
                      const updated = await updateMutation.mutateAsync({
                        id: wh.id,
                        input: { active: !wh.active },
                      });
                      showSuccess(`${updated.active ? 'Activated' : 'Deactivated'} ${updated.code}`);
                    }}
                  >
                    {wh.active ? 'Deactivate' : 'Activate'}
                  </Button>
                </div>
              )}
            </Card>
          ))}
        </div>
      )}

      <Modal
        open={modalOpen}
        title={editing ? `Edit ${editing.code}` : 'Add Warehouse'}
        description="Warehouse codes are permanent unique identifiers."
        onClose={() => setModalOpen(false)}
      >
        <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
          {Boolean(submitError) && <ErrorBanner error={submitError} />}

          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">Code</label>
            <input
              {...register('code')}
              disabled={Boolean(editing)}
              placeholder="e.g. WH-HYD-01"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm uppercase disabled:bg-slate-100 disabled:text-slate-500"
            />
            {errors.code && <p className="mt-1 text-xs text-rose-600">{errors.code.message}</p>}
          </div>

          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">Warehouse Name</label>
            <input
              {...register('name')}
              placeholder="Hyderabad South Hub"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {errors.name && <p className="mt-1 text-xs text-rose-600">{errors.name.message}</p>}
          </div>

          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">City</label>
              <input
                {...register('city')}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
              {errors.city && <p className="mt-1 text-xs text-rose-600">{errors.city.message}</p>}
            </div>
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Country</label>
              <input
                {...register('country')}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
              {errors.country && <p className="mt-1 text-xs text-rose-600">{errors.country.message}</p>}
            </div>
          </div>

          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">IANA Timezone</label>
            <input
              {...register('timezone')}
              placeholder="Asia/Kolkata or UTC"
              className="w-full rounded-lg border border-slate-300 px-3 py-2 font-mono text-sm"
            />
            {errors.timezone && <p className="mt-1 text-xs text-rose-600">{errors.timezone.message}</p>}
          </div>

          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setModalOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={isSubmitting}>
              {editing ? 'Save Changes' : 'Create Warehouse'}
            </Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
