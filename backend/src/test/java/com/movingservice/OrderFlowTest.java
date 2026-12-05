package com.movingservice;

import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import com.movingservice.order.VnpayClient;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/** Kiểm thử luồng đơn hàng và thanh toán qua HTTP, chạy trên H2 trong bộ nhớ và không gọi ra VNPay. */
@SpringBootTest
@AutoConfigureMockMvc
class OrderFlowTest {

    private static final AtomicInteger SEQUENCE = new AtomicInteger();
    private static final String PASSWORD = "matkhau123";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private VnpayClient vnpayClient;

    private record Fixture(
            String admin, String staff, String customerA, String customerB,
            long vehicleTypeId, long serviceId, long vehicleA, long vehicleB,
            long driver, long porterA, long porterB) {
    }

    // ---------------------------------------------------------------- đặt dịch vụ và đơn của khách

    @Test
    void estimateFollowsPriceFormula() throws Exception {
        Fixture f = fixture();

        send(post("/api/orders/estimate"), f.customerA(), estimateJson(f, 12, 3, 0, true))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.basePrice").value(300000))
                .andExpect(jsonPath("$.data.distanceFee").value(180000))
                .andExpect(jsonPath("$.data.floorFee").value(150000))
                .andExpect(jsonPath("$.data.servicesFee").value(200000))
                .andExpect(jsonPath("$.data.total").value(830000));

        send(post("/api/orders/estimate"), f.customerA(), estimateJson(f, 10, 0, 0, false))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.floorFee").value(0))
                .andExpect(jsonPath("$.data.servicesFee").value(0))
                .andExpect(jsonPath("$.data.total").value(450000));
    }

