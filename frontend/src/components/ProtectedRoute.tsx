import { useEffect, useState } from "react";
import { Navigate, useLocation } from "react-router-dom";

type AuthState = "checking" | "ok" | "unauthorized";

interface Props {
  children: React.ReactNode;
}

const API_BASE = import.meta.env.VITE_API_BASE ?? "";

export default function ProtectedRoute({ children }: Props) {
  const [authState, setAuthState] = useState<AuthState>("checking");
  const location = useLocation();

  useEffect(() => {
    let mounted = true;
    const existingRaw = localStorage.getItem("user");
    // 로그인 확인은 쿠키로 한다. 여기 저장된 값은 "로그인한 적이 있는 기기인가"만 알려 준다(토큰은 두지 않는다).
    let hasLocalSession = false;
    if (existingRaw) {
      try {
        const existing = JSON.parse(existingRaw) as { email?: string };
        hasLocalSession = typeof existing?.email === "string" && existing.email.length > 0;
      } catch {
        hasLocalSession = false;
      }
    }

    (async () => {
      try {
        const res = await fetch(`${API_BASE}/api/auth/me`, {
          credentials: "include",
        });
        if (!mounted) return;
        if (res.ok) {
          const user = await res.json();
          localStorage.setItem(
            "user",
            JSON.stringify({
              email: user?.email,
              nickname: user?.nickname,
              role: user?.role,
            })
          );
          setAuthState("ok");
          return;
        }
        if (res.status === 401 || res.status === 403) {
          if (hasLocalSession) {
            setAuthState("ok");
            return;
          }
          localStorage.removeItem("user");
          setAuthState("unauthorized");
          return;
        }
        if (hasLocalSession) {
          setAuthState("ok");
          return;
        }
        setAuthState("unauthorized");
      } catch {
        if (!mounted) return;
        if (hasLocalSession) {
          setAuthState("ok");
          return;
        }
        localStorage.removeItem("user");
        setAuthState("unauthorized");
      }
    })();

    return () => {
      mounted = false;
    };
  }, []);

  if (authState === "checking") {
    return (
      <div className="flex flex-col items-center gap-3 pt-28 text-center text-sm text-steel-400" role="status">
        <span className="dg-loading-plates" aria-hidden="true">
          <i />
          <i />
          <i />
          <i />
        </span>
        <span>인증 확인 중...</span>
      </div>
    );
  }

  if (authState === "unauthorized") {
    // 로그인 뒤 원래 보려던 화면으로 돌아오도록 지금 주소를 넘긴다(Login.tsx 의 resolveReturnPath)
    const from = `${location.pathname}${location.search}${location.hash}`;
    return <Navigate to="/login" replace state={{ from }} />;
  }

  return <>{children}</>;
}
