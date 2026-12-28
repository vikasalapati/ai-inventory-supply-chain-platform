import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiRequest } from '@/api/client';
import type { CreateWarehouseInput, UpdateWarehouseInput, Warehouse } from '@/api/types';

export function useWarehouses(active?: boolean) {
  return useQuery({
    queryKey: ['warehouses', { active }],
    queryFn: () =>
      apiRequest<Warehouse[]>('/api/v1/warehouses', {
        query: { active },
      }),
  });
}

export function useCreateWarehouse() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: CreateWarehouseInput) =>
      apiRequest<Warehouse>('/api/v1/warehouses', { method: 'POST', body: input }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['warehouses'] });
    },
  });
}

export function useUpdateWarehouse() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, input }: { id: string; input: UpdateWarehouseInput }) =>
      apiRequest<Warehouse>(`/api/v1/warehouses/${id}`, { method: 'PATCH', body: input }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['warehouses'] });
      void queryClient.invalidateQueries({ queryKey: ['inventory-balances'] });
    },
  });
}
