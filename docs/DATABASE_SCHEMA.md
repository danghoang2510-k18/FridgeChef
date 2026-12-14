# Cấu trúc dữ liệu BếpAI / FridgeChef

Đối chiếu mã nguồn ngày 14/12/2026. Bảng tin đã nâng cấp; xem [báo cáo Cooksnap](COMMUNITY_FEED_REPORT.md). Đây là sơ đồ cấu trúc đang được app sử dụng, không phải bản xuất các document hiện có trên cloud.

- Firebase project: `gen-lang-client-0719923142`.
- Firestore database: `ai-studio-android-9504733b-fa33-45c6-b7d2-bf289c3877ea`.
- Android gọi trực tiếp Firebase qua repository; chưa có backend riêng.
- Firestore là NoSQL: collection chứa document, document có thể chứa subcollection. Các ID liên kết dưới đây là quan hệ logic do code/rules xử lý, không phải khóa ngoại SQL.

## Tài khoản và đăng nhập

Firebase Authentication quản lý tài khoản đăng nhập Google: UID, thông tin nhà cung cấp, email, tên và ảnh đại diện nếu có. App dùng UID làm ID hồ sơ Firestore. App không lưu mật khẩu Google trong Firestore. Code cũng có luồng đăng nhập ẩn danh cho tài khoản demo.

`users/{uid}` lưu hồ sơ dùng trong app: `userId`, `displayName`, `bio`, `avatarUrl`, `levelTitle`, `recipesCount`, `cooksnapsCount`, `savedCount`, `aiScansCount`, `createdAt`, `updatedAt`. Các trường đếm là dữ liệu tổng hợp; danh sách nội dung thực tế nằm ở các collection tương ứng.

`public_profiles/{uid}` là bản chiếu hồ sơ dành cho người xem khác: chỉ có `userId`, `displayName`, `bio`, `avatarUrl`, `updatedAt`; không mở quyền đọc hồ sơ riêng. Trang tác giả lấy số bài/công thức bằng count trên nội dung công khai, không dùng các counter cũ. Xem [trang cá nhân và trang chủ](PUBLIC_PROFILES_AND_HOME.md) để biết cách đồng bộ và trạng thái triển khai rules mới.

## Sơ đồ quan hệ

```mermaid
flowchart TD
    AUTH["Firebase Authentication<br/>UID · Google account / anonymous"]
    USER["users/{uid}<br/>Hồ sơ người dùng"]
    PROFILE["public_profiles/{uid}<br/>Tên · ảnh · giới thiệu"]
    RECIPE["users/{uid}/recipes/{recipeId}<br/>Công thức gốc và bản đã lưu"]
    COLLECTION["users/{uid}/collections/{collectionId}<br/>Bộ sưu tập"]
    PANTRY["users/{uid}/pantry_items/{itemId}<br/>Nguyên liệu trong tủ lạnh"]
    SHOP["users/{uid}/shopping_items/{itemId}<br/>Danh sách đi chợ"]
    NOTICE["users/{uid}/notifications/{notificationId}<br/>Thông báo"]
    POST["community_posts/{postId}<br/>Bài đăng Cooksnap chung"]
    LIKE["users/{uid}/post_likes/{postId}<br/>Dấu thích của từng tài khoản"]
    BOOKMARK["users/{uid}/post_bookmarks/{postId}<br/>Dấu lưu bài đăng"]
    PUBLIC["public_recipes/{ownerUid_recipeId}<br/>Bản công khai của công thức"]
    PHOTO["shared_photos/{photoId}<br/>JPEG Blob + chủ sở hữu + public"]
    STATS["recipe_ratings/{key}<br/>sum · count · ownerId · recipeId · catalog"]
    VOTE["recipe_ratings/{key}/ratings/{voterUid}<br/>stars · updatedAt"]
    AUTH -->|UID| USER
    USER -->|Chiếu trường công khai| PROFILE
    USER --> RECIPE
    USER --> COLLECTION
    USER --> PANTRY
    USER --> SHOP
    USER --> NOTICE
    USER --> FOLLOW["following/{otherUid}<br/>Tài khoản theo dõi"]
    USER --> BLOCK["blocked_users/{otherUid}<br/>Tài khoản đã chặn"]
    USER --> REPORT["community_reports/{uid_postId}<br/>Báo cáo riêng tư"]
    USER --> LIKE
    USER --> BOOKMARK
    USER -->|userId tác giả| POST
    LIKE -. postId .-> POST
    BOOKMARK -. postId .-> POST
    RECIPE -. collectionId .-> COLLECTION
    RECIPE -->|visibility = public| PUBLIC
    POST -. recipeId tùy chọn .-> PUBLIC
    POST --> COMMENT["comments/{commentId}<br/>userId · authorName · text · createdAt"]
    POST -. imageKey .-> PHOTO
    RECIPE -. imageKey .-> PHOTO
    PUBLIC -. cùng danh tính công thức .-> STATS
    STATS --> VOTE
    VOTE -. voterUid .-> AUTH
```

