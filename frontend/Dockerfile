FROM node:24.19.0-alpine3.23 AS build
WORKDIR /app
ENV NEXT_TELEMETRY_DISABLED=1
COPY package.json package-lock.json ./
RUN npm ci
COPY . .
RUN npm run build

# Next.js'in standalone çıktısı: yalnızca gereken dosyalar, node_modules kurulmaz.
FROM node:24.19.0-alpine3.23
RUN addgroup -S app && adduser -S -G app app
WORKDIR /app
ENV NODE_ENV=production \
    NEXT_TELEMETRY_DISABLED=1 \
    HOSTNAME=0.0.0.0 \
    PORT=3000
COPY --from=build --chown=app:app /app/.next/standalone ./
COPY --from=build --chown=app:app /app/.next/static ./.next/static
COPY --from=build --chown=app:app /app/client-ip.cjs ./
USER app
EXPOSE 3000
# client-ip.cjs: X-Forwarded-For başlığını bağlantının gerçek adresiyle değiştirir (giriş denemesi sınırı için).
CMD ["node", "--require", "./client-ip.cjs", "server.js"]
