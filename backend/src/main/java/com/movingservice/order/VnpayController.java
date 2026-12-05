package com.movingservice.order;

import com.movingservice.common.ApiException;
import com.movingservice.common.ApiResponse;
import com.movingservice.order.OrderResponses.PaymentResult;
import com.movingservice.order.PaymentService.VnpayResult;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.HtmlUtils;

@RestController
@RequestMapping("/api/payments/vnpay")
@RequiredArgsConstructor
public class VnpayController {

    private final PaymentService paymentService;
    private final VnpayClient vnpayClient;

    @GetMapping("/return")
    public ApiResponse<PaymentResult> handleReturn(@RequestParam Map<String, String> params) {
        VnpayResult result = paymentService.handleVnpayResult(params);
        switch (result.outcome()) {
            case INVALID_SIGNATURE -> throw ApiException.badRequest("Chữ ký của kết quả thanh toán không hợp lệ");
            case NOT_FOUND -> throw ApiException.notFound("Không tìm thấy giao dịch");
            case INVALID_AMOUNT -> throw ApiException.badRequest("Số tiền của kết quả thanh toán không khớp");
            default -> {
            }
        }
        Payment payment = result.payment();
        boolean success = payment.getStatus() == Payment.Status.SUCCESS;
        return ApiResponse.ok(new PaymentResult(
                success,
                payment.getOrder().getId(),
                payment.getAmount(),
                success ? "Thanh toán thành công" : "Thanh toán không thành công"));
    }

    /** VNPay quy định định dạng trả lời riêng cho IPN, nên API này không bọc trong ApiResponse. */
    @GetMapping("/ipn")
    public Map<String, String> handleIpn(@RequestParam Map<String, String> params) {
        try {
            return switch (paymentService.handleVnpayResult(params).outcome()) {
                case PROCESSED -> ipn("00", "Confirm Success");
                case ALREADY_PROCESSED -> ipn("02", "Order already confirmed");
                case INVALID_SIGNATURE -> ipn("97", "Invalid signature");
                case NOT_FOUND -> ipn("01", "Order not found");
                case INVALID_AMOUNT -> ipn("04", "Invalid amount");
            };
        } catch (RuntimeException e) {
            return ipn("99", "Unknown error");
        }
    }

    /** Trang giả lập cổng thanh toán VNPay Sandbox khi bật app.vnpay.mock=true. */
    @GetMapping("/sandbox")
    public ResponseEntity<String> showMockSandbox(@RequestParam Map<String, String> params) {
        if (!vnpayClient.isMock()) {
            throw ApiException.notFound("Trang giả lập VNPay đang tắt");
        }
        Map<String, String> vnpParams = extractVnpParams(params);
        if (!vnpayClient.isValidMockRequest(vnpParams)) {
            return html(HttpStatus.BAD_REQUEST, renderErrorPage());
        }
        return html(HttpStatus.OK, renderSandboxPage(vnpParams));
    }

    /** Xử lý xác nhận hoặc hủy trên trang giả lập VNPay Sandbox, ký kết quả và chuyển về ReturnUrl. */
    @PostMapping("/sandbox")
    public ResponseEntity<Void> submitMockSandbox(@RequestParam Map<String, String> params) {
        if (!vnpayClient.isMock()) {
            throw ApiException.notFound("Trang giả lập VNPay đang tắt");
        }
        String action = params.get("action");
        if (!"pay".equals(action) && !"cancel".equals(action)) {
            throw ApiException.badRequest("Thao tác thanh toán không hợp lệ");
        }
        Map<String, String> vnpParams = extractVnpParams(params);
        if (!vnpayClient.isValidMockRequest(vnpParams)) {
            throw ApiException.badRequest("Tham số giao dịch VNPay không hợp lệ");
        }
        String redirectUrl = vnpayClient.buildMockReturnUrl(vnpParams, "pay".equals(action));
        return ResponseEntity.status(HttpStatus.SEE_OTHER)
                .header(HttpHeaders.LOCATION, redirectUrl)
                .build();
    }

    private Map<String, String> ipn(String code, String message) {
        Map<String, String> body = new LinkedHashMap<>();
        body.put("RspCode", code);
        body.put("Message", message);
        return body;
    }

    private static Map<String, String> extractVnpParams(Map<String, String> params) {
        Map<String, String> filtered = new TreeMap<>();
        params.forEach((key, value) -> {
            if (key.startsWith("vnp_")) {
                filtered.put(key, value);
            }
        });
        return filtered;
    }

    private static ResponseEntity<String> html(HttpStatus status, String body) {
        return ResponseEntity.status(status)
                .header(HttpHeaders.CONTENT_TYPE, "text/html;charset=UTF-8")
                .body(body);
    }

