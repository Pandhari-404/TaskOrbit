import axios, { AxiosError, InternalAxiosRequestConfig } from 'axios';

const API_BASE = import.meta.env.VITE_API_BASE_URL || '/api';

export const TOKEN_KEYS = {
  access: 'taskorbit_access_token',
  refresh: 'taskorbit_refresh_token',
};

export const api = axios.create({
  baseURL: API_BASE,
  headers: { 'Content-Type': 'application/json' },
  timeout: 20000,
});

api.interceptors.request.use((config: InternalAxiosRequestConfig) => {
  const token = localStorage.getItem(TOKEN_KEYS.access);
  if (token) {
    config.headers.Authorization = `Bearer ${token}`;
  }
  return config;
});

let refreshingPromise: Promise<string | null> | null = null;

api.interceptors.response.use(
  (res) => res,
  async (error: AxiosError<{ message?: string }>) => {
    const original = error.config as InternalAxiosRequestConfig & { _retry?: boolean };
    if (
      error.response?.status === 401 &&
      original &&
      !original._retry &&
      !original.url?.includes('/auth/login') &&
      !original.url?.includes('/auth/refresh')
    ) {
      const refreshToken = localStorage.getItem(TOKEN_KEYS.refresh);
      if (refreshToken) {
        original._retry = true;
        if (!refreshingPromise) {
          refreshingPromise = axios
            .post(`${API_BASE}/auth/refresh`, { refreshToken })
            .then((r) => {
              const data = r.data?.data;
              if (data?.accessToken) {
                localStorage.setItem(TOKEN_KEYS.access, data.accessToken);
                if (data.refreshToken) {
                  localStorage.setItem(TOKEN_KEYS.refresh, data.refreshToken);
                }
                return data.accessToken as string;
              }
              return null;
            })
            .catch(() => {
              localStorage.removeItem(TOKEN_KEYS.access);
              localStorage.removeItem(TOKEN_KEYS.refresh);
              return null;
            })
            .finally(() => {
              refreshingPromise = null;
            });
        }
        const newAccess = await refreshingPromise;
        if (newAccess) {
          original.headers.Authorization = `Bearer ${newAccess}`;
          return api(original);
        }
      }
    }
    return Promise.reject(error);
  }
);

export function getApiError(err: unknown, fallback = 'Something went wrong. Please try again.'): string {
  if (axios.isAxiosError(err)) {
    const msg = (err.response?.data as { message?: string } | undefined)?.message;
    if (msg) return msg;
    if (err.code === 'ERR_NETWORK') return 'Network unreachable. Please check that the server is running.';
  }
  if (err instanceof Error && err.message) return err.message;
  return fallback;
}

export async function unwrap<T>(promise: Promise<{ data: { data: T } }>): Promise<T> {
  const res = await promise;
  return res.data.data;
}
