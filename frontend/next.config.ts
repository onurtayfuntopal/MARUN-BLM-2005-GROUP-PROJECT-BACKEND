import type { NextConfig } from "next";

// Görseller MinIO'dan doğrudan tarayıcıya gelir; Next.js görsel optimizasyonu kullanılmaz.
const media = new URL(process.env.MEDIA_PUBLIC_BASE_URL ?? "http://localhost:9000");

const nextConfig: NextConfig = {
  // Docker imajı için yalnızca gereken dosyalar (.next/standalone).
  output: "standalone",
  // Her sayfa oturum çerezini okuduğu için istek anında üretilir; Cache Components kullanılmaz.
  cacheComponents: false,
  poweredByHeader: false,
  images: {
    unoptimized: true,
    remotePatterns: [
      {
        protocol: media.protocol.replace(":", "") as "http" | "https",
        hostname: media.hostname,
        port: media.port,
      },
    ],
  },
  experimental: {
    // Görsel yükleme 5 MB; çok parçalı gövdenin ek baytları için biraz pay.
    proxyClientMaxBodySize: "6mb",
    // Derleme işçisi sayısını çekirdek sayısına değil boş belleğe göre seç (Docker'da bellek sınırlı).
    memoryBasedWorkersCount: true,
  },
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