    private static String renderSandboxPage(Map<String, String> vnpParams) {
        BigDecimal amountVnd = new BigDecimal(vnpParams.get("vnp_Amount")).divide(BigDecimal.valueOf(100));
        String formattedAmount = NumberFormat.getInstance(Locale.forLanguageTag("vi-VN")).format(amountVnd) + "đ";
        StringBuilder hiddenFields = new StringBuilder();
        vnpParams.forEach((key, value) -> hiddenFields
                .append("<input type=\"hidden\" name=\"")
                .append(HtmlUtils.htmlEscape(key))
                .append("\" value=\"")
                .append(HtmlUtils.htmlEscape(value))
                .append("\">"));

        return """
                <!doctype html>
                <html lang="vi">
                <head>
                  <meta charset="utf-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1">
                  <title>Cổng thanh toán VNPay Sandbox (Giả lập)</title>
                  <style>
                    * { box-sizing: border-box; }
                    body { margin: 0; font-family: system-ui, -apple-system, sans-serif; background: #f3f5f8; color: #1e293b; }
                    .wrap { max-width: 520px; margin: 40px auto; padding: 0 16px; }
                    .card { background: #fff; border: 1px solid #e2e8f0; border-radius: 12px; padding: 24px; box-shadow: 0 4px 16px rgba(15, 23, 42, 0.06); }
                    .head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 16px; }
                    .brand { font-size: 20px; font-weight: 700; color: #005baa; }
                    .badge { background: #e0f2fe; color: #0369a1; font-size: 12px; font-weight: 600; padding: 4px 10px; border-radius: 999px; }
                    .notice { background: #fffbeb; border: 1px solid #fde68a; color: #92400e; font-size: 13px; padding: 10px 12px; border-radius: 8px; margin-bottom: 18px; line-height: 1.45; }
                    .summary { background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 8px; padding: 14px; margin-bottom: 18px; }
                    .row { display: flex; justify-content: space-between; gap: 12px; padding: 5px 0; font-size: 14px; }
                    .row span:first-child { color: #64748b; }
                    .amount { font-size: 18px; font-weight: 700; color: #0f172a; }
                    label { display: block; font-size: 13px; font-weight: 600; margin: 10px 0 4px; color: #334155; }
                    input, select { width: 100%%; padding: 9px 11px; border: 1px solid #cbd5e1; border-radius: 6px; font-size: 14px; background: #fff; }
                    .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
                    .actions { display: flex; gap: 10px; margin-top: 22px; }
                    button { flex: 1; padding: 11px 16px; border-radius: 8px; font-size: 14px; font-weight: 600; cursor: pointer; border: 1px solid transparent; }
                    .btn-pay { background: #005baa; color: #fff; }
                    .btn-pay:hover { background: #00498a; }
                    .btn-cancel { background: #fff; color: #475569; border-color: #cbd5e1; }
                    .btn-cancel:hover { background: #f8fafc; }
                  </style>
                </head>
                <body>
                  <div class="wrap">
                    <div class="card">
                      <div class="head">
                        <div class="brand">VNPAY Sandbox</div>
                        <span class="badge">Chế độ giả lập</span>
                      </div>
                      <div class="notice">
                        Trang giả lập cổng thanh toán VNPay cho môi trường phát triển. Giao dịch vẫn xác minh và ký trả về bằng <strong>HMAC-SHA512</strong> giống cổng thật.
                      </div>
                      <div class="summary">
                        <div class="row"><span>Mã website</span><strong>%s</strong></div>
                        <div class="row"><span>Mã tham chiếu</span><strong>%s</strong></div>
                        <div class="row"><span>Nội dung</span><span>%s</span></div>
                        <div class="row"><span>Số tiền thanh toán</span><span class="amount">%s</span></div>
                      </div>
                      <form method="post" action="/api/payments/vnpay/sandbox">
                        %s
                        <label for="bank">Ngân hàng thử nghiệm</label>
                        <select id="bank" name="bankCode">
                          <option value="NCB">NCB - Ngân hàng Quốc Dân (Thẻ thử VNPay)</option>
                        </select>
                        <label for="card">Số thẻ</label>
                        <input id="card" name="cardNumber" value="9704198526191432198" autocomplete="off">
                        <div class="grid">
                          <div>
                            <label for="holder">Tên chủ thẻ</label>
                            <input id="holder" name="cardHolder" value="NGUYEN VAN A" autocomplete="off">
                          </div>
                          <div>
                            <label for="otp">Ngày phát hành / OTP</label>
                            <input id="otp" name="otp" value="07/15 - OTP 123456" autocomplete="off">
                          </div>
                        </div>
                        <div class="actions">
                          <button type="submit" name="action" value="pay" class="btn-pay">Xác nhận thanh toán</button>
                          <button type="submit" name="action" value="cancel" class="btn-cancel">Hủy giao dịch</button>
                        </div>
                      </form>
                    </div>
                  </div>
                </body>
                </html>
                """.formatted(
                HtmlUtils.htmlEscape(vnpParams.get("vnp_TmnCode")),
                HtmlUtils.htmlEscape(vnpParams.get("vnp_TxnRef")),
                HtmlUtils.htmlEscape(vnpParams.get("vnp_OrderInfo")),
                HtmlUtils.htmlEscape(formattedAmount),
                hiddenFields);
    }

    private static String renderErrorPage() {
        return """
                <!doctype html>
                <html lang="vi">
                <head>
                  <meta charset="utf-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1">
                  <title>Lỗi giao dịch VNPay Sandbox</title>
                  <style>
                    body { margin: 0; font-family: system-ui, -apple-system, sans-serif; background: #f3f5f8; color: #1e293b; }
                    .card { max-width: 460px; margin: 60px auto; background: #fff; border: 1px solid #e2e8f0; border-radius: 12px; padding: 24px; text-align: center; }
                    h1 { font-size: 18px; color: #dc2626; margin-top: 0; }
                    p { color: #64748b; font-size: 14px; line-height: 1.5; }
                    a { display: inline-block; margin-top: 12px; padding: 9px 16px; background: #005baa; color: #fff; text-decoration: none; border-radius: 8px; font-size: 14px; }
                  </style>
                </head>
                <body>
                  <div class="card">
                    <h1>Không mở được giao dịch thanh toán</h1>
                    <p>Tham số hoặc chữ ký giao dịch VNPay không hợp lệ.</p>
                    <a href="/my-orders">Về danh sách đơn</a>
                  </div>
                </body>
                </html>
                """;
    }
}
