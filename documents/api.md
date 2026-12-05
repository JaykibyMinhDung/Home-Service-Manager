# Thiết kế API

Tổng cộng 44 API, kiểu REST, dữ liệu gửi và nhận là JSON.

## 1. Quy ước chung

| Mục | Quy ước |
|---|---|
| Địa chỉ gốc | `http://localhost:8090/api` |
| Xác thực | JWT. Sau khi đăng nhập, gửi kèm header `Authorization: Bearer <token>` ở mọi API cần đăng nhập |
| Ngày giờ | Chuỗi ISO, ví dụ `2026-12-05T08:30:00` |
| Tiền | Số nguyên, đơn vị VND |
| Phản hồi | Mọi API, kể cả khi lỗi, trả về cùng một dạng `ApiResponse`: `{ "status", "message", "data" }` (xem mục 3) |

### Quyền truy cập

| Ký hiệu | Ai gọi được |
|---|---|
| Công khai | Không cần đăng nhập |
| Đã đăng nhập | Mọi tài khoản đã đăng nhập |
| Khách | Tài khoản `CUSTOMER` |
| Nhân viên | Tài khoản `STAFF` và `ADMIN` |
| Admin | Chỉ tài khoản `ADMIN` |

### Mã HTTP

| Mã | Khi nào |
|---|---|
| 200 | Thành công |
| 201 | Tạo mới thành công |
| 400 | Dữ liệu gửi lên không hợp lệ |
| 401 | Chưa đăng nhập, token sai hoặc hết hạn |
| 403 | Không đủ quyền |
| 404 | Không tìm thấy |
| 409 | Vi phạm quy tắc nghiệp vụ, ví dụ hủy đơn đang thực hiện |
| 503 | Gọi thanh toán online khi backend chưa được cấu hình mã website và khóa bí mật của VNPay |

## 2. Danh sách API

Cột "CN" là số thứ tự chức năng trong [chuc-nang.md](chuc-nang.md). Cột "Kết quả" ghi mã HTTP và nội dung của trường `data`; API ghi "không có dữ liệu" trả `data` là `null`.

### 2.1. Tài khoản (5 API)

Module `auth` (API 1, 2) và `user` (API 3, 4, 5).

| # | Phương thức | Đường dẫn | Quyền | Dữ liệu gửi | Kết quả | CN |
|---|---|---|---|---|---|---|
| 1 | POST | `/auth/register` | Công khai | `fullName`, `email`, `phone`, `password` | 201, `token` và `user`. Tài khoản tạo ra có vai trò `CUSTOMER` | 1 |
| 2 | POST | `/auth/login` | Công khai | `email`, `password` | 200, `token` và `user` | 2 |
| 3 | GET | `/users/me` | Đã đăng nhập | Không | 200, `User` đang đăng nhập | 4 |
| 4 | PUT | `/users/me` | Đã đăng nhập | `fullName`, `phone` | 200, `User` sau khi sửa | 4 |
| 5 | PUT | `/users/me/password` | Đã đăng nhập | `oldPassword`, `newPassword` | 200, không có dữ liệu | 4 |

Đăng xuất (chức năng 3) không cần API: giao diện tự xóa token đang lưu.

### 2.2. Bảng giá công khai (2 API)

Module `catalog`.

| # | Phương thức | Đường dẫn | Quyền | Dữ liệu gửi | Kết quả | CN |
|---|---|---|---|---|---|---|
| 6 | GET | `/vehicle-types` | Công khai | Tham số `includeInactive` (chỉ Admin dùng được) | 200, danh sách `VehicleType` đang cung cấp, xếp theo tải trọng tăng dần | 5, 14 |
| 7 | GET | `/extra-services` | Công khai | Tham số `includeInactive` (chỉ Admin dùng được) | 200, danh sách `ExtraService` đang cung cấp | 5, 15 |

`includeInactive=true` chỉ có tác dụng khi người gọi là Admin; người gọi khác vẫn nhận danh sách đang cung cấp.

### 2.3. Đơn của khách (5 API)

Module `order`. Khách chỉ xem và hủy được đơn của chính mình.

