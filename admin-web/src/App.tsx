import { useCallback, useEffect, useState } from "react";
import { Loader2, RefreshCw } from "lucide-react";
import { LoginScreen, type AdminSession } from "./components/LoginScreen";
import { Sidebar } from "./components/Sidebar";
import { ToastBar } from "./components/ToastBar";
import {
  INITIAL_ADMINS,
  INITIAL_COOKSNAPS,
  INITIAL_RECIPES,
  INITIAL_USERS,
  WEEKLY_GROWTH,
} from "./data/mockData";
import { AdminsPage } from "./pages/AdminsPage";
import { CooksnapsPage } from "./pages/CooksnapsPage";
import { DashboardPage } from "./pages/DashboardPage";
import { RecipesPage } from "./pages/RecipesPage";
import { UsersPage } from "./pages/UsersPage";
import {
  addAdminRemote,
  deleteCommentRemote,
  deleteCooksnapRemote,
  deleteRecipeRemote,
  fetchAllAdminData,
  fetchPostComments,
  removeAdminRemote,
  resolveRecipeReportRemote,
  resolveReportRemote,
  setUserLockRemote,
  signOutAdmin,
} from "./services/adminFirestore";
import type {
  AdminCooksnap,
  AdminMember,
  AdminRecipe,
  AdminUser,
  DailyGrowthPoint,
  NavTab,
} from "./types/admin";

const PAGE_TITLES: Record<NavTab, { title: string; subtitle: string }> = {
  dashboard: {
    title: "Tổng quan hệ thống",
    subtitle: "Thống kê nội dung, báo cáo vi phạm và phân bố công thức",
  },
  users: {
    title: "Quản lý người dùng",
    subtitle: "Danh sách tài khoản từ Firebase Auth & hồ sơ người dùng (users)",
  },
  recipes: {
    title: "Quản lý công thức",
    subtitle: "Kiểm duyệt công thức công khai (public_recipes) & báo cáo vi phạm",
  },
  cooksnaps: {
    title: "Quản lý Cooksnap & Báo cáo",
    subtitle: "Duyệt bài cộng đồng (community_posts), bình luận và xử lý community_reports",
  },
  admins: {
    title: "Quản lý quản trị viên",
    subtitle: "Cấp hoặc gỡ quyền quản trị trong collection admins (đồng bộ App Android)",
  },
};

