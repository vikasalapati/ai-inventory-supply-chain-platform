import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { Check, Clock, KeyRound, Plus, Shield, UserCheck, UserX, X } from 'lucide-react';
import { z } from 'zod';
import { ApiError } from '@/api/client';
import type { RoleName } from '@/api/types';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { ErrorBanner } from '@/components/ErrorBanner';
import { TableSkeleton } from '@/components/LoadingSkeleton';
import { Modal } from '@/components/Modal';
import { useToast } from '@/components/Toast';
import { useAuth } from '@/features/auth/AuthContext';
import { formatDateTime } from '@/lib/format';
import {
  useApproveUser,
  useCreateUser,
  useRejectUser,
  useResetUserPassword,
  useRoles,
  useUpdateUser,
  useUsers,
} from './api';

const createUserSchema = z.object({
  email: z.string().trim().email('Enter a valid email'),
  fullName: z.string().trim().min(1, 'Full name is required').max(160),
  password: z.string().min(10, 'Minimum 10 characters'),
  role: z.enum(['ADMIN', 'WAREHOUSE_MANAGER', 'PROCUREMENT', 'ANALYST']),
});

const resetPasswordSchema = z.object({
  newPassword: z.string().min(10, 'Minimum 10 characters').max(100),
});

type CreateUserFormValues = z.infer<typeof createUserSchema>;
type ResetPasswordFormValues = z.infer<typeof resetPasswordSchema>;

