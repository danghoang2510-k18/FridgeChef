const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const firebase = require("firebase/compat/app");
require("firebase/compat/firestore");
const { serverTimestamp, increment } = firebase.firestore.FieldValue;

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_bepai_123";
const BOB_UID = "bob_bepai_456";

async function seedSocialPost(id = "discussion") {
  await testEnv.withSecurityRulesDisabled(async context => {
    const db = context.firestore();
    await db.doc(`users/${ALICE_UID}`).set({displayName: "Alice"});
    await db.doc(`users/${BOB_UID}`).set({displayName: "Bob"});
    await db.doc(`community_posts/${id}`).set({userId: ALICE_UID, authorName: "Alice", caption: "Cơm nhà",
      likesCount: 0, commentsCount: 0, createdAt: new Date(), updatedAt: new Date()});
  });
}

function eventNotice(type, postId, commentId = "") {
  return {userId: ALICE_UID, actorId: BOB_UID, eventType: type, postId, commentId,
    title: type === "like" ? "Cooksnap có lượt thích mới" : "Cooksnap có bình luận mới",
    body: `Bob ${type === "like" ? "đã thích" : "đã bình luận về"} Cooksnap của bạn.`,
    category: "community", targetType: "post", targetId: postId, actionLabel: "Xem bài đăng",
    unread: true, createdAt: serverTimestamp(), updatedAt: serverTimestamp()};
}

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
      category: "Rau củ",
      freshness: "Dùng sớm",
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
      collectionId: "col_family",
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

  // Collections, ShoppingItems, shared CommunityPosts, Notifications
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
    aliceDb.collection("community_posts").doc("post_1").set({
      userId: ALICE_UID,
      authorName: "Minh Anh",
      authorBadge: "BếpAI Master",
      caption: "Thành phẩm thịt kho nóng hổi cho bữa tối!",
      hashtag: "#BuaCom20Phut",
      recipeTitle: "Thịt kho tàu",
      recipeId: "",
      imageKey: "thit_kho_tau",
      likesCount: 1,
      commentsCount: 0,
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

test("New account can check the shared feed, initialize its profile, and save a scan atomically", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const profile = aliceDb.collection("users").doc(ALICE_UID);
  const ingredients = profile.collection("pantry_items");

  // ensureUserSeeded reads this before committing the new user's profile.
  await assertSucceeds(aliceDb.collection("community_posts").limit(1).get());

  const batch = aliceDb.batch();
  batch.set(profile, {
    userId: ALICE_UID, displayName: "Đầu Bếp Mới", levelTitle: "BếpAI Master",
    recipesCount: 0, cooksnapsCount: 0, savedCount: 0, aiScansCount: 0,
    createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
  });
  batch.set(ingredients.doc("starter"), {
    userId: ALICE_UID, name: "Trứng gà", quantity: "2 quả",
    category: "Tươi sống", freshness: "Tươi mới", pantryItem: false, selected: true,
    createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
  });
  await assertSucceeds(batch.commit());

  const scan = aliceDb.batch();
  scan.set(ingredients.doc("scanned"), {
    userId: ALICE_UID, name: "Cà chua", quantity: "1 quả",
    category: "Rau củ", freshness: "Tươi mới", pantryItem: false, selected: true,
    createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
  });
  scan.update(profile, { aiScansCount: increment(1), updatedAt: serverTimestamp() });
  await assertSucceeds(scan.commit());
  const { strict: assert } = require("node:assert");
  assert.equal((await profile.get()).data().aiScansCount, 1);
  assert.equal((await ingredients.get()).size, 2);

  await assertFails(bobDb.collection("users").doc(ALICE_UID).update({
    aiScansCount: increment(1), updatedAt: serverTimestamp(),
  }));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("pantry_items").get());
});

