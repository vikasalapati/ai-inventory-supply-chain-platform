/**
 * In-memory access token holder.
 * SECURITY LESSON: We intentionally do NOT store JWT access tokens in localStorage
 * or sessionStorage — any XSS script can read browser storage, whereas an in-memory
 * variable disappears on tab close and cannot be scraped from storage APIs.
 * Persistence across page refreshes uses the HttpOnly refresh cookie instead.
 */
let inMemoryAccessToken: string | null = null;

export function getAccessToken(): string | null {
  return inMemoryAccessToken;
}

export function setAccessToken(token: string | null): void {
  inMemoryAccessToken = token;
}
