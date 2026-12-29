import { Link } from 'react-router-dom';
import { AlertTriangle, ArrowRight, BellRing, Package, ShoppingCart } from 'lucide-react';
import { Badge } from '@/components/Badge';
import { Card } from '@/components/Card';
import { ErrorBanner } from '@/components/ErrorBanner';
import { useInventoryBalances, useReorderAlerts } from '@/features/inventory/api';
import { useProducts } from '@/features/products/api';
import { usePurchaseOrders } from '@/features/purchase-orders/api';
import { useSuppliers } from '@/features/suppliers/api';
import { useWarehouses } from '@/features/warehouses/api';

export function OverviewPage() {
  const products = useProducts({ active: true, page: 0, size: 1, sortBy: 'updatedAt', direction: 'desc' });
  const warehouses = useWarehouses(true);
  const suppliers = useSuppliers(true);
  const openPos = usePurchaseOrders({ status: 'SUBMITTED', page: 0, size: 1 });
  const openAlerts = useReorderAlerts({ status: 'OPEN', page: 0, size: 1 });
  const lowStock = useInventoryBalances({ lowStockOnly: true, page: 0, size: 5 });

  const anyError =
    products.error ?? warehouses.error ?? suppliers.error ?? lowStock.error ?? openPos.error ?? openAlerts.error;

  const stats = [
    {
      label: 'Active SKUs',
      value: products.data?.totalElements ?? '—',
      icon: Package,
      to: '/products',
      tone: 'bg-brand-50 text-brand-700',
    },
    {
      label: 'Submitted POs',
      value: openPos.data?.totalElements ?? '—',
      icon: ShoppingCart,
      to: '/purchase-orders',
      tone: 'bg-sky-50 text-sky-700',
    },
    {
      label: 'Open Reorder Alerts',
      value: openAlerts.data?.totalElements ?? '—',
      icon: BellRing,
      to: '/alerts',
      tone: 'bg-rose-50 text-rose-700',
    },
    {
      label: 'Low-Stock Balances',
      value: lowStock.data?.totalElements ?? '—',
      icon: AlertTriangle,
      to: '/inventory',
      tone: 'bg-amber-50 text-amber-700',
    },
  ];

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold tracking-tight text-slate-900">Operations Overview</h1>
        <p className="mt-1 text-sm text-slate-500">
          Live snapshot from PostgreSQL via Spring Boot. Redis caching &amp; AI forecasting charts
          arrive in Milestones 5 &amp; 6.
        </p>
      </div>

      {Boolean(anyError) && <ErrorBanner error={anyError} />}

      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
        {stats.map(({ label, value, icon: Icon, to, tone }) => (
          <Link key={label} to={to} className="group">
            <Card className="p-5 transition-colors group-hover:border-brand-300">
              <div className="flex items-center justify-between">
                <span className="text-sm font-medium text-slate-500">{label}</span>
                <span className={`flex h-9 w-9 items-center justify-center rounded-lg ${tone}`}>
                  <Icon className="h-4 w-4" />
                </span>
              </div>
              <p className="mt-3 text-3xl font-bold tracking-tight text-slate-900">{value}</p>
              <p className="mt-2 inline-flex items-center gap-1 text-xs font-medium text-brand-600">
                Explore <ArrowRight className="h-3 w-3 transition-transform group-hover:translate-x-0.5" />
              </p>
            </Card>
          </Link>
        ))}
      </div>

      <Card>
        <div className="flex items-center justify-between border-b border-slate-200 px-5 py-4">
          <div>
            <h2 className="text-base font-semibold text-slate-900">Attention Needed: Low Stock</h2>
            <p className="text-xs text-slate-500">
              SKUs where <code className="font-mono">available = on_hand - reserved</code> is below
              safety stock.
            </p>
          </div>
          <Link
            to="/inventory"
            className="text-xs font-semibold text-brand-600 hover:text-brand-700"
          >
            View all balances
          </Link>
        </div>

        <div className="divide-y divide-slate-100">
          {lowStock.isLoading && (
            <p className="px-5 py-6 text-sm text-slate-500">Loading stock health...</p>
          )}
          {lowStock.data?.items.length === 0 && (
            <p className="px-5 py-6 text-sm text-slate-500">
              All tracked SKUs are currently above safety stock.
            </p>
          )}
          {lowStock.data?.items.map((item) => (
            <div key={item.id} className="flex items-center justify-between gap-4 px-5 py-3.5">
              <div>
                <p className="font-mono text-xs font-semibold text-slate-900">
                  {item.sku} · <span className="font-sans font-normal text-slate-600">{item.warehouseCode}</span>
                </p>
                <p className="text-sm text-slate-700">{item.productName}</p>
              </div>
              <div className="flex items-center gap-3">
                <span className="text-right font-mono text-xs text-slate-500">
                  <strong className="text-slate-900">{item.availableQty}</strong> / {item.safetyStock} min
                </span>
                <Badge variant="warning">Low</Badge>
              </div>
            </div>
          ))}
        </div>
      </Card>
    </div>
  );
}