| # | Phương thức | Đường dẫn | Quyền | Dữ liệu gửi | Kết quả | CN |
|---|---|---|---|---|---|---|
| 8 | POST | `/orders/estimate` | Khách | `distanceKm`, `pickupFloor`, `deliveryFloor`, `vehicleTypeId`, `extraServiceIds` | 200, `PriceEstimate` | 6 |
| 9 | POST | `/orders` | Khách | `pickupAddress`, `deliveryAddress`, `movingTime`, `distanceKm`, `pickupFloor`, `deliveryFloor`, `vehicleTypeId`, `extraServiceIds`, `note` | 201, `Order` ở trạng thái `PENDING` | 6 |
| 10 | GET | `/orders/my` | Khách | Tham số `status` (không bắt buộc) | 200, danh sách `Order` của khách, mới nhất trước | 7 |
| 11 | GET | `/orders/{id}` | Khách | Không | 200, `Order` | 7 |
| 12 | POST | `/orders/{id}/cancel` | Khách | `reason` | 200, `Order` ở trạng thái `CANCELLED`. Chỉ hủy được đơn `PENDING` | 8 |

### 2.4. Xử lý đơn (10 API)

Module `order` (API 13 đến 19 và 41) và `fleet` (API 20, 21).

| # | Phương thức | Đường dẫn | Quyền | Dữ liệu gửi | Kết quả | CN |
|---|---|---|---|---|---|---|
| 13 | GET | `/staff/orders` | Nhân viên | Tham số `status` (không bắt buộc) | 200, danh sách `Order`, mới nhất trước | 9 |
| 14 | GET | `/staff/orders/{id}` | Nhân viên | Không | 200, `Order` | 9 |
| 15 | POST | `/staff/orders/{id}/confirm` | Nhân viên | `finalPrice`, `vehicleId`, `workerIds` | 200, `Order` chuyển `PENDING` → `CONFIRMED` | 10 |
| 16 | POST | `/staff/orders/{id}/start` | Nhân viên | Không | 200, `Order` chuyển `CONFIRMED` → `IN_PROGRESS`. Xe và nhân sự chuyển `BUSY` | 11 |
| 17 | POST | `/staff/orders/{id}/complete` | Nhân viên | Không | 200, `Order` chuyển `IN_PROGRESS` → `COMPLETED`. Xe và nhân sự về `AVAILABLE` | 11 |
| 18 | POST | `/staff/orders/{id}/cancel` | Nhân viên | `reason` | 200, `Order` ở trạng thái `CANCELLED`. Chỉ hủy được đơn `PENDING` hoặc `CONFIRMED` | 13 |
| 19 | POST | `/staff/orders/{id}/payments` | Nhân viên | `amount`, `method` (`CASH` hoặc `TRANSFER`), `note` | 201, `Order` với lần thanh toán mới và trạng thái thanh toán đã tính lại | 12 |
| 41 | DELETE | `/staff/orders/{id}/payments/{paymentId}` | Nhân viên | Không | 200, `Order` sau khi xóa lần ghi nhầm. Chỉ xóa được lần ghi tay (`CASH`, `TRANSFER`) | 12 |
| 20 | GET | `/staff/vehicles/available` | Nhân viên | Tham số `vehicleTypeId` (không bắt buộc) | 200, danh sách `Vehicle` đang `AVAILABLE` | 10 |
| 21 | GET | `/staff/workers/available` | Nhân viên | Không | 200, danh sách `Worker` đang `AVAILABLE` | 10 |

### 2.5. Quản trị loại xe và dịch vụ kèm theo (6 API)

Module `catalog`. Danh sách dùng lại API 6 và 7 với `includeInactive=true`.

| # | Phương thức | Đường dẫn | Quyền | Dữ liệu gửi | Kết quả | CN |
|---|---|---|---|---|---|---|
| 22 | POST | `/admin/vehicle-types` | Admin | `name`, `capacityKg`, `basePrice`, `pricePerKm` | 201, `VehicleType` | 14 |
| 23 | PUT | `/admin/vehicle-types/{id}` | Admin | `name`, `capacityKg`, `basePrice`, `pricePerKm`, `active` | 200, `VehicleType` | 14 |
| 24 | DELETE | `/admin/vehicle-types/{id}` | Admin | Không | 200, không có dữ liệu. Trả 409 nếu loại xe đã có xe hoặc đơn dùng tới | 14 |
| 25 | POST | `/admin/extra-services` | Admin | `name`, `description`, `price` | 201, `ExtraService` | 15 |
| 26 | PUT | `/admin/extra-services/{id}` | Admin | `name`, `description`, `price`, `active` | 200, `ExtraService` | 15 |
| 27 | DELETE | `/admin/extra-services/{id}` | Admin | Không | 200, không có dữ liệu. Trả 409 nếu dịch vụ đã có đơn dùng tới | 15 |

