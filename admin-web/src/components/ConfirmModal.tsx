import { useEffect, useState } from "react";
import { X } from "lucide-react";

interface ConfirmModalProps {
  open: boolean;
  title: string;
  description: string;
  confirmLabel: string;
  tone?: "danger" | "primary" | "secondary";
  requireReason?: boolean;
  reasonPlaceholder?: string;
  onCancel: () => void;
  onConfirm: (reason: string) => void;
}

export function ConfirmModal({
  open,
  title,
  description,
  confirmLabel,
  tone = "danger",
  requireReason = false,
  reasonPlaceholder = "Nhập lý do thực hiện thao tác...",
  onCancel,
  onConfirm,
}: ConfirmModalProps) {
  const [reason, setReason] = useState("");

  useEffect(() => {
    if (open) setReason("");
  }, [open]);

  if (!open) return null;

  const btnStyle =
    tone === "danger"
      ? "bg-[#D9534F] hover:bg-[#C34541] text-white"
      : tone === "secondary"
        ? "bg-[#366945] hover:bg-[#2C5638] text-white"
        : "bg-[#A23F09] hover:bg-[#8A3508] text-white";

  return (
    <div className="fixed inset-0 z-50 bg-[#1B1C1C]/35 flex items-center justify-center p-4">
      <div className="w-full max-w-[440px] bg-white border border-[#EAE3DC] rounded-2xl p-6">
        <div className="flex items-start justify-between gap-3">
          <h3 className="text-base font-bold text-[#1B1C1C]">{title}</h3>
          <button
            type="button"
            onClick={onCancel}
            className="w-7 h-7 rounded-lg flex items-center justify-center text-[#777777] hover:bg-[#FCF9F8] cursor-pointer"
          >
            <X className="w-4 h-4" />
          </button>
        </div>
        <p className="text-sm text-[#57423A] mt-2 leading-relaxed">{description}</p>

        {requireReason && (
          <div className="mt-4">
            <label className="block text-xs font-semibold text-[#1B1C1C] mb-1.5">
              Lý do
            </label>
            <textarea
              rows={3}
              value={reason}
              onChange={(e) => setReason(e.target.value)}
              placeholder={reasonPlaceholder}
              className="w-full p-3 rounded-xl border border-[#EAE3DC] bg-[#FCF9F8] text-sm text-[#1B1C1C] outline-none focus:border-[#A23F09] resize-none"
            />
          </div>
        )}

        <div className="mt-5 flex items-center justify-end gap-2.5">
          <button
            type="button"
            onClick={onCancel}
            className="h-9 px-4 rounded-xl border border-[#EAE3DC] text-sm font-medium text-[#57423A] hover:bg-[#FCF9F8] cursor-pointer"
          >
            Hủy
          </button>
          <button
            type="button"
            onClick={() => onConfirm(reason.trim())}
            className={`h-9 px-4 rounded-xl text-sm font-semibold transition-colors cursor-pointer ${btnStyle}`}
          >
            {confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
}
