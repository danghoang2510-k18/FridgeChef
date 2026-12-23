export type NavTab = "dashboard" | "users" | "recipes" | "cooksnaps" | "reports" | "admins";

export type AuthProvider = "google" | "email" | "facebook";

export interface AdminUser {
  uid: string;
  displayName: string;
  email: string;
  bio: string;
  avatarInitials: string;
  avatarBg: string;
  provider: AuthProvider;
  emailVerified: boolean;
  publicRecipesCount: number;
  cooksnapsCount: number;
  reportsAgainstCount: number;
  status: "active" | "locked";
  lockReason?: string;
  createdAt: string;
  lastActiveAt: string;
}

export interface RecipeIngredientItem {
  name: string;
  amount: string;
  unit: string;
}

export interface RecipeStepItem {
  stepNumber: number;
  title: string;
  instruction: string;
  durationSeconds: number;
  heatLevel: string;
  tip?: string;
}

export type RecipeSource = "user" | "ai" | "catalog";
export type RecipeStatus = "public";

export type RecipeCategory =
  | "Món mặn"
  | "Món chay"
  | "Món xào"
  | "Món canh"
  | "Món tráng miệng";

export interface AdminRecipe {
  id: string;
  originalRecipeId: string;
  ownerUid: string;
  ownerName: string;
  title: string;
  story: string;
  category: RecipeCategory;
  difficulty: "Dễ" | "Trung bình" | "Khó";
  prepMinutes: number;
  cookMinutes: number;
  servings: number;
  calories: number;
  source: RecipeSource;
  status: RecipeStatus;
  ratingSum: number;
  ratingCount: number;
  imageTint: string;
  imageTag: string;
  imageKey?: string;
  ingredients: RecipeIngredientItem[];
  steps: RecipeStepItem[];
  reports: CooksnapReport[];
  updatedAt: string;
}

export interface CooksnapComment {
  id: string;
  userId: string;
  authorName: string;
  text: string;
  createdAt: string;
}

export interface CooksnapReport {
  id: string;
  reporterUid: string;
  reporterName: string;
  reason: string;
  status: "pending" | "resolved" | "dismissed";
  createdAt: string;
}

export interface AdminCooksnap {
  id: string;
  userId: string;
  authorName: string;
  caption: string;
  hashtag: string;
  recipeId?: string;
  recipeTitle?: string;
  photoId: string;
  photoSizeBytes: number;
  imageTint: string;
  imageTag: string;
  imageKey?: string;
  likesCount: number;
  commentsCount: number;
  status: "visible";
  createdAt: string;
  comments: CooksnapComment[];
  reports: CooksnapReport[];
}

export interface AdminReportItem {
  id: string;
  targetType: "cooksnap" | "recipe";
  targetId: string;
  targetTitle: string;
  targetAuthorName: string;
  targetExists: boolean;
  reporterUid: string;
  reporterName: string;
  reason: string;
  status: "pending" | "resolved" | "dismissed";
  createdAt: string;
  handledBy?: string;
  handledAt?: string;
}

export interface DailyGrowthPoint {
  date: string;
  cooksnaps: number;
  recipes: number;
}

export interface AdminMember {
  uid: string;
  email: string;
  displayName: string;
  addedBy: string;
  createdAt: string;
}
