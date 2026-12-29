import http from "k6/http";
import { check, sleep } from "k6";

// Usage:
//   k6 run -e BASE_URL=https://dxxxxx.cloudfront.net -e EMAIL=admin@example.com -e PASSWORD=... tests/load/smoke.js
// Never hardcode real passwords in this file!

const BASE_URL = (__ENV.BASE_URL || "http://localhost:3000").replace(/\/$/, "");
const EMAIL = __ENV.EMAIL || "";
const PASSWORD = __ENV.PASSWORD || "";

export const options = {
  stages: [
    { duration: "15s", target: 5 },
    { duration: "30s", target: 10 },
    { duration: "15s", target: 0 },
  ],
  thresholds: {
    http_req_failed: ["rate<0.01"],
    "http_req_duration{endpoint:products}": ["p(95)<250"],
    "http_req_duration{endpoint:dashboard}": ["p(95)<250"],
  },
};

export function setup() {
  if (!EMAIL || !PASSWORD) {
    return { token: "" };
  }
  const loginRes = http.post(
    `${BASE_URL}/api/v1/auth/login`,
    JSON.stringify({ email: EMAIL, password: PASSWORD }),
    {
      headers: {
        "Content-Type": "application/json",
        "X-Requested-With": "ChainPulse",
      },
    }
  );
  check(loginRes, { "login returns 200": (r) => r.status === 200 });
  const body = loginRes.json();
  return { token: body && body.accessToken ? body.accessToken : "" };
}

export default function (data) {
  const uiRes = http.get(`${BASE_URL}/`, { tags: { endpoint: "ui" } });
  check(uiRes, { "SPA loads 200": (r) => r.status === 200 });

  if (data.token) {
    const headers = { Authorization: `Bearer ${data.token}` };

    const dashRes = http.get(`${BASE_URL}/api/v1/dashboard/summary`, {
      headers,
      tags: { endpoint: "dashboard" },
    });
    check(dashRes, { "dashboard 200": (r) => r.status === 200 });

    const prodRes = http.get(`${BASE_URL}/api/v1/products?page=0&size=20`, {
      headers,
      tags: { endpoint: "products" },
    });
    check(prodRes, { "products 200": (r) => r.status === 200 });
  } else {
    // Public auth-guard probe when running without credentials
    const guardRes = http.get(`${BASE_URL}/api/v1/products`, {
      tags: { endpoint: "guard" },
    });
    check(guardRes, { "unauthenticated guard returns 401": (r) => r.status === 401 });
  }

  sleep(1);
}
