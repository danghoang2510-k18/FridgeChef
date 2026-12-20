import {
  GoogleAuthProvider,
  signInWithEmailAndPassword,
  signInWithPopup,
  signOut,
} from "firebase/auth";
import {
  Bytes,
  Timestamp,
  collection,
  deleteDoc,
  doc,
  getDoc,
  getDocs,
  limit,
  orderBy,
  query,
  serverTimestamp,
  setDoc,
  updateDoc,
} from "firebase/firestore";
import { getFirebaseAuth, getNamedFirestore } from "../lib/firebase";
import type {
  AdminCooksnap,
  AdminRecipe,
  AdminUser,
  CooksnapComment,
  CooksnapReport,
  DailyGrowthPoint,
} from "../types/admin";

const PHOTO_PREFIX = "firestore-photo://";
const photoUrlCache = new Map<string, string>();

const AVATAR_COLORS = [
  "#A23F09",
  "#366945",
  "#845400",
  "#4F5D75",
  "#8F4F3F",
  "#2E6F65",
];

function colorForId(id: string): string {
  let hash = 0;
  for (let i = 0; i < id.length; i += 1) {
    hash = (hash * 31 + id.charCodeAt(i)) >>> 0;
  }
  return AVATAR_COLORS[hash % AVATAR_COLORS.length];
}