test("Shared feed keeps private markers and restricts cross-user changes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const post = aliceDb.collection("community_posts").doc("shared_post");
  await assertSucceeds(post.set({
    userId: ALICE_UID, authorName: "Minh Anh", caption: "Bữa cơm nhà",
    likesCount: 0, commentsCount: 0,
    createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
  }));
  await assertSucceeds(bobDb.collection("community_posts").limit(100).get());
  await assertFails(bobDb.collection("community_posts").get());
  await assertFails(testEnv.unauthenticatedContext().firestore().collection("community_posts").limit(1).get());

  const bobPost = bobDb.collection("community_posts").doc("shared_post");
  await assertFails(bobPost.update({ caption: "Nội dung bị sửa", updatedAt: serverTimestamp() }));
  await assertFails(bobPost.update({ likesCount: 1, updatedAt: serverTimestamp() }));
  const marker = bobDb.collection("users").doc(BOB_UID).collection("post_likes").doc("shared_post");
  const like = bobDb.batch();
  like.set(marker, { postId: "shared_post", createdAt: serverTimestamp() });
  like.update(bobPost, { likesCount: increment(1), updatedAt: serverTimestamp() });
  await assertSucceeds(like.commit());
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("post_likes").get());

  const unlike = bobDb.batch();
  unlike.delete(marker);
  unlike.update(bobPost, { likesCount: increment(-1), updatedAt: serverTimestamp() });
  await assertSucceeds(unlike.commit());
  await assertSucceeds(bobDb.collection("users").doc(BOB_UID).collection("post_bookmarks").doc("shared_post").set({
    postId: "shared_post", createdAt: serverTimestamp(),
  }));
  await assertFails(aliceDb.collection("users").doc(BOB_UID).collection("post_bookmarks").get());
});

test("Only a post owner can delete it together with their markers and decrement the profile count", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const post = aliceDb.collection("community_posts").doc("delete_own");
  const profile = aliceDb.collection("users").doc(ALICE_UID);
  await assertSucceeds(profile.set({
    userId: ALICE_UID, displayName: "Minh Anh", levelTitle: "BếpAI Mới",
    recipesCount: 0, cooksnapsCount: 1, savedCount: 0, aiScansCount: 0,
    createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
  }));
  await assertSucceeds(post.set({
    userId: ALICE_UID, authorName: "Minh Anh", caption: "Bài thử xóa",
    likesCount: 0, commentsCount: 0, createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
  }));
  await assertFails(bobDb.collection("community_posts").doc("delete_own").delete());
  await assertFails(testEnv.unauthenticatedContext().firestore().collection("community_posts").doc("delete_own").delete());
  await assertSucceeds(aliceDb.runTransaction(async tx => {
    const snapshot = await tx.get(post);
    const owner = await tx.get(profile);
    require("node:assert/strict").equal(snapshot.data().userId, ALICE_UID);
    tx.delete(post);
    tx.update(profile, {cooksnapsCount: Math.max(0, owner.data().cooksnapsCount - 1), updatedAt: serverTimestamp()});
  }));
  const cleanup = aliceDb.batch();
  cleanup.delete(profile.collection("post_likes").doc("delete_own"));
  cleanup.delete(profile.collection("post_bookmarks").doc("delete_own"));
  await assertSucceeds(cleanup.commit());
  require("node:assert/strict").equal((await profile.get()).data().cooksnapsCount, 0);
  require("node:assert/strict").equal((await post.get()).exists, false);
});

test("Deleting a collection unlinks recipes without deleting them or changing favorites, and denies other accounts", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const group = aliceDb.collection("users").doc(ALICE_UID).collection("collections").doc("dinner");
  const recipes = aliceDb.collection("users").doc(ALICE_UID).collection("recipes");
  const recipe = {
    userId: ALICE_UID, title: "Canh rau", category: "Canh", difficulty: "Dễ",
    prepMinutes: 5, cookMinutes: 10, servings: 2, calories: 100, rating: 0, matchPercent: 0,
    authorName: "Minh Anh", source: "user", favorite: true, collectionId: "dinner",
    ingredients: [], steps: [], tags: [], createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
  };
  await assertSucceeds(group.set({userId: ALICE_UID, title: "Bữa tối", recipeCount: 1,
    createdAt: serverTimestamp(), updatedAt: serverTimestamp()}));
  await assertSucceeds(recipes.doc("soup").set(recipe));
  await assertSucceeds(recipes.doc("other").set({...recipe, collectionId: "another"}));
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("collections").doc("dinner").delete());
  const members = await assertSucceeds(recipes.where("collectionId", "==", "dinner").get());
  const unlink = aliceDb.batch();
  members.docs.forEach(doc => unlink.update(doc.ref, {collectionId: "", updatedAt: serverTimestamp()}));
  await assertSucceeds(unlink.commit());
  await assertSucceeds(group.delete());
  const assert = require("node:assert/strict");
  assert.equal((await recipes.doc("soup").get()).data().favorite, true);
  assert.equal((await recipes.doc("soup").get()).data().collectionId, "");
  assert.equal((await recipes.doc("other").get()).data().collectionId, "another");
  assert.equal((await group.get()).exists, false);
});

