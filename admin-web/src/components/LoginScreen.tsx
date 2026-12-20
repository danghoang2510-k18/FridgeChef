import { useState, type FormEvent } from "react";
import { AlertCircle, ChefHat, Loader2, ShieldCheck } from "lucide-react";
import { isFirebaseConfigured } from "../lib/firebase";
import {
  signInAdminWithEmail,
  signInAdminWithGoogle,
} from "../services/adminFirestore";

export interface AdminSession {
  uid: string;
  email: string;
  mode: "firebase" | "demo";
}

interface LoginScreenProps {
  onLogin: (session: AdminSession) => void;
}

export function LoginScreen({ onLogin }: LoginScreenProps) {
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const handleSubmit = async (e: FormEvent) => {
    e.preventDefault();
    setError(null);
    if (!isFirebaseConfigured) {
      setError(
        "Chưa cấu hình VITE_FIREBASE_API_KEY và VITE_FIREBASE_APP_ID trong admin-web/.env. Bạn có thể bấm nút Demo bên dưới để xem giao diện."
      );
      return;
    }
    setBusy(true);
    try {
      const user = await signInAdminWithEmail(email, password);
      onLogin({ uid: user.uid, email: user.email, mode: "firebase" });
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Không thể đăng nhập. Vui lòng kiểm tra email, mật khẩu và quyền Admin."
      );
    } finally {
      setBusy(false);
    }
  };

  const handleGoogleLogin = async () => {
    setError(null);
    if (!isFirebaseConfigured) {
      setError(
        "Chưa cấu hình Firebase Web trong admin-web/.env. Hãy điền khóa từ Firebase Console trước khi đăng nhập Google."
      );
      return;
    }
    setBusy(true);
    try {
      const user = await signInAdminWithGoogle();
      onLogin({ uid: user.uid, email: user.email, mode: "firebase" });
    } catch (err) {
      setError(
        err instanceof Error
          ? err.message
          : "Đăng nhập Google thất bại hoặc tài khoản chưa được cấp quyền Admin."
      );
    } finally {
      setBusy(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#FFF5EB] flex items-center justify-center p-6">
      <div className="w-full max-w-[440px] bg-white border border-[#EAE3DC] rounded-2xl p-8">
        <div className="flex items-center gap-3 mb-7">
          <div className="w-11 h-11 rounded-xl bg-[#A23F09] text-white flex items-center justify-center shrink-0">
            <ChefHat className="w-6 h-6" />
          </div>
          <div>
            <h1 className="text-xl font-bold text-[#1B1C1C] leading-tight">BếpAI Admin</h1>
            <p className="text-xs text-[#57423A] mt-0.5">
              Trang quản trị nội dung FridgeChef
            </p>
          </div>
        </div>

        {error && (
          <div className="mb-4 p-3 rounded-xl bg-[#FFDAD6] border border-[#F5B9B3] text-xs text-[#7A1D19] flex items-start gap-2 leading-relaxed">
            <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
            <span>{error}</span>
          </div>
        )}

        <form onSubmit={handleSubmit} className="space-y-4">
          <div>
            <label htmlFor="admin-email" className="block text-sm font-medium text-[#1B1C1C] mb-1.5">
              Email quản trị viên
            </label>
            <input
              id="admin-email"
              type="email"
              required
              disabled={busy}
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="admin@bepai.vn"
              className="w-full h-11 px-3.5 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm text-[#1B1C1C] outline-none focus:border-[#A23F09]"
            />
          </div>

          <div>
            <label htmlFor="admin-password" className="block text-sm font-medium text-[#1B1C1C] mb-1.5">
              Mật khẩu
            </label>
            <input
              id="admin-password"
              type="password"
              required
              disabled={busy}
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              placeholder="••••••••"
              className="w-full h-11 px-3.5 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm text-[#1B1C1C] outline-none focus:border-[#A23F09]"
            />
          </div>

          <button
            type="submit"
            disabled={busy}
            className="w-full h-11 rounded-xl bg-[#A23F09] hover:bg-[#8D3608] disabled:opacity-60 text-white text-sm font-semibold transition-colors flex items-center justify-center gap-2 cursor-pointer"
          >
            {busy && <Loader2 className="w-4 h-4 animate-spin" />}
            Đăng nhập bằng Email
          </button>
        </form>

        <button
          type="button"
          disabled={busy}
          onClick={handleGoogleLogin}
          className="w-full h-11 mt-2.5 rounded-xl border border-[#EAE3DC] bg-white hover:bg-[#FCF9F8] disabled:opacity-60 text-[#1B1C1C] text-sm font-semibold transition-colors cursor-pointer"
        >
          Đăng nhập bằng Google
        </button>

        <div className="my-5 flex items-center gap-3">
          <div className="h-px flex-1 bg-[#EAE3DC]" />
          <span className="text-xs text-[#777777]">hoặc</span>
          <div className="h-px flex-1 bg-[#EAE3DC]" />
        </div>

        <button
          type="button"
          disabled={busy}
          onClick={() =>
            onLogin({
              uid: "demo_admin",
              email: "demo-admin@bepai.vn",
              mode: "demo",
            })
          }
          className="w-full h-11 rounded-xl border border-[#366945] bg-[#E7F0E5] hover:bg-[#DAE9D7] text-[#366945] text-sm font-semibold flex items-center justify-center gap-2 transition-colors cursor-pointer"
        >
          <ShieldCheck className="w-4 h-4" />
          Vào nhanh Demo Admin (Mock Data)
        </button>

        <p className="mt-5 text-center text-[11px] text-[#777777] leading-relaxed">
          {isFirebaseConfigured
            ? "Đã phát hiện cấu hình Firebase Web SDK."
            : "Chưa có file admin-web/.env — xem .env.example để nối Firestore thật."}
        </p>
      </div>
    </div>
  );
}
