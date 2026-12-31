import { useEffect, useState } from 'react';
import { useForm } from 'react-hook-form';
import { zodResolver } from '@hookform/resolvers/zod';
import { ArrowLeft, Boxes, CheckCircle2, Clock, KeyRound, Lock, Mail, ShieldCheck, UserPlus } from 'lucide-react';
import { Navigate, useLocation, useNavigate, useSearchParams } from 'react-router-dom';
import { z } from 'zod';
import { apiRequest } from '@/api/client';
import type { AuthConfigResponse, ForgotPasswordResponse, RoleName } from '@/api/types';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { ErrorBanner } from '@/components/ErrorBanner';
import { useAuth } from './AuthContext';

type AuthMode = 'login' | 'register' | 'forgot' | 'reset';

const loginSchema = z.object({
  email: z.string().trim().email('Enter a valid email address'),
  password: z.string().min(1, 'Password is required'),
});

const registerSchema = z
  .object({
    fullName: z.string().trim().min(1, 'Full name is required').max(160),
    email: z.string().trim().email('Enter a valid email address').max(160),
    requestedRole: z.enum(['ANALYST', 'PROCUREMENT', 'WAREHOUSE_MANAGER', 'ADMIN']),
    password: z.string().min(10, 'Password must be at least 10 characters').max(100),
    confirmPassword: z.string().min(1, 'Please confirm your password'),
  })
  .refine((data) => data.password === data.confirmPassword, {
    message: 'Passwords do not match',
    path: ['confirmPassword'],
  });

const forgotSchema = z.object({
  email: z.string().trim().email('Enter a valid email address'),
});

const resetSchema = z
  .object({
    newPassword: z.string().min(10, 'Password must be at least 10 characters').max(100),
    confirmPassword: z.string().min(1, 'Please confirm your password'),
  })
  .refine((data) => data.newPassword === data.confirmPassword, {
    message: 'Passwords do not match',
    path: ['confirmPassword'],
  });

type LoginFormValues = z.infer<typeof loginSchema>;
type RegisterFormValues = z.infer<typeof registerSchema>;
type ForgotFormValues = z.infer<typeof forgotSchema>;
type ResetFormValues = z.infer<typeof resetSchema>;

const DEV_ACCOUNTS = [
  { label: 'Admin', email: 'admin@chainpulse.local', note: 'Full access + Users + Audit Logs' },
  { label: 'Procurement', email: 'procurement@chainpulse.local', note: 'Edit SKUs & Suppliers' },
  { label: 'Warehouse Mgr', email: 'warehouse@chainpulse.local', note: 'Stock movements & PO receipts' },
  { label: 'Analyst', email: 'analyst@chainpulse.local', note: 'Read-only access' },
];

