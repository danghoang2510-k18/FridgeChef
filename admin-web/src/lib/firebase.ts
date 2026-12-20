import { initializeApp, getApps, type FirebaseApp } from "firebase/app";
import { connectAuthEmulator, getAuth, type Auth } from "firebase/auth";
import {
  connectFirestoreEmulator,
  getFirestore,
  type Firestore,
} from "firebase/firestore";

const DEFAULT_PROJECT_ID = "gen-lang-client-0719923142";
const DEFAULT_DATABASE_ID = "ai-studio-android-9504733b-fa33-45c6-b7d2-bf289c3877ea";

const apiKey = import.meta.env.VITE_FIREBASE_API_KEY?.trim() ?? "";
const appId = import.meta.env.VITE_FIREBASE_APP_ID?.trim() ?? "";
const useEmulators = import.meta.env.VITE_USE_EMULATORS === "true";

export const firebaseConfig = {
  apiKey: apiKey || (useEmulators ? "demo-api-key" : ""),
  appId: appId || (useEmulators ? "1:000000000000:web:demo" : ""),
  projectId: import.meta.env.VITE_FIREBASE_PROJECT_ID?.trim() || DEFAULT_PROJECT_ID,
  authDomain:
    import.meta.env.VITE_FIREBASE_AUTH_DOMAIN?.trim() ||
    `${DEFAULT_PROJECT_ID}.firebaseapp.com`,
  storageBucket:
    import.meta.env.VITE_FIREBASE_STORAGE_BUCKET?.trim() ||
    `${DEFAULT_PROJECT_ID}.firebasestorage.app`,
  messagingSenderId:
    import.meta.env.VITE_FIREBASE_MESSAGING_SENDER_ID?.trim() || "44236043387",
};

export const FIRESTORE_DATABASE_ID =
  import.meta.env.VITE_FIRESTORE_DATABASE_ID?.trim() || DEFAULT_DATABASE_ID;

export const isFirebaseConfigured = Boolean(
  firebaseConfig.apiKey && firebaseConfig.appId
);

let cachedApp: FirebaseApp | null = null;
let cachedAuth: Auth | null = null;
let cachedDb: Firestore | null = null;
let emulatorsConnected = false;

function getFirebaseApp(): FirebaseApp {
  if (cachedApp) return cachedApp;
  const existing = getApps();
  cachedApp = existing.length > 0 ? existing[0] : initializeApp(firebaseConfig);
  return cachedApp;
}

export function getFirebaseAuth(): Auth {
  if (!cachedAuth) {
    cachedAuth = getAuth(getFirebaseApp());
  }
  if (useEmulators && !emulatorsConnected) {
    connectAuthEmulator(cachedAuth, "http://127.0.0.1:9099", {
      disableWarnings: true,
    });
  }
  return cachedAuth;
}

export function getNamedFirestore(): Firestore {
  if (!cachedDb) {
    cachedDb = getFirestore(getFirebaseApp(), FIRESTORE_DATABASE_ID);
  }
  if (useEmulators && !emulatorsConnected) {
    connectFirestoreEmulator(cachedDb, "127.0.0.1", 8085);
    emulatorsConnected = true;
  }
  return cachedDb;
}
