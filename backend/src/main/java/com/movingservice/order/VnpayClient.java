package com.movingservice.order;

import java.math.BigDecimal;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HexFormat;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.Collectors;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Ký và xác minh tham số theo API thanh toán VNPay 2.1.0:
 * HMAC-SHA512 trên chuỗi "tên=giá trị đã URL-encode" nối bằng "&", tên tham số xếp tăng dần,
 * bỏ tham số rỗng, bỏ vnp_SecureHash và vnp_SecureHashType.
 */
@Component
public class VnpayClient {

    private static final ZoneId VIETNAM = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final int EXPIRE_MINUTES = 15;
    private static final String MOCK_PAY_URL = "/api/payments/vnpay/sandbox";
    private static final String MOCK_DEFAULT_TMN_CODE = "DEMOVNPAY";
    private static final String MOCK_DEFAULT_HASH_SECRET = "moving-service-vnpay-sandbox-mock-secret-key";

    private final boolean mock;
    private final String tmnCode;
    private final String hashSecret;
    private final String payUrl;
    private final String returnUrl;

    public VnpayClient(String tmnCode, String hashSecret, String payUrl, String returnUrl) {
        this(tmnCode, hashSecret, payUrl, returnUrl, false);
    }

    @Autowired
    public VnpayClient(
            @Value("${app.vnpay.tmn-code}") String tmnCode,
            @Value("${app.vnpay.hash-secret}") String hashSecret,
            @Value("${app.vnpay.pay-url}") String payUrl,
            @Value("${app.vnpay.return-url}") String returnUrl,
            @Value("${app.vnpay.mock:false}") boolean mock) {
        this.mock = mock;
        String trimmedCode = tmnCode.trim();
        String trimmedSecret = hashSecret.trim();
        this.tmnCode = mock && trimmedCode.isEmpty() ? MOCK_DEFAULT_TMN_CODE : trimmedCode;
        this.hashSecret = mock && trimmedSecret.isEmpty() ? MOCK_DEFAULT_HASH_SECRET : trimmedSecret;
        this.payUrl = mock ? MOCK_PAY_URL : payUrl;
        this.returnUrl = returnUrl;
    }

    public boolean isConfigured() {
        return !tmnCode.isEmpty() && !hashSecret.isEmpty();
    }

    public boolean isMock() {
        return mock;
    }

    public int expireMinutes() {
        return EXPIRE_MINUTES;
    }

    public String buildPaymentUrl(String txnRef, BigDecimal amount, String orderInfo, String ipAddress) {
        ZonedDateTime now = ZonedDateTime.now(VIETNAM);
        Map<String, String> params = new TreeMap<>();
        params.put("vnp_Version", "2.1.0");
        params.put("vnp_Command", "pay");
        params.put("vnp_TmnCode", tmnCode);
        params.put("vnp_Amount", amount.multiply(BigDecimal.valueOf(100)).toBigInteger().toString());
        params.put("vnp_CurrCode", "VND");
        params.put("vnp_TxnRef", txnRef);
        params.put("vnp_OrderInfo", orderInfo);
        params.put("vnp_OrderType", "other");
        params.put("vnp_Locale", "vn");
        params.put("vnp_ReturnUrl", returnUrl);
        params.put("vnp_IpAddr", normalizeIp(ipAddress));
        params.put("vnp_CreateDate", now.format(TIMESTAMP));
        params.put("vnp_ExpireDate", now.plusMinutes(EXPIRE_MINUTES).format(TIMESTAMP));
        String query = encode(params);
        return payUrl + "?" + query + "&vnp_SecureHash=" + hmac(query);
    }

    public boolean isValidMockRequest(Map<String, String> params) {
        if (!mock || !verify(params)) {
            return false;
        }
        String amount = params.get("vnp_Amount");
        if (amount == null || !amount.matches("[1-9]\\d*00")) {
            return false;
        }
        String txnRef = params.get("vnp_TxnRef");
        return tmnCode.equals(params.get("vnp_TmnCode"))
                && returnUrl.equals(params.get("vnp_ReturnUrl"))
                && txnRef != null
                && !txnRef.isBlank();
    }

    public String buildMockReturnUrl(Map<String, String> requestParams, boolean success) {
        String txnNo = "%08d".formatted(System.currentTimeMillis() % 100_000_000L);
        Map<String, String> result = new TreeMap<>();
        result.put("vnp_Amount", requestParams.get("vnp_Amount"));
        result.put("vnp_BankCode", "NCB");
        if (success) {
            result.put("vnp_BankTranNo", "VNP" + txnNo);
            result.put("vnp_TransactionNo", txnNo);
        }
        result.put("vnp_CardType", "ATM");
        result.put("vnp_OrderInfo", requestParams.get("vnp_OrderInfo"));
        result.put("vnp_PayDate", ZonedDateTime.now(VIETNAM).format(TIMESTAMP));
        result.put("vnp_ResponseCode", success ? "00" : "24");
        result.put("vnp_TmnCode", tmnCode);
        result.put("vnp_TransactionStatus", success ? "00" : "02");
        result.put("vnp_TxnRef", requestParams.get("vnp_TxnRef"));
        String query = encode(result);
        return returnUrl + "?" + query + "&vnp_SecureHash=" + hmac(query);
    }

    static String normalizeIp(String ipAddress) {
        if (ipAddress == null || ipAddress.isBlank()) {
            return "127.0.0.1";
        }
        String ip = ipAddress.split(",")[0].trim();
        if (ip.startsWith("::ffff:")) {
            ip = ip.substring(7);
        }
        if (ip.isEmpty() || ip.contains(":")) {
            return "127.0.0.1";
        }
        return ip;
    }

    public String sign(Map<String, String> params) {
        Map<String, String> signed = new TreeMap<>(params);
        signed.remove("vnp_SecureHash");
        signed.remove("vnp_SecureHashType");
        return hmac(encode(signed));
    }

    public boolean verify(Map<String, String> params) {
        String received = params.get("vnp_SecureHash");
        if (received == null || received.isBlank() || !isConfigured()) {
            return false;
        }
        return MessageDigest.isEqual(
                sign(params).getBytes(StandardCharsets.US_ASCII),
                received.toLowerCase().getBytes(StandardCharsets.US_ASCII));
    }

    private String encode(Map<String, String> sortedParams) {
        return sortedParams.entrySet().stream()
                .filter(entry -> entry.getValue() != null && !entry.getValue().isEmpty())
                .map(entry -> URLEncoder.encode(entry.getKey(), StandardCharsets.US_ASCII)
                        + "="
                        + URLEncoder.encode(entry.getValue(), StandardCharsets.US_ASCII))
                .collect(Collectors.joining("&"));
    }

    private String hmac(String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA512");
            mac.init(new SecretKeySpec(hashSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA512"));
            return HexFormat.of().formatHex(mac.doFinal(data.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.GeneralSecurityException e) {
            throw new IllegalStateException("Không ký được tham số VNPay", e);
        }
    }
}
