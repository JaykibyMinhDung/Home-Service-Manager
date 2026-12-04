package com.movingservice.order;

import com.movingservice.common.ApiResponse;
import com.movingservice.order.OrderResponses.OrderDetail;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/staff/orders")
@RequiredArgsConstructor
public class StaffOrderController {

    private final OrderService orderService;
    private final PaymentService paymentService;

    @GetMapping
    public ApiResponse<List<OrderDetail>> list(@RequestParam(required = false) Order.Status status) {
        return ApiResponse.ok(orderService.listForStaff(status));
    }

    @GetMapping("/{id}")
    public ApiResponse<OrderDetail> detail(@PathVariable Long id) {
        return ApiResponse.ok(orderService.getForStaff(id));
    }

    @PostMapping("/{id}/confirm")
    public ApiResponse<OrderDetail> confirm(@PathVariable Long id, @Valid @RequestBody OrderRequests.Confirm request) {
        return ApiResponse.ok(orderService.confirm(id, request));
    }

    @PostMapping("/{id}/start")
    public ApiResponse<OrderDetail> start(@PathVariable Long id) {
        return ApiResponse.ok(orderService.start(id));
    }

    @PostMapping("/{id}/complete")
    public ApiResponse<OrderDetail> complete(@PathVariable Long id) {
        return ApiResponse.ok(orderService.complete(id));
    }

    @PostMapping("/{id}/cancel")
    public ApiResponse<OrderDetail> cancel(@PathVariable Long id, @Valid @RequestBody OrderRequests.Cancel request) {
        return ApiResponse.ok(orderService.cancelByStaff(id, request.reason()));
    }

    @PostMapping("/{id}/payments")
    @ResponseStatus(HttpStatus.CREATED)
    public ApiResponse<OrderDetail> recordPayment(
            @PathVariable Long id,
            @Valid @RequestBody OrderRequests.RecordPayment request,
            Authentication authentication) {
        return ApiResponse.created(paymentService.record(id, authentication.getName(), request));
    }

    @DeleteMapping("/{id}/payments/{paymentId}")
    public ApiResponse<OrderDetail> deletePayment(@PathVariable Long id, @PathVariable Long paymentId) {
        return ApiResponse.ok(paymentService.delete(id, paymentId));
    }
}
