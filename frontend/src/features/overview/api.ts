import { useQuery } from '@tanstack/react-query';
import { apiRequest } from '@/api/client';
import type { DashboardSummary } from '@/api/types';

export function useDashboardSummary(warehouseId?: string) {
  return useQuery({
    queryKey: ['dashboard-summary', { warehouseId: warehouseId || 'all' }],
    queryFn: () =>
      apiRequest<DashboardSummary>('/api/v1/dashboard/summary', {
        query: { warehouseId: warehouseId || undefined },
      }),
    // Disable client-side caching window slightly so users clearly observe Redis CACHE vs DATABASE!
    staleTime: 0,
  });
}

export async function fetchDashboardBypassCache(warehouseId?: string): Promise<DashboardSummary> {
  return apiRequest<DashboardSummary>('/api/v1/dashboard/summary', {
    query: { warehouseId: warehouseId || undefined, bypassCache: true },
  });
}
