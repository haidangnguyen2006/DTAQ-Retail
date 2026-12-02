# Test case UC015 và kiểu hiển thị UC012

Ngày thực hiện 2026-11-18. Phạm vi theo D1 phân nhóm báo cáo sản phẩm và D2 kiểu hiển thị dialog khuyến mãi. D3 đã được bỏ khỏi phạm vi.

## Điều kiện kiểm thử

- JDK 21, Maven và JUnit Jupiter theo POM của repo.
- DAO giả lập cho báo cáo, dùng phiên quản lý giả lập khi đi qua controller. Các thao tác Swing chạy trên EDT.
- Dialog được khởi tạo dưới FlatLightLaf trong môi trường desktop. Test sẽ báo skipped nếu chạy headless.
- Callback submit của dialog được bắt để kiểm tra dữ liệu gửi đi. Việc lưu giao dịch vào DB nằm ngoài lớp kiểm thử này.
- Với phản hồi bất đồng bộ, dùng latch/future để chủ động cho kỳ mới trả về trước kỳ cũ. Sau khi giải phóng kỳ cũ, test quan sát kết quả qua nhiều lần dispatch EDT trong 500 ms, với timeout 5 giây cho các bước chờ.

## Bộ ca kiểm thử

| ID | Dữ liệu và thao tác | Kết quả mong đợi | Kiểm thử tự động |
|---|---|---|---|
| SP-01 | A bán 0, trả 1, tồn 3, doanh số âm. B bán 2, trả 1, tồn 0. C bán 0, trả 0, tồn 4. D bán 0, trả 0, tồn 0 | 2 dòng có trả, 1 dòng chỉ trả, 2 dòng tồn chưa bán. Cho phép nhóm giao nhau, không gọi thêm DAO | ThongKeSanPhamControllerTest.nhanXetDemNhomChongLapVaTraTuKyTruoc |
| SP-02 | Một dòng bán 0, trả 0, tồn 3 | Câu không phát sinh và đếm 1 dòng hiện còn tồn | ThongKeSanPhamControllerTest.nhanXetKhongPhatSinhVanDemTonHienTai |
| SP-03 | Danh sách kết quả rỗng | Thông báo chưa có dòng trong phạm vi báo cáo | Cùng method SP-02 |
| SP-04 | Báo cáo 25 dòng, chuyển trang 2 rồi chọn một dòng | Bảng vẫn có 5 dòng trang 2, mã dòng và focus đúng lựa chọn | SalesByProductPageTest.chonDongTrangHaiKhongResetBang |
| SP-05 | Giữ phản hồi kỳ cũ, áp dụng kỳ mới, hoàn tất kỳ mới trước, sau đó trả thành công kỳ cũ | Focus, range và trạng thái CONTENT vẫn của kỳ mới | SalesByProductLoadingTest.ketQuaCuKhongGhiDeKyMoi(false) |
| SP-06 | Như SP-05 nhưng kỳ cũ trả lỗi | Lỗi của kỳ cũ không chuyển báo cáo kỳ mới sang ERROR | SalesByProductLoadingTest.ketQuaCuKhongGhiDeKyMoi(true) |
| SP-07 | Đã có báo cáo, bắt đầu tải lại và chủ động giữ phản hồi | Rows cũ được xóa, khóa export, hiện LOADING và câu đang tổng hợp | SalesByProductLoadingTest.loadingVaLoiXoaNhanXetCuVaKhoaExport |
| SP-08 | Cho lần tải trong SP-07 trả lỗi | Hiện ERROR, export vẫn khóa, thay câu nhận xét bằng thông báo tải thất bại | Cùng method SP-07 |
| SP-09 | Sau lỗi, áp dụng lại và trả báo cáo hợp lệ | CONTENT, mở export, focus dữ liệu mới, bỏ câu tải thất bại | Cùng method SP-07 |
| SP-10 | DAO trả một dòng bán 0, trả 0, tồn 3 | Bảng EMPTY, export khóa, card vẫn có số dòng tồn chưa bán | SalesByProductLoadingTest.khongPhatSinhVanHienThiNhomTonVaKhoaExport |
| KM-01 | Chọn hai danh mục và bấm Xem trước | Callback preview nhận đủ DM1, DM2 và mã dòng null | AddPromotionDialogTest.xemTruocGuiDayDuHaiDanhMuc |
| KM-02 | Đã chọn hai danh mục, chuyển sang chọn một dòng rồi preview | Xóa và khóa danh mục, callback chỉ chứa mã dòng | AddPromotionDialogTest.chonDongXoaKhoaDanhMucVaBoChonChoPhepChonLai |
| KM-03 | Đang chọn dòng, bật/tắt busy rồi bỏ chọn dòng | Danh mục vẫn khóa khi dòng được chọn. Bỏ chọn dòng thì cho chọn danh mục và giữ lựa chọn rỗng | Cùng method KM-02 |
| KM-04 | Đã chọn hai danh mục, bật busy rồi bấm Preview/Lưu, sau đó tắt busy và preview | Busy chặn callback. Sau đó khôi phục chọn nhiều và gửi đủ hai danh mục | AddPromotionDialogTest.busyChanSubmitVaKhoiPhucChonNhieu |
| KM-05 | Điền form lưu hợp lệ, nhập tuổi tồn -1 rồi sửa thành 0 | Giá trị âm chặn submit. Giá trị 0 được gửi với tên đã trim, tỷ lệ 12,5 thành BigDecimal 12.5, mã dòng và danh mục rỗng đúng chế độ | AddPromotionDialogTest.luuGuiFormHopLeVaTuChoiTuoiTonAm |

