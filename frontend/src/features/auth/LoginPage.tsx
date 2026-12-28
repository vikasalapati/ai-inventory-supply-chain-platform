import { useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { Boxes, Lock, ShieldCheck } from 'lucide-react';
import { Navigate, useLocation, useNavigate } from 'react-router-dom';
import { z } from 'zod';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { ErrorBanner } from '@/components/ErrorBanner';
import { useAuth } from './AuthContext';

const loginSchema = z.object({
  email: z.string().trim().email('Enter a valid email address'),
  password: z.string().min(1, 'Password is required'),
});

type LoginFormValues = z.infer<typeof loginSchema>;

const DEV_ACCOUNTS = [
  { label: 'Admin', email: 'admin@chainpulse.local', note: 'Full access + Users + Audit Logs' },
  { label: 'Procurement', email: 'procurement@chainpulse.local', note: 'Edit SKUs & Suppliers' },
  { label: 'Warehouse Mgr', email: 'warehouse@chainpulse.local', note: 'View catalog & stock (writes in M4)' },
  { label: 'Analyst', email: 'analyst@chainpulse.local', note: 'Read-only access' },
];

export function LoginPage() {
  const { user, isLoading, login } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [error, setError] = useState<unknown>(null);

  const from = (location.state as { from?: { pathname?: string } } | null)?.from?.pathname ?? '/';

  const {
    register,
    handleSubmit,
    setValue,
    formState: { errors, isSubmitting },
  } = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '' },
  });

  if (!isLoading && user) {
    return <Navigate to={from} replace />;
  }

  async function onSubmit(values: LoginFormValues) {
    setError(null);
    try {
      await login(values.email, values.password);
      navigate(from, { replace: true });
    } catch (err) {
      setError(err);
    }
  }

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-10">
      <div className="w-full max-w-md space-y-6">
        <div className="text-center">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-brand-600 text-white shadow-sm">
            <Boxes className="h-6 w-6" />
          </div>
          <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900">
            Sign in to ChainPulse
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            AI-Powered Cloud Inventory &amp; Supply Chain Platform
          </p>
        </div>

        <Card className="p-6">
          <form onSubmit={handleSubmit(onSubmit)} className="space-y-4">
            {Boolean(error) && <ErrorBanner error={error} />}

            <div>
              <label htmlFor="email" className="mb-1 block text-sm font-medium text-slate-700">
                Email address
              </label>
              <input
                id="email"
                type="email"
                autoComplete="email"
                {...register('email')}
                placeholder="admin@chainpulse.local"
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900"
              />
              {errors.email && (
                <p className="mt-1 text-xs text-rose-600">{errors.email.message}</p>
              )}
            </div>

            <div>
              <label htmlFor="password" className="mb-1 block text-sm font-medium text-slate-700">
                Password
              </label>
              <input
                id="password"
                type="password"
                autoComplete="current-password"
                {...register('password')}
                className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900"
              />
              {errors.password && (
                <p className="mt-1 text-xs text-rose-600">{errors.password.message}</p>
              )}
            </div>

            <Button type="submit" disabled={isSubmitting} className="w-full">
              <Lock className="h-4 w-4" />
              {isSubmitting ? 'Signing in...' : 'Sign in'}
            </Button>
          </form>

          <div className="mt-5 flex items-start gap-2 rounded-lg bg-slate-50 p-3 text-xs text-slate-600 ring-1 ring-inset ring-slate-200">
            <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0 text-brand-600" />
            <p>
              Access JWT lives in <strong>memory only</strong> (never{' '}
              <code className="font-mono">localStorage</code>). Sessions persist via a rotating{' '}
              <code className="font-mono">HttpOnly</code> refresh cookie.
            </p>
          </div>
        </Card>

        {import.meta.env.DEV && (
          <Card className="p-4">
            <p className="text-xs font-semibold tracking-wide text-slate-500 uppercase">
              Local Dev Accounts (dev profile only)
            </p>
            <p className="mt-1 text-xs text-slate-500">
              Click any role to prefill email (default password in your local{' '}
              <code className="font-mono">.env</code>: <code className="font-mono">DEV_SEED_PASSWORD</code>).
            </p>
            <div className="mt-3 grid grid-cols-2 gap-2">
              {DEV_ACCOUNTS.map((acct) => (
                <button
                  key={acct.email}
                  type="button"
                  onClick={() => setValue('email', acct.email, { shouldValidate: true })}
                  className="cursor-pointer rounded-lg border border-slate-200 px-3 py-2 text-left transition-colors hover:border-brand-300 hover:bg-brand-50/50"
                >
                  <p className="text-xs font-semibold text-slate-800">{acct.label}</p>
                  <p className="text-[11px] text-slate-500">{acct.note}</p>
                </button>
              ))}
            </div>
          </Card>
        )}
      </div>
    </div>
  );
}
