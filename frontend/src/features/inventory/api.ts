import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiRequest } from '@/api/client';
import type {
  InventoryBalance,
  PageResponse,
  ReorderAlert,
  StockAdjustmentInput,
  StockMovement,
  StockTransferInput,
} from '@/api/types';

export function useInventoryBalances(params: {
  warehouseId?: string;
  productId?: string;
  lowStockOnly: boolean;
  page: number;
  size: number;
}) {
  return useQuery({
    queryKey: ['inventory-balances', params],
    queryFn: () =>
      apiRequest<PageResponse<InventoryBalance>>('/api/v1/inventory/balances', {
        query: {
          warehouseId: params.warehouseId,
          productId: params.productId,
          lowStockOnly: params.lowStockOnly,
          page: params.page,
          size: params.size,
        },
      }),
  });
}

export function useStockMovements(params: {
  warehouseId?: string;
  productId?: string;
  movementType?: string;
  page: number;
  size: number;
}) {
  return useQuery({
    queryKey: ['stock-movements', params],
    queryFn: () =>
      apiRequest<PageResponse<StockMovement>>('/api/v1/inventory/movements', {
        query: {
          warehouseId: params.warehouseId,
          productId: params.productId,
          movementType: params.movementType,
          page: params.page,
          size: params.size,
        },
      }),
  });
}

export function useAdjustStock() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ input, idempotencyKey }: { input: StockAdjustmentInput; idempotencyKey: string }) =>
      apiRequest<StockMovement>('/api/v1/inventory/adjustments', {
        method: 'POST',
        body: input,
        headers: { 'Idempotency-Key': idempotencyKey },
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['inventory-balances'] });
      void queryClient.invalidateQueries({ queryKey: ['stock-movements'] });
      void queryClient.invalidateQueries({ queryKey: ['alerts'] });
    },
  });
}

export function useTransferStock() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ input, idempotencyKey }: { input: StockTransferInput; idempotencyKey: string }) =>
      apiRequest<unknown>('/api/v1/inventory/transfers', {
        method: 'POST',
        body: input,
        headers: { 'Idempotency-Key': idempotencyKey },
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['inventory-balances'] });
      void queryClient.invalidateQueries({ queryKey: ['stock-movements'] });
      void queryClient.invalidateQueries({ queryKey: ['alerts'] });
    },
  });
}

export function useReorderAlerts(params: {
  status?: string;
  warehouseId?: string;
  severity?: string;
  page: number;
  size: number;
}) {
  return useQuery({
    queryKey: ['alerts', params],
    queryFn: () =>
      apiRequest<PageResponse<ReorderAlert>>('/api/v1/alerts', {
        query: {
          status: params.status,
          warehouseId: params.warehouseId,
          severity: params.severity,
          page: params.page,
          size: params.size,
        },
      }),
  });
}

export function useUpdateAlertStatus() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, status }: { id: string; status: 'ACKNOWLEDGED' | 'RESOLVED' }) =>
      apiRequest<ReorderAlert>(`/api/v1/alerts/${id}`, {
        method: 'PATCH',
        body: { status },
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['alerts'] });
    },
  });
}
