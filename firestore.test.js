const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_bepai_123";
const BOB_UID = "bob_bepai_456";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user cannot read or write any BếpAI user data", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 2000);

  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("pantry_items").get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("recipes").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Khách",
      levelTitle: "BếpAI Mới",
      recipesCount: 0,
      cooksnapsCount: 0,
      savedCount: 0,
      aiScansCount: 0,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Owner can create and update UserProfile; rejects ghost fields, future timestamps, and cross-user access", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Minh Anh",
      bio: "Yêu bếp Việt mỗi ngày",
      levelTitle: "BếpAI Master",
      recipesCount: 3,
      cooksnapsCount: 5,
      savedCount: 8,
      aiScansCount: 12,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Minh Anh Chef",
      aiScansCount: 13,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Reject future timestamp
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hacker",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject immutable createdAt mutation
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: new Date(Date.now() - 500),
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Cross-user denial
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({ displayName: "Stolen", updatedAt: new Date(Date.now() - 500) }));
});

test("PantryIngredient CRUD, list on empty/populated collection, and @DocumentId `id` rejection", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 5000);

  // Listing empty subcollection must succeed
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("pantry_items").get());

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("pantry_items").doc("ing_1").set({
      userId: ALICE_UID,
      name: "Thịt ba chỉ",
      quantity: "400g",
      category: "Tươi sống",
      freshness: "Tươi mới",
      pantryItem: false,
      selected: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("pantry_items").doc("ing_1").update({
      quantity: "500g",
      selected: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject storing `@DocumentId` id inside document map
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("pantry_items").doc("ing_2").set({
      id: "ing_2",
      userId: ALICE_UID,
      name: "Cà chua",
      quantity: "3 quả",
      category: "Rau củ",
      freshness: "Tươi mới",
      pantryItem: false,
      selected: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Cross-user isolation
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("pantry_items").get());
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("pantry_items").doc("ing_1").delete());
});

test("UserRecipe create, partial update, invalid difficulty enum rejection, and subcollections parity", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = new Date(Date.now() - 5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_thit_kho").set({
      userId: ALICE_UID,
      title: "Thịt kho tàu trứng cút",
      story: "Món cơm gia đình đậm đà chuẩn vị.",
      category: "Món mặn",
      difficulty: "Trung bình",
      prepMinutes: 15,
      cookMinutes: 40,
      servings: 4,
      calories: 520,
      rating: 4.9,
      matchPercent: 95,
      imageKey: "thit_kho_tau",
      authorName: "Minh Anh",
      aiTip: "Thắng nước màu lửa nhỏ giúp thịt óng đẹp.",
      source: "user",
      favorite: true,
      collectionId: "col_family",
      ingredients: [{ name: "Thịt ba chỉ", amount: "400", unit: "g", owned: true }],
      steps: [{ stepNumber: 1, title: "Sơ chế thịt", instruction: "Thái miếng vuông vừa ăn.", durationSeconds: 300, heatLevel: "Lửa vừa", tip: "Chần sơ nước sôi" }],
      tags: ["Món Việt", "Cơm nhà"],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Toggle favorite partial update
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_thit_kho").update({
      favorite: false,
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Reject invalid difficulty enum
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("recipes").doc("rec_bad").set({
      userId: ALICE_UID,
      title: "Món lỗi",
      category: "Món mặn",
      difficulty: "Siêu khó",
      prepMinutes: 10,
      cookMinutes: 20,
      servings: 2,
      calories: 300,
      rating: 4.5,
      matchPercent: 80,
      authorName: "Minh Anh",
      source: "user",
      favorite: false,
      ingredients: [],
      steps: [],
      tags: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Collections, ShoppingItems, CommunityPosts, Notifications
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("collections").doc("col_1").set({
      userId: ALICE_UID,
      title: "Bữa cơm 20 phút",
      subtitle: "Nhanh gọn sau giờ làm",
      coverKey: "trung_ca_chua",
      recipeCount: 4,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("shopping_items").doc("shop_1").set({
      userId: ALICE_UID,
      name: "Nước dừa tươi",
      amount: "300ml",
      recipeTitle: "Thịt kho tàu",
      checked: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("community_posts").doc("post_1").set({
      userId: ALICE_UID,
      authorName: "Minh Anh",
      authorBadge: "BếpAI Master",
      caption: "Thành phẩm thịt kho nóng hổi cho bữa tối!",
      hashtag: "#BuaCom20Phut",
      recipeTitle: "Thịt kho tàu",
      recipeId: "rec_thit_kho",
      imageKey: "thit_kho_tau",
      likesCount: 1,
      commentsCount: 0,
      liked: true,
      bookmarked: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("notifications").doc("notif_1").set({
      userId: ALICE_UID,
      title: "Trợ lý BếpAI gợi ý bữa tối",
      body: "Bạn đang có trứng và cà chua — thử ngay món Trứng bác cà chua!",
      category: "ai",
      actionLabel: "Xem công thức",
      targetType: "recipe",
      targetId: "catalog_trung_ca_chua",
      unread: true,
      createdAt: created,
      updatedAt: created,
    })
  );
});
