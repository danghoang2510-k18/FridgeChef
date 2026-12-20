# FridgeChef — BếpAI

**Ứng dụng Android giúp tìm món ăn từ nguyên liệu đang có và chia sẻ thành phẩm với cộng đồng.**

Chụp hoặc chọn ảnh nguyên liệu, kiểm tra kết quả nhận diện, bổ sung thông tin tủ lạnh rồi tìm món phù hợp từ kho công thức cá nhân, công thức cộng đồng và gợi ý AI. Khi chọn một món do AI đề xuất, ứng dụng mới tạo hướng dẫn chi tiết để giảm thời gian chờ ban đầu.

Giao diện sử dụng **Kotlin + Jetpack Compose + Material 3**, hỗ trợ tiếng Việt với font Be Vietnam Pro. Dữ liệu tài khoản và nội dung được lưu trên Firebase; mô hình YOLO nhận diện nguyên liệu chạy trực tiếp trên thiết bị.

## Tính năng chính

| Nhóm | Chức năng |
| --- | --- |
| Tài khoản | Đăng nhập Google; đăng ký/đăng nhập email và mật khẩu; xác minh email; quên mật khẩu; liên kết mật khẩu với tài khoản Google |
| Tủ lạnh | Thêm nguyên liệu bằng ảnh hoặc nhập tay; chỉnh sửa, xóa và chọn nguyên liệu dùng để tìm món |
| Nhận diện | YOLO11n VN-24 qua LiteRT, mỗi nhãn chỉ xuất hiện một lần; dùng Gemini dự phòng khi nhận diện cục bộ không có kết quả hoặc không sẵn sàng |
| Gợi ý món | Kết hợp công thức đã có với gợi ý AI; lọc theo nguyên liệu và phong cách nấu; tạo chi tiết AI khi người dùng chọn món |
| Công thức | Tạo, sửa, xóa; nhập từng nguyên liệu và từng bước; chọn Công khai/Riêng tư; đánh giá sao thật; hướng dẫn nấu và hẹn giờ |
| Đã lưu | Lưu công thức, xem Cooksnap đã lưu, quản lý/xóa bộ sưu tập và danh sách đi chợ |
| Cộng đồng | Đăng Cooksnap có ảnh và liên kết công thức công khai; sửa/xóa bài của mình; thích, bình luận, lưu bài; feed phân trang, theo dõi, chặn và báo cáo |
| Trang tác giả | Xem tên, ảnh, giới thiệu, số Cooksnap và công thức công khai; hai tab nội dung; theo dõi/bỏ theo dõi |
| Thông báo | Thông báo tương tác cộng đồng và nhắc hẹn giờ nấu ăn, tùy quyền Android |

Thử thách và huy hiệu đã được gỡ khỏi giao diện và luồng sử dụng hiện tại.

## Luồng sử dụng

1. Đăng nhập Google hoặc đăng ký email, sau đó xác minh email.
2. Mở **AI Bếp** để chụp/chọn ảnh hoặc thêm nguyên liệu thủ công.
3. Kiểm tra nguyên liệu nhận diện, điều chỉnh định lượng và tự chọn gia vị đang có.
4. Tìm món, xem công thức phù hợp rồi mở chi tiết hoặc bắt đầu nấu.
5. Lưu công thức, gom vào bộ sưu tập hoặc bổ sung nguyên liệu thiếu vào danh sách đi chợ.
6. Chia sẻ thành phẩm qua **Khám phá → Cộng đồng**, đính kèm ảnh và công thức nếu muốn.

Thanh điều hướng gồm **Trang chủ · Khám phá · AI Bếp · Đã lưu · Cá nhân**. Chạm tên/ảnh tác giả trên Cooksnap, bình luận hoặc tên tác giả trong công thức để mở trang cá nhân của họ.

## Kiến trúc

Ứng dụng dùng mô hình MVVM: màn hình Compose nhận trạng thái từ ViewModel qua `StateFlow`; repository thực hiện đọc/ghi Firebase và gọi AI. Android kết nối trực tiếp Firebase, chưa có backend riêng hoặc Cloud Functions trong repository.