function initialsFor(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return "BA";
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

function formatTs(value: unknown): string {
  if (value instanceof Timestamp) {
    const d = value.toDate();
    const pad = (n: number) => String(n).padStart(2, "0");
    return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())}`;
  }
  if (typeof value === "string") return value;
  return "";
}

function dayKeyFromTs(value: unknown): string | null {
  if (!(value instanceof Timestamp)) return null;
  const d = value.toDate();
  return `${String(d.getDate()).padStart(2, "0")}/${String(d.getMonth() + 1).padStart(2, "0")}`;
}

export async function verifyAdminRole(uid: string): Promise<void> {
  const db = getNamedFirestore();
  const snap = await getDoc(doc(db, "admins", uid));
  if (!snap.exists()) {
    await signOut(getFirebaseAuth());
    throw new Error(
      `Tài khoản (UID: ${uid}) chưa được cấp quyền Admin trong collection admins/{uid}.`
    );
  }
}

export async function signInAdminWithEmail(
  email: string,
  password: string
): Promise<{ uid: string; email: string }> {
  const auth = getFirebaseAuth();
  const cred = await signInWithEmailAndPassword(auth, email.trim(), password);
  await verifyAdminRole(cred.user.uid);
  return { uid: cred.user.uid, email: cred.user.email ?? email.trim() };
}

export async function signInAdminWithGoogle(): Promise<{
  uid: string;
  email: string;
}> {
  const auth = getFirebaseAuth();
  const provider = new GoogleAuthProvider();
  const cred = await signInWithPopup(auth, provider);
  await verifyAdminRole(cred.user.uid);
  return { uid: cred.user.uid, email: cred.user.email ?? cred.user.uid };
}

export async function signOutAdmin(): Promise<void> {
  await signOut(getFirebaseAuth());
}

export async function loadSharedPhotoUrl(imageKey: string): Promise<string | null> {
  if (!imageKey) return null;
  if (imageKey.startsWith("http://") || imageKey.startsWith("https://")) {
    return imageKey;
  }
  if (!imageKey.startsWith(PHOTO_PREFIX)) return null;

  const cached = photoUrlCache.get(imageKey);
  if (cached) return cached;

  const photoId = imageKey.slice(PHOTO_PREFIX.length);
  if (!/^[a-zA-Z0-9_-]{1,128}$/.test(photoId)) return null;

  const db = getNamedFirestore();
  const snap = await getDoc(doc(db, "shared_photos", photoId));
  if (!snap.exists()) return null;

  const rawImage = snap.data().image;
  if (rawImage instanceof Bytes) {
    const bytes = rawImage.toUint8Array();
    const copy = new Uint8Array(bytes.byteLength);
    copy.set(bytes);
    const blob = new Blob([copy], { type: "image/jpeg" });
    const url = URL.createObjectURL(blob);
    photoUrlCache.set(imageKey, url);
    return url;
  }
  return null;
}

export async function fetchPostComments(
  postId: string
): Promise<CooksnapComment[]> {
  const db = getNamedFirestore();
  const q = query(
    collection(db, "community_posts", postId, "comments"),
    orderBy("createdAt", "desc"),
    limit(100)
  );
  const snap = await getDocs(q);
  return snap.docs.map((d) => {
    const data = d.data();
    return {
      id: d.id,
      userId: String(data.userId ?? ""),
      authorName: String(data.authorName ?? "Người dùng"),
      text: String(data.text ?? ""),
      createdAt: formatTs(data.createdAt),
    };
  });
}

export async function fetchAllAdminData(): Promise<{
  users: AdminUser[];
  recipes: AdminRecipe[];
  cooksnaps: AdminCooksnap[];
  growthData: DailyGrowthPoint[];
}> {
  const db = getNamedFirestore();

  const [profilesSnap, locksSnap, recipesSnap, ratingsSnap, postsSnap, reportsSnap] =
    await Promise.all([
      getDocs(query(collection(db, "public_profiles"), limit(200))),
      getDocs(collection(db, "admin_user_locks")),
      getDocs(query(collection(db, "public_recipes"), limit(200))),
      getDocs(query(collection(db, "recipe_ratings"), limit(300))),
      getDocs(
        query(
          collection(db, "community_posts"),
          orderBy("createdAt", "desc"),
          limit(100)
        )
      ),
      getDocs(query(collection(db, "community_reports"), limit(200))),
    ]);

  const lockMap = new Map<string, { locked: boolean; reason: string }>();
  locksSnap.docs.forEach((d) => {
    const data = d.data();
    lockMap.set(d.id, {
      locked: Boolean(data.locked),
      reason: String(data.reason ?? ""),
    });
  });

  const ratingMap = new Map<string, { sum: number; count: number }>();
  ratingsSnap.docs.forEach((d) => {
    const data = d.data();
    ratingMap.set(d.id, {
      sum: Number(data.sum ?? 0),
      count: Number(data.count ?? 0),
    });
  });

  const reportsByPost = new Map<string, CooksnapReport[]>();
  const reportCountByOwner = new Map<string, number>();
  reportsSnap.docs.forEach((d) => {
    const data = d.data();
    const postId = String(data.postId ?? "");
    const postOwnerId = String(data.postOwnerId ?? "");
    const status =
      data.status === "resolved" || data.status === "dismissed"
        ? data.status
        : "pending";
    const rep: CooksnapReport = {
      id: d.id,
      reporterUid: String(data.userId ?? ""),
      reporterName: String(data.userId ?? "Người dùng").slice(0, 12),
      reason: `${String(data.reason ?? "other")}${
        data.details ? ` — ${String(data.details)}` : ""
      }`,
      status,
      createdAt: formatTs(data.createdAt),
    };
    const arr = reportsByPost.get(postId) ?? [];
    arr.push(rep);
    reportsByPost.set(postId, arr);
    if (postOwnerId) {
      reportCountByOwner.set(
        postOwnerId,
        (reportCountByOwner.get(postOwnerId) ?? 0) + 1
      );
    }
  });

  const recipesCountByOwner = new Map<string, number>();
  const recipes: AdminRecipe[] = recipesSnap.docs.map((d) => {
    const data = d.data();
    const ownerUid = String(data.userId ?? "");
    recipesCountByOwner.set(
      ownerUid,
      (recipesCountByOwner.get(ownerUid) ?? 0) + 1
    );
    const rating = ratingMap.get(d.id) ?? { sum: 0, count: 0 };
    const cat = String(data.category ?? "Món mặn");
    const allowedCats = [
      "Món mặn",
      "Canh & Lẩu",
      "Món xào",
      "Bữa sáng",
      "Ăn vặt",
    ] as const;
    const category = allowedCats.includes(cat as (typeof allowedCats)[number])
      ? (cat as AdminRecipe["category"])
      : "Món mặn";
    const src = String(data.source ?? "user");
    const source: AdminRecipe["source"] =
      src === "ai" || src === "catalog" ? src : "user";
    const diff = String(data.difficulty ?? "Dễ");
    const difficulty: AdminRecipe["difficulty"] =
      diff === "Trung bình" || diff === "Khó" ? diff : "Dễ";

    return {
      id: d.id,
      originalRecipeId: String(data.originalRecipeId ?? d.id),
      ownerUid,
      ownerName: String(data.authorName ?? "Người dùng"),
      title: String(data.title ?? "Công thức"),
      story: String(data.story ?? ""),
      category,
      difficulty,
      prepMinutes: Number(data.prepMinutes ?? 10),
      cookMinutes: Number(data.cookMinutes ?? 15),
      servings: Number(data.servings ?? 2),
      calories: Number(data.calories ?? 0),
      source,
      status: "public",
      ratingSum: rating.sum,
      ratingCount: rating.count,
      imageTint: "#F7DFCE",
      imageTag: source === "ai" ? "Gợi ý AI" : source === "catalog" ? "Catalog" : "Công khai",
      imageKey: data.imageKey ? String(data.imageKey) : undefined,
      ingredients: Array.isArray(data.ingredients)
        ? data.ingredients.map((item: Record<string, unknown>) => ({
            name: String(item.name ?? ""),
            amount: String(item.amount ?? ""),
            unit: String(item.unit ?? ""),
          }))
        : [],
      steps: Array.isArray(data.steps)
        ? data.steps.map((s: Record<string, unknown>, idx: number) => ({
            stepNumber: Number(s.stepNumber ?? idx + 1),
            title: String(s.title ?? `Bước ${idx + 1}`),
            instruction: String(s.instruction ?? ""),
            durationSeconds: Number(s.durationSeconds ?? 180),
            heatLevel: String(s.heatLevel ?? "Lửa vừa"),
            tip: s.tip ? String(s.tip) : undefined,
          }))
        : [],
      updatedAt: formatTs(data.updatedAt),
    };
  });

  const postsCountByOwner = new Map<string, number>();
  const cooksnaps: AdminCooksnap[] = postsSnap.docs.map((d) => {
    const data = d.data();
    const userId = String(data.userId ?? "");
    postsCountByOwner.set(userId, (postsCountByOwner.get(userId) ?? 0) + 1);
    const imageKey = data.imageKey ? String(data.imageKey) : undefined;
    const photoId =
      imageKey && imageKey.startsWith(PHOTO_PREFIX)
        ? imageKey.slice(PHOTO_PREFIX.length)
        : d.id;

    return {
      id: d.id,
      userId,
      authorName: String(data.authorName ?? "Người dùng"),
      caption: String(data.caption ?? ""),
      hashtag: String(data.hashtag ?? ""),
      recipeId: data.recipeId ? String(data.recipeId) : undefined,
      recipeTitle: data.recipeTitle ? String(data.recipeTitle) : undefined,
      photoId,
      photoSizeBytes: 0,
      imageTint: "#F4D5C1",
      imageTag: imageKey ? "Ảnh Blob" : "Cooksnap",
      imageKey,
      likesCount: Number(data.likesCount ?? 0),
      status: "visible",
      createdAt: formatTs(data.createdAt),
      comments: [],
      reports: reportsByPost.get(d.id) ?? [],
    };
  });

  const users: AdminUser[] = profilesSnap.docs.map((d) => {
    const data = d.data();
    const displayName = String(data.displayName ?? "Người dùng");
    const lock = lockMap.get(d.id);
    return {
      uid: d.id,
      displayName,
      email: `UID: ${d.id.slice(0, 14)}...`,
      bio: String(data.bio ?? ""),
      avatarInitials: initialsFor(displayName),
      avatarBg: colorForId(d.id),
      provider: "google",
      emailVerified: true,
      publicRecipesCount: recipesCountByOwner.get(d.id) ?? 0,
      cooksnapsCount: postsCountByOwner.get(d.id) ?? 0,
      reportsAgainstCount: reportCountByOwner.get(d.id) ?? 0,
      status: lock?.locked ? "locked" : "active",
      lockReason: lock?.locked ? lock.reason : undefined,
      createdAt: formatTs(data.updatedAt),
      lastActiveAt: formatTs(data.updatedAt) || "—",
    };
  });

  // Build 7-day growth series from Firestore timestamps
  const today = new Date();
  const buckets = new Map<string, DailyGrowthPoint>();
  for (let i = 6; i >= 0; i -= 1) {
    const dt = new Date(today);
    dt.setDate(today.getDate() - i);
    const key = `${String(dt.getDate()).padStart(2, "0")}/${String(dt.getMonth() + 1).padStart(2, "0")}`;
    buckets.set(key, { date: key, cooksnaps: 0, recipes: 0 });
  }
  postsSnap.docs.forEach((d) => {
    const key = dayKeyFromTs(d.data().createdAt);
    const bucket = key ? buckets.get(key) : undefined;
    if (bucket) bucket.cooksnaps += 1;
  });
  recipesSnap.docs.forEach((d) => {
    const key = dayKeyFromTs(d.data().createdAt ?? d.data().updatedAt);
    const bucket = key ? buckets.get(key) : undefined;
    if (bucket) bucket.recipes += 1;
  });

  return {
    users,
    recipes,
    cooksnaps,
    growthData: Array.from(buckets.values()),
  };
}

export async function setUserLockRemote(
  uid: string,
  lock: boolean,
  reason: string,
  adminUid: string
): Promise<void> {
  const db = getNamedFirestore();
  const ref = doc(db, "admin_user_locks", uid);
  if (lock) {
    await setDoc(ref, {
      locked: true,
      reason: (reason || "Vi phạm quy định cộng đồng.").slice(0, 300),
      updatedAt: serverTimestamp(),
      updatedBy: adminUid,
    });
  } else {
    await deleteDoc(ref);
  }
}

export async function deleteRecipeRemote(publicRecipeId: string): Promise<void> {
  const db = getNamedFirestore();
  await deleteDoc(doc(db, "public_recipes", publicRecipeId));
}

export async function deleteCooksnapRemote(postId: string): Promise<void> {
  const db = getNamedFirestore();
  await deleteDoc(doc(db, "community_posts", postId));
}

export async function deleteCommentRemote(
  postId: string,
  commentId: string
): Promise<void> {
  const db = getNamedFirestore();
  await deleteDoc(doc(db, "community_posts", postId, "comments", commentId));
}

export async function resolveReportRemote(
  reportId: string,
  status: "resolved" | "dismissed"
): Promise<void> {
  const db = getNamedFirestore();
  await updateDoc(doc(db, "community_reports", reportId), { status });
}
