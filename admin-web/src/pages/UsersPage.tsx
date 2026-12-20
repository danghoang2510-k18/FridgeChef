import { useMemo, useState } from "react";
import { Lock, Search, Unlock } from "lucide-react";
import type { AdminCooksnap, AdminRecipe, AdminUser, AuthProvider } from "../types/admin";
import { DetailDrawer } from "../components/DetailDrawer";
import { ConfirmModal } from "../components/ConfirmModal";

interface UsersPageProps {
  users: AdminUser[];
  recipes: AdminRecipe[];
  cooksnaps: AdminCooksnap[];
  onToggleLockUser: (uid: string, lock: boolean, reason: string) => void;
}

const PROVIDER_LABELS: Record<AuthProvider, string> = {
  google: "Google",
  email: "Email",
  facebook: "Facebook",
};

export function UsersPage({
  users,
  recipes,
  cooksnaps,
  onToggleLockUser,
}: UsersPageProps) {
  const [query, setQuery] = useState("");
  const [providerFilter, setProviderFilter] = useState<string>("all");
  const [statusFilter, setStatusFilter] = useState<string>("all");
  const [selectedUid, setSelectedUid] = useState<string | null>(null);
  const [confirmUser, setConfirmUser] = useState<AdminUser | null>(null);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return users.filter((u) => {
      if (providerFilter !== "all" && u.provider !== providerFilter) return false;
      if (statusFilter !== "all" && u.status !== statusFilter) return false;
      if (!q) return true;
      return (
        u.displayName.toLowerCase().includes(q) ||
        u.email.toLowerCase().includes(q) ||
        u.uid.toLowerCase().includes(q)
      );
    });
  }, [users, query, providerFilter, statusFilter]);

  const selectedUser = users.find((u) => u.uid === selectedUid) ?? null;
  const userRecipes = selectedUser
    ? recipes.filter((r) => r.ownerUid === selectedUser.uid)
    : [];
  const userCooksnaps = selectedUser
    ? cooksnaps.filter((p) => p.userId === selectedUser.uid)
    : [];

  return (
    <div className="space-y-4">
      <div className="bg-white border border-[#EAE3DC] rounded-2xl p-4 flex flex-wrap items-center gap-3">
        <div className="relative flex-1 min-w-[220px]">
          <Search className="w-4 h-4 text-[#777777] absolute left-3.5 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Tìm theo tên, email hoặc UID..."
            className="w-full h-10 pl-10 pr-3.5 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm outline-none focus:border-[#A23F09]"
          />
        </div>

        <select
          value={providerFilter}
          onChange={(e) => setProviderFilter(e.target.value)}
          className="h-10 px-3 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm text-[#1B1C1C] outline-none focus:border-[#A23F09]"
        >
          <option value="all">Tất cả đăng nhập</option>
          <option value="google">Google</option>
          <option value="email">Email</option>
          <option value="facebook">Facebook</option>
        </select>

        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          className="h-10 px-3 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm text-[#1B1C1C] outline-none focus:border-[#A23F09]"
        >
          <option value="all">Mọi trạng thái</option>
          <option value="active">Đang hoạt động</option>
          <option value="locked">Đã khóa</option>
        </select>
      </div>

      <div className="bg-white border border-[#EAE3DC] rounded-2xl overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="bg-[#FCF9F8] border-b border-[#EAE3DC] text-xs font-semibold text-[#57423A]">
                <th className="py-3.5 px-4">Người dùng</th>
                <th className="py-3.5 px-4">Đăng nhập</th>
                <th className="py-3.5 px-4 text-center">Công thức</th>
                <th className="py-3.5 px-4 text-center">Cooksnap</th>
                <th className="py-3.5 px-4 text-center">Báo cáo</th>
                <th className="py-3.5 px-4">Trạng thái</th>
                <th className="py-3.5 px-4 text-right">Thao tác</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#EAE3DC] text-sm">
              {filtered.length === 0 ? (
                <tr>
                  <td colSpan={7} className="py-10 text-center text-[#777777]">
                    Không tìm thấy tài khoản phù hợp.
                  </td>
                </tr>
              ) : (
                filtered.map((user) => (
                  <tr
                    key={user.uid}
                    onClick={() => setSelectedUid(user.uid)}
                    className="hover:bg-[#FFF5EB]/60 cursor-pointer transition-colors"
                  >
                    <td className="py-3.5 px-4">
                      <div className="flex items-center gap-3">
                        <div
                          className="w-9 h-9 rounded-full text-white text-xs font-bold flex items-center justify-center shrink-0"
                          style={{ backgroundColor: user.avatarBg }}
                        >
                          {user.avatarInitials}
                        </div>
                        <div className="min-w-0">
                          <p className="font-semibold text-[#1B1C1C] truncate">
                            {user.displayName}
                          </p>
                          <p className="text-xs text-[#777777] truncate">{user.email}</p>
                        </div>
                      </div>
                    </td>
                    <td className="py-3.5 px-4">
                      <span className="inline-flex items-center px-2.5 py-1 rounded-full text-xs font-medium bg-[#F6F3F2] text-[#57423A]">
                        {PROVIDER_LABELS[user.provider]}
                        {user.provider === "email" && !user.emailVerified && " · Chưa xác minh"}
                      </span>
                    </td>
                    <td className="py-3.5 px-4 text-center font-medium">{user.publicRecipesCount}</td>
                    <td className="py-3.5 px-4 text-center font-medium">{user.cooksnapsCount}</td>
                    <td className="py-3.5 px-4 text-center">
                      {user.reportsAgainstCount > 0 ? (
                        <span className="inline-flex items-center px-2 py-0.5 rounded-full text-xs font-semibold bg-[#FFDAD6] text-[#D9534F]">
                          {user.reportsAgainstCount}
                        </span>
                      ) : (
                        <span className="text-[#777777]">0</span>
                      )}
                    </td>
                    <td className="py-3.5 px-4">
                      {user.status === "active" ? (
                        <span className="inline-flex items-center px-2.5 py-1 rounded-full text-xs font-semibold bg-[#E7F0E5] text-[#366945]">
                          Hoạt động
                        </span>
                      ) : (
                        <span className="inline-flex items-center px-2.5 py-1 rounded-full text-xs font-semibold bg-[#FFDAD6] text-[#D9534F]">
                          Đã khóa
                        </span>
                      )}
                    </td>
                    <td
                      className="py-3.5 px-4 text-right"
                      onClick={(e) => e.stopPropagation()}
                    >
                      <button
                        type="button"
                        onClick={() => setConfirmUser(user)}
                        className={`h-8 px-3 rounded-lg text-xs font-semibold border transition-colors cursor-pointer inline-flex items-center gap-1.5 ${
                          user.status === "active"
                            ? "border-[#EAE3DC] text-[#D9534F] hover:bg-[#FFDAD6]"
                            : "border-[#366945] text-[#366945] hover:bg-[#E7F0E5]"
                        }`}
                      >
                        {user.status === "active" ? (
                          <>
                            <Lock className="w-3.5 h-3.5" />
                            Khóa
                          </>
                        ) : (
                          <>
                            <Unlock className="w-3.5 h-3.5" />
                            Mở khóa
                          </>
                        )}
                      </button>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      <DetailDrawer
        open={Boolean(selectedUser)}
        title={selectedUser?.displayName ?? ""}
        subtitle={selectedUser ? `UID: ${selectedUser.uid}` : undefined}
        onClose={() => setSelectedUid(null)}
        footer={
          selectedUser && (
            <button
              type="button"
              onClick={() => setConfirmUser(selectedUser)}
              className={`h-9 px-4 rounded-xl text-sm font-semibold cursor-pointer inline-flex items-center gap-1.5 ${
                selectedUser.status === "active"
                  ? "bg-[#D9534F] hover:bg-[#C34541] text-white"
                  : "bg-[#366945] hover:bg-[#2C5638] text-white"
              }`}
            >
              {selectedUser.status === "active" ? (
                <>
                  <Lock className="w-4 h-4" /> Khóa tài khoản
                </>
              ) : (
                <>
                  <Unlock className="w-4 h-4" /> Mở khóa tài khoản
                </>
              )}
            </button>
          )
        }
      >
        {selectedUser && (
          <>
            <div className="flex items-center gap-4 p-4 rounded-2xl bg-[#FFF5EB] border border-[#EAE3DC]">
              <div
                className="w-14 h-14 rounded-full text-white text-lg font-bold flex items-center justify-center shrink-0"
                style={{ backgroundColor: selectedUser.avatarBg }}
              >
                {selectedUser.avatarInitials}
              </div>
              <div className="min-w-0">
                <p className="font-bold text-[#1B1C1C]">{selectedUser.displayName}</p>
                <p className="text-xs text-[#57423A] mt-0.5">{selectedUser.email}</p>
                <p className="text-xs text-[#777777] mt-1">
                  Tham gia {selectedUser.createdAt} · Hoạt động {selectedUser.lastActiveAt}
                </p>
              </div>
            </div>

            <div>
              <h3 className="text-xs font-bold text-[#57423A] uppercase tracking-wide mb-2">
                Hồ sơ công khai (public_profiles)
              </h3>
              <p className="text-sm text-[#1B1C1C] bg-[#FCF9F8] border border-[#EAE3DC] rounded-xl p-3.5 leading-relaxed">
                {selectedUser.bio || "Người dùng chưa thêm giới thiệu."}
              </p>
            </div>

            {selectedUser.status === "locked" && selectedUser.lockReason && (
              <div className="p-3.5 rounded-xl bg-[#FFDAD6] border border-[#F5B9B3] text-sm text-[#7A1D19]">
                <span className="font-bold">Lý do khóa:</span> {selectedUser.lockReason}
              </div>
            )}

            <div className="grid grid-cols-3 gap-3">
              <div className="p-3 rounded-xl border border-[#EAE3DC] text-center">
                <p className="text-xl font-extrabold text-[#A23F09]">{selectedUser.publicRecipesCount}</p>
                <p className="text-[11px] text-[#57423A] mt-0.5">Công thức</p>
              </div>
              <div className="p-3 rounded-xl border border-[#EAE3DC] text-center">
                <p className="text-xl font-extrabold text-[#366945]">{selectedUser.cooksnapsCount}</p>
                <p className="text-[11px] text-[#57423A] mt-0.5">Cooksnap</p>
              </div>
              <div className="p-3 rounded-xl border border-[#EAE3DC] text-center">
                <p className="text-xl font-extrabold text-[#D9534F]">{selectedUser.reportsAgainstCount}</p>
                <p className="text-[11px] text-[#57423A] mt-0.5">Báo cáo</p>
              </div>
            </div>

            <div>
              <h3 className="text-xs font-bold text-[#57423A] uppercase tracking-wide mb-2">
                Công thức mẫu của tác giả ({userRecipes.length})
              </h3>
              {userRecipes.length === 0 ? (
                <p className="text-xs text-[#777777]">Chưa có công thức trong danh sách hiển thị.</p>
              ) : (
                <ul className="space-y-2">
                  {userRecipes.map((r) => (
                    <li
                      key={r.id}
                      className="p-3 rounded-xl border border-[#EAE3DC] flex items-center justify-between gap-3 text-sm"
                    >
                      <span className="font-medium text-[#1B1C1C] truncate">{r.title}</span>
                      <span className="text-xs text-[#777777] shrink-0">{r.category}</span>
                    </li>
                  ))}
                </ul>
              )}
            </div>

            <div>
              <h3 className="text-xs font-bold text-[#57423A] uppercase tracking-wide mb-2">
                Bài Cooksnap gần đây ({userCooksnaps.length})
              </h3>
              {userCooksnaps.length === 0 ? (
                <p className="text-xs text-[#777777]">Chưa có bài đăng trong danh sách hiển thị.</p>
              ) : (
                <ul className="space-y-2">
                  {userCooksnaps.map((p) => (
                    <li
                      key={p.id}
                      className="p-3 rounded-xl border border-[#EAE3DC] text-xs text-[#57423A] leading-relaxed"
                    >
                      <p className="text-sm text-[#1B1C1C] font-medium line-clamp-2">{p.caption}</p>
                      <p className="mt-1">{p.createdAt} · {p.likesCount} lượt thích</p>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </>
        )}
      </DetailDrawer>

      <ConfirmModal
        open={Boolean(confirmUser)}
        title={
          confirmUser?.status === "active"
            ? `Khóa tài khoản “${confirmUser.displayName}”?`
            : `Mở khóa tài khoản “${confirmUser?.displayName}”?`
        }
        description={
          confirmUser?.status === "active"
            ? "Tài khoản sẽ không thể đăng bài Cooksnap hay tạo công thức công khai mới."
            : "Tài khoản sẽ được khôi phục quyền hoạt động bình thường trên ứng dụng."
        }
        confirmLabel={confirmUser?.status === "active" ? "Xác nhận khóa" : "Mở khóa"}
        tone={confirmUser?.status === "active" ? "danger" : "secondary"}
        requireReason={confirmUser?.status === "active"}
        onCancel={() => setConfirmUser(null)}
        onConfirm={(reason) => {
          if (!confirmUser) return;
          onToggleLockUser(confirmUser.uid, confirmUser.status === "active", reason);
          setConfirmUser(null);
        }}
      />
    </div>
  );
}