test("Shared photos allow authenticated reads, owner creation/deletion, and enforce size and immutability", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const guestDb = testEnv.unauthenticatedContext().firestore();
  const photo = {
    userId: ALICE_UID,
    image: firebase.firestore.Blob.fromUint8Array(new Uint8Array([255, 216, 255, 217])),
    contentType: "image/jpeg", createdAt: serverTimestamp(),
  };
  const ref = aliceDb.collection("shared_photos").doc("photo_1");
  await assertSucceeds(ref.set(photo));
  const read = await assertSucceeds(bobDb.collection("shared_photos").doc("photo_1").get());
  require("node:assert/strict").equal(read.data().image.toUint8Array().length, 4);
  await assertFails(guestDb.collection("shared_photos").doc("photo_1").get());
  await assertFails(bobDb.collection("shared_photos").get());
  await assertFails(bobDb.collection("shared_photos").doc("forged").set(photo));
  await assertFails(ref.set({...photo, image: firebase.firestore.Blob.fromUint8Array(new Uint8Array([1]))}));
  await assertFails(aliceDb.collection("shared_photos").doc("oversized").set({
    ...photo, image: firebase.firestore.Blob.fromUint8Array(new Uint8Array(120001)),
  }));
  await assertFails(aliceDb.collection("shared_photos").doc("wrong_type").set({...photo, contentType: "text/html"}));
  await assertFails(bobDb.collection("shared_photos").doc("photo_1").delete());
  await assertSucceeds(ref.delete());
});

test("Public recipes are readable by signed-in users and can be made private without exposing the private cookbook", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const guest = testEnv.unauthenticatedContext().firestore();
  const recipe = {
    userId: ALICE_UID, title: "Trứng chiên", category: "Món mặn", difficulty: "Dễ",
    prepMinutes: 5, cookMinutes: 5, servings: 2, calories: 200, rating: 0, matchPercent: 0,
    authorName: "Minh Anh", source: "user", favorite: true, visibility: "private",
    ingredients: [{name: "Trứng", amount: "2", unit: "quả", owned: true}],
    steps: [{stepNumber: 1, title: "Chiên", instruction: "Chiên chín.", durationSeconds: 120, heatLevel: "Lửa vừa", tip: ""}],
    tags: [], createdAt: serverTimestamp(), updatedAt: serverTimestamp(),
  };
  const privateRef = alice.collection("users").doc(ALICE_UID).collection("recipes").doc("recipe_1");
  const publicId = `${ALICE_UID}_recipe_1`;
  const publicRef = alice.collection("public_recipes").doc(publicId);
  await assertSucceeds(privateRef.set(recipe));
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("recipes").doc("recipe_1").get());
  await assertFails(privateRef.update({visibility: "public", updatedAt: serverTimestamp()}));
  const publish = alice.batch();
  publish.update(privateRef, {visibility: "public", updatedAt: serverTimestamp()});
  publish.set(publicRef, {...recipe, visibility: "public", favorite: false, originalRecipeId: "recipe_1"});
  await assertSucceeds(publish.commit());
  await assertSucceeds(castVote(bob, BOB_UID, publicId, 4, ALICE_UID, "recipe_1", false));
  await assertSucceeds(bob.collection("public_recipes").get());
  await assertSucceeds(bob.collection("public_recipes").doc(publicId).get());
  await assertFails(guest.collection("public_recipes").doc(publicId).get());
  await assertFails(bob.collection("public_recipes").doc(publicId).update({title: "Stolen"}));
  await assertFails(bob.collection("public_recipes").doc(publicId).delete());
  await assertFails(alice.collection("public_recipes").doc(`${ALICE_UID}_missing`).set({...recipe, visibility: "public", favorite: false, originalRecipeId: "missing"}));
  const post = {userId: ALICE_UID, authorName: "Minh Anh", caption: "Thành phẩm",
    recipeId: publicId, recipeTitle: recipe.title, likesCount: 0, commentsCount: 0,
    createdAt: serverTimestamp(), updatedAt: serverTimestamp()};
  await assertSucceeds(alice.collection("community_posts").doc("public_link").set(post));
  await assertFails(alice.collection("community_posts").doc("private_snapshot").set({...post, linkedRecipe: recipe}));
  await assertFails(privateRef.update({visibility: "private", updatedAt: serverTimestamp()}));
  const edit = alice.batch();
  edit.update(privateRef, {title: "Trứng chiên mới", updatedAt: serverTimestamp()});
  edit.set(publicRef, {...recipe, title: "Trứng chiên mới", visibility: "public", favorite: false, originalRecipeId: "recipe_1"});
  await assertSucceeds(edit.commit());
  require("node:assert/strict").equal((await bob.collection("public_recipes").doc(publicId).get()).data().title, "Trứng chiên mới");
  const hide = alice.batch();
  hide.update(privateRef, {visibility: "private", updatedAt: serverTimestamp()});
  hide.delete(publicRef);
  await assertSucceeds(hide.commit());
  require("node:assert/strict").equal((await bob.collection("public_recipes").doc(publicId).get()).exists, false);
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("recipes").doc("recipe_1").get());
  await assertFails(bob.collection("recipe_ratings").doc(publicId).get());
  await assertSucceeds(privateRef.update({title: "Chỉ mình tôi", updatedAt: serverTimestamp()}));
  await assertFails(bob.collection("users").doc(ALICE_UID).collection("recipes").doc("recipe_1").delete());
  await assertSucceeds(privateRef.delete());
  const privatePhoto = alice.collection("shared_photos").doc("private_cover");
  await assertSucceeds(privatePhoto.set({userId: ALICE_UID, public: false,
    image: firebase.firestore.Blob.fromUint8Array(new Uint8Array([255, 216, 255, 217])), contentType: "image/jpeg", createdAt: serverTimestamp()}));
  await assertSucceeds(privatePhoto.get());
  await assertFails(bob.collection("shared_photos").doc("private_cover").get());
  await assertSucceeds(privatePhoto.update({public: true}));
  await assertSucceeds(bob.collection("shared_photos").doc("private_cover").get());
});

