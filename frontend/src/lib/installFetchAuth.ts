const API_BASE = import.meta.env.VITE_API_BASE ?? "";
const RETRY_HEADER = "x-auth-retry";

function readUserRecord(): Record<string, unknown> | null {
  try {
    const raw = localStorage.getItem("user");
    if (!raw) return null;
    const parsed = JSON.parse(raw);
    return parsed && typeof parsed === "object" ? parsed : null;
  } catch {
    return null;
  }
}

// 액세스 토큰 · 리프레시 토큰은 서버가 httpOnly 쿠키로만 다룬다. 자바스크립트(localStorage)에는 두지 않는다.
// 화면에 스크립트가 끼어들어도 토큰을 읽어 갈 수 없게 하려는 것이다.
// 예전 버전이 저장해 둔 accessToken · refreshToken 이 남아 있으면 지운다.
export function scrubStoredTokens() {
  try {
    const user = readUserRecord();
    if (!user || !("accessToken" in user || "refreshToken" in user)) return;
    delete user.accessToken;
    delete user.refreshToken;
    localStorage.setItem("user", JSON.stringify(user));
  } catch {
    // ignore storage errors
  }
}

type HeaderLike = HeadersInit | undefined;

function toHeadersObject(headers: HeaderLike): Record<string, string> {
  if (!headers) return {};
  if (headers instanceof Headers) {
    const out: Record<string, string> = {};
    headers.forEach((value, key) => {
      out[key] = value;
    });
    return out;
  }
  if (Array.isArray(headers)) {
    return Object.fromEntries(headers);
  }
  return { ...headers };
}

function hasRetryMarker(input: RequestInfo | URL, init?: RequestInit): boolean {
  const initHeaders = toHeadersObject(init?.headers);
  if (initHeaders[RETRY_HEADER] === "1") return true;
  if (typeof Request !== "undefined" && input instanceof Request) {
    return input.headers.get(RETRY_HEADER) === "1";
  }
  return false;
}

function isRefreshRequest(url: string): boolean {
  return url.includes("/api/auth/refresh");
}

function isApiRequest(url: string): boolean {
  if (url.startsWith("http")) {
    return url.includes("/api/");
  }
  return url.startsWith("/api/");
}

function resolveUrl(input: RequestInfo | URL): string {
  if (typeof input === "string") return input;
  if (input instanceof URL) return input.toString();
  if (typeof Request !== "undefined" && input instanceof Request) return input.url;
  return String(input);
}

export function installFetchAuth() {
  const globalAny = window as unknown as { __authFetchInstalled?: boolean };
  if (globalAny.__authFetchInstalled) return;
  globalAny.__authFetchInstalled = true;
  scrubStoredTokens();

  const originalFetch = window.fetch.bind(window);
  let refreshPromise: Promise<boolean> | null = null;

  async function refreshAccessToken(): Promise<boolean> {
    const refreshUrl = API_BASE ? `${API_BASE}/api/auth/refresh` : "/api/auth/refresh";
    // 리프레시 토큰은 httpOnly 쿠키로 자동 전송되고, 새 액세스 토큰도 쿠키로 내려온다(credentials: "include").
    // 응답 본문의 토큰은 읽지 않는다.
    const res = await originalFetch(refreshUrl, {
      method: "POST",
      credentials: "include",
      headers: { [RETRY_HEADER]: "1" },
    });
    return res.ok;
  }

  window.fetch = async (input: RequestInfo | URL, init?: RequestInit): Promise<Response> => {
    const url = resolveUrl(input);
    // 로그인은 쿠키로 확인한다. API 요청에는 쿠키가 함께 가도록만 해 둔다(따로 정한 값이 있으면 그대로).
    const effectiveInit: RequestInit | undefined = isApiRequest(url)
      ? { ...init, credentials: init?.credentials ?? "include" }
      : init;
    const response = await originalFetch(input, effectiveInit);

    if (response.status !== 401) return response;
    if (!isApiRequest(url) || isRefreshRequest(url) || hasRetryMarker(input, init)) return response;

    if (!refreshPromise) {
      refreshPromise = refreshAccessToken().finally(() => {
        refreshPromise = null;
      });
    }
    const refreshed = await refreshPromise;
    if (!refreshed) return response;

    if (typeof Request !== "undefined" && input instanceof Request) {
      const retryRequest = new Request(input, {
        credentials: "include",
        headers: {
          ...toHeadersObject(input.headers),
          ...toHeadersObject(init?.headers),
          [RETRY_HEADER]: "1",
        },
      });
      return originalFetch(retryRequest);
    }

    return originalFetch(input, {
      ...init,
      credentials: "include",
      headers: {
        ...toHeadersObject(init?.headers),
        [RETRY_HEADER]: "1",
      },
    });
  };
}

export async function bootstrapAuthSession(): Promise<boolean> {
  const user = readUserRecord();
  if (!user) return false;
  const refreshUrl = API_BASE ? `${API_BASE}/api/auth/refresh` : "/api/auth/refresh";
  try {
    const res = await fetch(refreshUrl, {
      method: "POST",
      credentials: "include",
      headers: { [RETRY_HEADER]: "1" },
    });
    if (!res.ok) {
      // Safari can fail early refresh-cookie reads right after navigation.
      // Do not clear local user here; let normal API auth checks decide
      // whether the session is actually invalid.
      return false;
    }
    return true;
  } catch {
    // Keep local user on temporary network errors.
    return false;
  }
}
