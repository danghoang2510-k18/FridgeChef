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
  AdminMember,
  AdminRecipe,
  AdminReportItem,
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
      `Tài khoản này hiện tại chưa được cấp quyền quản trị nên không thể truy cập. Vui lòng liên hệ người quản trị hệ thống`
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
  reports: AdminReportItem[];
  admins: AdminMember[];
  growthData: DailyGrowthPoint[];
}> {
  const db = getNamedFirestore();

  const [usersSnap, recipesSnap, postsSnap, reportsSnap, recipeReportsSnap, adminsSnap] =
    await Promise.all([
      getDocs(query(collection(db, "users"), limit(200))),
      getDocs(query(collection(db, "public_recipes"), limit(200))),
      getDocs(
        query(
          collection(db, "community_posts"),
          orderBy("createdAt", "desc"),
          limit(100)
        )
      ),
      getDocs(query(collection(db, "community_reports"), limit(200))),
      getDocs(query(collection(db, "recipe_reports"), limit(200))),
      getDocs(query(collection(db, "admins"), limit(100))),
    ]);

  const userNameById = new Map<string, string>();
  usersSnap.docs.forEach((d) => {
    const name = String(d.data().displayName ?? "").trim();
    if (name) userNameById.set(d.id, name);
  });

  const adminNameById = new Map<string, string>();
  adminsSnap.docs.forEach((d) => {
    const data = d.data();
    const label = String(data.displayName ?? "").trim() || String(data.email ?? "").trim();
    if (label) adminNameById.set(d.id, label);
  });

  const postInfoById = new Map<string, { caption: string; authorName: string }>();
  postsSnap.docs.forEach((d) => {
    const data = d.data();
    postInfoById.set(d.id, {
      caption: String(data.caption ?? ""),
      authorName: String(data.authorName ?? "Người dùng"),
    });
  });

  const recipeInfoById = new Map<string, { title: string; authorName: string }>();
  recipesSnap.docs.forEach((d) => {
    const data = d.data();
    recipeInfoById.set(d.id, {
      title: String(data.title ?? "Công thức"),
      authorName: String(data.authorName ?? "Người dùng"),
    });
  });

  const toMillis = (ts: unknown): number =>
    ts instanceof Timestamp ? ts.toMillis() : 0;

  const mapReportDoc = (
    d: (typeof reportsSnap.docs)[number],
    targetType: "cooksnap" | "recipe"
  ): {
    rep: CooksnapReport;
    fullItem: AdminReportItem;
    sortMs: number;
    targetId: string;
    ownerId: string;
  } => {
    const data = d.data();
    const targetId = String(
      targetType === "cooksnap" ? (data.postId ?? "") : (data.recipeId ?? "")
    );
    const ownerId = String(
      targetType === "cooksnap"
        ? (data.postOwnerId ?? "")
        : (data.recipeOwnerId ?? "")
    );
    const reporterUid = String(data.userId ?? "");
    const status: CooksnapReport["status"] =
      data.status === "resolved"
        ? "resolved"
        : data.status === "rejected" || data.status === "dismissed"
          ? "dismissed"
          : "pending";
    const reason = `${String(data.reason ?? "other")}${
      data.details ? ` — ${String(data.details)}` : ""
    }`;
    const createdAt = formatTs(data.createdAt);
    const reporterName =
      userNameById.get(reporterUid) ??
      (String(data.reporterName ?? "").trim() ||
        reporterUid.slice(0, 12) ||
        "Người dùng");
    const handledByRaw = String(data.handledBy ?? "").trim();
    const handledBy = handledByRaw
      ? (adminNameById.get(handledByRaw) ??
        userNameById.get(handledByRaw) ??
        handledByRaw.slice(0, 14))
      : undefined;
    const handledAt = formatTs(data.handledAt) || undefined;

    const livePost =
      targetType === "cooksnap" ? postInfoById.get(targetId) : undefined;
    const liveRecipe =
      targetType === "recipe" ? recipeInfoById.get(targetId) : undefined;
    const targetExists = Boolean(livePost || liveRecipe);
    const targetTitle =
      livePost?.caption ||
      liveRecipe?.title ||
      String(
        data.captionSnapshot ??
          data.recipeTitle ??
          data.titleSnapshot ??
          "(Nội dung đã bị xóa)"
      );
    const targetAuthorName =
      livePost?.authorName ||
      liveRecipe?.authorName ||
      userNameById.get(ownerId) ||
      String(data.authorName ?? "Người dùng");

    const rep: CooksnapReport = {
      id: d.id,
      reporterUid,
      reporterName,
      reason,
      status,
      createdAt,
    };

    const fullItem: AdminReportItem = {
      id: d.id,
      targetType,
      targetId,
      targetTitle,
      targetAuthorName,
      targetExists,
      reporterUid,
      reporterName,
      reason,
      status,
      createdAt,
      handledBy,
      handledAt,
    };

    return { rep, fullItem, sortMs: toMillis(data.createdAt), targetId, ownerId };
  };

  const reportsByPost = new Map<string, CooksnapReport[]>();
  const reportsByRecipe = new Map<string, CooksnapReport[]>();
  const reportCountByOwner = new Map<string, number>();
  const allReportsWithSort: { item: AdminReportItem; sortMs: number }[] = [];

  reportsSnap.docs.forEach((d) => {
    const { rep, fullItem, sortMs, targetId, ownerId } = mapReportDoc(
      d,
      "cooksnap"
    );
    const arr = reportsByPost.get(targetId) ?? [];
    arr.push(rep);
    reportsByPost.set(targetId, arr);
    allReportsWithSort.push({ item: fullItem, sortMs });
    if (ownerId) {
      reportCountByOwner.set(ownerId, (reportCountByOwner.get(ownerId) ?? 0) + 1);
    }
  });

  recipeReportsSnap.docs.forEach((d) => {
    const { rep, fullItem, sortMs, targetId, ownerId } = mapReportDoc(
      d,
      "recipe"
    );
    const arr = reportsByRecipe.get(targetId) ?? [];
    arr.push(rep);
    reportsByRecipe.set(targetId, arr);
    allReportsWithSort.push({ item: fullItem, sortMs });
    if (ownerId) {
      reportCountByOwner.set(ownerId, (reportCountByOwner.get(ownerId) ?? 0) + 1);
    }
  });

  allReportsWithSort.sort((a, b) => {
    const ap = a.item.status === "pending" ? 0 : 1;
    const bp = b.item.status === "pending" ? 0 : 1;
    if (ap !== bp) return ap - bp;
    return b.sortMs - a.sortMs;
  });
  const reports = allReportsWithSort.map((entry) => entry.item);

  const recipesCountByOwner = new Map<string, number>();
  const recipes: AdminRecipe[] = recipesSnap.docs.map((d) => {
    const data = d.data();
    const ownerUid = String(data.userId ?? "");
    recipesCountByOwner.set(
      ownerUid,
      (recipesCountByOwner.get(ownerUid) ?? 0) + 1
    );
    const avgRating = Number(data.rating ?? 0);
    const ratingSum = avgRating > 0 ? avgRating : 0;
    const ratingCount = avgRating > 0 ? 1 : 0;
    const cat = String(data.category ?? "Món mặn");
    const allowedCats = [
      "Món mặn",
      "Món chay",
      "Món xào",
      "Món canh",
      "Món tráng miệng",
    ] as const;
    const legacyCategoryMap: Record<string, AdminRecipe["category"]> = {
      "Canh & Lẩu": "Món canh",
      Healthy: "Món chay",
      Chay: "Món chay",
      "Ăn vặt": "Món tráng miệng",
      "Tráng miệng": "Món tráng miệng",
    };
    const category = allowedCats.includes(cat as (typeof allowedCats)[number])
      ? (cat as AdminRecipe["category"])
      : (legacyCategoryMap[cat] ?? "Món mặn");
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
      ratingSum,
      ratingCount,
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
      reports: reportsByRecipe.get(d.id) ?? [],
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
      commentsCount: Number(data.commentsCount ?? 0),
      status: "visible",
      createdAt: formatTs(data.createdAt),
      comments: [],
      reports: reportsByPost.get(d.id) ?? [],
    };
  });

  const users: AdminUser[] = usersSnap.docs.map((d) => {
    const data = d.data();
    const displayName = String(data.displayName ?? "Người dùng");
    const isBanned = data.banned === true;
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
      status: isBanned ? "locked" : "active",
      lockReason: isBanned
        ? "Tài khoản đã bị khóa bởi quản trị viên."
        : undefined,
      createdAt: formatTs(data.createdAt ?? data.updatedAt),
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

  const admins: AdminMember[] = adminsSnap.docs.map((d) => {
    const data = d.data();
    return {
      uid: d.id,
      email: String(data.email ?? ""),
      displayName: String(data.displayName ?? "Quản trị viên"),
      addedBy: String(data.addedBy ?? ""),
      createdAt: formatTs(data.createdAt ?? data.createadAt),
    };
  });

  return {
    users,
    recipes,
    cooksnaps,
    reports,
    admins,
    growthData: Array.from(buckets.values()),
  };
}

export async function setUserLockRemote(
  uid: string,
  lock: boolean,
  _reason: string,
  _adminUid: string
): Promise<void> {
  const db = getNamedFirestore();
  await updateDoc(doc(db, "users", uid), { banned: lock });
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
  status: "resolved" | "dismissed",
  adminUid: string,
  options?: { postId?: string; deletePost?: boolean }
): Promise<void> {
  const db = getNamedFirestore();
  if (options?.deletePost && options.postId) {
    await deleteDoc(doc(db, "community_posts", options.postId));
  }
  const firestoreStatus = status === "dismissed" ? "rejected" : "resolved";
  await updateDoc(doc(db, "community_reports", reportId), {
    status: firestoreStatus,
    handledBy: adminUid,
    handledAt: serverTimestamp(),
    adminNote: "",
  });
}

export async function resolveRecipeReportRemote(
  reportId: string,
  status: "resolved" | "dismissed",
  adminUid: string,
  options?: { recipeId?: string; deleteRecipe?: boolean }
): Promise<void> {
  const db = getNamedFirestore();
  if (options?.deleteRecipe && options.recipeId) {
    await deleteDoc(doc(db, "public_recipes", options.recipeId));
  }
  const firestoreStatus = status === "dismissed" ? "rejected" : "resolved";
  await updateDoc(doc(db, "recipe_reports", reportId), {
    status: firestoreStatus,
    handledBy: adminUid,
    handledAt: serverTimestamp(),
    adminNote: "",
  });
}

export async function addAdminRemote(
  uid: string,
  email: string,
  displayName: string,
  currentAdminUid: string
): Promise<void> {
  const db = getNamedFirestore();
  await setDoc(doc(db, "admins", uid.trim()), {
    email: email.trim(),
    displayName: displayName.trim() || "Quản trị viên",
    createdAt: serverTimestamp(),
    addedBy: currentAdminUid,
  });
}

export async function removeAdminRemote(uid: string): Promise<void> {
  const db = getNamedFirestore();
  await deleteDoc(doc(db, "admins", uid));
}
