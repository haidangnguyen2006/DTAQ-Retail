# DTAQ trong Figma Design

Plugin tạo một trang mới gồm các frame giao diện DTAQ theo nhóm. Trang có một điểm bắt đầu prototype **UC003 – Bán hàng**, từ Trang chủ Nhân viên bán hàng đến phiếu hóa đơn đã thanh toán.

Gói bản nhẹ dùng ảnh 1×. Nếu Figma gặp sự cố khi dựng đủ 54 frame, mở một tệp Figma Design mới và đánh dấu **Chỉ dựng prototype bán hàng (11 frame)** trong plugin.

## Cài và chạy

1. Giải nén cả thư mục. Giữ `manifest.json`, `code.js`, `ui.html` và `screens/` cạnh nhau.
2. Mở một tệp **Figma Design** có quyền chỉnh sửa trong **Figma Desktop**.
3. Chọn **Plugins → Development → Import plugin from manifest…**, rồi chọn `manifest.json`.
4. Chạy **DTAQ – Giao diện và luồng bán hàng**. Chọn toàn bộ tệp trong `screens/`, gồm `screens.json` và các ảnh PNG, rồi bấm **Dựng thiết kế**.
5. Bấm **Present** để chạy **UC003 – Bán hàng**. Nếu cần tệp `.fig`, chọn **File → Save local copy** sau khi plugin dựng xong.

## Chạy prototype

Từ **Trang chủ**, bấm **Lập hóa đơn**, **Tìm khách hàng**, ô **Số điện thoại**, **Tìm**, rồi **Chọn khách hàng**. Bấm ô **Tìm sản phẩm**, nút **Thêm** và ô **Tiền khách đưa**. Bấm **Thanh toán bằng tiền mặt** để xem trạng thái đang xử lý và phiếu kết quả. **Đóng hóa đơn** đưa về hóa đơn mới.

Các ô nhập trong prototype chuyển sang frame đã điền dữ liệu mẫu khi bấm. Mỗi khung dùng ảnh chụp Swing làm nền. Có thể sửa đường nối và vùng bấm trong Figma. Các phần tử bên trong ảnh chụp là ảnh raster.

## Chụp lại từ repo

Chạy bằng JDK và Maven của dự án trên máy có màn hình đồ họa. Dùng cơ sở dữ liệu PostgreSQL demo đã áp dụng migration, có tài khoản của hai vai trò. Các trang ngoài hóa đơn có thể hiển thị dữ liệu của cơ sở dữ liệu được cấu hình. Chuẩn bị dữ liệu demo trước khi chia sẻ ảnh.

```sh
tools/figma-plugin/export-screens.sh
tools\figma-plugin\export-screens.bat
```

Ảnh và `screens.json` được xuất vào `tools/figma-plugin/screens/`. Mặc định chụp cửa sổ 1440 × 900 ở tỉ lệ 2×. Các trạng thái bán hàng minh họa dùng dữ liệu mẫu trong bộ nhớ và không ghi giao dịch. Bản đóng gói kết hợp các ảnh bán hàng, xác thực và tài khoản mới với ảnh màn hình có sẵn cho các phân hệ còn lại. Các hộp thoại phụ thuộc bản ghi hoặc thao tác đặc thù cần được bổ sung theo tình huống demo.
