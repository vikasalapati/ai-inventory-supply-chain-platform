# ==============================================================================
# Stage 1: Build static React + TypeScript bundle
# ==============================================================================
FROM node:22-alpine AS builder
WORKDIR /build

COPY package.json package-lock.json ./
RUN npm ci

COPY . .
RUN npm run build

# ==============================================================================
# Stage 2: Minimal Alpine 3.24 + patched Nginx (1.30.9-r0+), running as non-root
# ==============================================================================
FROM alpine:3.24 AS runtime

RUN apk upgrade --no-cache \
 && apk add --no-cache nginx \
 && mkdir -p /usr/share/nginx/html /tmp/client_temp /tmp/proxy_temp /tmp/fastcgi_temp /tmp/uwsgi_temp /tmp/scgi_temp \
 && chown -R nginx:nginx /usr/share/nginx/html /tmp

COPY nginx.conf /etc/nginx/nginx.conf
COPY --from=builder /build/dist /usr/share/nginx/html

USER nginx

EXPOSE 8080

HEALTHCHECK --interval=15s --timeout=5s --start-period=5s --retries=3 \
  CMD wget -qO- http://127.0.0.1:8080/healthz | grep -q "ok" || exit 1

CMD ["nginx", "-e", "/dev/stderr", "-g", "daemon off;"]
