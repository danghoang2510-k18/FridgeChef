# Tài khoản, nội dung thật và hẹn giờ

Cập nhật 14/12/2026. **Thử thách và huy hiệu đã được gỡ ở bản sau; xem [báo cáo Cooksnap hiện tại](COMMUNITY_FEED_REPORT.md).** Các thay đổi này nằm trong working tree hiện tại, chưa commit/push.

## Cách sử dụng

1. Màn hình chào → **Đăng nhập / Đăng ký bằng email** → **Đăng ký**. Nhập tên, email, mật khẩu từ 8 ký tự và xác nhận mật khẩu. Mở email xác thực rồi quay về nhấn **Tôi đã xác thực**. Nút **Gửi lại email xác thực** có thời gian chờ 60 giây.
2. Quên mật khẩu: nhập email trên màn hình đăng nhập rồi nhấn **Quên mật khẩu?**.
3. Đang dùng Google: **Cá nhân → Tài khoản → Liên kết mật khẩu**. Thao tác liên kết giữ nguyên UID và dữ liệu. Firebase có thể yêu cầu đăng nhập Google lại nếu phiên đăng nhập đã cũ.
4. Bình luận: **Khám phá → Cộng đồng → Bình luận** trên bài đăng. Đọc tối đa 100 bình luận mới nhất; người viết có thể xóa bình luận của mình sau xác nhận. Bài đã bị xóa sẽ không nhận bình luận mới.
6. Thông báo: **Cá nhân → Bật thông báo**. Chạm thông báo tương tác mở bài đăng. Khi app đang chạy, thông báo cập nhật qua Firestore; khi app đóng, Android JobScheduler kiểm tra từ 15 phút và có thể trễ hơn do pin/mạng. Đồng bộ nền dùng con trỏ thời gian và tải tối đa 50 bản ghi mỗi lượt, không liên tục đọc lại toàn bộ lịch sử. Chưa có FCM push tức thì từ server.
7. Hẹn giờ: mở hướng dẫn nấu, nhấn **Bắt đầu** ở bước có thời gian. Hẹn giờ vẫn chạy khi rời màn hình, tắt màn hình hoặc tiến trình bị Android thu hồi. Có thể tạm dừng, cộng thời gian hoặc hủy/đặt lại. Để báo đúng giờ, người dùng cần cho phép thông báo và hẹn giờ chính xác trong Android. Khi thiếu quyền chính xác, Android có thể báo trễ. Khởi động lại điện thoại sẽ khôi phục các hẹn giờ đã lưu sau khi hệ thống phát BOOT_COMPLETED. Đăng xuất hủy hẹn giờ của tài khoản. Android Force stop có thể chặn alarm/job cho tới khi mở lại app.

Các đoạn giải thích phụ đã được bỏ khỏi giao diện chính. Nhãn nhập liệu, trạng thái dữ liệu, lỗi và xác nhận xóa vẫn giữ.

## Dữ liệu mẫu và thông tin recipe

- Hồ sơ mới bắt đầu trống. Đã gỡ cơ chế tạo bài đăng, lượt thích, bình luận, bộ sưu tập và thông báo giả cho tài khoản mới.
- Dữ liệu mẫu đã tồn tại trên cloud không bị tự xóa.
- Giữ 6 công thức biên soạn sẵn với nguồn BếpAI, phân biệt với nội dung cộng đồng.
- Recipe AI mới dùng ảnh minh họa trung tính. Recipe không có ảnh cũng dùng minh họa trung tính, không gán ảnh một món khác.
- Kcal bằng 0/chưa có dữ liệu được ẩn; số có sẵn được ghi là ước tính.
- Tỷ lệ có nguyên liệu được tính lại từ tủ lạnh của tài khoản hiện tại; không dùng phần trăm mặc định trên recipe. Tỷ lệ xét loại nguyên liệu, không xác nhận đủ định lượng. Bộ lọc chỉ món nấu được yêu cầu đủ các loại nguyên liệu; nguyên liệu thiếu đưa vào danh sách đi chợ cũng được tính từ trạng thái tủ lạnh mới nhất.

## Kiểm thử đã thực hiện

| Nhóm | Kết quả | Nội dung chính |
|---|---|---|
| Android unit/Robolectric | 24/24 | Kiểm tra form đăng ký, ngưỡng huy hiệu, hẹn giờ lưu/khôi phục/tạm dừng/cộng thời gian, tách UID, tính nguyên liệu thực tế, các kiểm thử recipe/nhận diện trước đó |
| Firestore Emulator | 15/15 | CRUD/phân quyền cũ; chặn email chưa xác thực; bình luận, giả tác giả, thông báo không có sự kiện thật, gửi lại thông báo, thử thách sai chủ/sai thời gian/entry độc lập |
| Auth Emulator | 2/2 | Tạo tài khoản, trùng email, xác thực email, mật khẩu sai, đặt lại mật khẩu; liên kết Google–mật khẩu giữ UID |
| Build | Thành công | `:app:assembleDebug :app:testDebugUnitTest --offline` |

Auth Emulator dùng tài khoản giả trong project `demo-fridgechef-rules`. Kiểm thử không tạo tài khoản người dùng hoặc gửi email trên Firebase thật. Chưa kiểm chứng email tới hộp thư thật, độ chính xác alarm trên Pixel, phục hồi sau reboot và độ trễ job nền bằng thử nghiệm thực tế trên thiết bị.

## Cấu hình cloud

Email/Password đã được xác nhận bật trên Firebase Console. Ngày 14/12/2026, rules mới đã được Publish sau xác nhận của người dùng; Firebase Console hiển thị “Success: Published changes can take up to a minute to propagate”. Nội dung đã đối chiếu với file local trước Publish (bỏ comment/khoảng trắng: 21.870 ký tự; FNV-1a `5a761647`). Giữ gói Spark, không bật Blaze hay triển khai Cloud Functions.

APK debug mới đã được cài cập nhật thành công lên Pixel 7a bằng `adb install -r`, giữ dữ liệu ứng dụng hiện có.

Rules bảo vệ thông báo tương tác bằng cách kiểm tra tác giả bài, người tương tác, nội dung, ID và sự kiện ghi trong cùng thao tác. Thành tích chỉ được ghi cùng bài mới sau khi tài khoản tham gia, với recipe phù hợp. App còn hỗ trợ các phiên anonymous cũ ở mức tương thích nhưng không cung cấp màn hình đăng nhập demo mới.

Sơ đồ dữ liệu cập nhật: [DATABASE_SCHEMA.md](DATABASE_SCHEMA.md).
