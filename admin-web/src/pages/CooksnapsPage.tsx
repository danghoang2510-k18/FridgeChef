import { useEffect, useMemo, useState } from "react";
import {
  AlertTriangle,
  Eye,
  EyeOff,
  Heart,
  Lock,
  MessageSquare,
  Search,
  Trash2,
  X,
} from "lucide-react";
import type { AdminCooksnap } from "../types/admin";
import { DetailDrawer } from "../components/DetailDrawer";
import { ConfirmModal } from "../components/ConfirmModal";
import { FirestorePhoto } from "../components/FirestorePhoto";

interface CooksnapsPageProps {
  cooksnaps: AdminCooksnap[];
  liveMode: boolean;
  initialSelectedPostId: string | null;
  onClearInitialSelected: () => void;
  onSelectPost: (postId: string) => void;
  onTogglePostStatus: (postId: string, hide: boolean, reason: string) => void;
  onDeletePost: (postId: string) => void;
  onDeleteComment: (postId: string, commentId: string) => void;
  onResolveReport: (
    postId: string,
    reportId: string,
    decision: "resolved" | "dismissed",
    deletePost?: boolean
  ) => void;
  onQuickLockAuthor: (uid: string, reason: string) => void;
}

export function CooksnapsPage({
  cooksnaps,
  liveMode,
  initialSelectedPostId,
  onClearInitialSelected,
  onSelectPost,
  onTogglePostStatus,
  onDeletePost,
  onDeleteComment,
  onResolveReport,
  onQuickLockAuthor,
}: CooksnapsPageProps) {
  const [subTab, setSubTab] = useState<"all" | "reports">("all");
  const [query, setQuery] = useState("");
  const [selectedPostId, setSelectedPostId] = useState<string | null>(null);
  const [modalAction, setModalAction] = useState<
    | { type: "hide" | "restore" | "delete" | "lockAuthor"; post: AdminCooksnap }
    | { type: "resolveDelete"; post: AdminCooksnap; reportId: string }
    | null
  >(null);

  useEffect(() => {
    if (initialSelectedPostId) {
      setSelectedPostId(initialSelectedPostId);
      onSelectPost(initialSelectedPostId);
      setSubTab("reports");
      onClearInitialSelected();
    }
  }, [initialSelectedPostId, onClearInitialSelected, onSelectPost]);

  const pendingReports = useMemo(
    () =>
      cooksnaps.flatMap((post) =>
        post.reports
          .filter((r) => r.status === "pending")
          .map((report) => ({ post, report }))
      ),
    [cooksnaps]
  );

  const filteredPosts = useMemo(() => {
    const q = query.trim().toLowerCase();
    return cooksnaps.filter((p) => {
      if (!q) return true;
      return (
        p.caption.toLowerCase().includes(q) ||
        p.authorName.toLowerCase().includes(q) ||
        p.hashtag.toLowerCase().includes(q)
      );
    });
  }, [cooksnaps, query]);

  const selectedPost = cooksnaps.find((p) => p.id === selectedPostId) ?? null;

  return (
    <div className="space-y-4">
      <div className="bg-white border border-[#EAE3DC] rounded-2xl p-4 flex flex-wrap items-center justify-between gap-3">
        <div className="inline-flex p-1 rounded-xl bg-[#FCF9F8] border border-[#EAE3DC]">
          <button
            type="button"
            onClick={() => setSubTab("all")}
            className={`px-4 py-2 rounded-lg text-sm font-semibold transition-colors cursor-pointer ${
              subTab === "all"
                ? "bg-white text-[#A23F09] border border-[#EAE3DC]"
                : "text-[#57423A]"
            }`}
          >
            Tất cả Cooksnap ({cooksnaps.length})
          </button>
          <button
            type="button"
            onClick={() => setSubTab("reports")}
            className={`px-4 py-2 rounded-lg text-sm font-semibold transition-colors cursor-pointer flex items-center gap-2 ${
              subTab === "reports"
                ? "bg-white text-[#D9534F] border border-[#EAE3DC]"
                : "text-[#57423A]"
            }`}
          >
            Báo cáo chờ xử lý
            {pendingReports.length > 0 && (
              <span className="min-w-[20px] h-5 px-1.5 rounded-full bg-[#D9534F] text-white text-[11px] font-bold flex items-center justify-center">
                {pendingReports.length}
              </span>
            )}
          </button>
        </div>

        {subTab === "all" && (
          <div className="relative min-w-[240px] flex-1 max-w-sm">
            <Search className="w-4 h-4 text-[#777777] absolute left-3.5 top-1/2 -translate-y-1/2" />
            <input
              type="text"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Tìm caption, hashtag hoặc tác giả..."
              className="w-full h-10 pl-10 pr-3.5 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm outline-none focus:border-[#A23F09]"
            />
          </div>
        )}
      </div>

      {subTab === "all" ? (
        <div className="grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-4">
          {filteredPosts.map((post) => {
            const pendingCount = post.reports.filter((r) => r.status === "pending").length;
            return (
              <article
                key={post.id}
                onClick={() => {
                  setSelectedPostId(post.id);
                  onSelectPost(post.id);
                }}
                className="bg-white border border-[#EAE3DC] rounded-2xl overflow-hidden hover:border-[#CBBFB5] transition-colors cursor-pointer flex flex-col"
              >
                <div
                  className="h-36 p-3.5 flex flex-col justify-between border-b border-[#EAE3DC]"
                  style={{ backgroundColor: post.imageTint }}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="px-2.5 py-0.5 rounded-full text-[11px] font-semibold bg-white/90 text-[#1B1C1C]">
                      {post.imageTag} · {Math.round(post.photoSizeBytes / 1024)} KB
                    </span>
                    {post.status === "hidden" ? (
                      <span className="px-2 py-0.5 rounded-full text-[11px] font-bold bg-[#1B1C1C] text-white">
                        Đã ẩn
                      </span>
                    ) : pendingCount > 0 ? (
                      <span className="px-2 py-0.5 rounded-full text-[11px] font-bold bg-[#D9534F] text-white flex items-center gap-1">
                        <AlertTriangle className="w-3 h-3" /> {pendingCount}
                      </span>
                    ) : null}
                  </div>
                  {post.recipeTitle && (
                    <span className="self-start px-2.5 py-1 rounded-lg bg-white/90 text-[11px] font-semibold text-[#366945] truncate max-w-full">
                      Liên kết: {post.recipeTitle}
                    </span>
                  )}
                </div>

                <div className="p-4 flex-1 flex flex-col justify-between gap-3">
                  <div>
                    <div className="flex items-center justify-between gap-2 mb-1.5">
                      <p className="text-sm font-bold text-[#1B1C1C] truncate">
                        {post.authorName}
                      </p>
                      <span className="text-[11px] text-[#777777] shrink-0">
                        {post.createdAt.slice(5, 16)}
                      </span>
                    </div>
                    <p className="text-sm text-[#57423A] line-clamp-2 leading-relaxed">
                      {post.caption}
                    </p>
                    <p className="text-xs text-[#A23F09] font-medium mt-1.5">{post.hashtag}</p>
                  </div>

                  <div className="flex items-center justify-between pt-3 border-t border-[#EAE3DC] text-xs text-[#57423A]">
                    <span className="flex items-center gap-3">
                      <span className="inline-flex items-center gap-1">
                        <Heart className="w-3.5 h-3.5" /> {post.likesCount}
                      </span>
                      <span className="inline-flex items-center gap-1">
                        <MessageSquare className="w-3.5 h-3.5" /> {post.comments.length}
                      </span>
                    </span>
                    <span className="font-semibold text-[#A23F09]">Chi tiết →</span>
                  </div>
                </div>
              </article>
            );
          })}
        </div>
      ) : (
        <div className="bg-white border border-[#EAE3DC] rounded-2xl overflow-hidden">
          {pendingReports.length === 0 ? (
            <div className="py-14 text-center text-sm text-[#366945] font-medium">
              Tất cả báo cáo vi phạm đã được xử lý xong!
            </div>
          ) : (
            <div className="divide-y divide-[#EAE3DC]">
              {pendingReports.map(({ post, report }) => (
                <div
                  key={report.id}
                  className="p-4 flex flex-wrap items-center justify-between gap-4 hover:bg-[#FFF5EB]/50"
                >
                  <div className="min-w-0 flex-1">
                    <div className="flex items-center gap-2 mb-1">
                      <span className="px-2 py-0.5 rounded-full text-[11px] font-bold bg-[#FFDAD6] text-[#D9534F]">
                        Chờ duyệt
                      </span>
                      <span className="text-xs text-[#777777]">
                        Báo bởi <strong>{report.reporterName}</strong> · {report.createdAt}
                      </span>
                    </div>
                    <p className="text-sm font-bold text-[#1B1C1C]">
                      Lý do: {report.reason}
                    </p>
                    <p className="text-xs text-[#57423A] mt-1 truncate">
                      Bài của <strong>{post.authorName}</strong>: “{post.caption}”
                    </p>
                  </div>

                  <div className="flex items-center gap-2 shrink-0">
                    <button
                      type="button"
                      onClick={() => {
                        setSelectedPostId(post.id);
                        onSelectPost(post.id);
                      }}
                      className="h-8 px-3 rounded-lg border border-[#EAE3DC] text-xs font-semibold text-[#1B1C1C] hover:bg-[#FFF5EB] cursor-pointer"
                    >
                      Mở bài
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        onResolveReport(post.id, report.id, "dismissed", false)
                      }
                      className="h-8 px-3 rounded-lg border border-[#EAE3DC] text-xs font-semibold text-[#57423A] hover:bg-[#F6F3F2] cursor-pointer inline-flex items-center gap-1"
                    >
                      <X className="w-3.5 h-3.5" /> Bỏ qua
                    </button>
                    <button
                      type="button"
                      onClick={() =>
                        setModalAction({
                          type: "resolveDelete",
                          post,
                          reportId: report.id,
                        })
                      }
                      className="h-8 px-3 rounded-lg bg-[#D9534F] text-white text-xs font-semibold hover:bg-[#C34541] cursor-pointer inline-flex items-center gap-1"
                    >
                      <Trash2 className="w-3.5 h-3.5" /> Xóa bài
                    </button>
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      <DetailDrawer
        open={Boolean(selectedPost)}
        title={selectedPost ? `Cooksnap của ${selectedPost.authorName}` : ""}
        subtitle={
          selectedPost
            ? `${selectedPost.createdAt} · shared_photos/${selectedPost.photoId} (${Math.round(
                selectedPost.photoSizeBytes / 1024
              )} KB)`
            : undefined
        }
        onClose={() => setSelectedPostId(null)}
        footer={
          selectedPost && (
            <>
              <button
                type="button"
                onClick={() => setModalAction({ type: "lockAuthor", post: selectedPost })}
                className="h-9 px-3.5 rounded-xl border border-[#EAE3DC] bg-white text-xs font-semibold text-[#D9534F] hover:bg-[#FFDAD6] cursor-pointer inline-flex items-center gap-1.5"
              >
                <Lock className="w-3.5 h-3.5" /> Khóa tác giả
              </button>
              <button
                type="button"
                onClick={() =>
                  setModalAction({
                    type: selectedPost.status === "visible" ? "hide" : "restore",
                    post: selectedPost,
                  })
                }
                className="h-9 px-3.5 rounded-xl border border-[#EAE3DC] bg-white text-xs font-semibold text-[#1B1C1C] hover:bg-[#FFF5EB] cursor-pointer inline-flex items-center gap-1.5"
              >
                {selectedPost.status === "visible" ? (
                  <>
                    <EyeOff className="w-3.5 h-3.5" /> Ẩn bài
                  </>
                ) : (
                  <>
                    <Eye className="w-3.5 h-3.5" /> Hiện bài
                  </>
                )}
              </button>
              <button
                type="button"
                onClick={() => setModalAction({ type: "delete", post: selectedPost })}
                className="h-9 px-4 rounded-xl bg-[#D9534F] hover:bg-[#C34541] text-white text-xs font-semibold cursor-pointer inline-flex items-center gap-1.5"
              >
                <Trash2 className="w-3.5 h-3.5" /> Xóa bài
              </button>
            </>
          )
        }
      >
        {selectedPost && (
          <>
            <div className="h-48 rounded-2xl border border-[#EAE3DC] overflow-hidden">
              <FirestorePhoto
                imageKey={selectedPost.imageKey}
                alt={selectedPost.caption}
                liveMode={liveMode}
                fallback={
                  <div
                    className="w-full h-full flex flex-col items-center justify-center p-4 text-center"
                    style={{ backgroundColor: selectedPost.imageTint }}
                  >
                    <p className="text-sm font-bold text-[#1B1C1C]">
                      Ảnh JPEG Blob: {selectedPost.imageTag}
                    </p>
                    <p className="text-xs text-[#57423A] mt-1">
                      Dung lượng nén: {(selectedPost.photoSizeBytes / 1024).toFixed(1)} KB / tối đa 120 KB
                    </p>
                  </div>
                }
              />
            </div>

            <div>
              <p className="text-sm text-[#1B1C1C] leading-relaxed">{selectedPost.caption}</p>
              <p className="text-xs font-semibold text-[#A23F09] mt-2">{selectedPost.hashtag}</p>
              {selectedPost.recipeTitle && (
                <p className="text-xs text-[#366945] font-medium mt-2">
                  Công thức liên kết: {selectedPost.recipeTitle}
                </p>
              )}
            </div>

            {selectedPost.status === "hidden" && selectedPost.hiddenReason && (
              <div className="p-3 rounded-xl bg-[#FFDAD6] text-xs text-[#7A1D19]">
                <span className="font-bold">Lý do ẩn bài:</span> {selectedPost.hiddenReason}
              </div>
            )}

            <div>
              <h3 className="text-xs font-bold text-[#57423A] uppercase tracking-wide mb-2">
                Báo cáo vi phạm ({selectedPost.reports.length})
              </h3>
              {selectedPost.reports.length === 0 ? (
                <p className="text-xs text-[#777777]">Bài viết chưa có báo cáo nào.</p>
              ) : (
                <div className="space-y-2.5">
                  {selectedPost.reports.map((rep) => (
                    <div
                      key={rep.id}
                      className="p-3 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8]"
                    >
                      <div className="flex items-center justify-between gap-2">
                        <span className="text-xs font-bold text-[#1B1C1C]">
                          {rep.reporterName}
                        </span>
                        <span
                          className={`px-2 py-0.5 rounded-full text-[10px] font-bold ${
                            rep.status === "pending"
                              ? "bg-[#FFDAD6] text-[#D9534F]"
                              : rep.status === "resolved"
                                ? "bg-[#E7F0E5] text-[#366945]"
                                : "bg-[#EAE3DC] text-[#57423A]"
                          }`}
                        >
                          {rep.status === "pending"
                            ? "Chờ duyệt"
                            : rep.status === "resolved"
                              ? "Đã xử lý"
                              : "Đã bỏ qua"}
                        </span>
                      </div>
                      <p className="text-xs text-[#57423A] mt-1">{rep.reason}</p>
                      {rep.status === "pending" && (
                        <div className="flex items-center gap-2 mt-2.5">
                          <button
                            type="button"
                            onClick={() =>
                              setModalAction({
                                type: "resolveDelete",
                                post: selectedPost,
                                reportId: rep.id,
                              })
                            }
                            className="h-7 px-2.5 rounded-lg bg-[#D9534F] hover:bg-[#C34541] text-white text-[11px] font-semibold cursor-pointer inline-flex items-center gap-1"
                          >
                            <Trash2 className="w-3 h-3" /> Xóa bài
                          </button>
                          <button
                            type="button"
                            onClick={() =>
                              onResolveReport(
                                selectedPost.id,
                                rep.id,
                                "dismissed",
                                false
                              )
                            }
                            className="h-7 px-2.5 rounded-lg border border-[#EAE3DC] bg-white text-[#57423A] text-[11px] font-semibold cursor-pointer"
                          >
                            Bỏ qua
                          </button>
                        </div>
                      )}
                    </div>
                  ))}
                </div>
              )}
            </div>

            <div>
              <h3 className="text-xs font-bold text-[#57423A] uppercase tracking-wide mb-2">
                Bình luận ({selectedPost.comments.length})
              </h3>
              {selectedPost.comments.length === 0 ? (
                <p className="text-xs text-[#777777]">Chưa có bình luận nào.</p>
              ) : (
                <div className="space-y-2">
                  {selectedPost.comments.map((c) => (
                    <div
                      key={c.id}
                      className="p-3 rounded-xl border border-[#EAE3DC] flex items-start justify-between gap-3"
                    >
                      <div className="min-w-0">
                        <p className="text-xs font-bold text-[#1B1C1C]">
                          {c.authorName}{" "}
                          <span className="font-normal text-[#777777]">· {c.createdAt}</span>
                        </p>
                        <p className="text-sm text-[#57423A] mt-0.5">{c.text}</p>
                      </div>
                      <button
                        type="button"
                        aria-label="Xóa bình luận"
                        onClick={() => onDeleteComment(selectedPost.id, c.id)}
                        className="w-7 h-7 rounded-lg text-[#D9534F] hover:bg-[#FFDAD6] flex items-center justify-center shrink-0 cursor-pointer"
                      >
                        <Trash2 className="w-3.5 h-3.5" />
                      </button>
                    </div>
                  ))}
                </div>
              )}
            </div>
          </>
        )}
      </DetailDrawer>

      <ConfirmModal
        open={Boolean(modalAction)}
        title={
          modalAction?.type === "resolveDelete"
            ? "Xóa bài bị báo cáo?"
            : modalAction?.type === "delete"
              ? "Xóa bài Cooksnap này?"
              : modalAction?.type === "hide"
                ? "Ẩn bài Cooksnap?"
                : modalAction?.type === "lockAuthor"
                  ? `Khóa tài khoản “${modalAction.post.authorName}”?`
                  : "Hiện lại bài Cooksnap?"
        }
        description={
          modalAction?.type === "resolveDelete"
            ? "Bài đăng sẽ bị xóa vĩnh viễn và báo cáo được đánh dấu đã xử lý."
            : modalAction?.type === "delete"
              ? "Bài đăng và các bình luận liên quan sẽ bị xóa khỏi danh sách demo."
              : modalAction?.type === "hide"
                ? "Bài đăng sẽ tạm ẩn khỏi bảng tin cộng đồng."
                : modalAction?.type === "lockAuthor"
                  ? "Tài khoản tác giả sẽ bị khóa quyền đăng bài mới."
                  : "Bài đăng sẽ xuất hiện trở lại trên bảng tin cộng đồng."
        }
        confirmLabel={
          modalAction?.type === "resolveDelete"
            ? "Xóa bài"
            : modalAction?.type === "restore"
              ? "Hiện lại"
              : "Xác nhận"
        }
        tone={modalAction?.type === "restore" ? "secondary" : "danger"}
        requireReason={
          modalAction?.type === "hide" || modalAction?.type === "lockAuthor"
        }
        onCancel={() => setModalAction(null)}
        onConfirm={(reason) => {
          if (!modalAction) return;
          if (modalAction.type === "resolveDelete") {
            onResolveReport(
              modalAction.post.id,
              modalAction.reportId,
              "resolved",
              true
            );
            if (selectedPostId === modalAction.post.id) setSelectedPostId(null);
          } else if (modalAction.type === "delete") {
            onDeletePost(modalAction.post.id);
            if (selectedPostId === modalAction.post.id) setSelectedPostId(null);
          } else if (modalAction.type === "lockAuthor") {
            onQuickLockAuthor(modalAction.post.userId, reason);
          } else {
            onTogglePostStatus(
              modalAction.post.id,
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