### 2.6. Quản trị xe và đội vận chuyển (8 API)

Module `fleet`.

| # | Phương thức | Đường dẫn | Quyền | Dữ liệu gửi | Kết quả | CN |
|---|---|---|---|---|---|---|
| 28 | GET | `/admin/vehicles` | Admin | Không | 200, danh sách `Vehicle` | 16 |
| 29 | POST | `/admin/vehicles` | Admin | `licensePlate`, `vehicleTypeId` | 201, `Vehicle` ở trạng thái `AVAILABLE` | 16 |
| 30 | PUT | `/admin/vehicles/{id}` | Admin | `licensePlate`, `vehicleTypeId`, `status` | 200, `Vehicle` | 16 |
| 31 | DELETE | `/admin/vehicles/{id}` | Admin | Không | 200, không có dữ liệu. Trả 409 nếu xe đã từng được phân công | 16 |
| 32 | GET | `/admin/workers` | Admin | Không | 200, danh sách `Worker` | 17 |
| 33 | POST | `/admin/workers` | Admin | `fullName`, `phone`, `position` | 201, `Worker` ở trạng thái `AVAILABLE` | 17 |
| 34 | PUT | `/admin/workers/{id}` | Admin | `fullName`, `phone`, `position`, `status` | 200, `Worker` | 17 |
| 35 | DELETE | `/admin/workers/{id}` | Admin | Không | 200, không có dữ liệu. Trả 409 nếu nhân sự đã từng được phân công | 17 |

### 2.7. Quản trị tài khoản nhân viên (3 API)

Module `user`.

| # | Phương thức | Đường dẫn | Quyền | Dữ liệu gửi | Kết quả | CN |
|---|---|---|---|---|---|---|
| 36 | GET | `/admin/staff` | Admin | Không | 200, danh sách `User` có vai trò `STAFF` | 18 |
| 37 | POST | `/admin/staff` | Admin | `fullName`, `email`, `phone`, `password` | 201, `User` có vai trò `STAFF` | 18 |
| 38 | PUT | `/admin/staff/{id}/active` | Admin | `active` | 200, `User` sau khi khóa hoặc mở khóa. Trả 404 nếu `id` không phải tài khoản nhân viên | 18 |

### 2.8. Thống kê (2 API)

Module `report`. Doanh thu chỉ tính đơn `COMPLETED`, theo giá chốt và theo tháng của ngày chuyển. Cả hai API lọc đơn theo năm của ngày chuyển (`movingTime`).

| # | Phương thức | Đường dẫn | Quyền | Dữ liệu gửi | Kết quả | CN |
|---|---|---|---|---|---|---|
| 39 | GET | `/admin/reports/revenue` | Admin | Tham số `year` | 200, 12 dòng `month`, `revenue`, `orderCount`; tháng không có đơn là 0 | 19 |
| 40 | GET | `/admin/reports/orders-by-status` | Admin | Tham số `year` | 200, đủ 5 trạng thái, mỗi trạng thái một dòng `status`, `count` | 19 |

### 2.9. Thanh toán online qua VNPay (3 API)

Module `order`. Luồng đầy đủ nằm ở luồng 10 trong [luong-chinh.md](luong-chinh.md).

| # | Phương thức | Đường dẫn | Quyền | Dữ liệu gửi | Kết quả | CN |
|---|---|---|---|---|---|---|
| 42 | POST | `/orders/{id}/payments/vnpay` | Khách | `type` (`DEPOSIT` hoặc `FULL`) | 201, `VnpayLink`. Tạo một lần thanh toán `PENDING` và trả về đường dẫn sang VNPay | 21 |
| 43 | GET | `/payments/vnpay/return` | Công khai | Toàn bộ tham số `vnp_*` mà VNPay gắn vào địa chỉ quay về | 200, `PaymentResult`. Màn Kết quả thanh toán gọi API này | 21 |
| 44 | GET | `/payments/vnpay/ipn` | Công khai | Toàn bộ tham số `vnp_*` do máy chủ VNPay gửi | 200, `{ "RspCode": "00", "Message": "Confirm Success" }` theo quy định của VNPay | 21 |

