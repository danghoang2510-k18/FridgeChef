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
import { ReportsPage } from "./pages/ReportsPage";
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
  AdminReportItem,
  AdminUser,
  DailyGrowthPoint,
  NavTab,
} from "./types/admin";

function buildMockReports(
  cooksnaps: AdminCooksnap[],
  recipes: AdminRecipe[]
): AdminReportItem[] {
  const fromPosts: AdminReportItem[] = cooksnaps.flatMap((post) =>
    post.reports.map((rep) => ({
      id: rep.id,
      targetType: "cooksnap" as const,
      targetId: post.id,
      targetTitle: post.caption,
      targetAuthorName: post.authorName,
      targetExists: true,
      reporterUid: rep.reporterUid,
      reporterName: rep.reporterName,
      reason: rep.reason,
      status: rep.status,
      createdAt: rep.createdAt,
    }))
  );
  const fromRecipes: AdminReportItem[] = recipes.flatMap((recipe) =>
    recipe.reports.map((rep) => ({
      id: rep.id,
      targetType: "recipe" as const,
      targetId: recipe.id,
      targetTitle: recipe.title,
      targetAuthorName: recipe.ownerName,
      targetExists: true,
      reporterUid: rep.reporterUid,
      reporterName: rep.reporterName,
      reason: rep.reason,
      status: rep.status,
      createdAt: rep.createdAt,
    }))
  );
  return [...fromPosts, ...fromRecipes].sort((a, b) => {
    const ap = a.status === "pending" ? 0 : 1;
    const bp = b.status === "pending" ? 0 : 1;
    if (ap !== bp) return ap - bp;
    return b.createdAt.localeCompare(a.createdAt);
  });
}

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
  reports: {
    title: "Lịch sử phiếu báo cáo",
    subtitle: "Toàn bộ phiếu community_reports và recipe_reports (kể cả sau khi xóa bài hoặc công thức)",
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
  const [reports, setReports] = useState<AdminReportItem[]>(() =>
    buildMockReports(INITIAL_COOKSNAPS, INITIAL_RECIPES)
  );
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
      setReports(data.reports);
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
      setReports([]);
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
    setReports((prev) =>
      prev.map((rep) =>
        rep.targetType === "recipe" && rep.targetId === id
          ? { ...rep, targetExists: false }
          : rep
      )
    );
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
    setReports((prev) =>
      prev.map((rep) =>
        rep.targetType === "cooksnap" && rep.targetId === postId
          ? { ...rep, targetExists: false }
          : rep
      )
    );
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
    setReports((prev) =>
      prev.map((rep) => {
        if (rep.targetType === "cooksnap" && rep.id === reportId) {
          return {
            ...rep,
            status: decision,
            handledBy: session?.email ?? "Quản trị viên",
            handledAt: "Vừa xong",
            targetExists: deletePost ? false : rep.targetExists,
          };
        }
        if (deletePost && rep.targetType === "cooksnap" && rep.targetId === postId) {
          return { ...rep, targetExists: false };
        }
        return rep;
      })
    );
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
    setReports((prev) =>
      prev.map((rep) => {
        if (rep.targetType === "recipe" && rep.id === reportId) {
          return {
            ...rep,
            status: decision,
            handledBy: session?.email ?? "Quản trị viên",
            handledAt: "Vừa xong",
            targetExists: deleteRecipe ? false : rep.targetExists,
          };
        }
        if (deleteRecipe && rep.targetType === "recipe" && rep.targetId === recipeId) {
          return { ...rep, targetExists: false };
        }
        return rep;
      })
    );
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
              onDeleteRecipe={(id) => void handleDeleteRecipe(id)}
              onResolveRecipeReport={(recipeId, reportId, decision, deleteRecipe) =>
                void handleResolveRecipeReport(
                  recipeId,
                  reportId,
                  decision,
                  deleteRecipe
                )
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
              onDeletePost={(postId) => void handleDeletePost(postId)}
              onDeleteComment={(postId, commentId) =>
                void handleDeleteComment(postId, commentId)
              }
              onResolveReport={(postId, reportId, decision, deletePost) =>
                void handleResolveReport(postId, reportId, decision, deletePost)
              }
              onQuickLockAuthor={(uid, reason) =>
                void handleToggleLockUser(uid, true, reason)
              }
            />
          )}
          {activeTab === "reports" && (
            <ReportsPage
              reports={reports}
              onResolveReport={(
                targetType,
                targetId,
                reportId,
                decision,
                deleteTarget
              ) => {
                if (targetType === "cooksnap") {
                  void handleResolveReport(
                    targetId,
                    reportId,
                    decision,
                    deleteTarget
                  );
                } else {
                  void handleResolveRecipeReport(
                    targetId,
                    reportId,
                    decision,
                    deleteTarget
                  );
                }
              }}
              onOpenTarget={(targetType, targetId) => {
                if (targetType === "cooksnap") {
                  setJumpPostId(targetId);
                  setActiveTab("cooksnaps");
                } else {
                  setActiveTab("recipes");
                }
              }}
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