```mermaid
flowchart TD
    UI[Jetpack Compose / Navigation] --> VM[BepViewModel / SocialViewModel]
    VM --> REPO[Repositories]
    VM --> YOLO[YOLO11n VN-24 / LiteRT trên thiết bị]
    REPO --> AUTH[Firebase Authentication]
    REPO --> DB[Cloud Firestore / Security Rules]
    REPO --> AI[Firebase AI Logic / Gemini]
    CHECK[Firebase App Check] -. bảo vệ truy cập dịch vụ .-> DB
    CHECK -. bảo vệ truy cập dịch vụ .-> AI
```

### Dữ liệu được lưu ở đâu?

Firestore là **cơ sở dữ liệu NoSQL dạng collection/document**, không phải cơ sở dữ liệu quan hệ. Ảnh là phần dữ liệu được lưu dưới dạng Blob trong một số document; điều đó không biến toàn bộ database thành kho Blob.

| Đường dẫn | Nội dung |
| --- | --- |
| Firebase Authentication | Danh tính đăng nhập và UID; thông tin xác thực không được lưu trong hồ sơ Firestore |
| `users/{uid}` | Hồ sơ riêng của tài khoản |
| `public_profiles/{uid}` | Bản hồ sơ công khai: tên, ảnh, giới thiệu, UID và thời gian cập nhật |
| `users/{uid}/pantry_items` | Nguyên liệu tủ lạnh |
| `users/{uid}/recipes` | Công thức gốc và các bản công thức đã lưu |
| `public_recipes/{ownerUid_recipeId}` | Bản công khai của recipe được chủ sở hữu chia sẻ |
| `users/{uid}/collections` | Bộ sưu tập công thức |
| `users/{uid}/shopping_items` | Danh sách đi chợ |
| `community_posts/{postId}` | Bài Cooksnap chung; bình luận ở subcollection `comments` |
| `users/{uid}/post_likes`, `post_bookmarks` | Dấu thích và lưu bài của từng tài khoản |
| `users/{uid}/following`, `blocked_users` | Quan hệ theo dõi và danh sách chặn riêng tư |
| `recipe_ratings/{key}/ratings/{uid}` | Phiếu đánh giá của mỗi tài khoản; document cha lưu tổng điểm và số phiếu |
| `shared_photos/{photoId}` | Ảnh JPEG nén, tối đa 120.000 byte/ảnh, và thông tin quyền truy cập |
| `users/{uid}/notifications` | Thông báo trong ứng dụng |
| `community_reports/{reporterUid_postId}` | Báo cáo bài đăng để quản trị viên xử lý |

Ảnh dùng khóa `firestore-photo://...`. Bản hiện tại **không dùng Firebase Storage** và được triển khai trên gói Spark; việc sử dụng vẫn chịu hạn mức dịch vụ của project. Rules tách dữ liệu riêng của tài khoản với nội dung công khai. Hẹn giờ và trạng thái thông báo đã gửi còn có dữ liệu cục bộ qua `SharedPreferences`.

Xem sơ đồ và các trường chi tiết trong [DATABASE_SCHEMA.md](docs/DATABASE_SCHEMA.md).

### Trang chủ đang chọn nội dung thế nào?

- **Món ngon hôm nay:** công thức cá nhân, công thức cộng đồng công khai chưa trùng kho cá nhân, rồi 6 công thức catalog có sẵn; lọc theo nhóm món. Các nguồn Firestore theo thời gian cập nhật, catalog giữ thứ tự cố định.
- **Món phù hợp tủ lạnh:** 4 công thức có tỷ lệ khớp loại nguyên liệu cao nhất. Tỷ lệ này chưa xác nhận đủ khối lượng nguyên liệu.
- **Cooksnap mới từ cộng đồng:** một bài mới nhất trong truy vấn 50 bài gần đây, sau khi lọc tài khoản đã chặn.

