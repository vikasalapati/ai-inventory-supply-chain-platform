import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiRequest } from '@/api/client';
import type {
  CreateSupplierInput,
  LinkProductSupplierInput,
  ProductSupplier,
  Supplier,
  UpdateSupplierInput,
} from '@/api/types';

export function useSuppliers(active?: boolean) {
  return useQuery({
    queryKey: ['suppliers', { active }],
    queryFn: () =>
      apiRequest<Supplier[]>('/api/v1/suppliers', {
        query: { active },
      }),
  });
}

export function useSupplierProducts(supplierId: string | null) {
  return useQuery({
    queryKey: ['supplier-products', supplierId],
    enabled: Boolean(supplierId),
    queryFn: () => apiRequest<ProductSupplier[]>(`/api/v1/suppliers/${supplierId}/products`),
  });
}

export function useCreateSupplier() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: CreateSupplierInput) =>
      apiRequest<Supplier>('/api/v1/suppliers', { method: 'POST', body: input }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['suppliers'] });
    },
  });
}

export function useUpdateSupplier() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, input }: { id: string; input: UpdateSupplierInput }) =>
      apiRequest<Supplier>(`/api/v1/suppliers/${id}`, { method: 'PATCH', body: input }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['suppliers'] });
    },
  });
}

export function useLinkProductSupplier() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ supplierId, input }: { supplierId: string; input: LinkProductSupplierInput }) =>
      apiRequest<ProductSupplier>(`/api/v1/suppliers/${supplierId}/products`, {
        method: 'PUT',
        body: input,
      }),
    onSuccess: (_, variables) => {
      void queryClient.invalidateQueries({
        queryKey: ['supplier-products', variables.supplierId],
      });
    },
  });
}
