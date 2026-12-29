import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiRequest } from '@/api/client';
import type {
  CreateSalesOrderInput,
  CsvImportResult,
  PageResponse,
  SalesOrder,
} from '@/api/types';

export function useSalesOrders(params: {
  warehouseId?: string;
  source?: string;
  page: number;
  size: number;
}) {
  return useQuery({
    queryKey: ['sales-orders', params],
    queryFn: () =>
      apiRequest<PageResponse<SalesOrder>>('/api/v1/sales-orders', {
        query: {
          warehouseId: params.warehouseId,
          source: params.source,
          page: params.page,
          size: params.size,
        },
      }),
  });
}

export function useCreateSalesOrder() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ input, idempotencyKey }: { input: CreateSalesOrderInput; idempotencyKey: string }) =>
      apiRequest<SalesOrder>('/api/v1/sales-orders', {
        method: 'POST',
        body: input,
        headers: { 'Idempotency-Key': idempotencyKey },
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['sales-orders'] });
      void queryClient.invalidateQueries({ queryKey: ['inventory-balances'] });
      void queryClient.invalidateQueries({ queryKey: ['stock-movements'] });
      void queryClient.invalidateQueries({ queryKey: ['alerts'] });
    },
  });
}

export function useImportSalesCsv() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (file: File) => {
      const formData = new FormData();
      formData.append('file', file);
      return apiRequest<CsvImportResult>('/api/v1/sales-orders/import', {
        method: 'POST',
        body: formData,
      });
    },
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['sales-orders'] });
    },
  });
}