## Cây collection và các trường chính

```text
Firestore database
├── users/{uid}
│   ├── userId, displayName, bio, avatarUrl, levelTitle
│   ├── recipesCount, cooksnapsCount, savedCount, aiScansCount
│   ├── createdAt, updatedAt
│   ├── pantry_items/{itemId}
│   │   └── userId, name, quantity, category, freshness, pantryItem,
│   │       selected, createdAt, updatedAt
│   ├── recipes/{recipeId}
│   │   └── Xem cấu trúc recipe bên dưới
│   ├── collections/{collectionId}
│   │   └── userId, title, subtitle, coverKey, recipeCount, createdAt, updatedAt
│   ├── shopping_items/{itemId}
│   │   └── userId, name, amount, recipeTitle, checked, createdAt, updatedAt
│   ├── following/{otherUid}: userId, displayName, createdAt
│   ├── blocked_users/{otherUid}: userId, displayName, createdAt
│   ├── notifications/{notificationId}
│   │   └── userId, title, body, category, actionLabel, targetType,
│   │       targetId, unread, createdAt, updatedAt
│   │       actorId, eventType, postId, commentId (với thông báo tương tác)
│   ├── post_likes/{postId}
│   │   └── postId, createdAt
│   └── post_bookmarks/{postId}
│       └── postId, createdAt
├── community_posts/{postId}
│   └── userId, authorName, authorBadge, caption, hashtag, recipeTitle,
│       recipeId, imageKey, authorAvatarUrl (tùy chọn), likesCount, commentsCount, createdAt, updatedAt
│   └── comments/{commentId}: userId, authorName, text, createdAt
├── public_recipes/{ownerUid_recipeId}
│   └── Bản sao công khai của recipe, kèm originalRecipeId
├── shared_photos/{photoId}
│   └── userId, image (Blob), contentType, public, createdAt
└── recipe_ratings/{key}
    ├── ownerId, recipeId, catalog, sum, count, updatedAt
    └── ratings/{voterUid}
        └── stars (1–5), updatedAt
```

Các trường tùy chọn có thể không xuất hiện trên mọi document. ID document không cần lưu thành trường `id`: model nhận ID qua `@DocumentId`.

## Công thức và danh sách đã lưu

Recipe gồm các nhóm trường sau:

| Nhóm | Trường |
|---|---|
| Chủ sở hữu/nguồn | `userId`, `authorName`, `source` (`catalog`, `ai`, `user`), `originalRecipeId` khi có nguồn công khai |
| Nội dung | `title`, `story`, `category`, `difficulty`, `imageKey`, `aiTip`, `tags[]` |
| Thời gian/khẩu phần | `prepMinutes`, `cookMinutes`, `servings`, `calories`, `matchPercent` |
| Quyền và sắp xếp | `visibility` (`private`/`public`), `favorite`, `collectionId` |
| Nguyên liệu | `ingredients[]`: `name`, `amount`, `unit`, `owned` |
| Các bước | `steps[]`: `stepNumber`, `title`, `instruction`, `durationSeconds`, `heatLevel`, `tip` |
| Khác | `createdAt`, `updatedAt`, trường `rating` cũ còn giữ để tương thích |