Các test có sẵn còn kiểm tra quyền quản lý, khoảng ngày đảo ngược, tổng báo cáo, badge hiện hữu và nghiệp vụ controller khuyến mãi gồm đa danh mục, xung đột và xác nhận danh sách áp dụng.

## Thực thi và kết quả

```powershell
mvn "-Dtest=ThongKeSanPhamControllerTest,SalesByProductPageTest,SalesByProductLoadingTest,AddPromotionDialogTest,KhuyenMaiControllerTest" test
```

Kết quả 32 tests, 0 failures, 0 errors, 0 skipped. Có 4 lượt test mới cho luồng tải báo cáo (3 method, gồm hai biến thể SP-05/SP-06), cùng 4 test method mới cho dialog.

Log tại `target/product-insights-functional-test.log`, báo cáo JUnit tại `target/surefire-reports/`. Log chứa stack trace cố ý sinh ở ca lỗi giả lập. Kết luận pass/fail lấy từ kết quả JUnit.

Trước khi bổ sung test, debug đã chạy lại 24 test mục tiêu thành công và smoke khởi tạo/render hai giao diện dưới FlatLightLaf thành công. Đã xem ảnh render ở giai đoạn triển khai. Không có thay đổi production mới trong giai đoạn bổ sung testcase này.

## Ca còn cần thao tác thực tế

| ID | Thao tác | Kết quả cần kiểm tra | Trạng thái |
|---|---|---|---|
| MAN-01 | Đăng nhập quản lý trên app dùng DB test, chọn kỳ có bán và trả, đối chiếu chứng từ | Số nhóm trên card khớp dữ liệu truy vấn, chỉ phiếu trả hoàn tất được tính | Logic DB và đối chiếu đã đạt qua integration test. Thao tác trên app còn chưa thực hiện |
| MAN-02 | Dùng Ctrl/Shift và bàn phím trong danh sách danh mục, chuyển focus, cuộn, chọn tên dài | Chọn nhiều và focus rõ, danh sách/combobox hiển thị đúng trên màn hình thực | Chưa thực hiện. Test hiện tại chọn bằng API Swing |
| MAN-03 | Preview, xác nhận và lưu khuyến mãi trên DB test, mở lại chương trình | Số dòng và chi tiết lưu đúng, kiểm tra lại xung đột tại thời điểm lưu | Luồng controller/DAO đạt trên DB test, gồm chặn danh sách xác nhận cũ. Thao tác trên app còn chưa thực hiện |
| MAN-04 | Xuất Excel từ báo cáo thật, mở file và đối chiếu toàn bộ dữ liệu kỳ | Dữ liệu export khớp báo cáo theo hợp đồng hiện hữu | Xuất bằng controller và mở lại bằng POI đạt trên dữ liệu DB test. Thao tác hộp thoại chọn file trên app còn chưa thực hiện |

## Kiểm thử tích hợp tiếp theo

Đã xác minh database `dtaq_w6_test` tại `127.0.0.1:55476`, PostgreSQL 16, Flyway version 16. Khởi động lại cluster test hiện có trong `target/w6-test-aa2ec32c/db`. Kết nối TCP trong sandbox bị từ chối, kiểm thử DB đã chạy thành công với quyền mở rộng. Phiên kiểm thử không chạy migration mới.

| ID | Kiểm tra | Kết quả |
|---|---|---|
| DB-01 | Nhóm nhận xét từ controller khớp truy vấn EXISTS độc lập trên hóa đơn đã thanh toán và phiếu trả hoàn tất, kỳ 01/01–31/12/2026 | PASS |
| DB-02 | Xuất kết quả DB thành XLSX, mở lại, đối chiếu mã, tên, danh mục, số bán, số trả và hai cột tiền cho tất cả dòng | PASS |
| DB-03 | Preview hai danh mục, gửi danh sách xác nhận cũ và kiểm tra bị chặn, sau đó lưu bằng danh sách đúng, nạp lại đủ chi tiết và dọn bản ghi test | PASS |

Ba ca được tự động hóa trong `src/test/java/com/dtaq/retail/controller/ProductInsightsDbTest.java`. Test mới chỉ bật khi `DTAQ_DB_URL` trỏ đúng DB test W6 và kiểm tra lại tên database/cổng trên kết nối thực tế trước khi chạy.

Đã chạy `ThongKeSanPhamDaoImplTest,KhuyenMaiDaoImplTest` đạt 13 tests và `ProductInsightsDbTest` đạt 3 tests, đều 0 failures/errors/skipped. Log tại `target/product-insights-db-test.log` và `target/product-insights-integration.log`. Các bản ghi test được dọn theo mã riêng. Các lần chạy trước có 32 test chức năng đạt.

Computer-use qua `@oai/sky` và `cua.getState` cùng lỗi `failed to write kernel assets: The system cannot find the path specified. (os error 3)`. Vì vậy chưa thể thực hiện MAN-02 và phần thao tác trực tiếp trên app của MAN-01/03/04. Đây là giới hạn của công cụ desktop, không phải kết quả fail của chức năng.