async function castVote(db, uid, key, stars, ownerId = "", recipeId = key, catalog = true) {
  const stats = db.collection("recipe_ratings").doc(key);
  const mine = stats.collection("ratings").doc(uid);
  return db.runTransaction(async tx => {
    const old = await tx.get(mine);
    tx.set(stats, {ownerId, recipeId, catalog,
      sum: increment(stars - (old.data()?.stars || 0)),
      count: increment(old.exists ? 0 : 1), updatedAt: serverTimestamp()}, {merge: true});
    tx.set(mine, {stars, updatedAt: serverTimestamp()});
  });
}

test("Ratings are one per account, update totals atomically, and reject forged totals or other people's votes", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const key = "catalog_thit_kho_tau";
  await assertSucceeds(castVote(alice, ALICE_UID, key, 4));
  await assertSucceeds(castVote(bob, BOB_UID, key, 2));
  await assertSucceeds(castVote(alice, ALICE_UID, key, 5));
  const stats = alice.collection("recipe_ratings").doc(key);
  const assert = require("node:assert/strict");
  assert.equal((await stats.get()).data().sum, 7);
  assert.equal((await stats.get()).data().count, 2);
  await assertFails(castVote(bob, BOB_UID, key, 6));
  await assertFails(bob.collection("recipe_ratings").doc(key).update({sum: 100, updatedAt: serverTimestamp()}));
  await assertFails(bob.collection("recipe_ratings").doc(key).collection("ratings").doc(ALICE_UID).set({stars: 1, updatedAt: serverTimestamp()}));
  await assertFails(alice.collection("recipe_ratings").doc(key).collection("ratings").doc(ALICE_UID).update({stars: 1, updatedAt: serverTimestamp()}));
  await assertFails(bob.collection("recipe_ratings").doc(key).collection("ratings").doc(ALICE_UID).get());
  await assertFails(testEnv.unauthenticatedContext().firestore().collection("recipe_ratings").doc(key).get());
  await assertFails(bob.collection("recipe_ratings").doc(`${ALICE_UID}_private`).get());
  const votes = await Promise.all([castVote(alice, ALICE_UID, key, 3), castVote(bob, BOB_UID, key, 4)]);
  assert.equal(votes.length, 2);
  assert.equal((await stats.get()).data().sum, 7);
  assert.equal((await stats.get()).data().count, 2);
});


test("Password accounts cannot access app data until their email is verified", async () => {
  const unverified = testEnv.authenticatedContext(ALICE_UID, {email_verified: false, firebase: {sign_in_provider: "password"}}).firestore();
  const verified = testEnv.authenticatedContext(ALICE_UID, {email_verified: true, firebase: {sign_in_provider: "password"}}).firestore();
  await assertFails(unverified.collection("community_posts").limit(1).get());
  await assertFails(unverified.doc(`users/${ALICE_UID}`).get());
  await assertSucceeds(verified.collection("community_posts").limit(1).get());
});

