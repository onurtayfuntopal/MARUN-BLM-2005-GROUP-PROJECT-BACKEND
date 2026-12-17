"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";

/** Ödeme süresinin geri sayımı; süre dolunca sayfa güncel durumu yeniden alır. */
export function Countdown({ until }: { until: string }) {
  const router = useRouter();
  const end = Date.parse(until);
  const [now, setNow] = useState<number | null>(null);

  useEffect(() => {
    const tick = () => setNow(Date.now());
    tick();
    const timer = setInterval(tick, 1000);
    return () => clearInterval(timer);
  }, []);

  const left = now === null ? null : Math.max(0, end - now);

  useEffect(() => {
    if (left === 0) {
      // Backend'deki zamanlanmış iş birkaç saniye içinde rezervasyonu iptal eder.
      const timer = setTimeout(() => router.refresh(), 3000);
      return () => clearTimeout(timer);
    }
  }, [left, router]);

  if (left === null) return <span>—</span>;
  if (left === 0) return <span data-testid="countdown">Süre doldu</span>;
  const minutes = Math.floor(left / 60_000);
  const seconds = Math.floor((left % 60_000) / 1000);
  return (
    <span data-testid="countdown" className="font-mono">
      {String(minutes).padStart(2, "0")}:{String(seconds).padStart(2, "0")}
    </span>
  );
}
