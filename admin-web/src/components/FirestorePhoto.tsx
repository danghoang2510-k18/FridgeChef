import { useEffect, useState, type ReactNode } from "react";
import { loadSharedPhotoUrl } from "../services/adminFirestore";

interface FirestorePhotoProps {
  imageKey?: string;
  alt: string;
  liveMode: boolean;
  className?: string;
  fallback: ReactNode;
}

export function FirestorePhoto({
  imageKey,
  alt,
  liveMode,
  className = "",
  fallback,
}: FirestorePhotoProps) {
  const [url, setUrl] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    if (!liveMode || !imageKey) {
      setUrl(null);
      return;
    }
    loadSharedPhotoUrl(imageKey)
      .then((resolved) => {
        if (active) setUrl(resolved);
      })
      .catch(() => {
        if (active) setUrl(null);
      });
    return () => {
      active = false;
    };
  }, [imageKey, liveMode]);

  if (url) {
    return (
      <img
        src={url}
        alt={alt}
        className={`w-full h-full object-cover ${className}`}
      />
    );
  }
  return <>{fallback}</>;
}