test("Comments and notifications require real matching events and protect author identity", async () => {
  await seedSocialPost();
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const comment = bob.doc("community_posts/discussion/comments/comment1");
  const notice = bob.doc(`users/${ALICE_UID}/notifications/comment_comment1`);
  const vote = {userId: BOB_UID, authorName: "Bob", text: "Nhìn ngon quá!", createdAt: serverTimestamp()};
  await assertFails(notice.set(eventNotice("comment", "discussion", "comment1")));
  await assertFails(comment.set({...vote, userId: ALICE_UID}));
  await assertFails(comment.set({...vote, authorName: "Alice"}));
  await assertFails(comment.set({...vote, text: "x".repeat(601)}));
  const batch = bob.batch();
  batch.set(comment, vote);
  batch.set(notice, eventNotice("comment", "discussion", "comment1"));
  await assertSucceeds(batch.commit());
  await assertSucceeds(alice.doc(`users/${ALICE_UID}/notifications/comment_comment1`).get());
  await assertFails(notice.get());
  await assertFails(notice.set(eventNotice("comment", "discussion", "comment1")));
  await assertSucceeds(alice.doc(`users/${ALICE_UID}/notifications/comment_comment1`).update({unread: false, updatedAt: serverTimestamp()}));
  await assertSucceeds(alice.collection("community_posts/discussion/comments").orderBy("createdAt", "desc").limit(100).get());
  await assertFails(alice.doc("community_posts/discussion/comments/comment1").delete());
  await assertSucceeds(comment.delete());
  await alice.doc("community_posts/discussion").delete();
  await assertFails(bob.doc("community_posts/discussion/comments/orphan").set(vote));
});

test("Like notifications cannot be forged, replayed or sent to unrelated recipients", async () => {
  await seedSocialPost("likes_real");
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const post = bob.doc("community_posts/likes_real");
  const marker = bob.doc(`users/${BOB_UID}/post_likes/likes_real`);
  const ref = bob.doc(`users/${ALICE_UID}/notifications/like_likes_real_${BOB_UID}`);
  await assertFails(ref.set(eventNotice("like", "likes_real")));
  const batch = bob.batch();
  batch.set(marker, {postId: "likes_real", createdAt: serverTimestamp()});
  batch.update(post, {likesCount: increment(1), updatedAt: serverTimestamp()});
  batch.set(ref, eventNotice("like", "likes_real"));
  await assertSucceeds(batch.commit());
  await assertFails(ref.set(eventNotice("like", "likes_real")));
  const unlike = bob.batch(); unlike.delete(marker); unlike.update(post, {likesCount: increment(-1), updatedAt: serverTimestamp()});
  await assertSucceeds(unlike.commit());
  const again = bob.batch(); again.set(marker, {postId: "likes_real", createdAt: serverTimestamp()});
  again.update(post, {likesCount: increment(1), updatedAt: serverTimestamp()}); again.set(ref, eventNotice("like", "likes_real"));
  await assertSucceeds(again.commit());
  await assertFails(bob.doc(`users/${ALICE_UID}/notifications/invented`).set(eventNotice("like", "likes_real")));
});


test("Removed challenge endpoints and new challenge-tagged posts are denied", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  await assertFails(alice.doc(`users/${ALICE_UID}/challenges/quick20`).set({joinedAt:serverTimestamp()}));
  await assertFails(alice.doc(`users/${ALICE_UID}/challenges/quick20/entries/fake`).set({postId:"fake", recipeId:"catalog_trung_ca_chua",createdAt:serverTimestamp()}));
  await assertFails(alice.doc("community_posts/challenge_removed").set({userId:ALICE_UID,authorName:"Alice",caption:"Cơm nhanh",challengeId:"quick20",likesCount:0,commentsCount:0,createdAt:serverTimestamp(),updatedAt:serverTimestamp()}));
});

