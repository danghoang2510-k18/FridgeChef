import { useEffect, type ReactNode } from "react";
import { X } from "lucide-react";

interface DetailDrawerProps {
  open: boolean;
  title: string;
  subtitle?: string;
  onClose: () => void;
  children: ReactNode;
  footer?: ReactNode;
}

export function DetailDrawer({
  open,
  title,
  subtitle,
  onClose,
  children,
  footer,
}: DetailDrawerProps) {
  useEffect(() => {
    if (!open) return;
    const onKeyDown = (e: KeyboardEvent) => {
      if (e.key === "Escape") onClose();
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [open, onClose]);

  if (!open) return null;

  return (
    <div className="fixed inset-0 z-40 flex justify-end">
      <button
        type="button"
        aria-label="Đóng bảng chi tiết"
        onClick={onClose}
        className="flex-1 bg-[#1B1C1C]/25 cursor-default"
      />
      <div className="w-full max-w-[520px] h-full bg-white border-l border-[#EAE3DC] flex flex-col">
        <div className="px-6 py-4 border-b border-[#EAE3DC] flex items-start justify-between gap-4">
          <div className="min-w-0">
            <h2 className="text-lg font-bold text-[#1B1C1C] leading-snug">{title}</h2>
            {subtitle && (
              <p className="text-xs text-[#57423A] mt-0.5 truncate">{subtitle}</p>
            )}
          </div>
          <button
            type="button"
            onClick={onClose}
            className="w-8 h-8 rounded-lg border border-[#EAE3DC] flex items-center justify-center text-[#57423A] hover:bg-[#FCF9F8] cursor-pointer shrink-0"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
        <div className="flex-1 overflow-y-auto px-6 py-5 space-y-5">{children}</div>
        {footer && (
          <div className="px-6 py-4 border-t border-[#EAE3DC] bg-[#FCF9F8] flex items-center justify-end gap-2.5 flex-wrap">
            {footer}
          </div>
        )}
      </div>
    </div>
  );
}
