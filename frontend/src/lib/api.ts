import axios from "axios";

const API_BASE = import.meta.env.VITE_API_BASE ?? "";

export const api = axios.create({
  baseURL: API_BASE,
  withCredentials: true,
});

// 액세스 토큰 · 리프레시 토큰은 httpOnly 쿠키로만 오간다(withCredentials). 여기서 읽거나 저장하지 않는다.

let refreshing = false;
let waiters: Array<(success: boolean) => void> = [];

function isRefreshRequest(url?: string): boolean {
  return typeof url === "string" && url.includes("/api/auth/refresh");
}

api.interceptors.response.use(
  (response) => response,
  async (error) => {
    const originalRequest = error?.config;
    if (
      !error?.response ||
      error.response.status !== 401 ||
      originalRequest?._retry ||
      isRefreshRequest(originalRequest?.url)
    ) {
      return Promise.reject(error);
    }

    if (refreshing) {
      const refreshed = await new Promise<boolean>((resolve) => waiters.push(resolve));
      if (!refreshed) {
        return Promise.reject(error);
      }
      return api(originalRequest);
    }

    refreshing = true;
    originalRequest._retry = true;
    try {
      // 리프레시 토큰은 httpOnly 쿠키(withCredentials)로 자동 전송되고, 새 액세스 토큰도 쿠키로 내려온다.
      await api.post("/api/auth/refresh");
      waiters.forEach((resolve) => resolve(true));
      waiters = [];
      return api(originalRequest);
    } catch (refreshError) {
      waiters.forEach((resolve) => resolve(false));
      waiters = [];
      // Safari can intermittently miss refresh cookies.
      // Avoid immediate local sign-out here.
      return Promise.reject(refreshError);
    } finally {
      refreshing = false;
    }
  }
);
