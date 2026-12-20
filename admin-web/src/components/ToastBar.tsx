import { CheckCircle2, X } from "lucide-react";

interface ToastBarProps {
  message: string | null;
  onDismiss: () => void;
}

export function ToastBar({ message, onDismiss }: ToastBarProps) {
  if (!message) return null;
  return (
    <div className="fixed bottom-5 right-5 z-50 flex items-center gap-2.5 px-4 py-3 rounded-xl bg-[#1B1C1C] text-white text-sm font-medium max-w-md">
      <CheckCircle2 className="w-4 h-4 text-[#B5EDC0] shrink-0" />
      <span className="flex-1">{message}</span>
      <button
        type="button"
        onClick={onDismiss}
        className="text-white/70 hover:text-white cursor-pointer"
        aria-label="Đóng thông báo"
      >
        <X className="w-4 h-4" />
      </button>
    </div>
  );
}
