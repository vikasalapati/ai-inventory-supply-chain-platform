import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiRequest } from '@/api/client';
import type {
  CreatePurchaseOrderInput,
  PageResponse,
  PurchaseOrder,
  ReceivePurchaseOrderInput,
} from '@/api/types';

export function usePurchaseOrders(params: {
  status?: string;
  warehouseId?: string;
  page: number;
  size: number;
}) {
  return useQuery({
    queryKey: ['purchase-orders', params],
    queryFn: () =>
      apiRequest<PageResponse<PurchaseOrder>>('/api/v1/purchase-orders', {
        query: {
          status: params.status,
          warehouseId: params.warehouseId,
          page: params.page,
          size: params.size,
        },
      }),
  });
}

export function useCreatePurchaseOrder() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: CreatePurchaseOrderInput) =>
      apiRequest<PurchaseOrder>('/api/v1/purchase-orders', { method: 'POST', body: input }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['purchase-orders'] });
    },
  });
}

export function useSubmitPurchaseOrder() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) =>
      apiRequest<PurchaseOrder>(`/api/v1/purchase-orders/${id}/submit`, { method: 'POST' }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['purchase-orders'] });
    },
  });
}

export function useCancelPurchaseOrder() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) =>
      apiRequest<PurchaseOrder>(`/api/v1/purchase-orders/${id}/cancel`, { method: 'POST' }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['purchase-orders'] });
    },
  });
}

export function useReceivePurchaseOrder() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({
      id,
      input,
      idempotencyKey,
    }: {
      id: string;
      input: ReceivePurchaseOrderInput;
      idempotencyKey: string;
    }) =>
      apiRequest<PurchaseOrder>(`/api/v1/purchase-orders/${id}/receive`, {
        method: 'POST',
        body: input,
        headers: { 'Idempotency-Key': idempotencyKey },
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['purchase-orders'] });
      void queryClient.invalidateQueries({ queryKey: ['inventory-balances'] });
      void queryClient.invalidateQueries({ queryKey: ['stock-movements'] });
      void queryClient.invalidateQueries({ queryKey: ['alerts'] });
    },
  });
}
