import { useState, type FormEvent } from "react";
import { ShieldCheck, Trash2, UserPlus } from "lucide-react";
import type { AdminMember, AdminUser } from "../types/admin";
import { ConfirmModal } from "../components/ConfirmModal";

interface AdminsPageProps {
  admins: AdminMember[];
  users: AdminUser[];
  currentAdminUid: string;
  onAddAdmin: (uid: string, email: string, displayName: string) => void;
  onRemoveAdmin: (uid: string) => void;
}

const VALID_UID_RE = /^[a-zA-Z0-9_-]{1,128}$/;

export function AdminsPage({
  admins,
  users,
  currentAdminUid,
  onAddAdmin,
  onRemoveAdmin,
}: AdminsPageProps) {
  const [uid, setUid] = useState("");
  const [email, setEmail] = useState("");
  const [displayName, setDisplayName] = useState("");
  const [formError, setFormError] = useState<string | null>(null);
  const [removeTarget, setRemoveTarget] = useState<AdminMember | null>(null);

  const nonAdminUsers = users.filter(
    (u) => !admins.some((a) => a.uid === u.uid)
  );

  const handleSubmit = (e: FormEvent) => {
    e.preventDefault();
    const cleanUid = uid.trim();
    if (!VALID_UID_RE.test(cleanUid)) {
      setFormError("UID không hợp lệ (chỉ gồm chữ, số, _, - và tối đa 128 ký tự).");
      return;
    }
    if (admins.some((a) => a.uid === cleanUid)) {
      setFormError("UID này đã nằm trong danh sách quản trị viên.");
      return;
    }
    setFormError(null);
    onAddAdmin(cleanUid, email.trim(), displayName.trim() || "Quản trị viên");
    setUid("");
    setEmail("");
    setDisplayName("");
  };

  return (
    <div className="space-y-5">
      <div className="bg-white border border-[#EAE3DC] rounded-2xl p-5">
        <div className="flex items-center gap-2.5 mb-4">
          <div className="w-9 h-9 rounded-xl bg-[#FFDBCD] text-[#A23F09] flex items-center justify-center">
            <UserPlus className="w-[18px] h-[18px]" />
          </div>
          <div>
            <h2 className="text-base font-bold text-[#1B1C1C]">Thêm quản trị viên mới</h2>
            <p className="text-xs text-[#777777]">
              Thêm UID vào collection admins trên Cloud Firestore (đồng bộ realtime với App Android)
            </p>
          </div>
        </div>

        <form onSubmit={handleSubmit} className="grid grid-cols-1 md:grid-cols-4 gap-3">
          <div>
            <label className="block text-[11px] font-semibold text-[#57423A] mb-1">
              Firebase Auth UID *
            </label>
            <input
              type="text"
              value={uid}
              onChange={(e) => setUid(e.target.value)}
              placeholder="Ví dụ: owUJaWdttp..."
              className="w-full h-10 px-3 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm outline-none focus:border-[#A23F09]"
            />
          </div>
          <div>
            <label className="block text-[11px] font-semibold text-[#57423A] mb-1">
              Email (tùy chọn)
            </label>
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="admin@gmail.com"
              className="w-full h-10 px-3 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm outline-none focus:border-[#A23F09]"
            />
          </div>
          <div>
            <label className="block text-[11px] font-semibold text-[#57423A] mb-1">
              Tên hiển thị
            </label>
            <input
              type="text"
              value={displayName}
              onChange={(e) => setDisplayName(e.target.value)}
              placeholder="Quản trị viên"
              className="w-full h-10 px-3 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm outline-none focus:border-[#A23F09]"
            />
          </div>
          <div className="flex items-end">
            <button
              type="submit"
              className="w-full h-10 px-4 rounded-xl bg-[#A23F09] text-white text-sm font-semibold hover:bg-[#873407] transition-colors cursor-pointer"
            >
              Cấp quyền Admin
            </button>
          </div>
        </form>

        {nonAdminUsers.length > 0 && (
          <div className="mt-3 flex flex-wrap items-center gap-2 text-xs">
            <span className="text-[#777777]">Chọn nhanh từ người dùng:</span>
            <select
              defaultValue=""
              onChange={(e) => {
                const picked = nonAdminUsers.find((u) => u.uid === e.target.value);
                if (picked) {
                  setUid(picked.uid);
                  setDisplayName(picked.displayName);
                  setFormError(null);
                }
                e.target.value = "";
              }}
              className="h-8 px-2.5 rounded-lg border border-[#EAE3DC] bg-[#FCF9F8] text-xs outline-none focus:border-[#A23F09]"
            >
              <option value="" disabled>
                -- Chọn tài khoản --
              </option>
              {nonAdminUsers.map((u) => (
                <option key={u.uid} value={u.uid}>
                  {u.displayName} ({u.uid.slice(0, 10)}...)
                </option>
              ))}
            </select>
          </div>
        )}

        {formError && (
          <p className="mt-2.5 text-xs font-medium text-[#D9534F]">{formError}</p>
        )}
      </div>

      <div className="bg-white border border-[#EAE3DC] rounded-2xl overflow-hidden">
        <div className="px-5 py-4 border-b border-[#EAE3DC] flex items-center justify-between">
          <div>
            <h2 className="text-base font-bold text-[#1B1C1C]">
              Danh sách quản trị viên ({admins.length})
            </h2>
            <p className="text-xs text-[#777777] mt-0.5">
              Không thể tự gỡ quyền của chính mình để tránh mất quyền quản trị cuối cùng
            </p>
          </div>
        </div>

        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="bg-[#FCF9F8] border-b border-[#EAE3DC] text-xs font-semibold text-[#57423A]">
                <th className="py-3 px-4">Quản trị viên</th>
                <th className="py-3 px-4">Email</th>
                <th className="py-3 px-4">Firebase UID</th>
                <th className="py-3 px-4">Ngày cấp</th>
                <th className="py-3 px-4 text-right">Thao tác</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#EAE3DC] text-sm">
              {admins.length === 0 ? (
                <tr>
                  <td colSpan={5} className="py-10 text-center text-[#777777]">
                    Chưa có quản trị viên nào.
                  </td>
                </tr>
              ) : (
                admins.map((a) => {
                  const isSelf = a.uid === currentAdminUid;
                  return (
                    <tr key={a.uid} className="hover:bg-[#FFF5EB]/50">
                      <td className="py-3.5 px-4">
                        <div className="flex items-center gap-2.5">
                          <div className="w-8 h-8 rounded-full bg-[#E7F0E5] text-[#366945] flex items-center justify-center shrink-0">
                            <ShieldCheck className="w-4 h-4" />
                          </div>
                          <span className="font-semibold text-[#1B1C1C]">
                            {a.displayName}
                          </span>
                          {isSelf && (
                            <span className="px-2 py-0.5 rounded-full text-[10px] font-bold bg-[#FFDBCD] text-[#A23F09]">
                              Bạn
                            </span>
                          )}
                        </div>
                      </td>
                      <td className="py-3.5 px-4 text-[#57423A]">
                        {a.email || "—"}
                      </td>
                      <td className="py-3.5 px-4 font-mono text-xs text-[#57423A]">
                        {a.uid}
                      </td>
                      <td className="py-3.5 px-4 text-xs text-[#777777]">
                        {a.createdAt || "—"}
                      </td>
                      <td className="py-3.5 px-4 text-right">
                        <button
                          type="button"
                          disabled={isSelf}
                          onClick={() => setRemoveTarget(a)}
                          className="h-8 px-3 rounded-lg border border-[#EAE3DC] text-xs font-semibold text-[#D9534F] hover:bg-[#FFDAD6] inline-flex items-center gap-1 cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed"
                          title={isSelf ? "Không thể tự gỡ quyền của chính mình" : "Gỡ quyền Admin"}
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                          Gỡ quyền
                        </button>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>

      <ConfirmModal
        open={Boolean(removeTarget)}
        title={`Gỡ quyền quản trị của “${removeTarget?.displayName ?? ""}”?`}
        description={`Tài khoản ${removeTarget?.email || removeTarget?.uid || ""} sẽ không còn truy cập được trang Admin Web và mục Quản trị trên App Android.`}
        confirmLabel="Gỡ quyền Admin"
        tone="danger"
        onCancel={() => setRemoveTarget(null)}
        onConfirm={() => {
          if (removeTarget) {
            onRemoveAdmin(removeTarget.uid);
          }
          setRemoveTarget(null);
        }}
      />
    </div>
  );
}
