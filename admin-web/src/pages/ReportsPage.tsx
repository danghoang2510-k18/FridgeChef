import { useMemo, useState } from "react";
import {
  AlertTriangle,
  CheckCircle2,
  ExternalLink,
  Flag,
  Search,
  Trash2,
  X,
  XCircle,
} from "lucide-react";
import { ConfirmModal } from "../components/ConfirmModal";
import type { AdminReportItem } from "../types/admin";

interface ReportsPageProps {
  reports: AdminReportItem[];
  onResolveReport: (
    targetType: "cooksnap" | "recipe",
    targetId: string,
    reportId: string,
    decision: "resolved" | "dismissed",
    deleteTarget: boolean
  ) => void;
  onOpenTarget: (targetType: "cooksnap" | "recipe", targetId: string) => void;
}

const STATUS_BADGES: Record<
  AdminReportItem["status"],
  { label: string; className: string }
> = {
  pending: {
    label: "Chờ duyệt",
    className: "bg-[#FFDAD6] text-[#D9534F]",
  },
  resolved: {
    label: "Đã xử lý",
    className: "bg-[#E7F0E5] text-[#366945]",
  },
  dismissed: {
    label: "Đã bỏ qua",
    className: "bg-[#EAE3DC] text-[#57423A]",
  },
};