test("Only the author can edit a Cooksnap image, caption and recipe without changing identity or counters", async () => {
  await seedSocialPost("edit_post");
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ref = alice.doc("community_posts/edit_post");
  await assertSucceeds(ref.update({caption:"Đã sửa nội dung",recipeTitle:"Trứng cà chua",recipeId:"catalog_trung_ca_chua",imageKey:"firestore-photo://new_photo",updatedAt:serverTimestamp()}));
  await assertFails(bob.doc("community_posts/edit_post").update({caption:"Sửa của người khác",updatedAt:serverTimestamp()}));
  await assertFails(ref.update({userId:BOB_UID,updatedAt:serverTimestamp()}));
  await assertFails(ref.update({createdAt:serverTimestamp(),updatedAt:serverTimestamp()}));
  await assertFails(ref.update({likesCount:100,updatedAt:serverTimestamp()}));
  await assertFails(ref.update({recipeId:"missing_private_recipe",updatedAt:serverTimestamp()}));
  await assertFails(ref.update({imageKey:"x".repeat(501),updatedAt:serverTimestamp()}));
  const stored=(await ref.get()).data();
  assertEqual(stored.caption,"Đã sửa nội dung");
});

function assertEqual(actual, expected) { require("node:assert/strict").equal(actual, expected); }

test("Following and blocking are private, blocking removes both follows and prevents interactions in both directions", async () => {
  await seedSocialPost("block_post");
  const alice=testEnv.authenticatedContext(ALICE_UID).firestore(), bob=testEnv.authenticatedContext(BOB_UID).firestore();
  const aliceFollow=alice.doc(`users/${ALICE_UID}/following/${BOB_UID}`);
  const bobFollow=bob.doc(`users/${BOB_UID}/following/${ALICE_UID}`);
  const edge=(id,name)=>({userId:id,displayName:name,createdAt:serverTimestamp()});
  await assertSucceeds(aliceFollow.set(edge(BOB_UID,"Bob")));
  await assertSucceeds(bobFollow.set(edge(ALICE_UID,"Alice")));
  await assertFails(bob.doc(`users/${ALICE_UID}/following/${BOB_UID}`).get());
  await assertFails(alice.doc(`users/${ALICE_UID}/following/${ALICE_UID}`).set(edge(ALICE_UID,"Alice")));
  await assertFails(bob.doc(`users/${ALICE_UID}/following/${BOB_UID}`).delete());
  const block=alice.batch();
  block.set(alice.doc(`users/${ALICE_UID}/blocked_users/${BOB_UID}`),edge(BOB_UID,"Bob"));
  block.delete(aliceFollow);
  block.delete(alice.doc(`users/${BOB_UID}/following/${ALICE_UID}`));
  await assertSucceeds(block.commit());
  assertEqual((await bobFollow.get()).exists,false);
  await assertFails(aliceFollow.set(edge(BOB_UID,"Bob")));
  await assertFails(bobFollow.set(edge(ALICE_UID,"Alice")));
  await assertFails(bob.collection(`users/${ALICE_UID}/blocked_users`).get());
  await assertFails(bob.doc(`users/${BOB_UID}/blocked_users/${BOB_UID}`).set(edge(BOB_UID,"Bob")));
  const like=bob.batch();
  like.set(bob.doc(`users/${BOB_UID}/post_likes/block_post`),{postId:"block_post",createdAt:serverTimestamp()});
  like.update(bob.doc("community_posts/block_post"),{likesCount:increment(1),updatedAt:serverTimestamp()});
  await assertFails(like.commit());
  await assertFails(bob.doc("community_posts/block_post/comments/blocked").set({userId:BOB_UID,authorName:"Bob",text:"Bị chặn",createdAt:serverTimestamp()}));
  await assertFails(bob.doc(`users/${BOB_UID}/post_bookmarks/block_post`).set({postId:"block_post",createdAt:serverTimestamp()}));
  await assertSucceeds(alice.doc(`users/${ALICE_UID}/blocked_users/${BOB_UID}`).delete());
  await assertSucceeds(bobFollow.set(edge(ALICE_UID,"Alice")));
});

test("Reports capture a real post, are private and immutable, and cannot be self-reports or forged moderation", async () => {
  await seedSocialPost("report_post");
  const alice=testEnv.authenticatedContext(ALICE_UID).firestore(), bob=testEnv.authenticatedContext(BOB_UID).firestore();
  const ref=bob.doc(`community_reports/${BOB_UID}_report_post`);
  await assertSucceeds(ref.get());
  const report={userId:BOB_UID,postId:"report_post",postOwnerId:ALICE_UID,reason:"spam",details:"Nội dung quảng cáo",status:"pending",captionSnapshot:"Cơm nhà",imageSnapshot:"",createdAt:serverTimestamp()};
  await assertFails(ref.set({...report,status:"resolved"}));
  await assertFails(ref.set({...report,postOwnerId:BOB_UID}));
  await assertFails(ref.set({...report,captionSnapshot:"Bịa nội dung"}));
  await assertFails(ref.set({...report,reason:"invalid"}));
  await assertSucceeds(ref.set(report));
  await assertFails(ref.set(report));
  await assertFails(alice.doc(`community_reports/${BOB_UID}_report_post`).get());
  await assertFails(bob.collection("community_reports").get());
  await assertFails(ref.update({status:"resolved"}));
  await assertFails(alice.doc(`community_reports/${ALICE_UID}_report_post`).set({...report,userId:ALICE_UID}));
  await assertFails(testEnv.unauthenticatedContext().firestore().doc(`community_reports/${BOB_UID}_report_post`).get());
});

