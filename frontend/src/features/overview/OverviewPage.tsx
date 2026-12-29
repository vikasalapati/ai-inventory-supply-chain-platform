import { useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { Link } from 'react-router-dom';
import {
  AlertTriangle,
  ArrowRight,
  BellRing,
  Building2,
  Database,
  IndianRupee,
  Package,
  RefreshCw,
  ShoppingCart,
  Zap,
} from 'lucide-react';
import {
  Area,
  AreaChart,
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { ErrorBanner } from '@/components/ErrorBanner';
import { useInventoryBalances } from '@/features/inventory/api';
import { useWarehouses } from '@/features/warehouses/api';
import { formatCurrency, formatDateTime } from '@/lib/format';
import { fetchDashboardBypassCache, useDashboardSummary } from './api';

const CHART_COLORS = ['#4f46e5', '#0ea5e9', '#10b981', '#f59e0b', '#6366f1', '#ec4899'];

function formatShortInr(val: number): string {
  if (val >= 100_000) return `₹${(val / 100_000).toFixed(1)}L`;
  if (val >= 1_000) return `₹${(val / 1_000).toFixed(0)}k`;
  return `₹${val}`;
}

export function OverviewPage() {
  const queryClient = useQueryClient();
  const [warehouseId, setWarehouseId] = useState('');
  const [refreshingDb, setRefreshingDb] = useState(false);

  const warehousesQuery = useWarehouses(true);
  const summaryQuery = useDashboardSummary(warehouseId || undefined);
  const lowStockQuery = useInventoryBalances({
    warehouseId: warehouseId || undefined,
    lowStockOnly: true,
    page: 0,
    size: 5,
  });

  const data = summaryQuery.data;

  async function handleForceRefresh() {
    setRefreshingDb(true);
    try {
      const fresh = await fetchDashboardBypassCache(warehouseId || undefined);
      queryClient.setQueryData(['dashboard-summary', { warehouseId: warehouseId || 'all' }], fresh);
    } finally {
      setRefreshingDb(false);
    }
  }

  const kpis = [
    {
      label: 'Inventory Value',
      value: data ? formatCurrency(data.totalInventoryValue) : '—',
      icon: IndianRupee,
      to: '/inventory',
      tone: 'bg-brand-50 text-brand-700',
    },
    {
      label: 'Active SKUs',
      value: data?.activeSkuCount ?? '—',
      icon: Package,
      to: '/products',
      tone: 'bg-sky-50 text-sky-700',
    },
    {
      label: 'Open POs',
      value: data?.openPoCount ?? '—',
      icon: ShoppingCart,
      to: '/purchase-orders',
      tone: 'bg-emerald-50 text-emerald-700',
    },
    {
      label: 'Open Alerts',
      value: data?.openAlertsCount ?? '—',
      icon: BellRing,
      to: '/alerts',
      tone: 'bg-rose-50 text-rose-700',
    },
    {
      label: 'Low-Stock SKUs',
      value: data?.lowStockBalanceCount ?? '—',
      icon: AlertTriangle,
      to: '/inventory',
      tone: 'bg-amber-50 text-amber-700',
    },
    {
      label: 'Active Warehouses',
      value: data?.activeWarehouseCount ?? '—',
      icon: Building2,
      to: '/warehouses',
      tone: 'bg-indigo-50 text-indigo-700',
    },
  ];

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">Executive Dashboard</h1>
          <p className="mt-1 text-sm text-slate-500">
            SQL aggregations accelerated with Redis Cache-Aside (5-min TTL) &amp; automatic{' '}
            <code className="font-mono">AFTER_COMMIT</code> invalidation.
          </p>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {data && (
            <Badge variant={data.dataSource === 'CACHE' ? 'success' : 'brand'}>
              {data.dataSource === 'CACHE' ? (
                <Zap className="h-3 w-3" />
              ) : (
                <Database className="h-3 w-3" />
              )}
              {data.dataSource} · {data.queryTimeMs} ms
            </Badge>
          )}

          <select
            aria-label="Filter dashboard by warehouse"
            value={warehouseId}
            onChange={(e) => setWarehouseId(e.target.value)}
            className="rounded-lg border border-slate-300 bg-white px-3 py-1.5 text-sm text-slate-700"
          >
            <option value="">All warehouses</option>
            {warehousesQuery.data?.map((w) => (
              <option key={w.id} value={w.id}>
                {w.code} — {w.name}
              </option>
            ))}
          </select>

          <Button
            variant="secondary"
            size="sm"
            disabled={summaryQuery.isFetching || refreshingDb}
            onClick={() => void summaryQuery.refetch()}
          >
            <RefreshCw className={`h-3.5 w-3.5 ${summaryQuery.isFetching ? 'animate-spin' : ''}`} />
            Reload
          </Button>

          <Button
            variant="ghost"
            size="sm"
            disabled={refreshingDb}
            onClick={handleForceRefresh}
            title="Bypass Redis and recompute straight from PostgreSQL"
          >
            Bypass Cache
          </Button>
        </div>
      </div>

      {summaryQuery.isError && (
        <ErrorBanner error={summaryQuery.error} onRetry={() => summaryQuery.refetch()} />
      )}

      {/* KPI cards */}
      <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
        {kpis.map(({ label, value, icon: Icon, to, tone }) => (
          <Link key={label} to={to} className="group">
            <Card className="p-5 transition-colors group-hover:border-brand-300">
              <div className="flex items-center justify-between">
                <span className="text-sm font-medium text-slate-500">{label}</span>
                <span className={`flex h-9 w-9 items-center justify-center rounded-lg ${tone}`}>
                  <Icon className="h-4 w-4" />
                </span>
              </div>
              <p className="mt-3 text-2xl font-bold tracking-tight text-slate-900">{value}</p>
              <p className="mt-2 inline-flex items-center gap-1 text-xs font-medium text-brand-600">
                View details{' '}
                <ArrowRight className="h-3 w-3 transition-transform group-hover:translate-x-0.5" />
              </p>
            </Card>
          </Link>
        ))}
      </div>

      {/* Charts row */}
      {data && (
        <div className="grid gap-6 lg:grid-cols-2">
          <Card className="p-5">
            <div className="mb-4">
              <h2 className="text-base font-semibold text-slate-900">Inventory Value by Warehouse</h2>
              <p className="text-xs text-slate-500">On-hand units × unit cost (₹)</p>
            </div>
            <div className="h-64 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart data={data.warehouseBreakdown} margin={{ top: 4, right: 12, left: 0, bottom: 4 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="warehouseCode" tick={{ fontSize: 12, fill: '#475569' }} />
                  <YAxis tickFormatter={formatShortInr} tick={{ fontSize: 12, fill: '#475569' }} />
                  <Tooltip
                    formatter={(val) => [formatCurrency(Number(val ?? 0)), 'Inventory Value']}
                    contentStyle={{ borderRadius: 10, borderColor: '#e2e8f0', fontSize: 12 }}
                  />
                  <Bar dataKey="inventoryValue" radius={[6, 6, 0, 0]}>
                    {data.warehouseBreakdown.map((_, idx) => (
                      <Cell key={idx} fill={CHART_COLORS[idx % CHART_COLORS.length]} />
                    ))}
                  </Bar>
                </BarChart>
              </ResponsiveContainer>
            </div>
          </Card>

          <Card className="p-5">
            <div className="mb-4">
              <h2 className="text-base font-semibold text-slate-900">Inventory Value by Category</h2>
              <p className="text-xs text-slate-500">Capital allocation across product lines</p>
            </div>
            <div className="h-64 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <BarChart
                  data={data.categoryBreakdown}
                  layout="vertical"
                  margin={{ top: 4, right: 16, left: 24, bottom: 4 }}
                >
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis type="number" tickFormatter={formatShortInr} tick={{ fontSize: 12, fill: '#475569' }} />
                  <YAxis type="category" dataKey="categoryName" width={110} tick={{ fontSize: 12, fill: '#475569' }} />
                  <Tooltip
                    formatter={(val) => [formatCurrency(Number(val ?? 0)), 'Value']}
                    contentStyle={{ borderRadius: 10, borderColor: '#e2e8f0', fontSize: 12 }}
                  />
                  <Bar dataKey="inventoryValue" fill="#4f46e5" radius={[0, 6, 6, 0]} />
                </BarChart>
              </ResponsiveContainer>
            </div>
          </Card>
        </div>
      )}

      {/* Sales trend */}
      {data && (
        <Card className="p-5">
          <div className="mb-4 flex flex-col gap-1 sm:flex-row sm:items-center sm:justify-between">
            <div>
              <h2 className="text-base font-semibold text-slate-900">Daily Sales Trend (Last 30 Days)</h2>
              <p className="text-xs text-slate-500">
                Combines live outbound sales &amp; historical CSV imports — feeds AI forecasting in Milestone 6.
              </p>
            </div>
            <span className="text-[11px] text-slate-400">
              Computed {formatDateTime(data.computedAt)}
            </span>
          </div>
          {data.recentDailySales.length === 0 ? (
            <div className="flex h-48 flex-col items-center justify-center rounded-xl border border-dashed border-slate-200 bg-slate-50 text-center">
              <p className="text-sm font-medium text-slate-700">No sales history in the last 30 days yet</p>
              <p className="mt-1 text-xs text-slate-500">
                Record a live sale or import a CSV in{' '}
                <Link to="/sales" className="font-semibold text-brand-600 hover:underline">
                  Sales &amp; History
                </Link>{' '}
                to populate this chart.
              </p>
            </div>
          ) : (
            <div className="h-64 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <AreaChart data={data.recentDailySales} margin={{ top: 4, right: 12, left: 0, bottom: 4 }}>
                  <defs>
                    <linearGradient id="unitsGrad" x1="0" y1="0" x2="0" y2="1">
                      <stop offset="5%" stopColor="#4f46e5" stopOpacity={0.28} />
                      <stop offset="95%" stopColor="#4f46e5" stopOpacity={0.02} />
                    </linearGradient>
                  </defs>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="date" tick={{ fontSize: 11, fill: '#475569' }} />
                  <YAxis tick={{ fontSize: 12, fill: '#475569' }} />
                  <Tooltip contentStyle={{ borderRadius: 10, borderColor: '#e2e8f0', fontSize: 12 }} />
                  <Area
                    type="monotone"
                    dataKey="unitsSold"
                    name="Units Sold"
                    stroke="#4f46e5"
                    strokeWidth={2}
                    fill="url(#unitsGrad)"
                  />
                </AreaChart>
              </ResponsiveContainer>
            </div>
          )}
        </Card>
      )}

      {/* Attention needed feed */}
      <Card>
        <div className="flex items-center justify-between border-b border-slate-200 px-5 py-4">
          <div>
            <h2 className="text-base font-semibold text-slate-900">Attention Needed: Low Stock</h2>
            <p className="text-xs text-slate-500">
              SKUs where <code className="font-mono">available = on_hand - reserved</code> is below safety stock.
            </p>
          </div>
          <Link to="/alerts" className="text-xs font-semibold text-brand-600 hover:text-brand-700">
            Manage alerts
          </Link>
        </div>

        <div className="divide-y divide-slate-100">
          {lowStockQuery.isLoading && (
            <p className="px-5 py-6 text-sm text-slate-500">Loading stock health...</p>
          )}
          {lowStockQuery.data?.items.length === 0 && (
            <p className="px-5 py-6 text-sm text-slate-500">
              All tracked SKUs are currently above safety stock.
            </p>
          )}
          {lowStockQuery.data?.items.map((item) => (
            <div key={item.id} className="flex items-center justify-between gap-4 px-5 py-3.5">
              <div>
                <p className="font-mono text-xs font-semibold text-slate-900">
                  {item.sku} ·{' '}
                  <span className="font-sans font-normal text-slate-600">{item.warehouseCode}</span>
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
