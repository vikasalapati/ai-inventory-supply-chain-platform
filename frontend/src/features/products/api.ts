import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiRequest } from '@/api/client';
import type {
  Category,
  CreateProductInput,
  PageResponse,
  Product,
  UpdateProductInput,
} from '@/api/types';

export function useCategories() {
  return useQuery({
    queryKey: ['categories'],
    queryFn: () => apiRequest<Category[]>('/api/v1/categories'),
  });
}

export function useProducts(params: {
  search?: string;
  categoryId?: string;
  active?: boolean;
  page: number;
  size: number;
  sortBy: string;
  direction: 'asc' | 'desc';
}) {
  return useQuery({
    queryKey: ['products', params],
    queryFn: () =>
      apiRequest<PageResponse<Product>>('/api/v1/products', {
        query: {
          search: params.search,
          categoryId: params.categoryId,
          active: params.active,
          page: params.page,
          size: params.size,
          sortBy: params.sortBy,
          direction: params.direction,
        },
      }),
  });
}

export function useCreateProduct() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: CreateProductInput) =>
      apiRequest<Product>('/api/v1/products', { method: 'POST', body: input }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['products'] });
    },
  });
}

export function useUpdateProduct() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, input }: { id: string; input: UpdateProductInput }) =>
      apiRequest<Product>(`/api/v1/products/${id}`, { method: 'PATCH', body: input }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['products'] });
      void queryClient.invalidateQueries({ queryKey: ['inventory-balances'] });
    },
  });
}