Đây chưa phải hệ thống xếp hạng “nổi bật” theo lượt thích, lượt xem hoặc điểm đánh giá. Chi tiết tại [PUBLIC_PROFILES_AND_HOME.md](docs/PUBLIC_PROFILES_AND_HOME.md).

## Công nghệ và yêu cầu môi trường

| Thành phần | Cấu hình hiện tại |
| --- | --- |
| Giao diện | Kotlin, Jetpack Compose, Material 3, Navigation Compose |
| Bất đồng bộ | Coroutines, Flow/StateFlow |
| Android | `minSdk 24`, `targetSdk 36`, `compileSdk 36.1` |
| Android Gradle Plugin | `9.1.1` |
| Gradle | `9.3.1` |
| Firebase | Authentication, Firestore, App Check, AI Logic |
| Nhận diện | YOLO11n, 24 nhãn, LiteRT; model `.tflite` đóng gói trong assets |
| Ảnh và font | Coil, Be Vietnam Pro |
| Kiểm thử | JUnit, Robolectric, Firebase Auth/Firestore Emulator |

Dùng Android Studio hỗ trợ AGP 9.1.1 và JDK tương thích; AGP 9.1 yêu cầu tối thiểu JDK 17 theo [bảng tương thích chính thức](https://developer.android.com/build/releases/agp-9-1-0-release-notes). Có thể chọn JBR đi kèm Android Studio trong **Settings → Build Tools → Gradle → Gradle JDK**. SDK Manager cần có Android SDK Platform 36.1, Build-Tools và Platform-Tools.

Repository hiện có `gradle-wrapper.properties` nhưng **chưa có `gradlew`, `gradlew.bat` và `gradle-wrapper.jar`**. Các lệnh dưới đây dùng bản [Gradle 9.3.1](https://gradle.org/releases/) đã cài và có trong `PATH`.

## Cài đặt và chạy

### 1. Clone và mở dự án

```powershell
git clone https://github.com/danghoang2510-k18/FridgeChef.git
cd FridgeChef
```

Mở thư mục `FridgeChef` trong Android Studio. Cấu hình vị trí Android SDK qua IDE, hoặc tạo `local.properties` ở gốc dự án với đường dẫn SDK của máy, ví dụ:

```properties
sdk.dir=C:/Users/<ten-tai-khoan>/AppData/Local/Android/Sdk
```

### 2. Tạo khóa ký debug trên máy

Cấu hình build hiện trỏ tới `debug.keystore` tại gốc repository. File này được Git bỏ qua và không có trong bản clone mới. Chạy lệnh sau **khi file chưa tồn tại**:

```powershell
keytool -genkeypair -v -keystore debug.keystore -storepass android -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
keytool -list -v -keystore debug.keystore -alias androiddebugkey -storepass android
```

Lấy SHA-1/SHA-256 từ lệnh thứ hai để đăng ký bản debug trong Firebase. Khóa này chỉ dùng phát triển; không dùng làm khóa phát hành và không commit lên Git.

### 3. Cấu hình Firebase

Repo có cấu hình Firebase Android của dự án hiện tại. Để dùng project đó, người phát triển cần được cấp quyền cấu hình Firebase; người dùng cuối chỉ cần đăng ký/đăng nhập trong app.

Nếu dùng Firebase project riêng:

1. Đăng ký ứng dụng Android với package `com.aistudio.bepai.vxkpqm`; thêm SHA của khóa ký trên máy.
2. Tải `google-services.json` đặt vào `app/`. Bật **Google** và **Email/Password** trong Authentication.
3. Tạo Firestore database; cập nhật ID database trong `app/src/main/res/values/firebase_applet_config.xml` và `firebase.json` cho trùng nhau. Code hiện dùng named database, không tự chuyển sang `(default)`.
4. Triển khai `firestore.rules` và các composite index trong `firestore.indexes.json` vào đúng database. Chờ index ở trạng thái **Enabled**.
5. Cấu hình App Check cho app. Bản debug dùng Debug Provider với **một token cố định dùng chung cho cả nhóm** (xem mục bên dưới), nên không phải đăng ký lại mỗi khi đổi máy hay cài lại app.
6. Bật/cấu hình Firebase AI Logic để gọi Gemini trong project. Tên model được khai báo ở `MODEL_NAME` trong `BepAiRepository.kt`; kiểm tra model đó có được project hỗ trợ khi dùng cấu hình Firebase mới.

Luồng email/mật khẩu yêu cầu xác minh email trước khi vào app và truy cập dữ liệu được bảo vệ. AI dùng Firebase AI Logic; cấu hình hiện tại không yêu cầu thêm `GEMINI_API_KEY` vào `.env`.

#### Token App Check debug dùng chung

1. Thêm một dòng vào `local.properties` ở thư mục gốc (file này đã bị gitignore, không bao giờ commit):

   ```properties
   appcheck.debugToken=<token-uuid-của-nhóm>
   ```

   Token được gửi riêng trong nhóm (tin nhắn riêng), **không** đưa lên Git, không chụp màn hình công khai. Có thể dùng biến môi trường `APPCHECK_DEBUG_TOKEN` thay cho `local.properties` (ví dụ trên CI).
2. Token chỉ cần đăng ký **một lần** trong Firebase Console → App Check → Apps → `com.bepai.fridgechef` → ⋮ → **Manage debug tokens** → **Add debug token**.
3. Chỉ bản **debug** được gắn token (qua `BuildConfig.APP_CHECK_DEBUG_TOKEN`); bản **release** luôn để trống, nên APK phát hành không chứa token.
4. Nếu chưa có dòng trên, app tự sinh token ngẫu nhiên như cũ: tìm `debug token` trong Logcat và đăng ký thủ công.
5. Đổi token khi bị lộ: xóa token cũ trong Console, tạo một UUID mới, đăng ký nó trong Console rồi gửi cho cả nhóm cập nhật `local.properties`.

### 4. Build và cài lên thiết bị

Đảm bảo `JAVA_HOME` trỏ tới JDK/JBR đã chọn, sau đó chạy tại gốc dự án:

```powershell
gradle --version
gradle :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Hoặc chọn thiết bị trong Android Studio rồi nhấn **Run**. APK nằm tại `app/build/outputs/apk/debug/app-debug.apk`. Lần build đầu cần mạng để tải dependencies.

Nếu báo **AGP không tương thích**, kiểm tra phiên bản Android Studio và Gradle JDK. Nếu báo thiếu keystore, thực hiện bước tạo khóa debug. Nếu báo `PERMISSION_DENIED`, kiểm tra tài khoản đã xác minh email, App Check, database ID và rules đang được triển khai.

## Kiểm thử

### Android unit/Robolectric

```powershell
gradle :app:testDebugUnitTest
```

Báo cáo HTML: `app/build/reports/tests/testDebugUnitTest/index.html`.

### Auth và Firestore Security Rules

Cần Node.js **từ 24.12.0** để chạy phiên bản `@firebase/rules-unit-testing` đã dùng trong dự án, cùng Java có trong `PATH`. Bộ kiểm thử sử dụng Firebase Emulator, không tạo tài khoản hoặc bài đăng trên database thật.

Các lệnh PowerShell sau cài công cụ vào thư mục `.gradle` đã được Git bỏ qua:

```powershell
npm install --prefix .gradle/firebase-rules-check --no-save firebase@13.5.0 firebase-tools@15.39.0 @firebase/rules-unit-testing@6.0.0
$env:NODE_PATH = (Resolve-Path .gradle/firebase-rules-check/node_modules).Path
& ./.gradle/firebase-rules-check/node_modules/.bin/firebase.cmd emulators:exec --project demo-fridgechef-rules --only auth,firestore "node --test firestore.test.js auth.test.js"
```

Firestore Emulator dùng cổng `8085`, Auth Emulator dùng `9099`. Lần chạy đầu cần tải emulator; tham khảo [Firebase Local Emulator Suite](https://firebase.google.com/docs/emulator-suite/install_and_configure).

**Kết quả kiểm chứng ngày 14/12/2026:** build debug thành công, **31 kiểm thử Android** và **24 kiểm thử Auth/Firestore** đều qua. APK đã cài cập nhật lên Pixel 7a; chưa xác nhận trực tiếp toàn bộ giao diện sau lần cài mới nhất. Đây là kết quả kiểm thử cục bộ, chưa phải cam kết CI tự động hoặc kiểm chứng đầy đủ trên mọi thiết bị.

## Cấu trúc mã nguồn

```text
app/src/main/
├── java/com/example/
│   ├── MainActivity.kt
│   ├── data/
│   │   ├── ai/             # YOLO, Gemini, ghép và lưu đệm gợi ý
│   │   ├── model/          # Recipe, nguyên liệu, bài đăng, trạng thái
│   │   └── repository/     # Firebase, ảnh, cộng đồng, hồ sơ công khai
│   ├── ui/
│   │   ├── screens/        # Màn hình Compose
│   │   ├── components/     # Thành phần giao diện dùng chung
│   │   ├── navigation/     # Điều hướng và các tab
│   │   ├── viewmodel/      # BepViewModel, SocialViewModel
│   │   └── theme/          # Màu sắc, typography
│   └── util/               # Auth, App Check, ảnh, thông báo, hẹn giờ
├── assets/                 # Model YOLO, nhãn, giấy phép font
└── res/                    # Font, drawable, chuỗi và cấu hình Android
app/src/test/               # Kiểm thử unit/Robolectric
docs/                       # Kiến trúc và báo cáo chức năng
ml/                         # Công cụ dataset và notebook huấn luyện VN-24
firestore.rules             # Quyền truy cập và kiểm tra dữ liệu
firestore.indexes.json      # Composite indexes
firestore.test.js           # Kiểm thử Firestore Rules
auth.test.js                # Kiểm thử đăng nhập/xác minh/liên kết tài khoản
firebase.json               # Database, rules, indexes và emulator
```

## Dữ liệu thật và giới hạn hiện tại

- Tài khoản, recipe, đánh giá, bài đăng, bình luận, theo dõi, lưu bài và báo cáo có thao tác lưu dữ liệu thật. Tài khoản mới không được tự tạo bài đăng/lượt thích giả.
- Có **6 công thức catalog** biên soạn sẵn; nội dung này khác với recipe do người dùng chia sẻ và recipe AI. Chỉ recipe chọn Công khai mới xuất hiện trong danh mục cộng đồng.
- Nhận diện YOLO chạy trên thiết bị; đồng bộ dữ liệu và các yêu cầu Gemini cần kết nối mạng. Người dùng cần kiểm tra lại nhãn và định lượng trước khi nấu.
- Báo cáo được lưu riêng để quản trị viên xem trong Firebase Console; chưa có trang quản trị kiểm duyệt trong app hoặc cơ chế tự động gỡ bài.
- Thông báo nền dùng Android JobScheduler, chưa có FCM push tức thì từ backend. Hẹn giờ phụ thuộc quyền thông báo/hẹn giờ chính xác và chính sách hệ điều hành.
- Bản được kiểm chứng hiện là debug. Bản release cần khóa ký và cấu hình App Check phù hợp trước khi phát hành.

## Tài liệu liên quan

- [Sơ đồ và cấu trúc database](docs/DATABASE_SCHEMA.md)
- [Bảng tin cộng đồng, phân trang và phân quyền](docs/COMMUNITY_FEED_REPORT.md)
- [Hồ sơ tác giả và cách chọn nội dung trang chủ](docs/PUBLIC_PROFILES_AND_HOME.md)
- [Ghi chép triển khai tài khoản, thông báo và hẹn giờ](docs/ACCOUNTS_COMMUNITY_TIMERS.md) — tài liệu theo giai đoạn; các kết quả kiểm thử cũ được giữ làm lịch sử.
- [Giấy phép font Be Vietnam Pro](app/src/main/assets/licenses/be_vietnam_pro_OFL.txt)
