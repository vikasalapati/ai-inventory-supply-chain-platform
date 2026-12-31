import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { z } from 'zod';
import {
  BellRing,
  Boxes,
  BrainCircuit,
  Building2,
  FileText,
  KeyRound,
  LayoutDashboard,
  LogOut,
  Menu,
  Package,
  Receipt,
  ShoppingCart,
  Truck,
  Users,
  X,
} from 'lucide-react';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { ErrorBanner } from '@/components/ErrorBanner';
import { Modal } from '@/components/Modal';
import { useToast } from '@/components/Toast';
import { useAuth } from '@/features/auth/AuthContext';
import { cn } from '@/lib/format';

const changePasswordSchema = z
  .object({
    currentPassword: z.string().min(1, 'Current password is required'),
    newPassword: z.string().min(10, 'New password must be at least 10 characters').max(100),
    confirmPassword: z.string().min(1, 'Please confirm your new password'),
  })
  .refine((data) => data.newPassword === data.confirmPassword, {
    message: 'Passwords do not match',
    path: ['confirmPassword'],
  });

type ChangePasswordValues = z.infer<typeof changePasswordSchema>;

const navItems = [
  { to: '/', label: 'Overview', icon: LayoutDashboard, end: true },
  { to: '/products', label: 'Products (SKUs)', icon: Package },
  { to: '/inventory', label: 'Inventory & Ledger', icon: Boxes },
  { to: '/purchase-orders', label: 'Purchase Orders', icon: ShoppingCart },
  { to: '/sales', label: 'Sales & History', icon: Receipt },
  { to: '/forecasts', label: 'AI Forecasts', icon: BrainCircuit },
  { to: '/alerts', label: 'Reorder Alerts', icon: BellRing },
  { to: '/warehouses', label: 'Warehouses', icon: Building2 },
  { to: '/suppliers', label: 'Suppliers', icon: Truck },
];

const adminItems = [
  { to: '/users', label: 'Users & Roles', icon: Users },
  { to: '/audit-logs', label: 'Audit Logs', icon: FileText },
];

