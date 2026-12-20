import { useMemo, useState } from "react";
import { Clock, Eye, EyeOff, Search, Star, Trash2 } from "lucide-react";
import type { AdminRecipe } from "../types/admin";
import { DetailDrawer } from "../components/DetailDrawer";
import { ConfirmModal } from "../components/ConfirmModal";
import { FirestorePhoto } from "../components/FirestorePhoto";

interface RecipesPageProps {
  recipes: AdminRecipe[];
  liveMode: boolean;
  onToggleRecipeStatus: (id: string, hide: boolean, reason: string) => void;
  onDeleteRecipe: (id: string) => void;
}

const SOURCE_LABELS = {
  user: "Người dùng",
  ai: "Gợi ý AI",
  catalog: "Catalog mẫu",
};

export function RecipesPage({
  recipes,
  liveMode,
  onToggleRecipeStatus,
  onDeleteRecipe,
}: RecipesPageProps) {
  const [query, setQuery] = useState("");
  const [categoryFilter, setCategoryFilter] = useState("all");
  const [sourceFilter, setSourceFilter] = useState("all");
  const [statusFilter, setStatusFilter] = useState("all");
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [modalAction, setModalAction] = useState<
    { type: "hide" | "restore" | "delete"; recipe: AdminRecipe } | null
  >(null);

  const filtered = useMemo(() => {
    const q = query.trim().toLowerCase();
    return recipes.filter((r) => {
      if (categoryFilter !== "all" && r.category !== categoryFilter) return false;
      if (sourceFilter !== "all" && r.source !== sourceFilter) return false;
      if (statusFilter !== "all" && r.status !== statusFilter) return false;
      if (!q) return true;
      return (
        r.title.toLowerCase().includes(q) ||
        r.ownerName.toLowerCase().includes(q)
      );
    });
  }, [recipes, query, categoryFilter, sourceFilter, statusFilter]);

  const selected = recipes.find((r) => r.id === selectedId) ?? null;

  const avgRating = (r: AdminRecipe) =>
    r.ratingCount > 0 ? (r.ratingSum / r.ratingCount).toFixed(1) : "—";

  return (
    <div className="space-y-4">
      <div className="bg-white border border-[#EAE3DC] rounded-2xl p-4 flex flex-wrap items-center gap-3">
        <div className="relative flex-1 min-w-[220px]">
          <Search className="w-4 h-4 text-[#777777] absolute left-3.5 top-1/2 -translate-y-1/2" />
          <input
            type="text"
            value={query}
            onChange={(e) => setQuery(e.target.value)}
            placeholder="Tìm theo tên công thức hoặc tác giả..."
            className="w-full h-10 pl-10 pr-3.5 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm outline-none focus:border-[#A23F09]"
          />
        </div>

        <select
          value={categoryFilter}
          onChange={(e) => setCategoryFilter(e.target.value)}
          className="h-10 px-3 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm outline-none focus:border-[#A23F09]"
        >
          <option value="all">Mọi danh mục</option>
          <option value="Món mặn">Món mặn</option>
          <option value="Canh & Lẩu">Canh & Lẩu</option>
          <option value="Món xào">Món xào</option>
          <option value="Bữa sáng">Bữa sáng</option>
          <option value="Ăn vặt">Ăn vặt</option>
        </select>

        <select
          value={sourceFilter}
          onChange={(e) => setSourceFilter(e.target.value)}
          className="h-10 px-3 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm outline-none focus:border-[#A23F09]"
        >
          <option value="all">Mọi nguồn</option>
          <option value="user">Người dùng</option>
          <option value="ai">Gợi ý AI</option>
          <option value="catalog">Catalog mẫu</option>
        </select>

        <select
          value={statusFilter}
          onChange={(e) => setStatusFilter(e.target.value)}
          className="h-10 px-3 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm outline-none focus:border-[#A23F09]"
        >
          <option value="all">Mọi trạng thái</option>
          <option value="public">Công khai</option>
          <option value="hidden">Đã ẩn</option>
        </select>
      </div>

      <div className="bg-white border border-[#EAE3DC] rounded-2xl overflow-hidden">
        <div className="overflow-x-auto">
          <table className="w-full text-left border-collapse">
            <thead>
              <tr className="bg-[#FCF9F8] border-b border-[#EAE3DC] text-xs font-semibold text-[#57423A]">
                <th className="py-3.5 px-4">Công thức</th>
                <th className="py-3.5 px-4">Tác giả</th>
                <th className="py-3.5 px-4">Danh mục</th>
                <th className="py-3.5 px-4">Nguồn</th>
                <th className="py-3.5 px-4 text-center">Đánh giá</th>
                <th className="py-3.5 px-4">Trạng thái</th>
                <th className="py-3.5 px-4 text-right">Thao tác</th>
              </tr>
            </thead>
            <tbody className="divide-y divide-[#EAE3DC] text-sm">
              {filtered.length === 0 ? (
                <tr>
                  <td colSpan={7} className="py-10 text-center text-[#777777]">
                    Không tìm thấy công thức phù hợp.
                  </td>
                </tr>
              ) : (
                filtered.map((r) => (
                  <tr
                    key={r.id}
                    onClick={() => setSelectedId(r.id)}
                    className="hover:bg-[#FFF5EB]/60 cursor-pointer transition-colors"
                  >
                    <td className="py-3.5 px-4">
                      <div className="flex items-center gap-3">
                        <div
                          className="w-12 h-10 rounded-xl flex items-center justify-center text-[10px] font-bold text-[#57423A] shrink-0 border border-[#EAE3DC]"
                          style={{ backgroundColor: r.imageTint }}
                        >
                          {r.imageTag}
                        </div>
                        <div className="min-w-0">
                          <p className="font-semibold text-[#1B1C1C] truncate">{r.title}</p>
                          <p className="text-xs text-[#777777] flex items-center gap-1 mt-0.5">
                            <Clock className="w-3 h-3" />
                            {r.prepMinutes + r.cookMinutes} phút · {r.servings} phần
                          </p>
                        </div>
                      </div>
                    </td>
                    <td className="py-3.5 px-4 text-[#57423A]">{r.ownerName}</td>
                    <td className="py-3.5 px-4 text-[#57423A]">{r.category}</td>
                    <td className="py-3.5 px-4">
                      <span className="inline-flex px-2.5 py-1 rounded-full text-xs font-medium bg-[#F6F3F2] text-[#57423A]">
                        {SOURCE_LABELS[r.source]}
                      </span>
                    </td>
                    <td className="py-3.5 px-4 text-center">
                      <span className="inline-flex items-center gap-1 font-semibold text-[#1B1C1C]">
                        <Star className="w-3.5 h-3.5 fill-[#E9A23B] text-[#E9A23B]" />
                        {avgRating(r)}
                        <span className="text-xs font-normal text-[#777777]">({r.ratingCount})</span>
                      </span>
                    </td>
                    <td className="py-3.5 px-4">
                      {r.status === "public" ? (
                        <span className="inline-flex px-2.5 py-1 rounded-full text-xs font-semibold bg-[#E7F0E5] text-[#366945]">
                          Công khai
                        </span>
                      ) : (
                        <span className="inline-flex px-2.5 py-1 rounded-full text-xs font-semibold bg-[#FFDAD6] text-[#D9534F]">
                          Đã ẩn
                        </span>
                      )}
                    </td>
                    <td
                      className="py-3.5 px-4 text-right"
                      onClick={(e) => e.stopPropagation()}
                    >
                      <div className="inline-flex items-center gap-1.5">
                        <button
                          type="button"
                          onClick={() =>
                            setModalAction({
                              type: r.status === "public" ? "hide" : "restore",
                              recipe: r,
                            })
                          }
                          className="h-8 px-2.5 rounded-lg border border-[#EAE3DC] text-xs font-semibold text-[#57423A] hover:bg-[#FFF5EB] cursor-pointer inline-flex items-center gap-1"
                        >
                          {r.status === "public" ? (
                            <>
                              <EyeOff className="w-3.5 h-3.5" /> Ẩn
                            </>
                          ) : (
                            <>
                              <Eye className="w-3.5 h-3.5" /> Hiện
                            </>
                          )}
                        </button>
                        <button
                          type="button"
                          aria-label="Xóa công thức"
                          onClick={() => setModalAction({ type: "delete", recipe: r })}
                          className="w-8 h-8 rounded-lg border border-[#EAE3DC] text-[#D9534F] hover:bg-[#FFDAD6] flex items-center justify-center cursor-pointer"
                        >
                          <Trash2 className="w-3.5 h-3.5" />
                        </button>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      <DetailDrawer
        open={Boolean(selected)}
        title={selected?.title ?? ""}
        subtitle={
          selected
            ? `${selected.ownerName} · ${selected.category} · Cập nhật ${selected.updatedAt}`
            : undefined
        }
        onClose={() => setSelectedId(null)}
        footer={
          selected && (
            <>
              <button
                type="button"
                onClick={() =>
                  setModalAction({
                    type: selected.status === "public" ? "hide" : "restore",
                    recipe: selected,
                  })
                }
                className="h-9 px-4 rounded-xl border border-[#EAE3DC] bg-white text-sm font-semibold text-[#1B1C1C] hover:bg-[#FFF5EB] cursor-pointer"
              >
                {selected.status === "public" ? "Ẩn công thức" : "Khôi phục công khai"}
              </button>
              <button
                type="button"
                onClick={() => setModalAction({ type: "delete", recipe: selected })}
                className="h-9 px-4 rounded-xl bg-[#D9534F] hover:bg-[#C34541] text-white text-sm font-semibold cursor-pointer"
              >
                Xóa công thức
              </button>
            </>
          )
        }
      >
        {selected && (
          <>
            <div className="h-40 rounded-2xl border border-[#EAE3DC] overflow-hidden">
              <FirestorePhoto
                imageKey={selected.imageKey}
                alt={selected.title}
                liveMode={liveMode}
                fallback={
                  <div
                    className="w-full h-full flex items-center justify-center text-sm font-bold text-[#57423A]"
                    style={{ backgroundColor: selected.imageTint }}
                  >
                    Ảnh món: {selected.title}
                  </div>
                }
              />
            </div>

            <p className="text-sm text-[#57423A] leading-relaxed">{selected.story}</p>

            {selected.status === "hidden" && selected.hiddenReason && (
              <div className="p-3.5 rounded-xl bg-[#FFDAD6] text-xs text-[#7A1D19]">
                <span className="font-bold">Lý do ẩn:</span> {selected.hiddenReason}
              </div>
            )}

            <div className="grid grid-cols-3 gap-3 text-center">
              <div className="p-3 rounded-xl bg-[#FCF9F8] border border-[#EAE3DC]">
                <p className="text-base font-bold text-[#1B1C1C]">
                  {selected.prepMinutes + selected.cookMinutes} phút
                </p>
                <p className="text-[11px] text-[#777777]">Thời gian</p>
              </div>
              <div className="p-3 rounded-xl bg-[#FCF9F8] border border-[#EAE3DC]">
                <p className="text-base font-bold text-[#1B1C1C]">{selected.calories} kcal</p>
                <p className="text-[11px] text-[#777777]">Năng lượng</p>
              </div>
              <div className="p-3 rounded-xl bg-[#FCF9F8] border border-[#EAE3DC]">
                <p className="text-base font-bold text-[#A23F09]">
                  {avgRating(selected)} ★
                </p>
                <p className="text-[11px] text-[#777777]">{selected.ratingCount} phiếu</p>
              </div>
            </div>

            <div>
              <h3 className="text-xs font-bold text-[#57423A] uppercase tracking-wide mb-2">
                Nguyên liệu ({selected.ingredients.length})
              </h3>
              <ul className="divide-y divide-[#EAE3DC] border border-[#EAE3DC] rounded-xl overflow-hidden">
                {selected.ingredients.map((ing) => (
                  <li key={ing.name} className="px-3.5 py-2.5 flex justify-between text-sm">
                    <span className="text-[#1B1C1C]">{ing.name}</span>
                    <span className="font-semibold text-[#57423A]">
                      {ing.amount} {ing.unit}
                    </span>
                  </li>
                ))}
              </ul>
            </div>

            <div>
              <h3 className="text-xs font-bold text-[#57423A] uppercase tracking-wide mb-2">
                Các bước nấu ({selected.steps.length})
              </h3>
              <div className="space-y-3">
                {selected.steps.map((s) => (
                  <div
                    key={s.stepNumber}
                    className="p-3.5 rounded-xl bg-[#FCF9F8] border border-[#EAE3DC]"
                  >
                    <div className="flex items-center justify-between gap-2 mb-1">
                      <p className="text-sm font-bold text-[#1B1C1C]">
                        Bước {s.stepNumber}: {s.title}
                      </p>
                      <span className="text-[11px] font-semibold px-2 py-0.5 rounded-full bg-[#FFDBCD] text-[#A23F09]">
                        {s.heatLevel} · {Math.round(s.durationSeconds / 60)}p
                      </span>
                    </div>
                    <p className="text-xs text-[#57423A] leading-relaxed">{s.instruction}</p>
                    {s.tip && (
                      <p className="text-[11px] text-[#366945] mt-1.5 font-medium">
                        Mẹo: {s.tip}
                      </p>
                    )}
                  </div>
                ))}
              </div>
            </div>
          </>
        )}
      </DetailDrawer>

      <ConfirmModal
        open={Boolean(modalAction)}
        title={
          modalAction?.type === "delete"
            ? `Xóa công thức “${modalAction.recipe.title}”?`
            : modalAction?.type === "hide"
              ? `Ẩn công thức “${modalAction.recipe.title}”?`
              : `Khôi phục công thức “${modalAction?.recipe.title}”?`
        }
        description={
          modalAction?.type === "delete"
            ? "Công thức sẽ bị gỡ khỏi danh sách công khai và không thể hoàn tác trong demo."
            : modalAction?.type === "hide"
              ? "Công thức sẽ tạm gỡ khỏi public_recipes và liên kết Cooksnap."
              : "Công thức sẽ hiển thị lại ở mục công khai trên ứng dụng."
        }
        confirmLabel={
          modalAction?.type === "delete"
            ? "Xác nhận xóa"
            : modalAction?.type === "hide"
              ? "Ẩn công thức"
              : "Khôi phục"
        }
        tone={modalAction?.type === "restore" ? "secondary" : "danger"}
        requireReason={modalAction?.type === "hide"}
        onCancel={() => setModalAction(null)}
        onConfirm={(reason) => {
          if (!modalAction) return;
          if (modalAction.type === "delete") {
            onDeleteRecipe(modalAction.recipe.id);
            if (selectedId === modalAction.recipe.id) setSelectedId(null);
          } else {
            onToggleRecipeStatus(
              modalAction.recipe.id,
              modalAction.type === "hide",
              reason
            );
          }
          setModalAction(null);
        }}
      />
    </div>
  );
}