test("Cursor feed pages beyond fifty posts preserve timestamp ties, edits and following filters", async () => {
  const sameTime=new Date(Date.now()-10000);
  await testEnv.withSecurityRulesDisabled(async context=>{
    const db=context.firestore(), batch=db.batch();
    for(let i=0;i<63;i++)batch.set(db.doc(`community_posts/page_${String(i).padStart(3,"0")}`),{userId:i%2===0?ALICE_UID:BOB_UID,authorName:"Author",caption:"Cơm nhà",likesCount:0,commentsCount:0,createdAt:sameTime,updatedAt:sameTime});
    await batch.commit();
  });
  const db=testEnv.authenticatedContext(ALICE_UID).firestore();
  const base=db.collection("community_posts").orderBy("createdAt","desc").orderBy(firebase.firestore.FieldPath.documentId(),"desc");
  const ids=[];let cursor=null;
  while(true){
    const query=cursor?base.startAfter(cursor.createdAt,cursor.id):base;
    const page=await assertSucceeds(query.limit(20).get());
    ids.push(...page.docs.map(d=>d.id));
    if(page.size<20)break;
    const last=page.docs.at(-1);cursor={createdAt:last.get("createdAt"),id:last.id};
  }
  assertEqual(ids.length,63);assertEqual(new Set(ids).size,63);assertEqual(ids[0],"page_062");assertEqual(ids.at(-1),"page_000");
  const following=await assertSucceeds(db.collection("community_posts").where("userId","in",[BOB_UID]).orderBy("createdAt","desc").orderBy(firebase.firestore.FieldPath.documentId(),"desc").limit(20).get());
  assertEqual(following.size,20);require("node:assert/strict").ok(following.docs.every(d=>d.get("userId")===BOB_UID));
  await db.doc("community_posts/page_062").update({caption:"Đã chỉnh sửa",updatedAt:serverTimestamp()});
  assertEqual((await base.limit(1).get()).docs[0].id,"page_062");
});


test("Dense real posts can be edited and self-liked without exceeding rule evaluation limits", async () => {
  const alice=testEnv.authenticatedContext(ALICE_UID).firestore();
  const ref=alice.doc("community_posts/dense_post");
  await assertSucceeds(ref.set({userId:ALICE_UID,authorName:"Alice",authorAvatarUrl:"https://example.com/avatar",caption:"x".repeat(600),hashtag:"#ComNha",recipeTitle:"Trứng",recipeId:"catalog_trung_ca_chua",imageKey:"firestore-photo://dense_photo",likesCount:0,commentsCount:0,createdAt:serverTimestamp(),updatedAt:serverTimestamp()}));
  await assertSucceeds(ref.update({caption:"Nội dung mới",imageKey:"firestore-photo://another_photo",updatedAt:serverTimestamp()}));
  const like=alice.batch();like.set(alice.doc(`users/${ALICE_UID}/post_likes/dense_post`),{postId:"dense_post",createdAt:serverTimestamp()});
  like.update(ref,{likesCount:increment(1),updatedAt:serverTimestamp()});
  await assertSucceeds(like.commit());
});


