// Recharts tabanlı grafikler: yatay çubuk (HBar), yığılmış çubuk (StackedBar), zaman serisi (TrendLines).
// Renkler sabit bir paletten gelir; eksen/ızgara renkleri temaya (açık/koyu) göre CSS değişkenlerinden okunur.
import {
  Bar, BarChart, CartesianGrid, Cell, Legend, Line, LineChart, ResponsiveContainer, Tooltip, XAxis, YAxis,
} from 'recharts';

// Kategorik palet (sabit sıra, döngü yok) - doğrulanmış referans paletin ilk slotları.
export const SERIES = ['#2a78d6', '#eb6834', '#1baf7a', '#eda100'];
// Durum renkleri: anlama bağlı (her zaman etiketle birlikte gösterilir).
export const STATUS_COLOR = {
  AVAILABLE: '#1baf7a', ASSIGNED: '#2a78d6', IN_MAINTENANCE: '#eda100', FAULTY: '#e34948', RETIRED: '#94a3b8',
};
// Eksen, ızgara ve etiket renkleri tema değişkenlerinden gelir (koyu temada otomatik değişir).
const AXIS = { fontSize: 12, fill: 'var(--color-slate-500)' };
const GRID = 'var(--color-slate-100)';
const CURSOR = 'var(--color-slate-100)';
const SURFACE = 'var(--color-surface)';
const LEGEND = { fontSize: 12, color: 'var(--color-slate-600)' };

export function ChartTooltip({ active, payload, label, formatter }) {
  if (!active || !payload?.length) return null;
  return (
    <div className="rounded-lg border border-slate-200 bg-surface px-3 py-2 text-xs shadow-raised">
      {label != null && <p className="mb-1 font-medium text-slate-900">{label}</p>}
      {payload.map((p) => (
        <p key={p.dataKey + p.name} className="flex items-center gap-2 text-slate-600">
          <span className="h-2 w-2 rounded-full" style={{ background: p.color ?? p.payload?.fill }} />
          {p.name}: <span className="font-medium text-slate-900">{formatter ? formatter(p.value) : p.value}</span>
        </p>
      ))}
    </div>
  );
}

/** Yatay çubuk: rows [{name, value, color?}] - her çubuğun yanında değer etiketi. */
export function HBar({ rows, height, formatter }) {
  const h = height ?? Math.max(140, rows.length * 36 + 20);
  return (
    <ResponsiveContainer width="100%" height={h}>
      <BarChart data={rows} layout="vertical" margin={{ left: 8, right: 40, top: 4, bottom: 4 }} barCategoryGap={8}>
        <CartesianGrid horizontal={false} stroke={GRID} />
        <XAxis type="number" allowDecimals={false} tick={AXIS} axisLine={false} tickLine={false} />
        <YAxis type="category" dataKey="name" width={130} tick={AXIS} axisLine={false} tickLine={false} />
        <Tooltip cursor={{ fill: CURSOR }} content={<ChartTooltip formatter={formatter} />} />
        <Bar dataKey="value" name="Adet" radius={[0, 4, 4, 0]} maxBarSize={18}
          label={{ position: 'right', fontSize: 12, fill: 'var(--color-slate-700)', formatter }}>
          {rows.map((r, i) => <Cell key={r.name} fill={r.color ?? SERIES[0]} stroke={SURFACE} strokeWidth={i >= 0 ? 0 : 0} />)}
        </Bar>
      </BarChart>
    </ResponsiveContainer>
  );
}

/**
 * Yığılmış çubuk: series [{key, name}] (en fazla 4, sabit renk sırası).
 * horizontal: çubuklar yatay, kategori adları sol eksende (uzun adlar üst üste binmez).
 */
export function StackedBar({ data, xKey, series, height = 260, horizontal = false }) {
  if (horizontal) {
    return (
      <ResponsiveContainer width="100%" height={Math.max(height, data.length * 30 + 50)}>
        <BarChart data={data} layout="vertical" margin={{ left: 8, right: 16, top: 4, bottom: 0 }} barCategoryGap="22%">
          <CartesianGrid horizontal={false} stroke={GRID} />
          <XAxis type="number" allowDecimals={false} tick={AXIS} axisLine={false} tickLine={false} />
          <YAxis type="category" dataKey={xKey} width={140} tick={AXIS} axisLine={false} tickLine={false} interval={0} />
          <Tooltip cursor={{ fill: CURSOR }} content={<ChartTooltip />} />
          <Legend iconType="circle" iconSize={8} wrapperStyle={LEGEND} />
          {series.map((s, i) => (
            <Bar key={s.key} dataKey={s.key} name={s.name} stackId="a" fill={SERIES[i]} maxBarSize={18} stroke={SURFACE} strokeWidth={1}
              radius={i === series.length - 1 ? [0, 4, 4, 0] : 0} />
          ))}
        </BarChart>
      </ResponsiveContainer>
    );
  }
  return (
    <ResponsiveContainer width="100%" height={height}>
      <BarChart data={data} margin={{ left: -16, right: 8, top: 8, bottom: 0 }} barCategoryGap="28%">
        <CartesianGrid vertical={false} stroke={GRID} />
        <XAxis dataKey={xKey} tick={AXIS} axisLine={false} tickLine={false} interval={0} />
        <YAxis allowDecimals={false} tick={AXIS} axisLine={false} tickLine={false} />
        <Tooltip cursor={{ fill: CURSOR }} content={<ChartTooltip />} />
        <Legend iconType="circle" iconSize={8} wrapperStyle={LEGEND} />
        {series.map((s, i) => (
          <Bar key={s.key} dataKey={s.key} name={s.name} stackId="a" fill={SERIES[i]} maxBarSize={36} stroke={SURFACE} strokeWidth={2}
            radius={i === series.length - 1 ? [4, 4, 0, 0] : 0} />
        ))}
      </BarChart>
    </ResponsiveContainer>
  );
}

/** Zaman serisi: iki çizgi, tek eksen. */
export function TrendLines({ data, xKey, series, height = 240 }) {
  return (
    <ResponsiveContainer width="100%" height={height}>
      <LineChart data={data} margin={{ left: -16, right: 12, top: 8, bottom: 0 }}>
        <CartesianGrid vertical={false} stroke={GRID} />
        <XAxis dataKey={xKey} tick={AXIS} axisLine={false} tickLine={false} />
        <YAxis allowDecimals={false} tick={AXIS} axisLine={false} tickLine={false} />
        <Tooltip content={<ChartTooltip />} cursor={{ stroke: 'var(--color-slate-300)' }} />
        <Legend iconType="circle" iconSize={8} wrapperStyle={LEGEND} />
        {series.map((s, i) => (
          <Line key={s.key} type="linear" dataKey={s.key} name={s.name} stroke={SERIES[i]} strokeWidth={2}
            dot={{ r: 4, strokeWidth: 2, stroke: SURFACE, fill: SERIES[i] }} activeDot={{ r: 5, fill: SERIES[i] }} />
        ))}
      </LineChart>
    </ResponsiveContainer>
  );
}