export function Layout() {
  const [mobileOpen, setMobileOpen] = useState(false);
  const [pwModalOpen, setPwModalOpen] = useState(false);
  const [pwError, setPwError] = useState<unknown>(null);
  const { user, hasAnyRole, logout, changePassword } = useAuth();
  const { showSuccess } = useToast();
  const navigate = useNavigate();
  const isAdmin = hasAnyRole('ADMIN');

  const pwForm = useForm<ChangePasswordValues>({
    resolver: zodResolver(changePasswordSchema),
    defaultValues: { currentPassword: '', newPassword: '', confirmPassword: '' },
  });

  async function handleLogout() {
    await logout();
    navigate('/login', { replace: true });
  }

  async function handleChangePassword(values: ChangePasswordValues) {
    setPwError(null);
    try {
      await changePassword(values.currentPassword, values.newPassword);
      showSuccess('Password updated and other active sessions revoked.');
      setPwModalOpen(false);
      pwForm.reset();
    } catch (err) {
      setPwError(err);
    }
  }

  const sidebarContent = (
    <div className="flex h-full flex-col">
      <div className="flex h-16 items-center gap-2.5 border-b border-slate-200 px-5">
        <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-brand-600 text-white shadow-xs">
          <Boxes className="h-5 w-5" />
        </div>
        <div>
          <p className="text-sm font-bold tracking-tight text-slate-900">ChainPulse</p>
          <p className="text-[11px] font-medium text-slate-500">Inventory &amp; Supply Chain</p>
        </div>
      </div>

      <nav aria-label="Primary navigation" className="flex-1 space-y-1 overflow-y-auto px-3 py-4">
        {navItems.map(({ to, label, icon: Icon, end }) => (
          <NavLink
            key={to}
            to={to}
            end={end}
            onClick={() => setMobileOpen(false)}
            className={({ isActive }) =>
              cn(
                'flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition-colors',
                isActive
                  ? 'bg-brand-50 text-brand-700'
                  : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900',
              )
            }
          >
            <Icon className="h-4 w-4 shrink-0" />
            {label}
          </NavLink>
        ))}

        {isAdmin && (
          <div className="pt-4">
            <p className="px-3 pb-1.5 text-[11px] font-semibold tracking-wider text-slate-400 uppercase">
              Administration
            </p>
            <div className="space-y-1">
              {adminItems.map(({ to, label, icon: Icon }) => (
                <NavLink
                  key={to}
                  to={to}
                  onClick={() => setMobileOpen(false)}
                  className={({ isActive }) =>
                    cn(
                      'flex items-center gap-3 rounded-lg px-3 py-2.5 text-sm font-medium transition-colors',
                      isActive
                        ? 'bg-brand-50 text-brand-700'
                        : 'text-slate-600 hover:bg-slate-100 hover:text-slate-900',
                    )
                  }
                >
                  <Icon className="h-4 w-4 shrink-0" />
                  {label}
                </NavLink>
              ))}
            </div>
          </div>
        )}
      </nav>

      <div className="border-t border-slate-200 p-4 space-y-3">
        {user && (
          <div className="rounded-lg bg-slate-50 p-3 ring-1 ring-inset ring-slate-200">
            <p className="truncate text-sm font-semibold text-slate-900">{user.fullName}</p>
            <p className="truncate font-mono text-[11px] text-slate-500">{user.email}</p>
            <div className="mt-2 flex flex-wrap gap-1">
              {user.roles.map((r) => (
                <Badge key={r} variant={r === 'ADMIN' ? 'brand' : 'neutral'}>
                  {r}
                </Badge>
              ))}
            </div>
          </div>
        )}
        <div className="space-y-2">
          <Button
            variant="ghost"
            size="sm"
            onClick={() => {
              setPwError(null);
              pwForm.reset();
              setMobileOpen(false);
              setPwModalOpen(true);
            }}
            className="w-full justify-center border border-slate-200"
          >
            <KeyRound className="h-3.5 w-3.5" />
            Change password
          </Button>
          <Button variant="secondary" size="sm" onClick={handleLogout} className="w-full">
            <LogOut className="h-3.5 w-3.5" />
            Sign out
          </Button>
        </div>
      </div>
    </div>
  );

  return (
    <div className="flex min-h-screen bg-slate-50">
      <aside className="hidden w-64 shrink-0 border-r border-slate-200 bg-white lg:block">
        <div className="sticky top-0 h-screen">{sidebarContent}</div>
      </aside>

      {mobileOpen && (
        <div className="fixed inset-0 z-40 flex lg:hidden">
          <div
            className="fixed inset-0 bg-slate-900/40"
            onClick={() => setMobileOpen(false)}
            aria-hidden="true"
          />
          <aside className="relative z-50 w-64 bg-white shadow-xl">
            <button
              type="button"
              onClick={() => setMobileOpen(false)}
              aria-label="Close navigation menu"
              className="absolute right-3 top-4 rounded-lg p-1.5 text-slate-500 hover:bg-slate-100 cursor-pointer"
            >
              <X className="h-5 w-5" />
            </button>
            {sidebarContent}
          </aside>
        </div>
      )}

      <div className="flex min-w-0 flex-1 flex-col">
        <header className="sticky top-0 z-20 flex h-16 items-center justify-between border-b border-slate-200 bg-white/90 px-4 backdrop-blur-sm sm:px-6 lg:px-8">
          <div className="flex items-center gap-3">
            <button
              type="button"
              onClick={() => setMobileOpen(true)}
              aria-label="Open navigation menu"
              className="rounded-lg p-2 text-slate-600 hover:bg-slate-100 lg:hidden cursor-pointer"
            >
              <Menu className="h-5 w-5" />
            </button>
            <span className="text-sm font-medium text-slate-600">
              Multi-Warehouse Operations Workspace
            </span>
          </div>
          <span className="inline-flex items-center gap-1.5 rounded-full bg-emerald-50 px-2.5 py-1 text-xs font-medium text-emerald-700 ring-1 ring-inset ring-emerald-200">
            <span className="h-1.5 w-1.5 rounded-full bg-emerald-500" />
            AI + Redis + RBAC
          </span>
        </header>

        <main className="mx-auto w-full max-w-7xl flex-1 px-4 py-6 sm:px-6 lg:px-8">
          <Outlet />
        </main>
      </div>

      <Modal
        open={pwModalOpen}
        title="Change Password"
        description="Updates your password and revokes sessions on all other devices."
        onClose={() => setPwModalOpen(false)}
      >
        <form onSubmit={pwForm.handleSubmit(handleChangePassword)} className="space-y-4">
          {Boolean(pwError) && <ErrorBanner error={pwError} />}
          <div>
            <label htmlFor="cp-current" className="mb-1 block text-sm font-medium text-slate-700">
              Current password
            </label>
            <input
              id="cp-current"
              type="password"
              autoComplete="current-password"
              {...pwForm.register('currentPassword')}
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {pwForm.formState.errors.currentPassword && (
              <p className="mt-1 text-xs text-rose-600">
                {pwForm.formState.errors.currentPassword.message}
              </p>
            )}
          </div>
          <div>
            <label htmlFor="cp-new" className="mb-1 block text-sm font-medium text-slate-700">
              New password (min 10 characters)
            </label>
            <input
              id="cp-new"
              type="password"
              autoComplete="new-password"
              {...pwForm.register('newPassword')}
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {pwForm.formState.errors.newPassword && (
              <p className="mt-1 text-xs text-rose-600">
                {pwForm.formState.errors.newPassword.message}
              </p>
            )}
          </div>
          <div>
            <label htmlFor="cp-confirm" className="mb-1 block text-sm font-medium text-slate-700">
              Confirm new password
            </label>
            <input
              id="cp-confirm"
              type="password"
              autoComplete="new-password"
              {...pwForm.register('confirmPassword')}
              className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm"
            />
            {pwForm.formState.errors.confirmPassword && (
              <p className="mt-1 text-xs text-rose-600">
                {pwForm.formState.errors.confirmPassword.message}
              </p>
            )}
          </div>
          <div className="flex justify-end gap-2 pt-2">
            <Button variant="secondary" onClick={() => setPwModalOpen(false)}>
              Cancel
            </Button>
            <Button type="submit" disabled={pwForm.formState.isSubmitting}>
              {pwForm.formState.isSubmitting ? 'Saving...' : 'Update password'}
            </Button>
          </div>
        </form>
      </Modal>
    </div>
  );
}