export function UsersPage() {
  const { user: currentUser } = useAuth();
  const { showSuccess } = useToast();
  const [modalOpen, setModalOpen] = useState(false);
  const [submitError, setSubmitError] = useState<unknown>(null);
  const [resetTarget, setResetTarget] = useState<{ id: string; email: string } | null>(null);
  const [resetError, setResetError] = useState<unknown>(null);

  const usersQuery = useUsers();
  const rolesQuery = useRoles();
  const createUser = useCreateUser();
  const updateUser = useUpdateUser();
  const approveUser = useApproveUser();
  const rejectUser = useRejectUser();
  const resetUserPassword = useResetUserPassword();

  const pendingUsers = (usersQuery.data ?? []).filter((u) => u.approvalStatus === 'PENDING');

  const resetForm = useForm<ResetPasswordFormValues>({
    resolver: zodResolver(resetPasswordSchema),
    defaultValues: { newPassword: '' },
  });

  const {
    register,
    handleSubmit,
    reset,
    setError,
    formState: { errors, isSubmitting },
  } = useForm<CreateUserFormValues>({
    resolver: zodResolver(createUserSchema),
    defaultValues: { email: '', fullName: '', password: '', role: 'ANALYST' },
  });

  async function onSubmit(values: CreateUserFormValues) {
    setSubmitError(null);
    try {
      const created = await createUser.mutateAsync({
        email: values.email,
        fullName: values.fullName,
        password: values.password,
        roles: [values.role],
      });
      showSuccess(`Created user ${created.email}`);
      setModalOpen(false);
      reset();
    } catch (err) {
      if (err instanceof ApiError) {
        for (const [field, msg] of Object.entries(err.fieldErrors)) {
          if (field in values) {
            setError(field as keyof CreateUserFormValues, { message: msg });
          }
        }
      }
      setSubmitError(err);
    }
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Users &amp; Roles</h1>
          <p className="mt-1 text-sm text-slate-500">
            Admin-only user administration. Deactivating an account revokes all refresh tokens immediately.
          </p>
        </div>
        <Button
          onClick={() => {
            setSubmitError(null);
            reset({ email: '', fullName: '', password: '', role: 'ANALYST' });
            setModalOpen(true);
          }}
        >
          <Plus className="h-4 w-4" />
          Add User
        </Button>
      </div>

      {usersQuery.isError && (
        <ErrorBanner error={usersQuery.error} onRetry={() => usersQuery.refetch()} />
      )}

      {pendingUsers.length > 0 && (
        <Card className="border-amber-200 bg-amber-50/70 p-5">
          <div className="flex items-center gap-2">
            <Clock className="h-5 w-5 text-amber-600" />
            <h2 className="text-sm font-semibold text-amber-900">
              Pending Role Approval Requests ({pendingUsers.length})
            </h2>
          </div>
          <p className="mt-1 text-xs text-amber-800">
            These users requested elevated access during sign up and cannot log in until approved.
          </p>
          <div className="mt-4 space-y-2.5">
            {pendingUsers.map((p) => (
              <div
                key={p.id}
                className="flex flex-col justify-between gap-3 rounded-lg bg-white p-3.5 ring-1 ring-inset ring-amber-200 sm:flex-row sm:items-center"
              >
                <div>
                  <p className="text-sm font-semibold text-slate-900">
                    {p.fullName}{' '}
                    <Badge variant="warning">Requested: {p.requestedRole}</Badge>
                  </p>
                  <p className="font-mono text-xs text-slate-500">
                    {p.email} · {formatDateTime(p.createdAt)}
                  </p>
                </div>
                <div className="flex items-center gap-2">
                  <Button
                    size="sm"
                    disabled={approveUser.isPending || rejectUser.isPending}
                    onClick={async () => {
                      await approveUser.mutateAsync(p.id);
                      showSuccess(`Approved ${p.email} as ${p.requestedRole}`);
                    }}
                  >
                    <Check className="h-3.5 w-3.5" />
                    Approve
                  </Button>
                  <Button
                    size="sm"
                    variant="secondary"
                    disabled={approveUser.isPending || rejectUser.isPending}
                    onClick={async () => {
                      await rejectUser.mutateAsync(p.id);
                      showSuccess(`Declined request for ${p.email}`);
                    }}
                  >
                    <X className="h-3.5 w-3.5" />
                    Reject
                  </Button>
                </div>
              </div>
            ))}
          </div>
        </Card>
      )}

      <Card>
        {usersQuery.isLoading && <TableSkeleton rows={4} columns={5} />}
        {usersQuery.data && (
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                <tr>
                  <th className="px-5 py-3">User</th>
                  <th className="px-5 py-3">Roles</th>
                  <th className="px-5 py-3">Status</th>
                  <th className="px-5 py-3">Created</th>
                  <th className="px-5 py-3 text-right">Actions</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 bg-white">
                {usersQuery.data.map((u) => {
                  const isSelf = u.id === currentUser?.id;
                  return (
                    <tr key={u.id} className="hover:bg-slate-50/80">
                      <td className="px-5 py-3.5">
                        <p className="font-semibold text-slate-900">
                          {u.fullName}{' '}
                          {isSelf && <span className="text-xs font-normal text-slate-400">(you)</span>}
                        </p>
                        <p className="font-mono text-xs text-slate-500">{u.email}</p>
                      </td>
                      <td className="px-5 py-3.5">
                        <div className="flex flex-wrap gap-1">
                          {u.roles.map((r) => (
                            <Badge key={r} variant={r === 'ADMIN' ? 'brand' : 'neutral'}>
                              <Shield className="h-3 w-3" />
                              {r}
                            </Badge>
                          ))}
                        </div>
                      </td>
                      <td className="px-5 py-3.5">
                        {u.approvalStatus === 'PENDING' ? (
                          <Badge variant="warning">Pending ({u.requestedRole})</Badge>
                        ) : u.approvalStatus === 'REJECTED' ? (
                          <Badge variant="danger">Rejected</Badge>
                        ) : (
                          <Badge variant={u.active ? 'success' : 'danger'}>
                            {u.active ? 'Active' : 'Disabled'}
                          </Badge>
                        )}
                      </td>
                      <td className="px-5 py-3.5 text-xs whitespace-nowrap text-slate-500">
                        {formatDateTime(u.createdAt)}
                      </td>
                      <td className="px-5 py-3.5 text-right whitespace-nowrap">
                        <select
                          aria-label={`Change role for ${u.email}`}
                          value={u.roles[0] ?? 'ANALYST'}
                          disabled={updateUser.isPending}
                          onChange={async (e) => {
                            const nextRole = e.target.value as RoleName;
                            await updateUser.mutateAsync({ id: u.id, input: { roles: [nextRole] } });
                            showSuccess(`Updated role for ${u.email} to ${nextRole}`);
                          }}
                          className="mr-2 rounded-lg border border-slate-300 bg-white px-2 py-1 text-xs text-slate-700"
                        >
                          {(rolesQuery.data ?? []).map((r) => (
                            <option key={r.id} value={r.name}>
                              {r.name}
                            </option>
                          ))}
                        </select>

                        <Button
                          variant="ghost"
                          size="sm"
                          onClick={() => {
                            setResetError(null);
                            resetForm.reset({ newPassword: '' });
                            setResetTarget({ id: u.id, email: u.email });
                          }}
                        >
                          <KeyRound className="h-3.5 w-3.5" />
                          Reset PW
                        </Button>

                        {!isSelf && (
                          <Button
                            variant="ghost"
                            size="sm"
                            disabled={updateUser.isPending}
                            onClick={async () => {
                              await updateUser.mutateAsync({
                                id: u.id,
                                input: { active: !u.active },
                              });
                              showSuccess(`${u.active ? 'Deactivated' : 'Reactivated'} ${u.email}`);
                            }}
                          >
                            {u.active ? (
                              <>
                                <UserX className="h-3.5 w-3.5" />
                                Disable
                              </>
                            ) : (
                              <>
                                <UserCheck className="h-3.5 w-3.5" />
                                Enable
                              </>
                            )}
                          </Button>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </Card>

      <Modal open={modalOpen} title="Create User" onClose={() => setModalOpen(false)}>
        <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
          {Boolean(submitError) && <ErrorBanner error={submitError} />}
          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">Full Name</label>
            <input
              {...register('fullName')}
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {errors.fullName && (
              <p className="mt-1 text-xs text-rose-600">{errors.fullName.message}</p>
            )}
          </div>
          <div>
            <label className="mb-1 block text-sm font-medium text-slate-700">Email</label>
            <input
              type="email"
              {...register('email')}
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {errors.email && <p className="mt-1 text-xs text-rose-600">{errors.email.message}</p>}
          </div>
          <div className="grid gap-4 sm:grid-cols-2">
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">
                Password (min 10 chars)
              </label>
              <input
                type="password"
                {...register('password')}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
              />
              {errors.password && (
                <p className="mt-1 text-xs text-rose-600">{errors.password.message}</p>
              )}
            </div>
            <div>
              <label className="mb-1 block text-sm font-medium text-slate-700">Role</label>
              <select
                {...register('role')}
                className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
              >
                <option value="ANALYST">ANALYST (read-only)</option>
                <option value="PROCUREMENT">PROCUREMENT</option>
                <option value="WAREHOUSE_MANAGER">WAREHOUSE_MANAGER</option>
                <option value="ADMIN">ADMIN</option>
              </select>
            </div>
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setModalOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={isSubmitting}>
              Create User
            </Button>
          </div>
        </form>
      </Modal>

      <Modal
        open={Boolean(resetTarget)}
        title={`Reset Password`}
        description={resetTarget ? `Set a new password for ${resetTarget.email} and revoke their active sessions.` : undefined}
        onClose={() => setResetTarget(null)}
      >
        <form
          onSubmit={resetForm.handleSubmit(async (values) => {
            if (!resetTarget) return;
            setResetError(null);
            try {
              await resetUserPassword.mutateAsync({
                id: resetTarget.id,
                newPassword: values.newPassword,
              });
              showSuccess(`Reset password for ${resetTarget.email}`);
              setResetTarget(null);
              resetForm.reset();
            } catch (err) {
              setResetError(err);
            }
          })}
          className="space-y-4"
        >
          {Boolean(resetError) && <ErrorBanner error={resetError} />}
          <div>
            <label htmlFor="admin-reset-pw" className="mb-1 block text-sm font-medium text-slate-700">
              New password (min 10 characters)
            </label>
            <input
              id="admin-reset-pw"
              type="password"
              autoComplete="new-password"
              {...resetForm.register('newPassword')}
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {resetForm.formState.errors.newPassword && (
              <p className="mt-1 text-xs text-rose-600">
                {resetForm.formState.errors.newPassword.message}
              </p>
            )}
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setResetTarget(null)}>
              Cancel
            </Button>
            <Button type="submit" disabled={resetForm.formState.isSubmitting}>
              {resetForm.formState.isSubmitting ? 'Resetting...' : 'Reset Password'}
            </Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
