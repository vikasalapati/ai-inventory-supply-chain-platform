import { describe, expect, it } from 'vitest';
import { cn, formatCurrency } from './format';

describe('format helpers', () => {
  it('formats INR currency with two decimals', () => {
    const formatted = formatCurrency(5499);
    expect(formatted).toContain('5,499.00');
  });

  it('joins truthy CSS classes and skips falsy ones', () => {
    expect(cn('px-3', false, null, undefined, 'py-2')).toBe('px-3 py-2');
  });
});
