# Cooksnap: bảng tin, bài đã lưu và quản lý cộng đồng

Cập nhật 14/12/2026. Báo cáo này thay thế các phần thử thách/huy hiệu trong tài liệu trước. Thay đổi nằm trong working tree, chưa commit/push.

## Những chức năng đã triển khai

| Yêu cầu | Kết quả |
|---|---|
| Bỏ thử thách/huy hiệu | Gỡ màn hình, điều hướng, lựa chọn khi đăng, danh hiệu trong hồ sơ và thông báo thử thách. Rules mới không cho tạo dữ liệu thử thách. Dữ liệu lịch sử được giữ, không tự xóa bài đăng. |
| Bảng tin cuộn | Cooksnap hiển thị một cột toàn chiều ngang, ảnh lớn, tên/ảnh tác giả, thời gian, nội dung có Xem thêm/Thu gọn, menu ⋯, các nút Thích/Bình luận/Lưu. Không có bóng đổ hoặc các đoạn giải thích kỹ thuật. |
| Tải thêm | Mỗi trang 20 bài, tự tải gần cuối danh sách, có kéo làm mới và nút tải thêm để thử lại thao tác cuộn. Cursor dùng `createdAt` và document ID để không bỏ/trùng bài có cùng thời gian. Không giới hạn tổng bảng tin ở 50 bài. |
| Bài mới và cập nhật | Có thông báo Có Cooksnap mới thay vì tự đẩy vị trí đang đọc. Bài đang hiện trên màn hình có listener để nhận sửa/xóa/lượt thích. Listener được tháo khi rời màn hình. |
| Cooksnap đã lưu | Tab Đã lưu có lựa chọn Cooksnap, tách khỏi Công thức/Bộ sưu tập/Đi chợ. Đọc đúng marker lưu riêng của tài khoản, bỏ qua bài đã bị xóa và tài khoản bị chặn. Có thể bỏ lưu ngay trong danh sách. |
| Sửa Cooksnap | Menu bài của mình → Chỉnh sửa. Có thể đổi ảnh, tên món, cảm nhận, đính kèm/bỏ recipe; giữ tác giả, thời gian đăng và lượt thích. Phiên chỉnh sửa mất do process death sẽ yêu cầu mở lại bài, không tự tạo bản sao. |
| Theo dõi | Menu bài của người khác hoặc chạm tên tác giả → Theo dõi/Bỏ theo dõi. Bảng tin có Mới nhất và Đang theo dõi. Có trang Cooksnap riêng của từng tác giả và danh sách tài khoản đang theo dõi. |
| Báo cáo | Chọn lý do, nhập chi tiết tùy chọn, gửi một báo cáo cho mỗi người/bài. Lưu bản chụp nội dung và khóa ảnh lúc báo cáo, trạng thái pending. Chỉ người gửi đọc được báo cáo của mình qua SDK; người dùng khác không đọc được và client không thể tự duyệt/sửa trạng thái. |
| Chặn/bỏ chặn | Ẩn Cooksnap, bình luận và thông báo từ tài khoản bị chặn. Xóa quan hệ theo dõi hai chiều khi chặn. Rules ngăn thích, bình luận, lưu mới và theo dõi mới giữa hai phía. Có màn hình quản lý và bỏ chặn. Các tương tác lịch sử không bị tự xóa. |

## Đường dẫn trong app

- Khám phá → Cộng đồng: bảng tin Cooksnap.
- Mới nhất / Đang theo dõi: chọn nguồn bảng tin.
- Nút Bạn vừa nấu món gì?: tạo bài mới.
- Menu ⋯ của bài mình: chỉnh sửa hoặc xóa.
- Menu ⋯ của bài người khác: theo dõi, báo cáo hoặc chặn.
- Chạm tên/ảnh tác giả: xem các Cooksnap của tác giả, theo dõi hoặc chặn.
- Đã lưu → Cooksnap: xem và bỏ lưu Cooksnap.
- Bánh răng ở đầu bảng tin: quản lý Đang theo dõi và Đã chặn.
- Cá nhân → Cooksnap của tôi: xem bài đăng của mình.

## Lưu dữ liệu

```text
community_posts/{postId}
  userId, authorName, authorAvatarUrl?, caption, recipeTitle, recipeId?, imageKey,
  likesCount, commentsCount (legacy), createdAt, updatedAt
  comments/{commentId}
    userId, authorName, text, createdAt

users/{uid}/post_likes/{postId}
users/{uid}/post_bookmarks/{postId}
users/{uid}/following/{otherUid}
  userId, displayName, createdAt
users/{uid}/blocked_users/{otherUid}
  userId, displayName, createdAt

community_reports/{reporterUid_postId}
  userId, postId, postOwnerId, reason, details, status,
  captionSnapshot, imageSnapshot, createdAt
```

Ảnh vẫn được nén thành JPEG và lưu trong `shared_photos`; bài đăng giữ khóa ảnh. Không đổi sang Blaze, không thêm backend trả phí. Chặn là bộ lọc nội dung của app và ràng buộc tương tác; không biến bài công khai thành dữ liệu riêng tư trên Firestore.

## Xử lý báo cáo

Báo cáo có dữ liệu thật, nhưng chưa có trang quản trị kiểm duyệt trong app. Quản trị viên Firebase xem collection `community_reports` trong database `ai-studio-android-9504733b-fa33-45c6-b7d2-bf289c3877ea`, xem các bản ghi `status=pending` và xử lý bằng quyền quản trị. Việc báo cáo không tự động gỡ bài hoặc khóa tài khoản.

## Kiểm thử

- 28 kiểm thử Android/unit/Robolectric qua: có thêm các trường hợp phân trang vượt 50 bài cùng timestamp, cập nhật/xóa bài đang hiển thị, phát hiện bài mới, hủy kết quả tải cũ khi refresh, thay đổi theo dõi/chặn và lọc marker đã lưu.
- 22 kiểm thử Auth/Firestore Emulator qua (20 Firestore, 2 Auth): gồm phân trang 63 bài, sửa bài đúng chủ, giữ counter và danh tính, quan hệ theo dõi riêng tư, xóa theo dõi hai chiều khi chặn, chặn tương tác mới, quyền báo cáo và endpoint thử thách đã gỡ.
- Build debug và `git diff --check` đã được kiểm tra trong quá trình hoàn thiện.
- Dữ liệu kiểm thử chỉ nằm trong project emulator `demo-fridgechef-rules`; không đăng bài/bình luận/báo cáo thử vào database thật.

## Trạng thái triển khai

Index `community_posts`: `userId ASC`, `createdAt DESC`, scope Collection đã tạo trên Firebase và được xác nhận trạng thái **Enabled**. Cấu hình nằm trong `firestore.indexes.json`.

Rules mới đã Publish thành công sau xác nhận của người dùng, ngày 14/12/2026; Firebase Console hiển thị bản active mới ở Today • 4:24 PM. Đã đối chiếu bản nháp với file local trước Publish (bỏ comment/khoảng trắng: 23.224 ký tự, FNV-1a `2ce9e992`).

APK mới đã được cài cập nhật thành công lên Pixel 7a bằng `adb install -r`, giữ dữ liệu hiện có. Chưa kiểm tra trực tiếp trải nghiệm cuộn và form chỉnh sửa trên Pixel sau bản cập nhật này: cửa sổ Android Studio đang thu nhỏ và công cụ không đọc được màn hình phản chiếu ở trạng thái đó. Các kiểm thử nêu trên chạy trên unit/Robolectric và Firebase Emulator.