export function ReportsPage({
  reports,
  onResolveReport,
  onOpenTarget,
}: ReportsPageProps) {
  const [statusFilter, setStatusFilter] = useState<
    "all" | "pending" | "resolved" | "dismissed"
  >("all");
  const [typeFilter, setTypeFilter] = useState<"all" | "cooksnap" | "recipe">(
    "all"
  );
  const [query, setQuery] = useState("");
  const [confirmItem, setConfirmItem] = useState<AdminReportItem | null>(null);

  const counts = useMemo(() => {
    const pending = reports.filter((r) => r.status === "pending").length;
    const resolved = reports.filter((r) => r.status === "resolved").length;
    const dismissed = reports.filter((r) => r.status === "dismissed").length;
    return {
      total: reports.length,
      pending,
      resolved,
      dismissed,
    };
  }, [reports]);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return reports.filter((r) => {
      if (statusFilter !== "all" && r.status !== statusFilter) return false;
      if (typeFilter !== "all" && r.targetType !== typeFilter) return false;
      if (!q) return true;
      return (
        r.reason.toLowerCase().includes(q) ||
        r.targetTitle.toLowerCase().includes(q) ||
        r.targetAuthorName.toLowerCase().includes(q) ||
        r.reporterName.toLowerCase().includes(q)
      );
    });
  }, [reports, statusFilter, typeFilter, query]);

  const kpis = [
    {
      label: "Tổng phiếu báo cáo",
      value: counts.total,
      icon: Flag,
      accent: "bg-[#FFDBCD] text-[#A23F09]",
    },
    {
      label: "Chờ duyệt",
      value: counts.pending,
      icon: AlertTriangle,
      accent: "bg-[#FFDAD6] text-[#D9534F]",
    },
    {
      label: "Đã xử lý",
      value: counts.resolved,
      icon: CheckCircle2,
      accent: "bg-[#E7F0E5] text-[#366945]",
    },
    {
      label: "Đã bỏ qua",
      value: counts.dismissed,
      icon: XCircle,
      accent: "bg-[#F6F3F2] text-[#57423A]",
    },
  ];

  return (
    <div className="space-y-4">
      <div className="grid grid-cols-2 lg:grid-cols-4 gap-4">
        {kpis.map(({ label, value, icon: Icon, accent }) => (
          <div
            key={label}
            className="bg-white border border-[#EAE3DC] rounded-2xl p-4 flex items-center justify-between gap-3"
          >
            <div>
              <p className="text-xs font-medium text-[#57423A]">{label}</p>
              <p className="text-2xl font-bold text-[#1B1C1C] mt-1">{value}</p>
            </div>
            <div
              className={`w-10 h-10 rounded-xl flex items-center justify-center shrink-0 ${accent}`}
            >
              <Icon className="w-5 h-5" />
            </div>
          </div>
        ))}
      </div>

      <div className="bg-white border border-[#EAE3DC] rounded-2xl p-4 flex flex-wrap items-center justify-between gap-3">
        <div className="inline-flex flex-wrap p-1 rounded-xl bg-[#FCF9F8] border border-[#EAE3DC] gap-1">
          {(
            [
              { id: "all", label: `Tất cả (${counts.total})` },
              { id: "pending", label: `Chờ duyệt (${counts.pending})` },
              { id: "resolved", label: `Đã xử lý (${counts.resolved})` },
              { id: "dismissed", label: `Đã bỏ qua (${counts.dismissed})` },
            ] as const
          ).map((item) => (
            <button
              key={item.id}
              type="button"
              onClick={() => setStatusFilter(item.id)}
              className={`px-3.5 py-1.5 rounded-lg text-xs font-semibold transition-colors cursor-pointer ${
                statusFilter === item.id
                  ? item.id === "pending"
                    ? "bg-white text-[#D9534F] border border-[#EAE3DC]"
                    : item.id === "resolved"
                      ? "bg-white text-[#366945] border border-[#EAE3DC]"
                      : "bg-white text-[#A23F09] border border-[#EAE3DC]"
                  : "text-[#57423A]"
              }`}
            >
              {item.label}
            </button>
          ))}
        </div>

        <div className="flex flex-wrap items-center gap-2.5 flex-1 justify-end min-w-[260px]">
          <select
            value={typeFilter}
            onChange={(e) =>
              setTypeFilter(e.target.value as "all" | "cooksnap" | "recipe")
            }
            className="h-10 px-3 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm outline-none focus:border-[#A23F09]"
          >
            <option value="all">Mọi loại</option>
            <option value="cooksnap">Cooksnap</option>
            <option value="recipe">Công thức</option>
          </select>

          <div className="relative min-w-[220px] flex-1 max-w-sm">
            <Search className="w-4 h-4 text-[#777777] absolute left-3.5 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Tìm theo lý do, nội dung hoặc người báo cáo..."
              className="w-full h-10 pl-10 pr-3.5 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm outline-none focus:border-[#A23F09]"
            />
          </div>
        </div>
      </div>

      <div className="bg-white border border-[#EAE3DC] rounded-2xl overflow-hidden">
        {filtered.length === 0 ? (
          <div className="py-14 text-center text-sm text-[#777777]">
            Không có phiếu báo cáo nào khớp với bộ lọc hiện tại.
          </div>
        ) : (
          <div className="divide-y divide-[#EAE3DC]">
            {filtered.map((r) => {
              const badge = STATUS_BADGES[r.status];
              return (
                <div
                  key={`${r.targetType}-${r.id}`}
                  className="p-4 flex flex-wrap items-start justify-between gap-4 hover:bg-[#FFF5EB]/50 transition-colors"
                >
                  <div className="min-w-0 flex-1 space-y-1.5">
                    <div className="flex flex-wrap items-center gap-2">
                      <span
                        className={`px-2.5 py-0.5 rounded-full text-[11px] font-bold ${badge.className}`}
                      >
                        {badge.label}
                      </span>
                      <span className="px-2.5 py-0.5 rounded-full text-[11px] font-semibold bg-[#F6F3F2] text-[#57423A]">
                        {r.targetType === "cooksnap" ? "Cooksnap" : "Công thức"}
                      </span>
                      {!r.targetExists && (
                        <span className="px-2.5 py-0.5 rounded-full text-[11px] font-semibold bg-[#1B1C1C]/10 text-[#57423A]">
                          Nội dung đã bị xóa
                        </span>
                      )}
                      <span className="text-xs text-[#777777]">
                        Báo bởi <strong>{r.reporterName}</strong> ·{" "}
                        {r.createdAt || "—"}
                      </span>
                    </div>

                    <p className="text-sm font-bold text-[#1B1C1C]">
                      Lý do: {r.reason}
                    </p>

                    <p className="text-xs text-[#57423A]">
                      {r.targetType === "cooksnap" ? "Bài" : "Công thức"} của{" "}
                      <strong>{r.targetAuthorName}</strong>: “{r.targetTitle}”
                    </p>

                    {r.status !== "pending" && (
                      <p className="text-[11px] text-[#366945] font-medium">
                        Xử lý bởi {r.handledBy ?? "Quản trị viên"}
                        {r.handledAt ? ` · ${r.handledAt}` : ""}
                      </p>
                    )}
                  </div>

                  <div className="flex flex-wrap items-center gap-2 shrink-0">
                    {r.targetExists && (
                      <button
                        type="button"
                        onClick={() => onOpenTarget(r.targetType, r.targetId)}
                        className="h-8 px-3 rounded-lg border border-[#EAE3DC] text-xs font-semibold text-[#1B1C1C] hover:bg-[#FFF5EB] cursor-pointer inline-flex items-center gap-1"
                      >
                        <ExternalLink className="w-3.5 h-3.5" /> Mở nội dung
                      </button>
                    )}

                    {r.status === "pending" && (
                      <>
                        <button
                          type="button"
                          onClick={() =>
                            onResolveReport(
                              r.targetType,
                              r.targetId,
                              r.id,
                              "dismissed",
                              false
                            )
                          }
                          className="h-8 px-3 rounded-lg border border-[#EAE3DC] text-xs font-semibold text-[#57423A] hover:bg-[#F6F3F2] cursor-pointer inline-flex items-center gap-1"
                        >
                          <X className="w-3.5 h-3.5" /> Bỏ qua
                        </button>
                        {r.targetExists ? (
                          <button
                            type="button"
                            onClick={() => setConfirmItem(r)}
                            className="h-8 px-3 rounded-lg bg-[#D9534F] text-white text-xs font-semibold hover:bg-[#C34541] cursor-pointer inline-flex items-center gap-1"
                          >
                            <Trash2 className="w-3.5 h-3.5" />
                            {r.targetType === "cooksnap"
                              ? "Xóa bài"
                              : "Xóa công thức"}
                          </button>
                        ) : (
                          <button
                            type="button"
                            onClick={() =>
                              onResolveReport(
                                r.targetType,
                                r.targetId,
                                r.id,
                                "resolved",
                                false
                              )
                            }
                            className="h-8 px-3 rounded-lg bg-[#366945] text-white text-xs font-semibold hover:bg-[#2C5638] cursor-pointer inline-flex items-center gap-1"
                          >
                            <CheckCircle2 className="w-3.5 h-3.5" /> Đóng báo cáo
                          </button>
                        )}
                      </>
                    )}
                  </div>
                </div>
              );
            })}
          </div>
        )}
      </div>

      <ConfirmModal
        open={Boolean(confirmItem)}
        title={
          confirmItem?.targetType === "recipe"
            ? "Xóa công thức bị báo cáo?"
            : "Xóa bài bị báo cáo?"
        }
        description={
          confirmItem?.targetType === "recipe"
            ? "Công thức sẽ bị xóa vĩnh viễn khỏi danh mục công khai và phiếu báo cáo được lưu lại với trạng thái đã xử lý."
            : "Bài đăng sẽ bị xóa vĩnh viễn và phiếu báo cáo được lưu lại với trạng thái đã xử lý."
        }
        confirmLabel={
          confirmItem?.targetType === "recipe" ? "Xóa công thức" : "Xóa bài"
        }
        tone="danger"
        requireReason={false}
        onCancel={() => setConfirmItem(null)}
        onConfirm={() => {
          if (!confirmItem) return;
          onResolveReport(
            confirmItem.targetType,
            confirmItem.targetId,
            confirmItem.id,
            "resolved",
            true
          );
          setConfirmItem(null);
        }}
      />
    </div>
  );
}