API 43 và 44 không cần đăng nhập vì VNPay và trình duyệt vừa quay về không mang token. Thay vào đó, cả hai xác minh chữ ký `vnp_SecureHash` bằng khóa bí mật của VNPay; sai chữ ký thì từ chối.

API 43 và 44 dùng chung một đoạn xử lý và cho kết quả giống nhau dù được gọi một hay nhiều lần: lần thanh toán chỉ đổi trạng thái một lần duy nhất.

API 44 là API duy nhất không bọc kết quả trong `ApiResponse`, vì VNPay quy định sẵn định dạng trả lời. Giá trị `RspCode`: `00` đã ghi nhận, `02` giao dịch đã được ghi nhận từ trước, `01` không tìm thấy giao dịch, `04` sai số tiền, `97` sai chữ ký, `99` lỗi khác.

Tài liệu của VNPay khuyến nghị chỉ cập nhật kết quả ở IPN và dùng địa chỉ quay về để hiển thị. Hệ thống này cập nhật ở cả hai nơi (API 43 và 44) để vẫn chạy được trên máy cá nhân, nơi VNPay không gọi được IPN.

#### Cấu hình VNPay

Các giá trị dưới đây đặt trong `application.properties`; biến môi trường đọc tự động từ `.env` (cả khi chạy bằng Docker lẫn `spring-boot:run`), không ghi khóa thật vào file được git theo dõi.

| Thuộc tính | Biến môi trường | Ý nghĩa |
|---|---|---|
| `app.vnpay.mock` | `VNPAY_MOCK` | Bật cổng VNPay Sandbox giả lập tích hợp sẵn (`/api/payments/vnpay/sandbox`), mặc định `true` |
| `app.vnpay.tmn-code` | `VNPAY_TMN_CODE` | Mã website do VNPay cấp khi đăng ký sandbox |
| `app.vnpay.hash-secret` | `VNPAY_HASH_SECRET` | Khóa bí mật để ký và xác minh chữ ký |
| `app.vnpay.pay-url` | | Địa chỉ cổng thanh toán sandbox của VNPay (dùng khi `VNPAY_MOCK=false`) |
| `app.vnpay.return-url` | `APP_VNPAY_RETURN_URL` | Địa chỉ màn Kết quả thanh toán, mặc định `http://localhost:4200/payment-result` |
| `app.payment.deposit-percent` | | Tỷ lệ tiền cọc trên giá chốt, mặc định 30 |

Khi `VNPAY_MOCK=true`, hệ thống chuyển trình duyệt sang trang giả lập `/api/payments/vnpay/sandbox` (vẫn xác minh và ký trả về bằng `HMAC-SHA512` như cổng thật) để thanh toán thử ngay khi mã website chưa được VNPay phê duyệt. Khi đặt `VNPAY_MOCK=false`, hệ thống yêu cầu `VNPAY_TMN_CODE` và `VNPAY_HASH_SECRET` để chuyển sang `sandbox.vnpayment.vn`. Địa chỉ `vnp_IpAddr` luôn được chuẩn hóa về dạng IPv4 trước khi ký.

Máy chủ VNPay không gọi được vào `localhost`, nên khi chạy trên máy cá nhân API 44 sẽ không được gọi; kết quả khi đó được ghi nhận qua API 43.

## 3. Cấu trúc dữ liệu trả về

### `ApiResponse`

Vỏ chung của mọi phản hồi. Các cấu trúc bên dưới nằm trong trường `data`.

| Trường | Kiểu | Mô tả |
|---|---|---|
| `status` | số | Trùng với mã HTTP: 200, 201, 400, 401, 403, 404, 409 |
| `message` | chuỗi | Thành công: "Thành công", "Tạo mới thành công" hoặc câu riêng như "Đã xóa xe". Lỗi: nội dung lỗi bằng tiếng Việt |
| `data` | tùy API | Dữ liệu trả về; `null` khi lỗi hoặc khi API không có dữ liệu |

### `User`

| Trường | Kiểu | Mô tả |
|---|---|---|
| `id` | số | Mã tài khoản |
| `fullName` | chuỗi | Họ tên |
| `email` | chuỗi | Email |
| `phone` | chuỗi | Số điện thoại |
| `role` | chuỗi | `CUSTOMER`, `STAFF` hoặc `ADMIN` |
| `active` | đúng/sai | Tài khoản còn hoạt động hay đã khóa |

