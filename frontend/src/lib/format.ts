const inrFormatter = new Intl.NumberFormat('en-IN', {
  style: 'currency',
  currency: 'INR',
  minimumFractionDigits: 2,
  maximumFractionDigits: 2,
});

const dateTimeFormatter = new Intl.DateTimeFormat('en-IN', {
  dateStyle: 'medium',
  timeStyle: 'short',
});

export function formatCurrency(value: number): string {
  return inrFormatter.format(value);
}

export function formatDateTime(isoUtcString: string): string {
  const date = new Date(isoUtcString);
  if (Number.isNaN(date.getTime())) return isoUtcString;
  return dateTimeFormatter.format(date);
}

export function cn(...classes: Array<string | false | null | undefined>): string {
  return classes.filter(Boolean).join(' ');
}
