import type { ReactNode } from 'react';
import { Navigate, useLocation } from 'react-router-dom';
import { ShieldAlert } from 'lucide-react';
import type { RoleName } from '@/api/types';
import { Card } from '@/components/Card';
import { useAuth } from './AuthContext';

export function RequireAuth({
  children,
  roles,
}: {
  children: ReactNode;
  roles?: RoleName[];
}) {
  const { user, isLoading, hasAnyRole } = useAuth();
  const location = useLocation();

  if (isLoading) {
    return (
      <div className="flex min-h-screen items-center justify-center bg-slate-50 text-sm text-slate-500">
        Checking session...
      </div>
    );
  }

  if (!user) {
    return <Navigate to="/login" state={{ from: location }} replace />;
  }

  if (roles && roles.length > 0 && !hasAnyRole(...roles)) {
    return (
      <Card className="mx-auto max-w-md p-8 text-center">
        <div className="mx-auto mb-3 flex h-12 w-12 items-center justify-center rounded-full bg-rose-100 text-rose-600">
          <ShieldAlert className="h-6 w-6" />
        </div>
        <h1 className="text-lg font-semibold text-slate-900">Access Restricted</h1>
        <p className="mt-1 text-sm text-slate-600">
          Your current role ({user.roles.join(', ')}) cannot access this section.
          Backend <code className="font-mono">@PreAuthorize</code> enforces the same rule server-side.
        </p>
      </Card>
    );
  }

  return <>{children}</>;
}