Mật khẩu không bao giờ được trả về.

### `VehicleType`

| Trường | Kiểu | Mô tả |
|---|---|---|
| `id` | số | Mã loại xe |
| `name` | chuỗi | Tên loại xe |
| `capacityKg` | số | Tải trọng (kg) |
| `basePrice` | số | Giá mở cửa |
| `pricePerKm` | số | Giá mỗi km |
| `active` | đúng/sai | Còn cung cấp hay không |

### `ExtraService`

| Trường | Kiểu | Mô tả |
|---|---|---|
| `id` | số | Mã dịch vụ |
| `name` | chuỗi | Tên dịch vụ |
| `description` | chuỗi | Mô tả |
| `price` | số | Giá |
| `active` | đúng/sai | Còn cung cấp hay không |

### `Vehicle`

| Trường | Kiểu | Mô tả |
|---|---|---|
| `id` | số | Mã xe |
| `licensePlate` | chuỗi | Biển số |
| `vehicleType` | `VehicleType` | Loại xe |
| `status` | chuỗi | `AVAILABLE`, `BUSY` hoặc `MAINTENANCE` |

### `Worker`

| Trường | Kiểu | Mô tả |
|---|---|---|
| `id` | số | Mã nhân sự |
| `fullName` | chuỗi | Họ tên |
| `phone` | chuỗi | Số điện thoại |
| `position` | chuỗi | `DRIVER` hoặc `PORTER` |
| `status` | chuỗi | `AVAILABLE`, `BUSY` hoặc `INACTIVE` |

### `PriceEstimate`

| Trường | Kiểu | Mô tả |
|---|---|---|
| `basePrice` | số | Giá mở cửa của loại xe |
| `distanceFee` | số | Số km × giá mỗi km |
| `floorFee` | số | (Số tầng nơi đi + số tầng nơi đến) × phí mỗi tầng |
| `servicesFee` | số | Tổng giá dịch vụ kèm theo |
| `total` | số | Tổng giá ước tính |

### `Order`

| Trường | Kiểu | Mô tả |
|---|---|---|
| `id` | số | Mã đơn |
| `customer` | `User` | Khách đặt đơn |
| `pickupAddress` | chuỗi | Địa chỉ nơi đi |
| `deliveryAddress` | chuỗi | Địa chỉ nơi đến |
| `movingTime` | ngày giờ | Ngày giờ chuyển |
| `distanceKm` | số | Quãng đường (km) |
| `pickupFloor` | số | Số tầng nơi đi |
| `deliveryFloor` | số | Số tầng nơi đến |
| `vehicleType` | `VehicleType` | Loại xe khách chọn |
| `extraServices` | danh sách `ExtraService` | Dịch vụ kèm theo |
| `note` | chuỗi | Ghi chú của khách |
| `estimatedPrice` | số | Giá ước tính |
| `finalPrice` | số | Giá chốt, trống khi đơn chưa xác nhận |
| `status` | chuỗi | Trạng thái đơn |
| `paymentStatus` | chuỗi | Trạng thái thanh toán, hệ thống tự tính: `UNPAID`, `DEPOSITED` hoặc `PAID` |
| `paidAmount` | số | Tổng các lần thanh toán thành công |
| `remainingAmount` | số | Giá chốt trừ tổng đã trả; trống khi đơn chưa có giá chốt |
| `depositAmount` | số | Số tiền nếu khách chọn đặt cọc online; trống khi không đặt cọc được (đơn chưa có giá chốt, đã hủy, hoặc đã có lần thanh toán thành công) |
| `payments` | danh sách `Payment` | Lịch sử thanh toán, mới nhất trước |
| `vehicle` | `Vehicle` | Xe được phân công, trống khi đơn chưa xác nhận |
| `workers` | danh sách `Worker` | Nhân sự được phân công |
| `cancelReason` | chuỗi | Lý do hủy |
| `createdAt` | ngày giờ | Thời điểm đặt |

### `Payment`

