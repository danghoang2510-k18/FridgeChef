import {
  BookOpen,
  Camera,
  ChefHat,
  Flag,
  LayoutDashboard,
  LogOut,
  ShieldCheck,
  Users,
} from "lucide-react";
import type { NavTab } from "../types/admin";

interface SidebarProps {
  activeTab: NavTab;
  onSelectTab: (tab: NavTab) => void;
  pendingReportsCount: number;
  pendingRecipeReportsCount: number;
  adminEmail: string;
  onLogout: () => void;
}

const NAV_ITEMS: { id: NavTab; label: string; icon: typeof LayoutDashboard }[] = [
  { id: "dashboard", label: "Tổng quan", icon: LayoutDashboard },
  { id: "users", label: "Người dùng", icon: Users },
  { id: "recipes", label: "Công thức", icon: BookOpen },
  { id: "cooksnaps", label: "Cooksnap", icon: Camera },
  { id: "reports", label: "Báo cáo", icon: Flag },
  { id: "admins", label: "Quản trị viên", icon: ShieldCheck },
];

export function Sidebar({
  activeTab,
  onSelectTab,
  pendingReportsCount,
  pendingRecipeReportsCount,
  adminEmail,
  onLogout,
}: SidebarProps) {
  return (
    <aside className="w-64 shrink-0 bg-white border-r border-[#EAE3DC] flex flex-col justify-between sticky top-0 h-screen">
      <div>
        <div className="h-[72px] px-5 flex items-center gap-3 border-b border-[#EAE3DC]">
          <div className="w-9 h-9 rounded-xl bg-[#A23F09] text-white flex items-center justify-center shrink-0">
            <ChefHat className="w-5 h-5" />
          </div>
          <div className="min-w-0">
            <p className="text-[15px] font-bold text-[#1B1C1C] leading-tight truncate">BếpAI Admin</p>
            <p className="text-[11px] text-[#57423A] truncate">Quản trị FridgeChef</p>
          </div>
        </div>

        <nav className="p-3 space-y-1">
          {NAV_ITEMS.map(({ id, label, icon: Icon }) => {
            const active = activeTab === id;
            return (
              <button
                key={id}
                type="button"
                onClick={() => onSelectTab(id)}
                className={`w-full flex items-center justify-between px-3.5 py-2.5 rounded-xl text-sm font-medium transition-colors cursor-pointer ${
                  active
                    ? "bg-[#FFDBCD] text-[#A23F09] font-semibold"
                    : "text-[#57423A] hover:bg-[#FCF9F8] hover:text-[#1B1C1C]"
                }`}
              >
                <span className="flex items-center gap-3">
                  <Icon className="w-[18px] h-[18px]" />
                  {label}
                </span>
                {id === "recipes" && pendingRecipeReportsCount > 0 && (
                  <span className="min-w-[22px] h-5 px-1.5 rounded-full bg-[#D9534F] text-white text-[11px] font-bold flex items-center justify-center">
                    {pendingRecipeReportsCount}
                  </span>
                )}
                {id === "cooksnaps" && pendingReportsCount > 0 && (
                  <span className="min-w-[22px] h-5 px-1.5 rounded-full bg-[#D9534F] text-white text-[11px] font-bold flex items-center justify-center">
                    {pendingReportsCount}
                  </span>
                )}
                {id === "reports" && pendingReportsCount + pendingRecipeReportsCount > 0 && (
                  <span className="min-w-[22px] h-5 px-1.5 rounded-full bg-[#D9534F] text-white text-[11px] font-bold flex items-center justify-center">
                    {pendingReportsCount + pendingRecipeReportsCount}
                  </span>
                )}
              </button>
            );
          })}
        </nav>
      </div>

      <div className="p-4 border-t border-[#EAE3DC]">
        <div className="px-3 py-2.5 rounded-xl bg-[#FFF5EB] mb-2.5">
          <p className="text-xs font-semibold text-[#1B1C1C] truncate">Quản trị viên</p>
          <p className="text-[11px] text-[#57423A] truncate mt-0.5">{adminEmail}</p>
        </div>
        <button
          type="button"
          onClick={onLogout}
          className="w-full flex items-center justify-center gap-2 py-2 px-3 rounded-xl border border-[#EAE3DC] text-xs font-semibold text-[#57423A] hover:bg-[#FCF9F8] hover:text-[#D9534F] transition-colors cursor-pointer"
        >
          <LogOut className="w-3.5 h-3.5" />
          Đăng xuất
        </button>
      </div>
    </aside>
  );
}
