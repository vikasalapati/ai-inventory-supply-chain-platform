import { describe, expect, it } from 'vitest';
import { ApiError } from '@/api/client';

describe('ApiError', () => {
  it('preserves RFC 7807 ProblemDetail fields and traceId', () => {
    const err = new ApiError(
      400,
      {
        title: 'Request Validation Failed',
        detail: 'One or more fields failed validation.',
        traceId: 'abc123def456',
        errors: { sku: 'SKU is required' },
      },
      'Fallback',
    );

    expect(err.status).toBe(400);
    expect(err.title).toBe('Request Validation Failed');
    expect(err.message).toBe('One or more fields failed validation.');
    expect(err.traceId).toBe('abc123def456');
    expect(err.fieldErrors.sku).toBe('SKU is required');
  });

  it('uses fallback values when response is not RFC 7807 JSON', () => {
    const err = new ApiError(502, {}, 'Bad Gateway');
    expect(err.title).toBe('Request failed (502)');
    expect(err.message).toBe('Bad Gateway');
    expect(err.fieldErrors).toEqual({});
  });
});