| Trường | Kiểu | Mô tả |
|---|---|---|
| `id` | số | Mã lần thanh toán |
| `amount` | số | Số tiền |
| `method` | chuỗi | `CASH` (tiền mặt), `TRANSFER` (chuyển khoản) hoặc `VNPAY` |
| `status` | chuỗi | `PENDING`, `SUCCESS` hoặc `FAILED` |
| `note` | chuỗi | Ghi chú của nhân viên |
| `gatewayTxnNo` | chuỗi | Mã giao dịch của VNPay; trống với lần ghi tay |
| `recordedBy` | chuỗi | Họ tên nhân viên ghi nhận; trống với thanh toán online |
| `createdAt` | ngày giờ | Thời điểm tạo |
| `paidAt` | ngày giờ | Thời điểm thanh toán thành công |

### `VnpayLink`

| Trường | Kiểu | Mô tả |
|---|---|---|
| `paymentId` | số | Mã lần thanh toán vừa tạo |
| `amount` | số | Số tiền sẽ thanh toán |
| `paymentUrl` | chuỗi | Đường dẫn sang cổng VNPay; giao diện chuyển trình duyệt tới đây |

### `PaymentResult`

| Trường | Kiểu | Mô tả |
|---|---|---|
| `success` | đúng/sai | Thanh toán thành công hay không |
| `orderId` | số | Mã đơn, để giao diện dẫn về chi tiết đơn |
| `amount` | số | Số tiền của giao dịch |
| `message` | chuỗi | Câu thông báo hiển thị cho khách |

## 4. Kiểm tra dữ liệu và quy tắc nghiệp vụ

| # | API | Quy tắc | Mã lỗi khi vi phạm |
|---|---|---|---|
| 1 | 1, 37 | Email đúng định dạng và chưa được dùng | 400, 409 |
| 2 | 1, 5, 37 | Mật khẩu từ 6 ký tự | 400 |
| 3 | 2 | Sai email hoặc mật khẩu, hoặc tài khoản bị khóa | 401 |
| 4 | 5 | Mật khẩu cũ phải đúng | 400 |
| 5 | 8, 9 | `distanceKm` lớn hơn 0; số tầng từ 0 trở lên; loại xe và dịch vụ phải đang cung cấp | 400 |
| 6 | 9 | `movingTime` phải ở tương lai | 400 |
| 7 | 11, 12 | Đơn phải thuộc về khách đang đăng nhập | 404 |
| 8 | 12 | Đơn phải đang `PENDING` | 409 |
| 9 | 15 | Đơn phải đang `PENDING`; `finalPrice` lớn hơn 0; xe phải `AVAILABLE`; phải chọn ít nhất một nhân sự và tất cả đang `AVAILABLE` | 400, 409 |
| 10 | 16 | Đơn phải đang `CONFIRMED`; xe và nhân sự của đơn không được đang `BUSY` ở đơn khác | 409 |
| 11 | 17 | Đơn phải đang `IN_PROGRESS` | 409 |
| 12 | 18 | Đơn phải đang `PENDING` hoặc `CONFIRMED` | 409 |
| 13 | 19, 42 | Đơn phải đang `CONFIRMED`, `IN_PROGRESS` hoặc `COMPLETED` (đã có giá chốt) | 409 |
| 14 | 24, 27, 31, 35 | Không xóa được mục đã có đơn dùng tới | 409 |
| 15 | 12, 18 | `reason` không được để trống | 400 |
| 16 | 22, 23, 25, 26 | Tên loại xe và tên dịch vụ không được trùng (không phân biệt hoa thường); giá từ 0 trở lên, là số nguyên; tải trọng lớn hơn 0 | 409, 400 |
| 17 | 29, 30 | Biển số không được trùng (không phân biệt hoa thường, lưu dạng chữ hoa); loại xe phải tồn tại | 409, 400 |
| 18 | 33, 34 | Số điện thoại gồm 10 chữ số, bắt đầu bằng 0 | 400 |
| 19 | 39, 40 | `year` từ 2000 đến 2100 | 400 |
| 20 | 19 | `amount` lớn hơn 0 và không vượt số còn lại của đơn; `method` là `CASH` hoặc `TRANSFER` | 400, 409 |
| 21 | 41 | Lần thanh toán phải thuộc đơn đó và là lần ghi tay; không xóa được lần thanh toán qua VNPay | 404, 409 |
| 22 | 42 | Đơn phải thuộc về khách đang đăng nhập | 404 |
| 23 | 42 | Đơn phải còn số tiền chưa trả; `DEPOSIT` chỉ dùng được khi đơn chưa có lần thanh toán thành công nào | 409 |
| 24 | 42 | Số tiền do server tính: `DEPOSIT` là tỷ lệ cọc × giá chốt, `FULL` là số còn lại. Giao diện không gửi số tiền | |
| 25 | 43, 44 | Chữ ký `vnp_SecureHash` phải đúng; mã tham chiếu phải khớp một lần thanh toán `PENDING`; số tiền VNPay báo phải bằng số tiền của lần thanh toán đó | Từ chối, lần thanh toán giữ nguyên |
| 26 | 43, 44 | Lần thanh toán đã có kết quả thì không đổi nữa; lời gọi lặp lại trả về kết quả đã ghi | |
| 27 | 19, 41, 43, 44 | Sau mỗi thay đổi, trạng thái thanh toán của đơn được tính lại từ tổng các lần `SUCCESS` | |
| 28 | 42 | Đơn không được đang có lần thanh toán VNPay `PENDING` tạo trong 15 phút gần nhất. Lần `PENDING` quá 15 phút tự chuyển `FAILED` khi khách tạo giao dịch mới, vì VNPay cũng hết hạn giao dịch sau 15 phút | 409 |
| 29 | 42 | Backend phải có cấu hình VNPay | 503 |
| 30 | 15, 19 | `finalPrice` và `amount` là số nguyên | 400 |
| 31 | 43, 44 | Thành công khi `vnp_ResponseCode` là `00` và `vnp_TransactionStatus` (nếu có) là `00`; mọi giá trị khác là thất bại | |

