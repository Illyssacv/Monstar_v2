# Hai web (nhân viên, khách) và Caddy làm reverse proxy + HTTPS.
# Build từ thư mục gốc của repo: docker build -f deploy/web.Dockerfile .
FROM node:22-alpine AS staff
WORKDIR /src
COPY frontend/package.json frontend/package-lock.json ./
RUN npm ci
COPY frontend .
RUN npm run build

FROM node:22-alpine AS shop
WORKDIR /src
COPY storefront/package.json storefront/package-lock.json ./
RUN npm ci
COPY storefront .
RUN npm run build

FROM caddy:2-alpine
COPY deploy/Caddyfile /etc/caddy/Caddyfile
COPY --from=staff /src/dist /srv/staff
COPY --from=shop /src/dist /srv/shop
