import { useMemo, useState } from 'react';
import {
  AlertTriangle,
  BrainCircuit,
  CalendarClock,
  Sparkles,
  TrendingUp,
} from 'lucide-react';
import {
  Area,
  CartesianGrid,
  ComposedChart,
  Line,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts';
import { Badge } from '@/components/Badge';
import { Button } from '@/components/Button';
import { Card } from '@/components/Card';
import { ErrorBanner } from '@/components/ErrorBanner';
import { useToast } from '@/components/Toast';
import { useAuth } from '@/features/auth/AuthContext';
import { useProducts } from '@/features/products/api';
import { useWarehouses } from '@/features/warehouses/api';
import { formatDateTime } from '@/lib/format';
import { useDemandAnomalies, useForecast, useGenerateForecast } from './api';

interface ChartRow {
  date: string;
  actual?: number;
  predicted?: number;
  bandBase?: number;
  bandHeight?: number;
  lower?: number;
  upper?: number;
}

export function ForecastsPage() {
  const { hasAnyRole } = useAuth();
  const { showSuccess } = useToast();
  const canGenerate = hasAnyRole('ADMIN', 'PROCUREMENT', 'ANALYST');

  const productsQuery = useProducts({ active: true, page: 0, size: 100, sortBy: 'sku', direction: 'asc' });
  const warehousesQuery = useWarehouses(true);

  const [selectedProductId, setSelectedProductId] = useState('');
  const [selectedWarehouseId, setSelectedWarehouseId] = useState('');
  const [horizonDays, setHorizonDays] = useState(30);

  const defaultProduct =
    productsQuery.data?.items.find((p) => p.sku === 'SKU-EL-1001') ?? productsQuery.data?.items[0];
  const defaultWarehouse =
    warehousesQuery.data?.find((w) => w.code === 'WH-BLR-01') ?? warehousesQuery.data?.[0];
  const productId = selectedProductId || defaultProduct?.id || '';
  const warehouseId = selectedWarehouseId || defaultWarehouse?.id || '';

  const forecastQuery = useForecast({ productId, warehouseId, horizonDays });
  const generateMutation = useGenerateForecast();
  const anomaliesQuery = useDemandAnomalies(warehouseId || undefined);

  const forecast = forecastQuery.data;

  const chartData = useMemo<ChartRow[]>(() => {
    if (!forecast) return [];
    const rows: ChartRow[] = forecast.recentHistory.map((h) => ({
      date: h.date,
      actual: Number(h.quantity),
    }));
    for (const p of forecast.points) {
      const lo = Number(p.lowerBound);
      const hi = Number(p.upperBound);
      rows.push({
        date: p.date,
        predicted: Number(p.predictedQty),
        lower: lo,
        upper: hi,
        bandBase: lo,
        bandHeight: Math.max(0, hi - lo),
      });
    }
    return rows;
  }, [forecast]);

  async function handleRunLive() {
    if (!productId || !warehouseId) return;
    const res = await generateMutation.mutateAsync({ productId, warehouseId, horizonDays });
    showSuccess(
      res.stale
        ? `Fallback used (${res.source}) — AI service offline.`
        : `Generated ${res.horizonDays}d forecast via ${res.modelName}!`,
    );
  }

  function confidenceVariant(c: string): 'success' | 'warning' | 'danger' {
    if (c === 'HIGH') return 'success';
    if (c === 'MEDIUM') return 'warning';
    return 'danger';
  }

  return (
    <div className="space-y-6">
      <div className="flex flex-col gap-3 lg:flex-row lg:items-center lg:justify-between">
        <div>
          <h1 className="text-2xl font-bold tracking-tight text-slate-900">
            AI Demand Forecasting
          </h1>
          <p className="mt-1 text-sm text-slate-500">
            Python FastAPI microservice running a holdout tournament (Seasonal EWMA vs. Ridge ML) with Redis caching &amp; graceful fallback.
          </p>
        </div>

        {canGenerate && (
          <Button
            onClick={handleRunLive}
            disabled={!productId || !warehouseId || generateMutation.isPending}
          >
            <Sparkles className="h-4 w-4" />
            {generateMutation.isPending ? 'Running AI...' : 'Run Live AI Forecast'}
          </Button>
        )}
      </div>

      {/* Controls */}
      <Card className="p-4">
        <div className="flex flex-wrap items-center gap-3">
          <div className="min-w-[220px] flex-1">
            <label className="mb-1 block text-xs font-medium text-slate-500">Product SKU</label>
            <select
              value={productId}
              onChange={(e) => setSelectedProductId(e.target.value)}
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
            >
              {productsQuery.data?.items.map((p) => (
                <option key={p.id} value={p.id}>
                  {p.sku} — {p.name}
                </option>
              ))}
            </select>
          </div>

          <div className="min-w-[200px]">
            <label className="mb-1 block text-xs font-medium text-slate-500">Warehouse</label>
            <select
              value={warehouseId}
              onChange={(e) => setSelectedWarehouseId(e.target.value)}
              className="w-full rounded-lg border border-slate-300 bg-white px-3 py-2 text-sm"
            >
              {warehousesQuery.data?.map((w) => (
                <option key={w.id} value={w.id}>
                  {w.code} — {w.name}
                </option>
              ))}
            </select>
          </div>

          <div>
            <label className="mb-1 block text-xs font-medium text-slate-500">Horizon</label>
            <div className="inline-flex rounded-lg border border-slate-300 bg-white p-0.5">
              {[7, 14, 30].map((d) => (
                <button
                  key={d}
                  type="button"
                  onClick={() => setHorizonDays(d)}
                  className={`cursor-pointer rounded-md px-3 py-1.5 text-xs font-semibold transition-colors ${
                    horizonDays === d
                      ? 'bg-brand-600 text-white'
                      : 'text-slate-600 hover:bg-slate-100'
                  }`}
                >
                  {d}d
                </button>
              ))}
            </div>
          </div>
        </div>
      </Card>

      {forecastQuery.isError && (
        <ErrorBanner error={forecastQuery.error} onRetry={() => forecastQuery.refetch()} />
      )}

      {forecast?.stale && (
        <div
          role="status"
          className="flex items-start gap-3 rounded-xl border border-amber-200 bg-amber-50 px-4 py-3 text-sm text-amber-900"
        >
          <AlertTriangle className="mt-0.5 h-5 w-5 shrink-0 text-amber-600" />
          <div>
            <p className="font-semibold">Graceful Fallback Active ({forecast.source})</p>
            <p className="text-xs text-amber-800">{forecast.notes}</p>
          </div>
        </div>
      )}

      {forecast && (
        <>
          {/* Summary cards */}
          <div className="grid gap-4 sm:grid-cols-2 lg:grid-cols-4">
            <Card className="p-4">
              <p className="text-xs font-medium text-slate-500">Days of Supply Remaining</p>
              <p className="mt-2 flex items-center gap-2 text-2xl font-bold text-slate-900">
                <CalendarClock className="h-5 w-5 text-brand-600" />
                {forecast.daysOfSupplyRemaining !== null ? `${forecast.daysOfSupplyRemaining}d` : 'N/A'}
              </p>
              <p className="mt-1 text-xs text-slate-500">
                Available: <strong>{forecast.currentAvailableQty}</strong> units
              </p>
            </Card>

            <Card className="p-4">
              <p className="text-xs font-medium text-slate-500">Recommended Reorder Point</p>
              <p className="mt-2 flex items-center gap-2 text-2xl font-bold text-slate-900">
                <TrendingUp className="h-5 w-5 text-emerald-600" />
                {forecast.recommendedReorderPoint} units
              </p>
              <p className="mt-1 text-xs text-slate-500">
                Suggested safety stock: <strong>{forecast.recommendedSafetyStock}</strong> (current {forecast.currentSafetyStock})
              </p>
            </Card>

            <Card className="p-4">
              <p className="text-xs font-medium text-slate-500">Selected Model</p>
              <p className="mt-2 flex items-center gap-2 font-mono text-sm font-bold text-slate-900">
                <BrainCircuit className="h-4 w-4 shrink-0 text-indigo-600" />
                {forecast.modelName}
              </p>
              <p className="mt-1 text-xs text-slate-500">
                v{forecast.modelVersion} · Source: <strong>{forecast.source}</strong>
              </p>
            </Card>

            <Card className="p-4">
              <p className="text-xs font-medium text-slate-500">Confidence &amp; Backtest MAE</p>
              <div className="mt-2 flex items-center gap-2">
                <Badge variant={confidenceVariant(forecast.confidenceLevel)}>
                  {forecast.confidenceLevel}
                </Badge>
                <span className="font-mono text-sm font-semibold text-slate-900">
                  {forecast.mae !== null ? `MAE ${forecast.mae}` : 'Cold start'}
                </span>
              </div>
              <p className="mt-1 text-[11px] text-slate-400">
                Generated {formatDateTime(forecast.generatedAt)}
              </p>
            </Card>
          </div>

          {/* Forecast Chart */}
          <Card className="p-5">
            <div className="mb-4">
              <h2 className="text-base font-semibold text-slate-900">
                {forecast.sku} @ {forecast.warehouseCode} — Actual vs. {forecast.horizonDays}-Day Forecast
              </h2>
              {forecast.notes && <p className="mt-0.5 text-xs text-slate-500">{forecast.notes}</p>}
            </div>

            <div className="h-80 w-full">
              <ResponsiveContainer width="100%" height="100%">
                <ComposedChart data={chartData} margin={{ top: 8, right: 16, left: 0, bottom: 8 }}>
                  <CartesianGrid strokeDasharray="3 3" stroke="#e2e8f0" />
                  <XAxis dataKey="date" tick={{ fontSize: 11, fill: '#475569' }} minTickGap={24} />
                  <YAxis tick={{ fontSize: 12, fill: '#475569' }} />
                  <Tooltip
                    contentStyle={{ borderRadius: 10, borderColor: '#e2e8f0', fontSize: 12 }}
                    formatter={(value, name) => {
                      if (name === 'bandBase' || name === 'bandHeight') return [null, null];
                      return [value, name];
                    }}
                  />
                  {/* Shaded 90% prediction interval band (stacked transparent base + height) */}
                  <Area type="monotone" dataKey="bandBase" stackId="band" stroke="none" fill="transparent" legendType="none" />
                  <Area type="monotone" dataKey="bandHeight" stackId="band" stroke="none" fill="#6366f1" fillOpacity={0.16} name="90% Interval" />
                  <Line type="monotone" dataKey="actual" name="Actual Sales" stroke="#0f172a" strokeWidth={2} dot={false} connectNulls={false} />
                  <Line type="monotone" dataKey="predicted" name="AI Forecast" stroke="#4f46e5" strokeWidth={2.5} strokeDasharray="5 4" dot={false} connectNulls={false} />
                </ComposedChart>
              </ResponsiveContainer>
            </div>
          </Card>
        </>
      )}

      {/* Anomalies Table */}
      <Card>
        <div className="border-b border-slate-200 px-5 py-4">
          <h2 className="text-base font-semibold text-slate-900">Detected Demand Anomalies</h2>
          <p className="text-xs text-slate-500">
            Unusual spikes or drops flagged via Modified Z-Score (MAD) by the FastAPI AI service.
          </p>
        </div>
        {anomaliesQuery.data && anomaliesQuery.data.length === 0 ? (
          <p className="px-5 py-8 text-center text-sm text-slate-500">
            No anomalies detected yet. Click <strong>Run Live AI Forecast</strong> on a SKU with history (e.g. <code className="font-mono">SKU-EL-1001</code> at <code className="font-mono">WH-BLR-01</code>).
          </p>
        ) : (
          <div className="overflow-x-auto">
            <table className="min-w-full divide-y divide-slate-200 text-sm">
              <thead className="bg-slate-50 text-left text-xs font-semibold tracking-wide text-slate-500 uppercase">
                <tr>
                  <th className="px-5 py-3">Severity</th>
                  <th className="px-5 py-3">Date</th>
                  <th className="px-5 py-3">SKU / Warehouse</th>
                  <th className="px-5 py-3 text-right">Actual vs Expected</th>
                  <th className="px-5 py-3">Explanation</th>
                </tr>
              </thead>
              <tbody className="divide-y divide-slate-100 bg-white">
                {anomaliesQuery.data?.map((a) => (
                  <tr key={a.id} className="hover:bg-slate-50/80">
                    <td className="px-5 py-3.5">
                      <Badge variant={a.severity === 'HIGH' ? 'danger' : 'warning'}>
                        {a.severity}
                      </Badge>
                    </td>
                    <td className="px-5 py-3.5 font-mono text-xs text-slate-700">{a.anomalyDate}</td>
                    <td className="px-5 py-3.5">
                      <span className="font-mono text-xs font-semibold text-slate-900">{a.sku}</span>{' '}
                      <span className="text-xs text-slate-500">· {a.warehouseCode}</span>
                    </td>
                    <td className="px-5 py-3.5 text-right font-mono text-xs">
                      <strong className="text-slate-900">{a.actualQty}</strong>{' '}
                      <span className="text-slate-400">vs {a.expectedQty}</span>
                    </td>
                    <td className="px-5 py-3.5 text-xs text-slate-600">{a.explanation}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </Card>
    </div>
  );
}
