import { useQuery } from '@tanstack/react-query';
import { apiRequest } from '@/api/client';
import type { InventoryBalance, PageResponse } from '@/api/types';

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