Nguyên liệu và các bước là mảng nằm trong document recipe, không phải collection riêng. `heatLevel` vẫn tồn tại trong model nhưng màn hình hướng dẫn đã bỏ nhãn này. Kcal không có dữ liệu được ẩn. Độ khớp được tính lại từ các loại nguyên liệu đã chọn trong tủ lạnh; không dựa vào `matchPercent` cũ. Điểm sao thật lấy từ `recipe_ratings`, không lấy từ trường `rating` cũ.

- Công thức gốc luôn nằm trong `users/{uid}/recipes`.
- Khi Công khai, app ghi thêm bản sao vào `public_recipes/{uid}_{recipeId}` trong cùng batch. Bản chung có `favorite=false`, không chứa liên kết bộ sưu tập riêng.
- Khi chuyển Riêng tư, bản công khai được xóa; bản gốc vẫn giữ.
- Lưu công thức người khác tạo bản sao trong kho riêng, giữ `originalRecipeId` cho công thức công khai. Bản lưu hiện là snapshot, chưa tự đồng bộ mọi chỉnh sửa của tác giả. Đổi quyền riêng tư của tác giả cũng không thu hồi bản sao người khác đã lưu trước đó.
- `favorite=true` biểu thị recipe trong mục Đã lưu. `collectionId` gắn recipe vào một bộ sưu tập; hiện mỗi bản recipe chỉ gắn một bộ sưu tập.
- Bỏ lưu cập nhật `favorite=false` và xóa liên kết `collectionId`; không đồng nghĩa xóa recipe gốc.

## Bài đăng, ảnh và đánh giá

**Cooksnap:** nội dung nằm trong collection gốc `community_posts`, dùng chung cho các tài khoản đã đăng nhập. `userId` xác định tác giả; `authorName` là tên được chụp lại lúc đăng, nên không tự đổi theo mọi lần sửa hồ sơ. `recipeId` có thể trỏ tới bản công khai hoặc ID `catalog_*`; bài mới không nhúng toàn bộ recipe. Model vẫn có `linkedRecipe` để xử lý dữ liệu cũ, và có migration gỡ snapshot nhúng cũ. Bình luận mới nằm ở subcollection `comments`; màn hình đọc tối đa 100 bình luận mới nhất và không dùng trường `commentsCount` cũ để giả số bình luận. Tác giả bình luận có thể xóa bình luận của mình.

**Thông báo tương tác:** lượt thích/bình luận gửi thông báo thật tới tác giả, cùng thao tác ghi sự kiện. Rules kiểm tra người gửi, chủ bài, nội dung thông báo và sự kiện tương ứng. Thông báo Android cập nhật trong khi app đang chạy; khi đóng app, JobScheduler kiểm tra định kỳ tối thiểu 15 phút, có thể trễ do Android. Chưa có FCM push tức thì từ server. Kiểm tra nền dùng con trỏ thời gian để không tải lại toàn bộ lịch sử.

**Theo dõi/chặn/báo cáo:** các marker theo dõi và chặn nằm trong subcollection riêng của tài khoản. Báo cáo nằm ở `community_reports`, chỉ người gửi đọc qua SDK và quản trị viên Firebase xử lý trên console. Rules ngăn tương tác mới giữa tài khoản bị chặn; dữ liệu bài công khai vẫn có quy tắc đọc chung. Thử thách/huy hiệu đã được gỡ; dữ liệu lịch sử không tự bị xóa.

**Thích/lưu bài:** mỗi tài khoản có marker riêng trong `post_likes` và `post_bookmarks`. `liked`/`bookmarked` được ghép khi đọc, không ghi chung trên bài đăng. `likesCount` trên bài là tổng số lượt thích. Lưu bài đăng khác với lưu recipe.

**Ảnh:** phương án hiện tại không dùng Firebase Storage. App nén ảnh thành JPEG tối đa `120.000 bytes`, ghi Blob vào `shared_photos`, rồi lưu khóa `firestore-photo://{photoId}` vào `imageKey`. Ảnh mẫu có thể dùng khóa tài nguyên đóng gói sẵn. Xóa bài đăng không tự xóa Blob vì ảnh có thể còn được tham chiếu.