## 5. Ví dụ

### Đăng nhập (API 2)

Gửi:

```json
{
  "email": "khach@example.com",
  "password": "matkhau123"
}
```

Nhận:

```json
{
  "status": 200,
  "message": "Thành công",
  "data": {
    "token": "eyJhbGciOiJIUzI1NiJ9...",
    "user": {
      "id": 5,
      "fullName": "Nguyễn Văn A",
      "email": "khach@example.com",
      "phone": "0901234567",
      "role": "CUSTOMER",
      "active": true
    }
  }
}
```

### Tính giá ước tính (API 8)

Gửi:

```json
{
  "distanceKm": 12,
  "pickupFloor": 3,
  "deliveryFloor": 0,
  "vehicleTypeId": 1,
  "extraServiceIds": [2]
}
```

Nhận, với loại xe có giá mở cửa 300.000đ và 15.000đ mỗi km, phí mỗi tầng 50.000đ, dịch vụ kèm theo giá 200.000đ:

```json
{
  "status": 200,
  "message": "Thành công",
  "data": {
    "basePrice": 300000,
    "distanceFee": 180000,
    "floorFee": 150000,
    "servicesFee": 200000,
    "total": 830000
  }
}
```

### Xác nhận đơn (API 15)

Gửi:

```json
{
  "finalPrice": 850000,
  "vehicleId": 4,
  "workerIds": [1, 6, 7]
}
```

Nhận: `data` là `Order` với `status` là `CONFIRMED`, kèm `finalPrice`, `vehicle` và `workers` vừa chọn.

### Ghi nhận thanh toán (API 19)

Gửi:

```json
{
  "amount": 300000,
  "method": "CASH",
  "note": "Khách đặt cọc tại văn phòng"
}
```

Nhận: `Order` với `paidAmount` là 300000, `remainingAmount` là 550000, `paymentStatus` là `DEPOSITED` và lần thanh toán mới trong `payments`.

### Tạo giao dịch VNPay (API 42)

Gửi, với đơn có giá chốt 850.000đ và tỷ lệ cọc 30%:

```json
{
  "type": "DEPOSIT"
}
```

Nhận:

```json
{
  "paymentId": 7,
  "amount": 255000,
  "paymentUrl": "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html?vnp_Amount=25500000&vnp_TxnRef=..."
}
```

### Kết quả thanh toán (API 43)

Nhận:

```json
{
  "success": true,
  "orderId": 12,
  "amount": 255000,
  "message": "Thanh toán thành công"
}
```

### Lỗi (mã 409)

```json
{
  "status": 409,
  "message": "Chỉ hủy được đơn đang chờ xác nhận",
  "data": null
}
```
