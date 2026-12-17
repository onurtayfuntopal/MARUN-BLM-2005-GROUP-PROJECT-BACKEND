import { cookies } from "next/headers";
import { NextResponse, type NextRequest } from "next/server";
import { ACCESS_COOKIE } from "@/lib/auth/tokens";
import { config } from "@/lib/config";
import { errorMessage } from "@/lib/errors";

/** 5 MB görsel ve çok parçalı gövdenin ek baytları. */
const MAX_BODY = 5 * 1024 * 1024 + 64 * 1024;

const TARGET: Record<string, string> = { hotel: "hotels", roomType: "room-types" };

/**
 * Görsel yükleme: tarayıcı → bu Route Handler → Java. Server Action'ların aksine Route Handler'da Next.js kaynak
 * kontrolü yapmaz; Origin burada kontrol edilir.
 */
export async function POST(request: NextRequest, context: RouteContext<"/api/media/[kind]/[id]">) {
  if (!sameOrigin(request)) {
    return failure(403, "FORBIDDEN");
  }
  const { kind, id } = await context.params;
  const target = TARGET[kind];
  if (!target || !/^[0-9a-f-]{36}$/i.test(id)) {
    return failure(404, "NOT_FOUND");
  }
  if (Number(request.headers.get("content-length") ?? 0) > MAX_BODY) {
    return failure(413, "FILE_TOO_LARGE");
  }
  const token = (await cookies()).get(ACCESS_COOKIE)?.value;
  if (!token) {
    return failure(401, "UNAUTHENTICATED");
  }

  let file: FormDataEntryValue | null;
  try {
    file = (await request.formData()).get("file");
  } catch {
    return failure(400, "VALIDATION_FAILED");
  }
  if (!(file instanceof File) || file.size === 0) {
    return failure(400, "VALIDATION_FAILED");
  }
  if (file.size > 5 * 1024 * 1024) {
    return failure(413, "FILE_TOO_LARGE");
  }

  const body = new FormData();
  body.set("file", file, file.name);
  let response: Response;
  try {
    response = await fetch(`${config.apiBaseUrl}/admin/${target}/${id}/media`, {
      method: "POST",
      headers: { authorization: `Bearer ${token}` },
      body,
      cache: "no-store",
    });
  } catch {
    return failure(503, "UNAVAILABLE");
  }
  if (!response.ok) {
    const problem = (await response.json().catch(() => ({}))) as { code?: string; detail?: string };
    return failure(response.status, problem.code ?? "REQUEST_FAILED", problem.detail);
  }
  return NextResponse.json({ ok: true, message: "Görsel yüklendi." }, { status: 201 });
}

function sameOrigin(request: NextRequest): boolean {
  const origin = request.headers.get("origin");
  if (!origin) return false;
  const host = request.headers.get("x-forwarded-host") ?? request.headers.get("host");
  try {
    return new URL(origin).host === host;
  } catch {
    return false;
  }
}

function failure(status: number, code: string, detail?: string | null) {
  return NextResponse.json({ ok: false, error: errorMessage(code, detail) }, { status });
}