test("Public profiles expose only safe owner-matched fields while private profiles remain protected", async () => {
  const alice=testEnv.authenticatedContext(ALICE_UID).firestore(), bob=testEnv.authenticatedContext(BOB_UID).firestore();
  const privateProfile={userId:ALICE_UID,displayName:"Alice",bio:"Cơm nhà",avatarUrl:"https://example.com/alice",levelTitle:"Thành viên",recipesCount:0,cooksnapsCount:0,savedCount:0,aiScansCount:0,createdAt:serverTimestamp(),updatedAt:serverTimestamp()};
  const projection={userId:ALICE_UID,displayName:"Alice",bio:"Cơm nhà",avatarUrl:"https://example.com/alice",updatedAt:serverTimestamp()};
  const batch=alice.batch();batch.set(alice.doc(`users/${ALICE_UID}`),privateProfile);batch.set(alice.doc(`public_profiles/${ALICE_UID}`),projection);
  await assertSucceeds(batch.commit());
  await assertSucceeds(bob.doc(`public_profiles/${ALICE_UID}`).get());
  await assertSucceeds(bob.doc(`public_profiles/${BOB_UID}`).get());
  await assertFails(bob.doc(`users/${ALICE_UID}`).get());
  await assertFails(bob.collection("public_profiles").get());
  await assertFails(testEnv.unauthenticatedContext().firestore().doc(`public_profiles/${ALICE_UID}`).get());
  await assertFails(alice.doc(`public_profiles/${ALICE_UID}`).set({...projection,email:"private@example.test"}));
  await assertFails(alice.doc(`public_profiles/${ALICE_UID}`).set({...projection,bio:"Không khớp hồ sơ gốc"}));
  await assertFails(bob.doc(`public_profiles/${ALICE_UID}`).set(projection));
  const edit=alice.batch();edit.update(alice.doc(`users/${ALICE_UID}`),{displayName:"Alice mới",bio:"Giới thiệu mới",updatedAt:serverTimestamp()});
  edit.set(alice.doc(`public_profiles/${ALICE_UID}`),{...projection,displayName:"Alice mới",bio:"Giới thiệu mới"});
  await assertSucceeds(edit.commit());
  assertEqual((await bob.doc(`public_profiles/${ALICE_UID}`).get()).data().displayName,"Alice mới");
  await assertSucceeds(alice.doc(`users/${ALICE_UID}/blocked_users/${BOB_UID}`).set({userId:BOB_UID,displayName:"Bob",createdAt:serverTimestamp()}));
  await assertFails(bob.doc(`public_profiles/${ALICE_UID}`).get());
  await assertFails(alice.doc(`public_profiles/${BOB_UID}`).get());
});

test("Author counts and recipe pages use real public content without permitting unbounded global post reads", async () => {
  await testEnv.withSecurityRulesDisabled(async context=>{
    const db=context.firestore(),batch=db.batch(),now=new Date(Date.now()-5000);
    for(let i=0;i<65;i++)batch.set(db.doc(`community_posts/profile_post_${i}`),{userId:i<61?ALICE_UID:BOB_UID,authorName:"Author",caption:"Món nhà",createdAt:now,updatedAt:now});
    for(let i=0;i<25;i++)batch.set(db.doc(`public_recipes/${ALICE_UID}_r${String(i).padStart(2,"0")}`),{userId:ALICE_UID,title:`Món ${i}`,updatedAt:now,createdAt:now});
    batch.set(db.doc(`public_recipes/${BOB_UID}_r00`),{userId:BOB_UID,title:"Món Bob",updatedAt:now,createdAt:now});
    for(let i=0;i<4;i++)batch.set(db.doc(`users/${ALICE_UID}/recipes/private_${i}`),{userId:ALICE_UID,title:"Riêng tư",visibility:"private"});
    await batch.commit();
  });
  const bob=testEnv.authenticatedContext(BOB_UID).firestore();
  const {getCountFromServer}=require("firebase/firestore");
  const count=await assertSucceeds(getCountFromServer(bob.collection("community_posts").where("userId","==",ALICE_UID)._delegate));
  assertEqual(count.data().count,61);
  const recipes=await assertSucceeds(getCountFromServer(bob.collection("public_recipes").where("userId","==",ALICE_UID)._delegate));
  assertEqual(recipes.data().count,25);
  await assertFails(bob.collection("community_posts").get());
  await assertFails(getCountFromServer(bob.collection("community_posts")._delegate));
  await assertFails(bob.collection(`users/${ALICE_UID}/recipes`).get());
  const query=bob.collection("public_recipes").where("userId","==",ALICE_UID).orderBy("updatedAt","desc").orderBy(firebase.firestore.FieldPath.documentId(),"desc");
  const first=await assertSucceeds(query.limit(20).get()),last=first.docs.at(-1);
  const second=await assertSucceeds(query.startAfter(last.get("updatedAt"),last.id).limit(20).get());
  assertEqual(first.size,20);assertEqual(second.size,5);
  assertEqual(new Set([...first.docs,...second.docs].map(d=>d.id)).size,25);
});
