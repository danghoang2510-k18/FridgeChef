# Trang cá nhân công khai và dữ liệu trang chủ

Đối chiếu mã nguồn ngày 14/12/2026.

## Trang cá nhân tác giả

Chạm tên/ảnh tác giả trên Cooksnap, bình luận, tên tác giả công thức hoặc tên tác giả trong mục Cooksnap ở trang chủ để mở hồ sơ. Trang gồm ảnh đại diện, tên, giới thiệu nếu có, số Cooksnap và số công thức công khai; hai tab nội dung có phân trang. Có theo dõi/bỏ theo dõi và chặn/bỏ chặn. Công thức riêng tư và bản lưu của người khác không xuất hiện.

`public_profiles/{uid}` chỉ chứa `userId`, `displayName`, `bio`, `avatarUrl`, `updatedAt`. App ghi đồng thời với cập nhật hồ sơ riêng. Rules kiểm tra các giá trị phải khớp hồ sơ riêng của chính chủ; người đã đăng nhập được đọc từng hồ sơ, trừ khi bị chặn ở một trong hai chiều. Không cho liệt kê toàn bộ hồ sơ hoặc đưa email/trường riêng vào bản công khai.

Tài khoản cũ tự tạo bản hồ sơ công khai khi mở phiên bản mới. Trước đó trang dùng tên/ảnh từ Cooksnap mới nhất, hoặc tên tác giả công thức công khai; không đọc `users/{uid}` của người khác.

Thống kê dùng hai truy vấn aggregate count trên `community_posts` và `public_recipes` lọc `userId`, không lấy số đếm mặc định trong hồ sơ hoặc chỉ đếm trang đầu. Kéo để làm mới sẽ tải lại thống kê. Tab công thức tải 20 mục/trang, sắp `updatedAt DESC`, ID document DESC; index gồm `userId ASC, updatedAt DESC`. Bản gốc công thức được dùng khi chính chủ mở, tránh thao tác nhầm trên ID bản công khai.

## Trang chủ đang chọn nội dung thế nào?

- **Món ngon hôm nay:** lọc theo nhóm món đang chọn. Thứ tự là kho công thức cá nhân (cả công thức tự tạo và bản đã lưu), công thức công khai chưa trùng kho cá nhân, rồi 6 công thức catalog đóng gói trong app. Hai nguồn Firestore theo `updatedAt DESC`; catalog giữ thứ tự cố định. Chưa có điểm xếp hạng theo lượt xem, lượt thích hoặc đánh giá.
- **Món phù hợp tủ lạnh:** lấy 4 công thức có `matchPercent` cao nhất từ danh sách trên, tính từ các loại nguyên liệu đang chọn trong tủ lạnh. Không kiểm tra đủ khối lượng nguyên liệu.
- **Cooksnap mới từ cộng đồng:** lấy 1 bài mới nhất theo `createdAt DESC`, sau bộ lọc tài khoản đã chặn, từ truy vấn 50 bài gần nhất. Đây là bài mới, không phải bài được thích nhiều nhất. Nhấn thẻ mở bài; nhấn tác giả mở hồ sơ; Xem tất cả mở tab Cộng đồng.

Nếu cần một mục “nổi bật” thực sự, nên bổ sung xếp hạng riêng có cửa sổ thời gian, chống lạm dụng lượt tương tác và tiêu chí đa dạng tác giả. Bản thay đổi này giữ cách chọn hiện tại và đổi tên mục Cooksnap cho đúng hành vi.

## Kiểm chứng và triển khai

- Build debug thành công; 31 kiểm thử Android/unit/Robolectric qua.
- 24 kiểm thử Auth/Firestore Emulator qua, bao gồm whitelist hồ sơ, đồng bộ đúng chủ, chặn hai chiều, bảo vệ hồ sơ riêng, count 61 bài và 25 công thức, phân trang 20+5 và từ chối đọc toàn bộ bài không giới hạn.
- Không tạo nội dung thử trong database thật; không đổi gói Spark.
- Rules hồ sơ công khai đã Publish thành công sau xác nhận của người dùng ngày 14/12/2026; Firebase Console báo Success. Bản nháp đã đối chiếu với rules local sau khi bỏ comment/khoảng trắng: 24.234 ký tự, FNV-1a `b79f08b4`.
- Index `public_recipes` (`userId ASC`, `updatedAt DESC`, Collection) đã xác nhận **Enabled**, ID `CICAgJiUpoMK`, hoàn tất lúc 16:48:20 ngày 14/12/2026.
- APK debug đã cài cập nhật thành công lên Pixel 7a (`adb install -r`: Success). Chưa xác nhận trực tiếp giao diện trên điện thoại sau cài đặt; các kiểm thử trên đây là unit/Robolectric và Firebase Emulator.