**Đánh giá:** `key` của recipe người dùng là `{ownerUid}_{originalRecipeId}`; recipe catalog dùng chính ID `catalog_*`. Mỗi tài khoản có một document phiếu `ratings/{uid}`. Điểm trung bình tính `sum/count`. Transaction cập nhật phiếu và tổng; đổi sao không tăng số người đã đánh giá. Rules kiểm tra người ghi phiếu, giá trị 1–5 và độ khớp với tổng điểm. Recipe AI chưa lưu chưa có danh tính để đánh giá.

## Quyền truy cập hiện tại

| Dữ liệu | Đọc | Ghi |
|---|---|---|
| Hồ sơ và các subcollection của `users/{uid}` | Chủ tài khoản | Chủ tài khoản, theo kiểm tra từng loại dữ liệu |
| `community_posts` | Tài khoản đã đăng nhập | Tác giả tạo/sửa/xóa; người khác được thay tổng thích cùng marker của chính họ |
| `public_recipes` | Tài khoản đã đăng nhập | Chủ recipe, đồng bộ với recipe gốc |
| `shared_photos` | Chủ ảnh; tài khoản đã đăng nhập được đọc ảnh công khai hoặc ảnh cũ chưa có cờ `public` | Chủ ảnh; kiểm tra kiểu, kích thước, cờ chia sẻ |
| Tổng đánh giá | Catalog, recipe công khai; chủ sở hữu đọc đánh giá recipe riêng | Ghi cùng phiếu hợp lệ và đúng thay đổi tổng |
| Phiếu đánh giá | Chỉ chính người đánh giá, khi còn quyền đọc tổng đánh giá | Chính người đánh giá, thông qua thao tác cập nhật tổng và phiếu |

“Công khai” hiện có nghĩa là dùng chung trong app sau đăng nhập, không phải cho người chưa đăng nhập đọc tự do trên Internet.

## Phần dữ liệu mẫu còn tồn tại

- `CatalogData.catalogRecipes`: 6 recipe viết sẵn trong code, đóng gói cùng APK; không mặc định là 6 document trên Firestore. Lưu một recipe catalog mới tạo bản trong kho riêng.
- `ensureUserProfile()` chỉ tạo hồ sơ trống, không tạo bài đăng, thông báo, bộ sưu tập hay lượt tương tác mẫu. Dữ liệu mẫu từng được tạo trước bản cập nhật vẫn giữ nguyên; code tạo mẫu đã được gỡ.
- Bài Cooksnap, recipe, ảnh và đánh giá do người dùng thực sự gửi qua app được ghi thật lên Firestore.
- Gợi ý AI chưa được lưu chỉ là trạng thái/cache của app; khi lưu recipe mới ghi vào Firestore. Ảnh AI dùng minh họa trung tính, không gán ảnh một món cụ thể khác.
- Hẹn giờ lưu cục bộ trong SharedPreferences theo UID/recipe/bước; AlarmManager thực hiện báo giờ kể cả khi rời màn hình. Khi có quyền hẹn giờ chính xác, app dùng exact alarm; nếu chưa có quyền, Android có thể báo trễ. Đăng xuất hủy timer của tài khoản. Timer không lưu lên Firestore.

## Nguồn đối chiếu

- `app/src/main/java/com/example/util/AuthHelper.kt`
- `app/src/main/java/com/example/data/model/BepModels.kt`
- `app/src/main/java/com/example/data/model/RecipeAccess.kt`
- `app/src/main/java/com/example/data/repository/BepRepository.kt`
- `app/src/main/java/com/example/data/repository/PhotoRepository.kt`
- `app/src/main/java/com/example/data/repository/CommunityRepository.kt`
- `app/src/main/java/com/example/data/repository/SocialRepository.kt`
- `app/src/main/java/com/example/util/CookingTimer.kt`
- `app/src/main/java/com/example/util/AppNotifications.kt`
- `app/src/main/java/com/example/data/repository/CatalogData.kt`
- `firestore.rules`, `firebase.json`, `app/src/main/res/values/firebase_applet_config.xml`