    @Test
    void createOrderAndRejectInvalidInput() throws Exception {
        Fixture f = fixture();

        send(post("/api/orders"), f.customerA(), orderJson(f, future(), 12, 3, 0, "Số 12 Trần Phú", "Tòa CT2 Văn Quán"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING"))
                .andExpect(jsonPath("$.data.paymentStatus").value("UNPAID"))
                .andExpect(jsonPath("$.data.estimatedPrice").value(830000))
                .andExpect(jsonPath("$.data.finalPrice").value(nullValue()))
                .andExpect(jsonPath("$.data.extraServices", hasSize(1)));

        String yesterday = LocalDateTime.now().minusDays(1).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
        send(post("/api/orders"), f.customerA(), orderJson(f, yesterday, 12, 3, 0, "A", "B"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Ngày giờ chuyển phải ở tương lai"));
        send(post("/api/orders"), f.customerA(), orderJson(f, future(), 0, 3, 0, "A", "B"))
                .andExpect(status().isBadRequest());
        send(post("/api/orders"), f.customerA(), orderJson(f, future(), 12, -1, 0, "A", "B"))
                .andExpect(status().isBadRequest());
        send(post("/api/orders"), f.customerA(), orderJson(f, future(), 12, 3, 0, "A", " "))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Địa chỉ nơi đến không được để trống"));

        send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put(
                        "/api/admin/vehicle-types/" + f.vehicleTypeId()), f.admin(),
                "{\"name\":\"Loại ngừng %d\",\"capacityKg\":1000,\"basePrice\":300000,\"pricePerKm\":15000,\"active\":false}"
                        .formatted(SEQUENCE.incrementAndGet()))
                .andExpect(status().isOk());
        send(post("/api/orders"), f.customerA(), orderJson(f, future(), 12, 3, 0, "A", "B"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void customerSeesOnlyOwnOrders() throws Exception {
        Fixture f = fixture();
        long first = createOrder(f, f.customerA());
        long second = createOrder(f, f.customerA());
        long other = createOrder(f, f.customerB());

        send(get("/api/orders/my"), f.customerA(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].id").value(second))
                .andExpect(jsonPath("$.data[1].id").value(first));

        send(get("/api/orders/" + other), f.customerA(), null).andExpect(status().isNotFound());
        send(post("/api/orders/" + other + "/cancel"), f.customerA(), "{\"reason\":\"Thử hủy đơn người khác\"}")
                .andExpect(status().isNotFound());

        send(post("/api/orders/" + first + "/cancel"), f.customerA(), "{\"reason\":\"Đổi ngày chuyển\"}")
                .andExpect(status().isOk());
        send(get("/api/orders/my").param("status", "CANCELLED"), f.customerA(), null)
                .andExpect(jsonPath("$.data", hasSize(1)))
                .andExpect(jsonPath("$.data[0].id").value(first));

        confirm(f, second, 850000, f.vehicleA(), f.driver(), f.porterA());
        send(get("/api/orders/" + second), f.customerA(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.finalPrice").value(850000))
                .andExpect(jsonPath("$.data.vehicle.id").value(f.vehicleA()))
                .andExpect(jsonPath("$.data.workers", hasSize(2)))
                .andExpect(jsonPath("$.data.depositAmount").value(255000));
    }

    @Test
    void customerCancelRules() throws Exception {
        Fixture f = fixture();
        long pending = createOrder(f, f.customerA());
        long confirmed = createOrder(f, f.customerA());
        confirm(f, confirmed, 850000, f.vehicleA(), f.driver());

        send(post("/api/orders/" + pending + "/cancel"), f.customerA(), "{\"reason\":\" \"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Nhập lý do hủy"));
        send(post("/api/orders/" + pending + "/cancel"), f.customerA(), "{\"reason\":\"Đổi ngày chuyển\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.cancelReason").value("Đổi ngày chuyển"));
        send(post("/api/orders/" + confirmed + "/cancel"), f.customerA(), "{\"reason\":\"Muốn hủy\"}")
                .andExpect(status().isConflict());
        send(get("/api/orders/" + confirmed), f.customerA(), null)
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
    }

    // ---------------------------------------------------------------- xử lý đơn

    @Test
    void staffListsAndFiltersOrders() throws Exception {
        Fixture f = fixture();
        long a = createOrder(f, f.customerA());
        long b = createOrder(f, f.customerB());
        send(post("/api/staff/orders/" + a + "/cancel"), f.staff(), "{\"reason\":\"Khách báo hủy qua điện thoại\"}")
                .andExpect(status().isOk());

        String all = send(get("/api/staff/orders"), f.staff(), null)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Integer> ids = JsonPath.read(all, "$.data[*].id");
        org.junit.jupiter.api.Assertions.assertTrue(ids.contains((int) a) && ids.contains((int) b));
        org.junit.jupiter.api.Assertions.assertTrue(ids.indexOf((int) b) < ids.indexOf((int) a));

        String cancelled = send(get("/api/staff/orders").param("status", "CANCELLED"), f.staff(), null)
                .andReturn().getResponse().getContentAsString();
        List<String> statuses = JsonPath.read(cancelled, "$.data[*].status");
        org.junit.jupiter.api.Assertions.assertTrue(statuses.stream().allMatch("CANCELLED"::equals));

        send(get("/api/staff/orders/" + b), f.staff(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.customer.email").exists());
        send(get("/api/admin/staff"), f.staff(), null).andExpect(status().isForbidden());
        send(get("/api/staff/orders"), f.customerA(), null).andExpect(status().isForbidden());
    }

    @Test
    void confirmRules() throws Exception {
        Fixture f = fixture();
        long order = createOrder(f, f.customerA());
        String base = "/api/staff/orders/" + order + "/confirm";

        send(post(base), f.staff(), confirmJson(850000, f.vehicleA()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Chọn ít nhất một nhân sự"));
        send(post(base), f.staff(), confirmJson(0, f.vehicleA(), f.driver()))
                .andExpect(status().isBadRequest());

        setVehicleStatus(f, f.vehicleB(), "MAINTENANCE");
        send(post(base), f.staff(), confirmJson(850000, f.vehicleB(), f.driver()))
                .andExpect(status().isConflict());
        setWorkerStatus(f, f.porterB(), "INACTIVE");
        send(post(base), f.staff(), confirmJson(850000, f.vehicleA(), f.driver(), f.porterB()))
                .andExpect(status().isConflict());

        send(post(base), f.staff(), confirmJson(850000, f.vehicleA(), f.driver(), f.porterA()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"))
                .andExpect(jsonPath("$.data.finalPrice").value(850000))
                .andExpect(jsonPath("$.data.vehicle.id").value(f.vehicleA()))
                .andExpect(jsonPath("$.data.workers", hasSize(2)));
        send(post(base), f.staff(), confirmJson(850000, f.vehicleA(), f.driver()))
                .andExpect(status().isConflict());

        long cancelled = createOrder(f, f.customerA());
        send(post("/api/orders/" + cancelled + "/cancel"), f.customerA(), "{\"reason\":\"Đổi ý\"}");
        send(post("/api/staff/orders/" + cancelled + "/confirm"), f.staff(), confirmJson(850000, f.vehicleA(), f.driver()))
                .andExpect(status().isConflict());
    }

    @Test
    void progressRulesAndResourceStatus() throws Exception {
        Fixture f = fixture();
        long first = createOrder(f, f.customerA());
        long second = createOrder(f, f.customerB());
        long pending = createOrder(f, f.customerA());
        confirm(f, first, 850000, f.vehicleA(), f.driver(), f.porterA());
        confirm(f, second, 900000, f.vehicleA(), f.driver());

        send(post("/api/staff/orders/" + pending + "/start"), f.staff(), null).andExpect(status().isConflict());
        send(post("/api/staff/orders/" + first + "/complete"), f.staff(), null).andExpect(status().isConflict());

        send(post("/api/staff/orders/" + first + "/start"), f.staff(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("IN_PROGRESS"))
                .andExpect(jsonPath("$.data.vehicle.status").value("BUSY"))
                .andExpect(jsonPath("$.data.workers[0].status").value("BUSY"));

        String vehicles = send(get("/api/staff/vehicles/available").param("vehicleTypeId", "" + f.vehicleTypeId()), f.staff(), null)
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        List<Integer> vehicleIds = JsonPath.read(vehicles, "$.data[*].id");
        org.junit.jupiter.api.Assertions.assertEquals(List.of((int) f.vehicleB()), vehicleIds);
        long retired = createWorker(f.admin(), "Đã nghỉ " + SEQUENCE.incrementAndGet(), "PORTER");
        setWorkerStatus(f, retired, "INACTIVE");
        String workers = send(get("/api/staff/workers/available"), f.staff(), null)
                .andReturn().getResponse().getContentAsString();
        List<Integer> workerIds = JsonPath.read(workers, "$.data[*].id");
        org.junit.jupiter.api.Assertions.assertTrue(workerIds.contains((int) f.porterB()));
        org.junit.jupiter.api.Assertions.assertFalse(workerIds.contains((int) retired));
        org.junit.jupiter.api.Assertions.assertFalse(workerIds.contains((int) f.driver()));
        org.junit.jupiter.api.Assertions.assertFalse(workerIds.contains((int) f.porterA()));

        send(post("/api/staff/orders/" + second + "/start"), f.staff(), null).andExpect(status().isConflict());
        send(get("/api/staff/orders/" + second), f.staff(), null)
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));
        send(post("/api/staff/orders/" + first + "/cancel"), f.staff(), "{\"reason\":\"Thử hủy\"}")
                .andExpect(status().isConflict());

        send(post("/api/staff/orders/" + first + "/complete"), f.staff(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("COMPLETED"))
                .andExpect(jsonPath("$.data.vehicle.status").value("AVAILABLE"))
                .andExpect(jsonPath("$.data.workers[0].status").value("AVAILABLE"));
        send(post("/api/staff/orders/" + second + "/start"), f.staff(), null).andExpect(status().isOk());
    }

    @Test
    void staffCancelRules() throws Exception {
        Fixture f = fixture();
        long pending = createOrder(f, f.customerA());
        long confirmed = createOrder(f, f.customerA());
        confirm(f, confirmed, 850000, f.vehicleA(), f.driver());

        send(post("/api/staff/orders/" + pending + "/cancel"), f.staff(), "{\"reason\":\"Khách không nghe máy\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.cancelReason").value("Khách không nghe máy"));
        send(post("/api/staff/orders/" + confirmed + "/cancel"), f.staff(), "{\"reason\":\"Khách đổi kế hoạch\"}")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CANCELLED"))
                .andExpect(jsonPath("$.data.vehicle.status").value("AVAILABLE"));

        long next = createOrder(f, f.customerB());
        confirm(f, next, 700000, f.vehicleA(), f.driver());
    }

    // ---------------------------------------------------------------- thanh toán ghi tay

    @Test
    void manualPayments() throws Exception {
        Fixture f = fixture();
        long order = createOrder(f, f.customerA());
        long pending = createOrder(f, f.customerA());
        String payments = "/api/staff/orders/" + order + "/payments";

        send(post("/api/staff/orders/" + pending + "/payments"), f.staff(), paymentJson(100000, "CASH"))
                .andExpect(status().isConflict());
        confirm(f, order, 850000, f.vehicleA(), f.driver());

        String afterDeposit = send(post(payments), f.staff(), paymentJson(300000, "CASH"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.paymentStatus").value("DEPOSITED"))
                .andExpect(jsonPath("$.data.paidAmount").value(300000))
                .andExpect(jsonPath("$.data.remainingAmount").value(550000))
                .andExpect(jsonPath("$.data.payments", hasSize(1)))
                .andExpect(jsonPath("$.data.payments[0].status").value("SUCCESS"))
                .andExpect(jsonPath("$.data.payments[0].recordedBy").exists())
                .andReturn().getResponse().getContentAsString();
        long paymentId = ((Number) JsonPath.read(afterDeposit, "$.data.payments[0].id")).longValue();

        send(post(payments), f.staff(), paymentJson(600000, "TRANSFER"))
                .andExpect(status().isConflict());
        send(post(payments), f.staff(), paymentJson(0, "CASH")).andExpect(status().isBadRequest());
        send(post(payments), f.staff(), paymentJson(100000, "VNPAY")).andExpect(status().isBadRequest());
        send(get("/api/orders/" + order), f.customerA(), null)
                .andExpect(jsonPath("$.data.paidAmount").value(300000))
                .andExpect(jsonPath("$.data.payments", hasSize(1)));

        send(delete(payments + "/" + paymentId), f.staff(), null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentStatus").value("UNPAID"))
                .andExpect(jsonPath("$.data.paidAmount").value(0))
                .andExpect(jsonPath("$.data.payments", hasSize(0)));
        send(delete(payments + "/" + paymentId), f.staff(), null).andExpect(status().isNotFound());

        send(post(payments), f.staff(), paymentJson(300000, "CASH")).andExpect(status().isCreated());
        send(post(payments), f.staff(), paymentJson(550000, "TRANSFER"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.data.remainingAmount").value(0))
                .andExpect(jsonPath("$.data.payments", hasSize(2)));

        long cancelled = createOrder(f, f.customerB());
        send(post("/api/staff/orders/" + cancelled + "/cancel"), f.staff(), "{\"reason\":\"Hủy\"}");
        send(post("/api/staff/orders/" + cancelled + "/payments"), f.staff(), paymentJson(100000, "CASH"))
                .andExpect(status().isConflict());
    }

    // ---------------------------------------------------------------- thanh toán online

    @Test
    void vnpayDepositThenPayRemaining() throws Exception {
        Fixture f = fixture();
        long order = createOrder(f, f.customerA());
        confirm(f, order, 850000, f.vehicleA(), f.driver());

        Map<String, String> deposit = createVnpayPayment(f.customerA(), order, "DEPOSIT", 255000);
        send(post("/api/orders/" + order + "/payments/vnpay"), f.customerA(), "{\"type\":\"FULL\"}")
                .andExpect(status().isConflict());

        Map<String, String> result = vnpayResult(deposit, "00", "00");
        vnpayReturn(result)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.success").value(true))
                .andExpect(jsonPath("$.data.orderId").value(order))
                .andExpect(jsonPath("$.data.amount").value(255000));
        vnpayReturn(result)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.success").value(true));
        mockMvc.perform(withParams(get("/api/payments/vnpay/ipn"), result))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("02"));

        String afterDeposit = send(get("/api/orders/" + order), f.customerA(), null)
                .andExpect(jsonPath("$.data.paymentStatus").value("DEPOSITED"))
                .andExpect(jsonPath("$.data.paidAmount").value(255000))
                .andExpect(jsonPath("$.data.remainingAmount").value(595000))
                .andExpect(jsonPath("$.data.depositAmount").value(nullValue()))
                .andExpect(jsonPath("$.data.payments", hasSize(1)))
                .andExpect(jsonPath("$.data.payments[0].method").value("VNPAY"))
                .andExpect(jsonPath("$.data.payments[0].gatewayTxnNo").value("14725836"))
                .andReturn().getResponse().getContentAsString();
        long vnpayPaymentId = ((Number) JsonPath.read(afterDeposit, "$.data.payments[0].id")).longValue();
        send(delete("/api/staff/orders/" + order + "/payments/" + vnpayPaymentId), f.staff(), null)
                .andExpect(status().isConflict());

        send(post("/api/staff/orders/" + order + "/payments"), f.staff(), paymentJson(300000, "CASH"))
                .andExpect(status().isCreated());
        send(get("/api/staff/orders/" + order), f.staff(), null)
                .andExpect(jsonPath("$.data.payments", hasSize(2)))
                .andExpect(jsonPath("$.data.paidAmount").value(555000))
                .andExpect(jsonPath("$.data.remainingAmount").value(295000));

        send(post("/api/orders/" + order + "/payments/vnpay"), f.customerA(), "{\"type\":\"DEPOSIT\"}")
                .andExpect(status().isConflict());
        Map<String, String> full = createVnpayPayment(f.customerA(), order, "FULL", 295000);
        mockMvc.perform(withParams(get("/api/payments/vnpay/ipn"), vnpayResult(full, "00", "00")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.RspCode").value("00"));
        send(get("/api/orders/" + order), f.customerA(), null)
                .andExpect(jsonPath("$.data.paymentStatus").value("PAID"))
                .andExpect(jsonPath("$.data.remainingAmount").value(0));
        send(post("/api/orders/" + order + "/payments/vnpay"), f.customerA(), "{\"type\":\"FULL\"}")
                .andExpect(status().isConflict());
    }

    @Test
    void vnpayFailureAndRejectedResults() throws Exception {
        Fixture f = fixture();
        long order = createOrder(f, f.customerA());
        long pending = createOrder(f, f.customerA());

        send(post("/api/orders/" + pending + "/payments/vnpay"), f.customerA(), "{\"type\":\"DEPOSIT\"}")
                .andExpect(status().isConflict());
        confirm(f, order, 850000, f.vehicleA(), f.driver());
        send(post("/api/orders/" + order + "/payments/vnpay"), f.customerB(), "{\"type\":\"DEPOSIT\"}")
                .andExpect(status().isNotFound());

        Map<String, String> payment = createVnpayPayment(f.customerA(), order, "DEPOSIT", 255000);

        Map<String, String> badSignature = vnpayResult(payment, "00", "00");
        badSignature.put("vnp_SecureHash", "0".repeat(128));
        vnpayReturn(badSignature).andExpect(status().isBadRequest());
        mockMvc.perform(withParams(get("/api/payments/vnpay/ipn"), badSignature))
                .andExpect(jsonPath("$.RspCode").value("97"));

        Map<String, String> wrongAmount = new HashMap<>(payment);
        wrongAmount.put("vnp_Amount", "10000000");
        Map<String, String> wrongAmountResult = vnpayResult(wrongAmount, "00", "00");
        vnpayReturn(wrongAmountResult).andExpect(status().isBadRequest());
        mockMvc.perform(withParams(get("/api/payments/vnpay/ipn"), wrongAmountResult))
                .andExpect(jsonPath("$.RspCode").value("04"));

        Map<String, String> unknown = new HashMap<>(payment);
        unknown.put("vnp_TxnRef", "KHONGCO123");
        mockMvc.perform(withParams(get("/api/payments/vnpay/ipn"), vnpayResult(unknown, "00", "00")))
                .andExpect(jsonPath("$.RspCode").value("01"));

        send(get("/api/orders/" + order), f.customerA(), null)
                .andExpect(jsonPath("$.data.paymentStatus").value("UNPAID"))
                .andExpect(jsonPath("$.data.payments[0].status").value("PENDING"));

        vnpayReturn(vnpayResult(payment, "24", "02"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.success").value(false));
        send(get("/api/orders/" + order), f.customerA(), null)
                .andExpect(jsonPath("$.data.paymentStatus").value("UNPAID"))
                .andExpect(jsonPath("$.data.paidAmount").value(0))
                .andExpect(jsonPath("$.data.payments[0].status").value("FAILED"));

        createVnpayPayment(f.customerA(), order, "DEPOSIT", 255000);

        mockMvc.perform(get("/api/payments/vnpay/sandbox")).andExpect(status().isNotFound());
        mockMvc.perform(post("/api/payments/vnpay/sandbox")).andExpect(status().isNotFound());
    }

    @Test
    void vnpayNormalizesIpv6AndSupportsMockGateway() throws Exception {
        Fixture f = fixture();
        long order = createOrder(f, f.customerA());
        confirm(f, order, 850000, f.vehicleA(), f.driver());

        String ipv6Body = mockMvc.perform(post("/api/orders/" + order + "/payments/vnpay")
                        .header("Authorization", "Bearer " + f.customerA())
                        .with(req -> {
                            req.setRemoteAddr("0:0:0:0:0:0:0:1");
                            return req;
                        })
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"DEPOSIT\"}"))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Map<String, String> ipv6Params = queryParams(JsonPath.read(ipv6Body, "$.data.paymentUrl"));
        org.junit.jupiter.api.Assertions.assertEquals("127.0.0.1", ipv6Params.get("vnp_IpAddr"));
        org.junit.jupiter.api.Assertions.assertTrue(vnpayClient.verify(ipv6Params));

        VnpayClient unconfigured = new VnpayClient("", "", "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html",
                "http://localhost:4200/payment-result", false);
        org.junit.jupiter.api.Assertions.assertFalse(unconfigured.isConfigured());

        VnpayClient mockGateway = new VnpayClient("", "", "https://sandbox.vnpayment.vn/paymentv2/vpcpay.html",
                "http://localhost:4200/payment-result", true);
        org.junit.jupiter.api.Assertions.assertTrue(mockGateway.isConfigured());
        org.junit.jupiter.api.Assertions.assertTrue(mockGateway.isMock());
        String mockPayUrl = mockGateway.buildPaymentUrl("DH1T999", java.math.BigDecimal.valueOf(255000),
                "Thanh toan don hang 1", "::ffff:192.168.1.25, 10.0.0.1");
        org.junit.jupiter.api.Assertions.assertTrue(mockPayUrl.startsWith("/api/payments/vnpay/sandbox?"));
        Map<String, String> mockReqParams = queryParams(mockPayUrl);
        org.junit.jupiter.api.Assertions.assertEquals("192.168.1.25", mockReqParams.get("vnp_IpAddr"));
        org.junit.jupiter.api.Assertions.assertTrue(mockGateway.isValidMockRequest(mockReqParams));

        Map<String, String> tampered = new HashMap<>(mockReqParams);
        tampered.put("vnp_Amount", "10000");
        org.junit.jupiter.api.Assertions.assertFalse(mockGateway.isValidMockRequest(tampered));

        String returnRedirect = mockGateway.buildMockReturnUrl(mockReqParams, true);
        org.junit.jupiter.api.Assertions.assertTrue(returnRedirect.startsWith("http://localhost:4200/payment-result?"));
        org.junit.jupiter.api.Assertions.assertTrue(mockGateway.verify(queryParams(returnRedirect)));
    }

    @org.junit.jupiter.api.Nested
    @SpringBootTest(properties = {
            "spring.jpa.hibernate.ddl-auto=update",
            "app.vnpay.mock=true",
            "app.vnpay.tmn-code=",
            "app.vnpay.hash-secret="
    })
    @AutoConfigureMockMvc
    class MockSandboxGatewayFlowTest {

        @Autowired
        private MockMvc mockGatewayMvc;

        @Test
        void payAndCancelThroughBuiltInMockSandbox() throws Exception {
            Fixture f = fixture();
            long order = createOrder(f, f.customerA());
            confirm(f, order, 850000, f.vehicleA(), f.driver());

            String cancelLinkBody = sendWith(mockGatewayMvc, post("/api/orders/" + order + "/payments/vnpay"),
                    f.customerA(), "{\"type\":\"DEPOSIT\"}")
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            String cancelPayUrl = JsonPath.read(cancelLinkBody, "$.data.paymentUrl");
            org.junit.jupiter.api.Assertions.assertTrue(cancelPayUrl.startsWith("/api/payments/vnpay/sandbox?"));

            Map<String, String> cancelReqParams = queryParams(cancelPayUrl);
            mockGatewayMvc.perform(withParams(get("/api/payments/vnpay/sandbox"), cancelReqParams))
                    .andExpect(status().isOk());

            Map<String, String> badParams = new HashMap<>(cancelReqParams);
            badParams.put("vnp_SecureHash", "0".repeat(128));
            mockGatewayMvc.perform(withParams(get("/api/payments/vnpay/sandbox"), badParams))
                    .andExpect(status().isBadRequest());
            badParams.put("action", "pay");
            mockGatewayMvc.perform(withParams(post("/api/payments/vnpay/sandbox"), badParams))
                    .andExpect(status().isBadRequest());

            Map<String, String> cancelSubmit = new HashMap<>(cancelReqParams);
            cancelSubmit.put("action", "cancel");
            String cancelLocation = mockGatewayMvc.perform(withParams(post("/api/payments/vnpay/sandbox"), cancelSubmit))
                    .andExpect(status().isSeeOther())
                    .andReturn().getResponse().getHeader("Location");
            mockGatewayMvc.perform(withParams(get("/api/payments/vnpay/return"), queryParams(cancelLocation)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.success").value(false));

            String payLinkBody = sendWith(mockGatewayMvc, post("/api/orders/" + order + "/payments/vnpay"),
                    f.customerA(), "{\"type\":\"DEPOSIT\"}")
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            Map<String, String> paySubmit = new HashMap<>(queryParams(JsonPath.read(payLinkBody, "$.data.paymentUrl")));
            paySubmit.put("action", "pay");
            String payLocation = mockGatewayMvc.perform(withParams(post("/api/payments/vnpay/sandbox"), paySubmit))
                    .andExpect(status().isSeeOther())
                    .andReturn().getResponse().getHeader("Location");
            mockGatewayMvc.perform(withParams(get("/api/payments/vnpay/return"), queryParams(payLocation)))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.success").value(true))
                    .andExpect(jsonPath("$.data.amount").value(255000));

            sendWith(mockGatewayMvc, get("/api/orders/" + order), f.customerA(), null)
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.paymentStatus").value("DEPOSITED"))
                    .andExpect(jsonPath("$.data.paidAmount").value(255000))
                    .andExpect(jsonPath("$.data.remainingAmount").value(595000));
        }
    }

    // ---------------------------------------------------------------- hàm hỗ trợ

    private Fixture fixture() throws Exception {
        int n = SEQUENCE.incrementAndGet();
        String admin = login("admin@test.local", "AdminTest@123");
        long vehicleTypeId = createdId(send(post("/api/admin/vehicle-types"), admin,
                "{\"name\":\"Xe thử %d\",\"capacityKg\":1000,\"basePrice\":300000,\"pricePerKm\":15000}".formatted(n)));
        long serviceId = createdId(send(post("/api/admin/extra-services"), admin,
                "{\"name\":\"Dịch vụ thử %d\",\"description\":\"\",\"price\":200000}".formatted(n)));
        long vehicleA = createdId(send(post("/api/admin/vehicles"), admin,
                "{\"licensePlate\":\"TST-%dA\",\"vehicleTypeId\":%d}".formatted(n, vehicleTypeId)));
        long vehicleB = createdId(send(post("/api/admin/vehicles"), admin,
                "{\"licensePlate\":\"TST-%dB\",\"vehicleTypeId\":%d}".formatted(n, vehicleTypeId)));
        long driver = createWorker(admin, "Tài xế " + n, "DRIVER");
        long porterA = createWorker(admin, "Bốc xếp A" + n, "PORTER");
        long porterB = createWorker(admin, "Bốc xếp B" + n, "PORTER");
        send(post("/api/admin/staff"), admin,
                "{\"fullName\":\"Nhân viên %d\",\"email\":\"nv%d@test.local\",\"phone\":\"0904000000\",\"password\":\"%s\"}"
                        .formatted(n, n, PASSWORD))
                .andExpect(status().isCreated());
        return new Fixture(
                admin,
                login("nv%d@test.local".formatted(n), PASSWORD),
                register("khacha%d@test.local".formatted(n)),
                register("khachb%d@test.local".formatted(n)),
                vehicleTypeId, serviceId, vehicleA, vehicleB, driver, porterA, porterB);
    }

    private long createWorker(String admin, String name, String position) throws Exception {
        return createdId(send(post("/api/admin/workers"), admin,
                "{\"fullName\":\"%s\",\"phone\":\"0903000000\",\"position\":\"%s\"}".formatted(name, position)));
    }

    private void setVehicleStatus(Fixture f, long vehicleId, String status) throws Exception {
        send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/admin/vehicles/" + vehicleId),
                f.admin(),
                "{\"licensePlate\":\"TST-M%d\",\"vehicleTypeId\":%d,\"status\":\"%s\"}"
                        .formatted(vehicleId, f.vehicleTypeId(), status))
                .andExpect(status().isOk());
    }

    private void setWorkerStatus(Fixture f, long workerId, String status) throws Exception {
        send(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put("/api/admin/workers/" + workerId),
                f.admin(),
                "{\"fullName\":\"Nhân sự %d\",\"phone\":\"0903000000\",\"position\":\"PORTER\",\"status\":\"%s\"}"
                        .formatted(workerId, status))
                .andExpect(status().isOk());
    }

    private long createOrder(Fixture f, String customer) throws Exception {
        return createdId(send(post("/api/orders"), customer,
                orderJson(f, future(), 12, 3, 0, "Số 12 Trần Phú, Hà Đông", "Tòa CT2 Văn Quán, Hà Đông")));
    }

    private void confirm(Fixture f, long orderId, long finalPrice, long vehicleId, long... workerIds) throws Exception {
        send(post("/api/staff/orders/" + orderId + "/confirm"), f.staff(), confirmJson(finalPrice, vehicleId, workerIds))
                .andExpect(status().isOk());
    }

    private Map<String, String> createVnpayPayment(String customer, long orderId, String type, long expectedAmount)
            throws Exception {
        String body = send(post("/api/orders/" + orderId + "/payments/vnpay"), customer, "{\"type\":\"%s\"}".formatted(type))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.amount").value(expectedAmount))
                .andReturn().getResponse().getContentAsString();
        String url = JsonPath.read(body, "$.data.paymentUrl");
        Map<String, String> sent = queryParams(url);
        org.junit.jupiter.api.Assertions.assertTrue(vnpayClient.verify(sent), "Đường dẫn VNPay phải có chữ ký hợp lệ");
        org.junit.jupiter.api.Assertions.assertEquals(String.valueOf(expectedAmount * 100), sent.get("vnp_Amount"));
        Map<String, String> payment = new HashMap<>();
        payment.put("vnp_TxnRef", sent.get("vnp_TxnRef"));
        payment.put("vnp_Amount", sent.get("vnp_Amount"));
        return payment;
    }

    private Map<String, String> vnpayResult(Map<String, String> payment, String responseCode, String transactionStatus) {
        Map<String, String> params = new HashMap<>(payment);
        params.put("vnp_TmnCode", "TESTCODE");
        params.put("vnp_BankCode", "NCB");
        params.put("vnp_OrderInfo", "Thanh toan don hang");
        params.put("vnp_TransactionNo", "14725836");
        params.put("vnp_ResponseCode", responseCode);
        params.put("vnp_TransactionStatus", transactionStatus);
        params.put("vnp_SecureHash", vnpayClient.sign(params));
        return params;
    }

    private ResultActions vnpayReturn(Map<String, String> params) throws Exception {
        return mockMvc.perform(withParams(get("/api/payments/vnpay/return"), params));
    }

    private MockHttpServletRequestBuilder withParams(MockHttpServletRequestBuilder builder, Map<String, String> params) {
        params.forEach(builder::param);
        return builder;
    }

    private Map<String, String> queryParams(String url) {
        Map<String, String> parsed = new HashMap<>();
        for (String pair : url.substring(url.indexOf('?') + 1).split("&")) {
            String[] parts = pair.split("=", 2);
            parsed.put(parts[0], URLDecoder.decode(parts[1], StandardCharsets.US_ASCII));
        }
        return parsed;
    }

    private ResultActions send(MockHttpServletRequestBuilder builder, String token, String json) throws Exception {
        return sendWith(mockMvc, builder, token, json);
    }

    private ResultActions sendWith(
            MockMvc targetMvc, MockHttpServletRequestBuilder builder, String token, String json) throws Exception {
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        if (json != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(json);
        }
        return targetMvc.perform(builder);
    }

    private long createdId(ResultActions actions) throws Exception {
        String body = actions.andExpect(status().isCreated()).andReturn().getResponse().getContentAsString();
        return ((Number) JsonPath.read(body, "$.data.id")).longValue();
    }

    private String register(String email) throws Exception {
        String body = send(post("/api/auth/register"), null,
                "{\"fullName\":\"Khách thử\",\"email\":\"%s\",\"phone\":\"0901234567\",\"password\":\"%s\"}"
                        .formatted(email, PASSWORD))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.token");
    }

    private String login(String email, String password) throws Exception {
        String body = send(post("/api/auth/login"), null,
                "{\"email\":\"%s\",\"password\":\"%s\"}".formatted(email, password))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return JsonPath.read(body, "$.data.token");
    }

    private String future() {
        return LocalDateTime.now().plusDays(7).withNano(0).format(DateTimeFormatter.ISO_LOCAL_DATE_TIME);
    }

    private String estimateJson(Fixture f, double km, int pickupFloor, int deliveryFloor, boolean withService) {
        return "{\"distanceKm\":%s,\"pickupFloor\":%d,\"deliveryFloor\":%d,\"vehicleTypeId\":%d,\"extraServiceIds\":[%s]}"
                .formatted(km, pickupFloor, deliveryFloor, f.vehicleTypeId(), withService ? f.serviceId() : "");
    }

    private String orderJson(
            Fixture f, String movingTime, double km, int pickupFloor, int deliveryFloor, String pickup, String delivery) {
        return ("{\"pickupAddress\":\"%s\",\"deliveryAddress\":\"%s\",\"movingTime\":\"%s\",\"distanceKm\":%s,"
                + "\"pickupFloor\":%d,\"deliveryFloor\":%d,\"vehicleTypeId\":%d,\"extraServiceIds\":[%d],\"note\":\"Có tủ lạnh\"}")
                .formatted(pickup, delivery, movingTime, km, pickupFloor, deliveryFloor, f.vehicleTypeId(), f.serviceId());
    }

    private String confirmJson(long finalPrice, long vehicleId, long... workerIds) {
        String workers = java.util.Arrays.stream(workerIds)
                .mapToObj(String::valueOf)
                .collect(java.util.stream.Collectors.joining(","));
        return "{\"finalPrice\":%d,\"vehicleId\":%d,\"workerIds\":[%s]}".formatted(finalPrice, vehicleId, workers);
    }

    private String paymentJson(long amount, String method) {
        return "{\"amount\":%d,\"method\":\"%s\",\"note\":\"Ghi nhận thử\"}".formatted(amount, method);
    }
}
