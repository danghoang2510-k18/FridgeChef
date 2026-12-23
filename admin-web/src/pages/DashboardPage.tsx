import {
  AlertTriangle,
  ArrowRight,
  BookOpen,
  Camera,
  Sparkles,
  Users,
} from "lucide-react";
import {
  Bar,
  BarChart,
  CartesianGrid,
  Cell,
  Legend,
  Pie,
  PieChart,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import type {
  AdminCooksnap,
  AdminRecipe,
  AdminUser,
  DailyGrowthPoint,
  NavTab,
} from "../types/admin";

interface DashboardPageProps {
  users: AdminUser[];
  recipes: AdminRecipe[];
  cooksnaps: AdminCooksnap[];
  growthData: DailyGrowthPoint[];
  onNavigate: (tab: NavTab) => void;
  onOpenCooksnapReport: (postId: string) => void;
}

const PIE_COLORS = ["#A23F09", "#366945", "#F47C45", "#D4902A", "#6B5B53"];

export function DashboardPage({
  users,
  recipes,
  cooksnaps,
  growthData,
  onNavigate,
  onOpenCooksnapReport,
}: DashboardPageProps) {
  const publicRecipesCount = recipes.filter((r) => r.status === "public").length;
  const visibleCooksnapsCount = cooksnaps.filter((p) => p.status === "visible").length;
  const pendingCooksnapReports = cooksnaps.flatMap((post) =>
    post.reports
      .filter((r) => r.status === "pending")
      .map((report) => ({
        kind: "cooksnap" as const,
        targetId: post.id,
        title: `${post.authorName} — ${post.caption}`,
        report,
      }))
  );
  const pendingRecipeReports = recipes.flatMap((recipe) =>
    recipe.reports
      .filter((r) => r.status === "pending")
      .map((report) => ({
        kind: "recipe" as const,
        targetId: recipe.id,
        title: `Công thức: ${recipe.title}`,
        report,
      }))
  );
  const pendingReports = [...pendingRecipeReports, ...pendingCooksnapReports];

  const totalComments = cooksnaps.reduce(
    (s, p) => s + Math.max(p.commentsCount, p.comments.length),
    0
  );

  const sourceCounts = [
    {
      label: "Người dùng tự tạo",
      value: recipes.filter((r) => r.source === "user").length,
      color: "bg-[#A23F09]",
    },
    {
      label: "Gợi ý AI",
      value: recipes.filter((r) => r.source === "ai").length,
      color: "bg-[#366945]",
    },
    {
      label: "Catalog mẫu",
      value: recipes.filter((r) => r.source === "catalog").length,
      color: "bg-[#D4902A]",
    },
  ];
  const topContributors = [...users]
    .sort(
      (a, b) =>
        b.publicRecipesCount + b.cooksnapsCount - (a.publicRecipesCount + a.cooksnapsCount)
    )
    .slice(0, 3);

  const categoryCounts = Object.entries(
    recipes.reduce<Record<string, number>>((acc, r) => {
      acc[r.category] = (acc[r.category] || 0) + 1;
      return acc;
    }, {})
  ).map(([name, value]) => ({ name, value }));

  const kpis = [
    {
      label: "Tổng người dùng",
      value: users.length,
      note: `${users.filter((u) => u.status === "locked").length} tài khoản đang khóa`,
      icon: Users,
      accent: "bg-[#FFDBCD] text-[#A23F09]",
      tab: "users" as NavTab,
    },
    {
      label: "Công thức công khai",
      value: publicRecipesCount,
      note: `${recipes.filter((r) => r.source === "user").length} do người dùng tạo`,
      icon: BookOpen,
      accent: "bg-[#E7F0E5] text-[#366945]",
      tab: "recipes" as NavTab,
    },
    {
      label: "Bài Cooksnap",
      value: visibleCooksnapsCount,
      note: `${totalComments} bình luận`,
      icon: Camera,
      accent: "bg-[#FFDDB6] text-[#845400]",
      tab: "cooksnaps" as NavTab,
    },
    {
      label: "Báo cáo chờ xử lý",
      value: pendingReports.length,
      note: "Cần duyệt trong cộng đồng",
      icon: AlertTriangle,
      accent: "bg-[#FFDAD6] text-[#D9534F]",
      tab: "cooksnaps" as NavTab,
    },
  ];

  return (
    <div className="space-y-6">
      <div className="grid grid-cols-1 sm:grid-cols-2 xl:grid-cols-4 gap-4">
        {kpis.map(({ label, value, note, icon: Icon, accent, tab }) => (
          <button
            key={label}
            type="button"
            onClick={() => onNavigate(tab)}
            className="text-left bg-white border border-[#EAE3DC] rounded-2xl p-5 hover:border-[#CBBFB5] transition-colors cursor-pointer"
          >
            <div className="flex items-center justify-between gap-3">
              <span className="text-xs font-semibold text-[#57423A]">{label}</span>
              <span className={`w-9 h-9 rounded-xl flex items-center justify-center ${accent}`}>
                <Icon className="w-[18px] h-[18px]" />
              </span>
            </div>
            <p className="text-3xl font-extrabold text-[#1B1C1C] mt-3">{value}</p>
            <p className="text-xs text-[#777777] mt-1">{note}</p>
          </button>
        ))}
      </div>

      <div className="grid grid-cols-1 xl:grid-cols-3 gap-5">
        <div className="xl:col-span-2 bg-white border border-[#EAE3DC] rounded-2xl p-5">
          <div className="mb-4">
            <h2 className="text-base font-bold text-[#1B1C1C]">Nội dung mới 7 ngày gần nhất</h2>
            <p className="text-xs text-[#777777] mt-0.5">Số bài Cooksnap và công thức được tạo mới mỗi ngày</p>
          </div>
          <div className="h-[260px]">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={growthData} barGap={6}>
                <CartesianGrid strokeDasharray="3 3" stroke="#EAE3DC" vertical={false} />
                <XAxis dataKey="date" tick={{ fill: "#57423A", fontSize: 12 }} axisLine={false} tickLine={false} />
                <YAxis tick={{ fill: "#57423A", fontSize: 12 }} axisLine={false} tickLine={false} />
                <Tooltip
                  contentStyle={{
                    borderRadius: 12,
                    border: "1px solid #EAE3DC",
                    backgroundColor: "#FFFFFF",
                    fontSize: 12,
                  }}
                />
                <Legend wrapperStyle={{ fontSize: 12 }} />
                <Bar dataKey="cooksnaps" name="Cooksnap" fill="#A23F09" radius={[6, 6, 0, 0]} />
                <Bar dataKey="recipes" name="Công thức" fill="#366945" radius={[6, 6, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div>
        </div>

        <div className="bg-white border border-[#EAE3DC] rounded-2xl p-5">
          <div className="mb-4">
            <h2 className="text-base font-bold text-[#1B1C1C]">Phân bố danh mục món</h2>
            <p className="text-xs text-[#777777] mt-0.5">Theo {recipes.length} công thức trong hệ thống</p>
          </div>
          <div className="h-[210px]">
            <ResponsiveContainer width="100%" height="100%">
              <PieChart>
                <Pie
                  data={categoryCounts}
                  dataKey="value"
                  nameKey="name"
                  cx="50%"
                  cy="50%"
                  innerRadius={52}
                  outerRadius={80}
                  paddingAngle={2}
                >
                  {categoryCounts.map((entry, idx) => (
                    <Cell key={entry.name} fill={PIE_COLORS[idx % PIE_COLORS.length]} />
                  ))}
                </Pie>
                <Tooltip
                  contentStyle={{
                    borderRadius: 12,
                    border: "1px solid #EAE3DC",
                    fontSize: 12,
                  }}
                />
              </PieChart>
            </ResponsiveContainer>
          </div>
          <div className="grid grid-cols-2 gap-x-3 gap-y-1.5 mt-2">
            {categoryCounts.map((entry, idx) => (
              <div key={entry.name} className="flex items-center justify-between text-xs text-[#57423A]">
                <span className="flex items-center gap-1.5 truncate">
                  <span
                    className="w-2.5 h-2.5 rounded-full shrink-0"
                    style={{ backgroundColor: PIE_COLORS[idx % PIE_COLORS.length] }}
                  />
                  <span className="truncate">{entry.name}</span>
                </span>
                <span className="font-semibold text-[#1B1C1C]">{entry.value}</span>
              </div>
            ))}
          </div>
        </div>
      </div>

      <div className="grid grid-cols-1 xl:grid-cols-3 gap-5">
        <div className="xl:col-span-2 bg-white border border-[#EAE3DC] rounded-2xl p-5">
          <div className="flex items-center justify-between gap-3 mb-4">
            <div>
              <h2 className="text-base font-bold text-[#1B1C1C]">Báo cáo mới cần duyệt</h2>
              <p className="text-xs text-[#777777] mt-0.5">
                Từ community_reports & recipe_reports
              </p>
            </div>
            <button
              type="button"
              onClick={() => onNavigate("cooksnaps")}
              className="text-xs font-semibold text-[#A23F09] flex items-center gap-1 hover:underline cursor-pointer"
            >
              Xem tất cả
              <ArrowRight className="w-3.5 h-3.5" />
            </button>
          </div>

          {pendingReports.length === 0 ? (
            <div className="py-8 text-center text-sm text-[#366945] bg-[#E7F0E5] rounded-xl font-medium">
              Hiện không còn báo cáo nào chờ xử lý.
            </div>
          ) : (
            <div className="divide-y divide-[#EAE3DC]">
              {pendingReports.slice(0, 5).map(({ kind, targetId, title, report }) => (
                <div
                  key={report.id}
                  className="py-3.5 flex items-center justify-between gap-4"
                >
                  <div className="min-w-0">
                    <p className="text-sm font-semibold text-[#1B1C1C] truncate">
                      {title}
                    </p>
                    <p className="text-xs text-[#57423A] mt-0.5 truncate">
                      {kind === "recipe" ? "Công thức" : "Cooksnap"} · Lý do: {report.reason} · Báo bởi {report.reporterName}
                    </p>
                  </div>
                  <button
                    type="button"
                    onClick={() =>
                      kind === "recipe"
                        ? onNavigate("recipes")
                        : onOpenCooksnapReport(targetId)
                    }
                    className="h-8 px-3 rounded-lg bg-[#FFF5EB] border border-[#EAE3DC] text-xs font-semibold text-[#A23F09] hover:bg-[#FFDBCD] shrink-0 cursor-pointer"
                  >
                    Xem & xử lý
                  </button>
                </div>
              ))}
            </div>
          )}
        </div>

        <div className="bg-white border border-[#EAE3DC] rounded-2xl p-5 flex flex-col justify-between">
          <div>
            <div className="flex items-center gap-2.5 mb-4">
              <div className="w-9 h-9 rounded-xl bg-[#FFF5EB] text-[#A23F09] flex items-center justify-center">
                <Sparkles className="w-[18px] h-[18px]" />
              </div>
              <div>
                <h2 className="text-base font-bold text-[#1B1C1C]">Nguồn công thức</h2>
                <p className="text-xs text-[#777777]">Phân bố theo cách tạo</p>
              </div>
            </div>

            <div className="space-y-3 text-sm">
              {sourceCounts.map(({ label, value, color }) => {
                const pct =
                  recipes.length > 0 ? Math.round((value / recipes.length) * 100) : 0;
                return (
                  <div key={label}>
                    <div className="flex items-center justify-between mb-1">
                      <span className="text-xs text-[#57423A] font-medium">{label}</span>
                      <span className="text-xs font-bold text-[#1B1C1C]">
                        {value} ({pct}%)
                      </span>
                    </div>
                    <div className="w-full h-2 rounded-full bg-[#F6F3F2] overflow-hidden">
                      <div
                        className={`h-full rounded-full ${color}`}
                        style={{ width: `${pct}%` }}
                      />
                    </div>
                  </div>
                );
              })}
            </div>
          </div>

          <div className="mt-5 pt-4 border-t border-[#EAE3DC]">
            <p className="text-[11px] font-bold text-[#57423A] uppercase tracking-wide mb-2.5">
              Thành viên tích cực nhất
            </p>
            <div className="space-y-2">
              {topContributors.length === 0 ? (
                <p className="text-xs text-[#777777]">Chưa có dữ liệu tác giả.</p>
              ) : (
                topContributors.map((u) => (
                  <div
                    key={u.uid}
                    className="flex items-center justify-between gap-2 text-xs"
                  >
                    <div className="flex items-center gap-2 min-w-0">
                      <span
                        className="w-6 h-6 rounded-full text-white text-[10px] font-bold flex items-center justify-center shrink-0"
                        style={{ backgroundColor: u.avatarBg }}
                      >
                        {u.avatarInitials}
                      </span>
                      <span className="font-semibold text-[#1B1C1C] truncate">
                        {u.displayName}
                      </span>
                    </div>
                    <span className="text-[#57423A] shrink-0">
                      {u.publicRecipesCount} CT · {u.cooksnapsCount} CS
                    </span>
                  </div>
                ))
              )}
            </div>
          </div>
        </div>
      </div>
    </div>
  );
}
