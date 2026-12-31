import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { apiRequest } from '@/api/client';
import type {
  AuditLogEntry,
  CreateUserInput,
  PageResponse,
  RoleOption,
  UpdateUserInput,
  UserSummary,
} from '@/api/types';

export function useUsers() {
  return useQuery({
    queryKey: ['users'],
    queryFn: () => apiRequest<UserSummary[]>('/api/v1/users'),
  });
}

export function useRoles() {
  return useQuery({
    queryKey: ['roles'],
    queryFn: () => apiRequest<RoleOption[]>('/api/v1/users/roles'),
  });
}

export function useCreateUser() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (input: CreateUserInput) =>
      apiRequest<UserSummary>('/api/v1/users', { method: 'POST', body: input }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['users'] });
      void queryClient.invalidateQueries({ queryKey: ['audit-logs'] });
    },
  });
}

export function useUpdateUser() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, input }: { id: string; input: UpdateUserInput }) =>
      apiRequest<UserSummary>(`/api/v1/users/${id}`, { method: 'PATCH', body: input }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['users'] });
      void queryClient.invalidateQueries({ queryKey: ['audit-logs'] });
    },
  });
}

export function useApproveUser() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) =>
      apiRequest<UserSummary>(`/api/v1/users/${id}/approve`, { method: 'POST' }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['users'] });
      void queryClient.invalidateQueries({ queryKey: ['audit-logs'] });
    },
  });
}

export function useRejectUser() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: (id: string) =>
      apiRequest<UserSummary>(`/api/v1/users/${id}/reject`, { method: 'POST' }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['users'] });
      void queryClient.invalidateQueries({ queryKey: ['audit-logs'] });
    },
  });
}

export function useResetUserPassword() {
  const queryClient = useQueryClient();
  return useMutation({
    mutationFn: ({ id, newPassword }: { id: string; newPassword: string }) =>
      apiRequest<void>(`/api/v1/users/${id}/reset-password`, {
        method: 'POST',
        body: { newPassword },
      }),
    onSuccess: () => {
      void queryClient.invalidateQueries({ queryKey: ['audit-logs'] });
    },
  });
}

export function useAuditLogs(params: {
  entityType?: string;
  action?: string;
  actorEmail?: string;
  page: number;
  size: number;
}) {
  return useQuery({
    queryKey: ['audit-logs', params],
    queryFn: () =>
      apiRequest<PageResponse<AuditLogEntry>>('/api/v1/audit-logs', {
        query: {
          entityType: params.entityType,
          action: params.action,
          actorEmail: params.actorEmail,
          page: params.page,
          size: params.size,
        },
      }),
  });
}