export function App() {
  const [session, setSession] = useState<AdminSession | null>(null);
  const [activeTab, setActiveTab] = useState<NavTab>("dashboard");
  const [users, setUsers] = useState<AdminUser[]>(INITIAL_USERS);
  const [recipes, setRecipes] = useState<AdminRecipe[]>(INITIAL_RECIPES);
  const [cooksnaps, setCooksnaps] = useState<AdminCooksnap[]>(INITIAL_COOKSNAPS);
  const [admins, setAdmins] = useState<AdminMember[]>(INITIAL_ADMINS);
  const [growthData, setGrowthData] = useState<DailyGrowthPoint[]>(WEEKLY_GROWTH);
  const [loadingData, setLoadingData] = useState(false);
  const [jumpPostId, setJumpPostId] = useState<string | null>(null);
  const [toast, setToast] = useState<string | null>(null);

  const isLive = session?.mode === "firebase";

  const showToast = useCallback((msg: string) => {
    setToast(msg);
  }, []);

  useEffect(() => {
    if (!toast) return;
    const t = window.setTimeout(() => setToast(null), 3500);
    return () => window.clearTimeout(t);
  }, [toast]);

  const loadLiveData = useCallback(async () => {
    setLoadingData(true);
    try {
      const data = await fetchAllAdminData();
      setUsers(data.users);
      setRecipes(data.recipes);
      setCooksnaps(data.cooksnaps);
      setAdmins(data.admins);
      setGrowthData(data.growthData);
    } catch (err) {
      showToast(
        err instanceof Error
          ? `Lỗi tải Firestore: ${err.message}`
          : "Không thể tải dữ liệu từ Firestore."
      );
    } finally {
      setLoadingData(false);
    }
  }, [showToast]);

  const handleLogin = (newSession: AdminSession) => {
    setSession(newSession);
    setActiveTab("dashboard");
    if (newSession.mode === "firebase") {
      setUsers([]);
      setRecipes([]);
      setCooksnaps([]);
      setAdmins([]);
      setGrowthData([]);
      void loadLiveData();
    } else {
      setUsers(INITIAL_USERS);
      setRecipes(INITIAL_RECIPES);
      setCooksnaps(INITIAL_COOKSNAPS);
      setAdmins(INITIAL_ADMINS);
      setGrowthData(WEEKLY_GROWTH);
    }
  };

  const handleLogout = () => {
    if (isLive) {
      void signOutAdmin();
    }
    setSession(null);
  };

  const pendingReportsCount = cooksnaps.reduce(
    (sum, p) => sum + p.reports.filter((r) => r.status === "pending").length,
    0
  );
  const pendingRecipeReportsCount = recipes.reduce(
    (sum, r) => sum + r.reports.filter((rep) => rep.status === "pending").length,
    0
  );

  const handleToggleLockUser = async (uid: string, lock: boolean, reason: string) => {
    if (isLive && session) {
      try {
        await setUserLockRemote(uid, lock, reason, session.uid);
      } catch (err) {
        showToast(
          err instanceof Error ? `Lỗi cập nhật khóa: ${err.message}` : "Không thể khóa tài khoản."
        );
        return;
      }
    }
    setUsers((prev) =>
      prev.map((u) =>
        u.uid === uid
          ? {
              ...u,
              status: lock ? "locked" : "active",
              lockReason: lock ? reason || "Vi phạm quy định cộng đồng." : undefined,
            }
          : u
      )
    );
    showToast(lock ? "Đã khóa tài khoản thành công." : "Đã mở khóa tài khoản.");
  };

  const handleToggleRecipeStatus = async (id: string, hide: boolean, reason: string) => {
    if (isLive && hide) {
      try {
        await deleteRecipeRemote(id);
        setRecipes((prev) => prev.filter((r) => r.id !== id));
        showToast("Đã gỡ công thức khỏi danh mục công khai (public_recipes).");
      } catch (err) {
        showToast(
          err instanceof Error ? `Lỗi gỡ công thức: ${err.message}` : "Không thể gỡ công thức."
        );
      }
      return;
    }
    setRecipes((prev) =>
      prev.map((r) =>
        r.id === id
          ? {
              ...r,
              status: hide ? "hidden" : "public",
              hiddenReason: hide ? reason || "Ẩn bởi quản trị viên." : undefined,
            }
          : r
      )
    );
    showToast(hide ? "Đã ẩn công thức khỏi danh mục công khai." : "Đã khôi phục công thức.");
  };

  const handleDeleteRecipe = async (id: string) => {
    if (isLive) {
      try {
        await deleteRecipeRemote(id);
      } catch (err) {
        showToast(
          err instanceof Error ? `Lỗi xóa công thức: ${err.message}` : "Không thể xóa công thức."
        );
        return;
      }
    }
    setRecipes((prev) => prev.filter((r) => r.id !== id));
    showToast("Đã xóa công thức.");
  };

  const handleSelectPost = useCallback(
    (postId: string) => {
      if (!isLive) return;
      void fetchPostComments(postId)
        .then((comments) => {
          setCooksnaps((prev) =>
            prev.map((p) => (p.id === postId ? { ...p, comments } : p))
          );
        })
        .catch(() => {
          // Keep current state if comments query fails
        });
    },
    [isLive]
  );

  const handleTogglePostStatus = async (postId: string, hide: boolean, reason: string) => {
    if (isLive && hide) {
      try {
        await deleteCooksnapRemote(postId);
        setCooksnaps((prev) => prev.filter((p) => p.id !== postId));
        showToast("Đã xóa/gỡ bài Cooksnap khỏi community_posts.");
      } catch (err) {
        showToast(
          err instanceof Error ? `Lỗi gỡ bài: ${err.message}` : "Không thể gỡ bài Cooksnap."
        );
      }
      return;
    }
    setCooksnaps((prev) =>
      prev.map((p) =>
        p.id === postId
          ? {
              ...p,
              status: hide ? "hidden" : "visible",
              hiddenReason: hide ? reason || "Ẩn bởi quản trị viên." : undefined,
            }
          : p
      )
    );
    showToast(hide ? "Đã ẩn bài Cooksnap." : "Đã hiện lại bài Cooksnap.");
  };

  const handleDeletePost = async (postId: string) => {
    if (isLive) {
      try {
        await deleteCooksnapRemote(postId);
      } catch (err) {
        showToast(
          err instanceof Error ? `Lỗi xóa bài: ${err.message}` : "Không thể xóa bài Cooksnap."
        );
        return;
      }
    }
    setCooksnaps((prev) => prev.filter((p) => p.id !== postId));
    showToast("Đã xóa bài Cooksnap.");
  };

  const handleDeleteComment = async (postId: string, commentId: string) => {
    if (isLive) {
      try {
        await deleteCommentRemote(postId, commentId);
      } catch (err) {
        showToast(
          err instanceof Error ? `Lỗi xóa bình luận: ${err.message}` : "Không thể xóa bình luận."
        );
        return;
      }
    }
    setCooksnaps((prev) =>
      prev.map((p) =>
        p.id === postId
          ? { ...p, comments: p.comments.filter((c) => c.id !== commentId) }
          : p
      )
    );
    showToast("Đã xóa bình luận vi phạm.");
  };

  const handleResolveReport = async (
    postId: string,
    reportId: string,
    decision: "resolved" | "dismissed",
    deletePost = false
  ) => {
    if (isLive && session) {
      try {
        await resolveReportRemote(reportId, decision, session.uid, {
          postId,
          deletePost,
        });
      } catch (err) {
        showToast(
          err instanceof Error ? `Lỗi cập nhật báo cáo: ${err.message}` : "Không thể xử lý báo cáo."
        );
        return;
      }
    }
    if (deletePost) {
      setCooksnaps((prev) => prev.filter((p) => p.id !== postId));
    } else {
      setCooksnaps((prev) =>
        prev.map((p) =>
          p.id === postId
            ? {
                ...p,
                reports: p.reports.map((r) =>
                  r.id === reportId ? { ...r, status: decision } : r
                ),
              }
            : p
        )
      );
    }
    showToast(
      deletePost
        ? "Đã xóa bài và đóng báo cáo."
        : decision === "resolved"
          ? "Đã đánh dấu báo cáo là đã xử lý."
          : "Đã bỏ qua báo cáo."
    );
  };

  const handleResolveRecipeReport = async (
    recipeId: string,
    reportId: string,
    decision: "resolved" | "dismissed",
    deleteRecipe = false
  ) => {
    if (isLive && session) {
      try {
        await resolveRecipeReportRemote(reportId, decision, session.uid, {
          recipeId,
          deleteRecipe,
        });
      } catch (err) {
        showToast(
          err instanceof Error
            ? `Lỗi cập nhật báo cáo công thức: ${err.message}`
            : "Không thể xử lý báo cáo công thức."
        );
        return;
      }
    }
    if (deleteRecipe) {
      setRecipes((prev) => prev.filter((r) => r.id !== recipeId));
    } else {
      setRecipes((prev) =>
        prev.map((r) =>
          r.id === recipeId
            ? {
                ...r,
                reports: r.reports.map((rep) =>
                  rep.id === reportId ? { ...rep, status: decision } : rep
                ),
              }
            : r
        )
      );
    }
    showToast(
      deleteRecipe
        ? "Đã xóa công thức và đóng báo cáo."
        : decision === "resolved"
          ? "Đã đánh dấu báo cáo công thức là đã xử lý."
          : "Đã bỏ qua báo cáo công thức."
    );
  };

  const handleAddAdmin = async (
    uid: string,
    email: string,
    displayName: string
  ) => {
    if (isLive && session) {
      try {
        await addAdminRemote(uid, email, displayName, session.uid);
      } catch (err) {
        showToast(
          err instanceof Error
            ? `Lỗi thêm quản trị viên: ${err.message}`
            : "Không thể thêm quản trị viên."
        );
        return;
      }
    }
    setAdmins((prev) => [
      ...prev,
      {
        uid,
        email,
        displayName: displayName || "Quản trị viên",
        addedBy: session?.uid ?? "demo",
        createdAt: "Vừa xong",
      },
    ]);
    showToast(`Đã cấp quyền Admin cho ${displayName || uid}.`);
  };

  const handleRemoveAdmin = async (uid: string) => {
    if (isLive) {
      try {
        await removeAdminRemote(uid);
      } catch (err) {
        showToast(
          err instanceof Error
            ? `Lỗi gỡ quản trị viên: ${err.message}`
            : "Không thể gỡ quản trị viên."
        );
        return;
      }
    }
    setAdmins((prev) => prev.filter((a) => a.uid !== uid));
    showToast("Đã gỡ quyền quản trị viên.");
  };

  const handleOpenCooksnapReport = (postId: string) => {
    setJumpPostId(postId);
    setActiveTab("cooksnaps");
  };

  if (!session) {
    return <LoginScreen onLogin={handleLogin} />;
  }

  const header = PAGE_TITLES[activeTab];

  return (
    <div className="min-h-screen flex bg-[#FCF9F8] text-[#1B1C1C]">
      <Sidebar
        activeTab={activeTab}
        onSelectTab={setActiveTab}
        pendingReportsCount={pendingReportsCount}
        pendingRecipeReportsCount={pendingRecipeReportsCount}
        adminEmail={session.email}
        onLogout={handleLogout}
      />

      <div className="flex-1 min-w-0 flex flex-col">
        <header className="h-[72px] px-7 bg-white border-b border-[#EAE3DC] flex items-center justify-between gap-4 sticky top-0 z-20">
          <div className="min-w-0">
            <h1 className="text-xl font-bold text-[#1B1C1C] truncate">{header.title}</h1>
            <p className="text-xs text-[#57423A] truncate mt-0.5">{header.subtitle}</p>
          </div>
          <div className="flex items-center gap-2.5 shrink-0">
            {isLive && (
              <button
                type="button"
                disabled={loadingData}
                onClick={() => void loadLiveData()}
                className="h-9 px-3 rounded-xl border border-[#EAE3DC] bg-white hover:bg-[#FCF9F8] text-xs font-semibold text-[#1B1C1C] inline-flex items-center gap-1.5 cursor-pointer disabled:opacity-60"
              >
                <RefreshCw className={`w-3.5 h-3.5 ${loadingData ? "animate-spin" : ""}`} />
                Làm mới
              </button>
            )}
            <span
              className={`px-3 py-1.5 rounded-full text-xs font-semibold border ${
                isLive
                  ? "bg-[#E7F0E5] border-[#C9DEC5] text-[#366945]"
                  : "bg-[#FFF5EB] border-[#EAE3DC] text-[#A23F09]"
              }`}
            >
              {isLive ? "Firebase Live (Named DB)" : "Chế độ Demo UI (Mock Data)"}
            </span>
          </div>
        </header>

        <main className="flex-1 p-7 max-w-[1440px] w-full mx-auto">
          {loadingData && (
            <div className="mb-4 px-4 py-2.5 rounded-xl bg-white border border-[#EAE3DC] text-xs font-medium text-[#57423A] inline-flex items-center gap-2">
              <Loader2 className="w-3.5 h-3.5 animate-spin text-[#A23F09]" />
              Đang đồng bộ dữ liệu từ Cloud Firestore...
            </div>
          )}

          {activeTab === "dashboard" && (
            <DashboardPage
              users={users}
              recipes={recipes}
              cooksnaps={cooksnaps}
              growthData={growthData}
              onNavigate={setActiveTab}
              onOpenCooksnapReport={handleOpenCooksnapReport}
            />
          )}
          {activeTab === "users" && (
            <UsersPage
              users={users}
              recipes={recipes}
              cooksnaps={cooksnaps}
              onToggleLockUser={(uid, lock, reason) =>
                void handleToggleLockUser(uid, lock, reason)
              }
            />
          )}
          {activeTab === "recipes" && (
            <RecipesPage
              recipes={recipes}
              liveMode={isLive}
              onToggleRecipeStatus={(id, hide, reason) =>
                void handleToggleRecipeStatus(id, hide, reason)
              }
              onDeleteRecipe={(id) => void handleDeleteRecipe(id)}
              onResolveRecipeReport={(recipeId, reportId, decision) =>
                void handleResolveRecipeReport(recipeId, reportId, decision)
              }
            />
          )}
          {activeTab === "cooksnaps" && (
            <CooksnapsPage
              cooksnaps={cooksnaps}
              liveMode={isLive}
              initialSelectedPostId={jumpPostId}
              onClearInitialSelected={() => setJumpPostId(null)}
              onSelectPost={handleSelectPost}
              onTogglePostStatus={(postId, hide, reason) =>
                void handleTogglePostStatus(postId, hide, reason)
              }
              onDeletePost={(postId) => void handleDeletePost(postId)}
              onDeleteComment={(postId, commentId) =>
                void handleDeleteComment(postId, commentId)
              }
              onResolveReport={(postId, reportId, decision) =>
                void handleResolveReport(postId, reportId, decision)
              }
              onQuickLockAuthor={(uid, reason) =>
                void handleToggleLockUser(uid, true, reason)
              }
            />
          )}
          {activeTab === "admins" && (
            <AdminsPage
              admins={admins}
              users={users}
              currentAdminUid={session.uid}
              onAddAdmin={(uid, email, displayName) =>
                void handleAddAdmin(uid, email, displayName)
              }
              onRemoveAdmin={(uid) => void handleRemoveAdmin(uid)}
            />
          )}
        </main>
      </div>

      <ToastBar message={toast} onDismiss={() => setToast(null)} />
    </div>
  );
}

export default App;