export function LoginPage() {
  const { user, isLoading, login, register: registerAccount, clearLocalSession } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const [searchParams, setSearchParams] = useSearchParams();
  const resetToken = searchParams.get('resetToken') ?? '';

  const [mode, setMode] = useState<AuthMode>(resetToken ? 'reset' : 'login');
  const [selfSignupEnabled, setSelfSignupEnabled] = useState(true);
  const [error, setError] = useState<unknown>(null);
  const [successMessage, setSuccessMessage] = useState<string | null>(null);
  const [pendingMessage, setPendingMessage] = useState<string | null>(null);
  const [forgotResult, setForgotResult] = useState<ForgotPasswordResponse | null>(null);

  const from = (location.state as { from?: { pathname?: string } } | null)?.from?.pathname ?? '/';

  useEffect(() => {
    let active = true;
    apiRequest<AuthConfigResponse>('/api/v1/auth/config', { skipAuthRefresh: true })
      .then((cfg) => {
        if (active) setSelfSignupEnabled(cfg.selfSignupEnabled);
      })
      .catch(() => {
        // Keep safe default UI if config fetch fails during cold start
      });
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    if (resetToken) {
      setMode('reset');
    }
  }, [resetToken]);

  const loginForm = useForm<LoginFormValues>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '' },
  });

  const registerForm = useForm<RegisterFormValues>({
    resolver: zodResolver(registerSchema),
    defaultValues: {
      fullName: '',
      email: '',
      requestedRole: 'ANALYST',
      password: '',
      confirmPassword: '',
    },
  });
  const selectedRole = registerForm.watch('requestedRole');

  const forgotForm = useForm<ForgotFormValues>({
    resolver: zodResolver(forgotSchema),
    defaultValues: { email: '' },
  });

  const resetForm = useForm<ResetFormValues>({
    resolver: zodResolver(resetSchema),
    defaultValues: { newPassword: '', confirmPassword: '' },
  });

  // Allow /login?resetToken=... even when the user is currently logged in (from Change Password email).
  if (!isLoading && user && !resetToken) {
    return <Navigate to={from} replace />;
  }

  function switchMode(next: AuthMode) {
    setError(null);
    setSuccessMessage(null);
    setPendingMessage(null);
    setForgotResult(null);
    if (next !== 'reset' && resetToken) {
      setSearchParams({});
    }
    setMode(next);
  }

  async function onLoginSubmit(values: LoginFormValues) {
    setError(null);
    setSuccessMessage(null);
    try {
      await login(values.email, values.password);
      navigate(from, { replace: true });
    } catch (err) {
      setError(err);
    }
  }

  async function onRegisterSubmit(values: RegisterFormValues) {
    setError(null);
    setPendingMessage(null);
    try {
      const result = await registerAccount(
        values.fullName,
        values.email,
        values.password,
        values.requestedRole as RoleName,
      );
      if (result.pendingApproval) {
        setPendingMessage(result.message);
        registerForm.reset();
        return;
      }
      navigate(from, { replace: true });
    } catch (err) {
      setError(err);
    }
  }

  async function onForgotSubmit(values: ForgotFormValues) {
    setError(null);
    setForgotResult(null);
    try {
      const result = await apiRequest<ForgotPasswordResponse>('/api/v1/auth/forgot-password', {
        method: 'POST',
        body: { email: values.email },
        skipAuthRefresh: true,
      });
      setForgotResult(result);
    } catch (err) {
      setError(err);
    }
  }

  async function onResetSubmit(values: ResetFormValues) {
    setError(null);
    try {
      await apiRequest<void>('/api/v1/auth/reset-password', {
        method: 'POST',
        body: { token: resetToken, newPassword: values.newPassword },
        skipAuthRefresh: true,
      });
      clearLocalSession();
      setSearchParams({});
      resetForm.reset();
      setMode('login');
      setSuccessMessage('Password updated! All previous sessions were signed out—please sign in with your new password.');
    } catch (err) {
      setError(err);
    }
  }

  const heading =
    mode === 'register'
      ? 'Create your account'
      : mode === 'forgot'
        ? 'Reset your password'
        : mode === 'reset'
          ? 'Choose a new password'
          : 'Sign in to ChainPulse';

  const subtitle =
    mode === 'register'
      ? 'Select your role. Elevated roles require approval from an existing Admin.'
      : mode === 'forgot'
        ? 'Enter your email to request a single-use reset link.'
        : mode === 'reset'
          ? 'Setting a new password signs out all other active sessions.'
          : 'AI-Powered Cloud Inventory & Supply Chain Platform';

  return (
    <div className="flex min-h-screen items-center justify-center bg-slate-50 px-4 py-10">
      <div className="w-full max-w-md space-y-6">
        <div className="text-center">
          <div className="mx-auto flex h-12 w-12 items-center justify-center rounded-2xl bg-brand-600 text-white shadow-sm">
            <Boxes className="h-6 w-6" />
          </div>
          <h1 className="mt-4 text-2xl font-bold tracking-tight text-slate-900">{heading}</h1>
          <p className="mt-1 text-sm text-slate-500">{subtitle}</p>
        </div>

        <Card className="p-6">
          {Boolean(error) && <div className="mb-4"><ErrorBanner error={error} /></div>}

          {successMessage && (
            <div className="mb-4 flex items-start gap-2 rounded-lg bg-emerald-50 p-3 text-xs text-emerald-800 ring-1 ring-inset ring-emerald-200">
              <CheckCircle2 className="mt-0.5 h-4 w-4 shrink-0 text-emerald-600" />
              <p>{successMessage}</p>
            </div>
          )}

          {mode === 'login' && (
            <form onSubmit={loginForm.handleSubmit(onLoginSubmit)} className="space-y-4">
              <div>
                <label htmlFor="email" className="mb-1 block text-sm font-medium text-slate-700">
                  Email address
                </label>
                <input
                  id="email"
                  type="email"
                  autoComplete="email"
                  {...loginForm.register('email')}
                  placeholder="you@example.com"
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900"
                />
                {loginForm.formState.errors.email && (
                  <p className="mt-1 text-xs text-rose-600">
                    {loginForm.formState.errors.email.message}
                  </p>
                )}
              </div>

              <div>
                <div className="mb-1 flex items-center justify-between">
                  <label htmlFor="password" className="block text-sm font-medium text-slate-700">
                    Password
                  </label>
                  <button
                    type="button"
                    onClick={() => switchMode('forgot')}
                    className="cursor-pointer text-xs font-medium text-brand-600 hover:text-brand-700 hover:underline"
                  >
                    Forgot password?
                  </button>
                </div>
                <input
                  id="password"
                  type="password"
                  autoComplete="current-password"
                  {...loginForm.register('password')}
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900"
                />
                {loginForm.formState.errors.password && (
                  <p className="mt-1 text-xs text-rose-600">
                    {loginForm.formState.errors.password.message}
                  </p>
                )}
              </div>

              <Button type="submit" disabled={loginForm.formState.isSubmitting} className="w-full">
                <Lock className="h-4 w-4" />
                {loginForm.formState.isSubmitting ? 'Signing in...' : 'Sign in'}
              </Button>

              {selfSignupEnabled && (
                <div className="border-t border-slate-200 pt-4 text-center">
                  <p className="text-xs text-slate-500">New to ChainPulse?</p>
                  <Button
                    type="button"
                    variant="secondary"
                    onClick={() => switchMode('register')}
                    className="mt-2 w-full"
                  >
                    <UserPlus className="h-4 w-4" />
                    Sign up (create account)
                  </Button>
                </div>
              )}
            </form>
          )}

          {mode === 'register' && (
            <form onSubmit={registerForm.handleSubmit(onRegisterSubmit)} className="space-y-4">
              {pendingMessage ? (
                <div className="space-y-3 rounded-lg bg-amber-50 p-4 text-sm text-amber-900 ring-1 ring-inset ring-amber-200">
                  <div className="flex items-start gap-2.5">
                    <Clock className="mt-0.5 h-5 w-5 shrink-0 text-amber-600" />
                    <div>
                      <p className="font-semibold">Approval Request Submitted</p>
                      <p className="mt-1 text-xs leading-relaxed">{pendingMessage}</p>
                    </div>
                  </div>
                  <Button
                    type="button"
                    variant="secondary"
                    onClick={() => switchMode('login')}
                    className="w-full"
                  >
                    Back to sign in
                  </Button>
                </div>
              ) : (
                <>
                  <div>
                    <label htmlFor="reg-name" className="mb-1 block text-sm font-medium text-slate-700">
                      Full name
                    </label>
                    <input
                      id="reg-name"
                      type="text"
                      autoComplete="name"
                      {...registerForm.register('fullName')}
                      placeholder="Alex Patel"
                      className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900"
                    />
                    {registerForm.formState.errors.fullName && (
                      <p className="mt-1 text-xs text-rose-600">
                        {registerForm.formState.errors.fullName.message}
                      </p>
                    )}
                  </div>

                  <div>
                    <label htmlFor="reg-email" className="mb-1 block text-sm font-medium text-slate-700">
                      Email address
                    </label>
                    <input
                      id="reg-email"
                      type="email"
                      autoComplete="email"
                      {...registerForm.register('email')}
                      placeholder="you@example.com"
                      className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900"
                    />
                    {registerForm.formState.errors.email && (
                      <p className="mt-1 text-xs text-rose-600">
                        {registerForm.formState.errors.email.message}
                      </p>
                    )}
                  </div>

                  <div>
                    <label htmlFor="reg-role" className="mb-1 block text-sm font-medium text-slate-700">
                      Requested role
                    </label>
                    <select
                      id="reg-role"
                      {...registerForm.register('requestedRole')}
                      className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm text-slate-900"
                    >
                      <option value="ANALYST">ANALYST — Read-only (instant access)</option>
                      <option value="PROCUREMENT">PROCUREMENT — Catalog, suppliers &amp; POs (admin approval)</option>
                      <option value="WAREHOUSE_MANAGER">WAREHOUSE_MANAGER — Stock &amp; receiving (admin approval)</option>
                      <option value="ADMIN">ADMIN — Full access &amp; approvals (admin approval)</option>
                    </select>
                  </div>

                  <div>
                    <label htmlFor="reg-password" className="mb-1 block text-sm font-medium text-slate-700">
                      Password (min 10 characters)
                    </label>
                    <input
                      id="reg-password"
                      type="password"
                      autoComplete="new-password"
                      {...registerForm.register('password')}
                      className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900"
                    />
                    {registerForm.formState.errors.password && (
                      <p className="mt-1 text-xs text-rose-600">
                        {registerForm.formState.errors.password.message}
                      </p>
                    )}
                  </div>

                  <div>
                    <label htmlFor="reg-confirm" className="mb-1 block text-sm font-medium text-slate-700">
                      Confirm password
                    </label>
                    <input
                      id="reg-confirm"
                      type="password"
                      autoComplete="new-password"
                      {...registerForm.register('confirmPassword')}
                      className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900"
                    />
                    {registerForm.formState.errors.confirmPassword && (
                      <p className="mt-1 text-xs text-rose-600">
                        {registerForm.formState.errors.confirmPassword.message}
                      </p>
                    )}
                  </div>

                  <p
                    className={
                      selectedRole === 'ANALYST'
                        ? 'rounded-lg bg-emerald-50 px-3 py-2 text-xs text-emerald-800 ring-1 ring-inset ring-emerald-200'
                        : 'rounded-lg bg-amber-50 px-3 py-2 text-xs text-amber-900 ring-1 ring-inset ring-amber-200'
                    }
                  >
                    {selectedRole === 'ANALYST' ? (
                      <>
                        <strong>Instant access:</strong> your read-only <strong>ANALYST</strong>{' '}
                        account activates immediately.
                      </>
                    ) : (
                      <>
                        <strong>Admin approval required:</strong> your account stays inactive until
                        an existing Admin approves your <strong>{selectedRole}</strong> request in{' '}
                        <strong>Users &amp; Roles</strong>.
                      </>
                    )}
                  </p>

                  <Button type="submit" disabled={registerForm.formState.isSubmitting} className="w-full">
                    <UserPlus className="h-4 w-4" />
                    {registerForm.formState.isSubmitting
                      ? 'Submitting...'
                      : selectedRole === 'ANALYST'
                        ? 'Create account'
                        : 'Request account approval'}
                  </Button>

                  <button
                    type="button"
                    onClick={() => switchMode('login')}
                    className="flex w-full cursor-pointer items-center justify-center gap-1.5 text-xs font-medium text-slate-600 hover:text-slate-900"
                  >
                    <ArrowLeft className="h-3.5 w-3.5" />
                    Back to sign in
                  </button>
                </>
              )}
            </form>
          )}

          {mode === 'forgot' && (
            <form onSubmit={forgotForm.handleSubmit(onForgotSubmit)} className="space-y-4">
              {forgotResult ? (
                <div
                  className={
                    forgotResult.emailDeliveryConfigured
                      ? 'rounded-lg bg-emerald-50 p-3 text-xs text-emerald-800 ring-1 ring-inset ring-emerald-200'
                      : 'rounded-lg bg-amber-50 p-3 text-xs text-amber-900 ring-1 ring-inset ring-amber-200'
                  }
                >
                  <p className="font-medium">{forgotResult.message}</p>
                </div>
              ) : (
                <>
                  <div>
                    <label htmlFor="forgot-email" className="mb-1 block text-sm font-medium text-slate-700">
                      Account email address
                    </label>
                    <input
                      id="forgot-email"
                      type="email"
                      autoComplete="email"
                      {...forgotForm.register('email')}
                      placeholder="you@example.com"
                      className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900"
                    />
                    {forgotForm.formState.errors.email && (
                      <p className="mt-1 text-xs text-rose-600">
                        {forgotForm.formState.errors.email.message}
                      </p>
                    )}
                  </div>

                  <Button type="submit" disabled={forgotForm.formState.isSubmitting} className="w-full">
                    <Mail className="h-4 w-4" />
                    {forgotForm.formState.isSubmitting ? 'Sending...' : 'Send reset link'}
                  </Button>
                </>
              )}

              <button
                type="button"
                onClick={() => switchMode('login')}
                className="flex w-full cursor-pointer items-center justify-center gap-1.5 text-xs font-medium text-slate-600 hover:text-slate-900"
              >
                <ArrowLeft className="h-3.5 w-3.5" />
                Back to sign in
              </button>
            </form>
          )}

          {mode === 'reset' && (
            <form onSubmit={resetForm.handleSubmit(onResetSubmit)} className="space-y-4">
              <div>
                <label htmlFor="reset-password" className="mb-1 block text-sm font-medium text-slate-700">
                  New password (min 10 characters)
                </label>
                <input
                  id="reset-password"
                  type="password"
                  autoComplete="new-password"
                  {...resetForm.register('newPassword')}
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900"
                />
                {resetForm.formState.errors.newPassword && (
                  <p className="mt-1 text-xs text-rose-600">
                    {resetForm.formState.errors.newPassword.message}
                  </p>
                )}
              </div>

              <div>
                <label htmlFor="reset-confirm" className="mb-1 block text-sm font-medium text-slate-700">
                  Confirm new password
                </label>
                <input
                  id="reset-confirm"
                  type="password"
                  autoComplete="new-password"
                  {...resetForm.register('confirmPassword')}
                  className="w-full rounded-lg border border-slate-300 px-3 py-2 text-sm text-slate-900"
                />
                {resetForm.formState.errors.confirmPassword && (
                  <p className="mt-1 text-xs text-rose-600">
                    {resetForm.formState.errors.confirmPassword.message}
                  </p>
                )}
              </div>

              <Button type="submit" disabled={resetForm.formState.isSubmitting} className="w-full">
                <KeyRound className="h-4 w-4" />
                {resetForm.formState.isSubmitting ? 'Updating password...' : 'Reset password'}
              </Button>

              <button
                type="button"
                onClick={() => switchMode('login')}
                className="flex w-full cursor-pointer items-center justify-center gap-1.5 text-xs font-medium text-slate-600 hover:text-slate-900"
              >
                <ArrowLeft className="h-3.5 w-3.5" />
                Back to sign in
              </button>
            </form>
          )}

          <div className="mt-5 flex items-start gap-2 rounded-lg bg-slate-50 p-3 text-xs text-slate-600 ring-1 ring-inset ring-slate-200">
            <ShieldCheck className="mt-0.5 h-4 w-4 shrink-0 text-brand-600" />
            <p>
              Access JWT lives in <strong>memory only</strong> (never{' '}
              <code className="font-mono">localStorage</code>). Sessions persist via a rotating{' '}
              <code className="font-mono">HttpOnly</code> refresh cookie.
            </p>
          </div>
        </Card>

        {import.meta.env.DEV && mode === 'login' && (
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
                  onClick={() => loginForm.setValue('email', acct.email, { shouldValidate: true })}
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
