import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiRequest } from '@/api/client';
import type { DemandAnomaly, ForecastResponse } from '@/api/types';

export function useForecast(params: {
  productId: string;
  warehouseId: string;
  horizonDays: number;
}) {
  return useQuery({
    queryKey: ['forecast', params],
    enabled: Boolean(params.productId && params.warehouseId),
    queryFn: () =>
      apiRequest<ForecastResponse>('/api/v1/forecasts', {
        query: {
          productId: params.productId,
          warehouseId: params.warehouseId,
          horizonDays: params.horizonDays,
        },
      }),
    staleTime: 0,
  });
}

export function useGenerateForecast() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: { productId: string; warehouseId: string; horizonDays: number }) =>
      apiRequest<ForecastResponse>('/api/v1/forecasts/generate', {
        method: 'POST',
        body: input,
      }),
    onSuccess: (data, variables) => {
      queryClient.setQueryData(['forecast', variables], data);
      void queryClient.invalidateQueries({ queryKey: ['anomalies'] });
    },
  });
}

export function useDemandAnomalies(warehouseId?: string) {
  return useQuery({
    queryKey: ['anomalies', { warehouseId: warehouseId || 'all' }],
    queryFn: () =>
      apiRequest<DemandAnomaly[]>('/api/v1/forecasts/anomalies', {
        query: { warehouseId: warehouseId || undefined },
      }),
  });
}
