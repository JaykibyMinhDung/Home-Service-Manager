package com.movingservice.order;

import com.movingservice.common.ApiResponse;
import com.movingservice.order.OrderResponses.OrderDetail;
import com.movingservice.order.OrderResponses.PriceEstimate;
import com.movingservice.order.OrderResponses.VnpayLink;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class CustomerOrderController {

    private final OrderService orderService;
    private final PaymentService paymentService;

    @PostMapping("/estimate")
    public ApiResponse<PriceEstimate> estimate(@Valid @RequestBody OrderRequests.Estimate request) {
        return ApiResponse.ok(orderService.estimate(request));
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<OrderDetail> create(
            @Valid @RequestBody OrderRequests.Create request, Authentication authentication) {
        return ApiResponse.created(orderService.create(authentication.getName(), request));
    }

    @GetMapping("/my")
    public ApiResponse<List<OrderDetail>> myOrders(
            @RequestParam(required = false) Order.Status status, Authentication authentication) {
        return ApiResponse.ok(orderService.listForCustomer(authentication.getName(), status));
    }

    @GetMapping("/{id}")
    public ApiResponse<OrderDetail> detail(@PathVariable Long id, Authentication authentication) {
        return ApiResponse.ok(orderService.getForCustomer(authentication.getName(), id));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<OrderDetail> cancel(
            @PathVariable Long id, @Valid @RequestBody OrderRequests.Cancel request, Authentication authentication) {
        return ApiResponse.ok(orderService.cancelByCustomer(authentication.getName(), id, request.reason()));
    }

    @PostMapping("/{id}/payments/vnpay")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<VnpayLink> payWithVnpay(
            @PathVariable Long id,
            @Valid @RequestBody OrderRequests.VnpayPayment request,
            Authentication authentication,
            HttpServletRequest httpRequest) {
        return ApiResponse.created(paymentService.createVnpayLink(
                authentication.getName(), id, request.type(), clientIp(httpRequest)));
    }

    private static String clientIp(HttpServletRequest request) {
        String forwarded = request.getHeader("X-Forwarded-For");
        if (forwarded != null && !forwarded.isBlank()) {
            return forwarded;
        }
        String realIp = request.getHeader("X-Real-IP");
        if (realIp != null && !realIp.isBlank()) {
            return realIp;
        }
        return request.getRemoteAddr();
    }
}
