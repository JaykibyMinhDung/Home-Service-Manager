package com.movingservice.order;

import com.movingservice.catalog.CatalogService;
import com.movingservice.catalog.ExtraService;
import com.movingservice.catalog.ExtraServiceResponse;
import com.movingservice.catalog.VehicleType;
import com.movingservice.catalog.VehicleTypeResponse;
import com.movingservice.common.ApiException;
import com.movingservice.fleet.FleetService;
import com.movingservice.fleet.Vehicle;
import com.movingservice.fleet.VehicleResponse;
import com.movingservice.fleet.Worker;
import com.movingservice.fleet.WorkerResponse;
import com.movingservice.order.OrderResponses.OrderDetail;
import com.movingservice.order.OrderResponses.PaymentItem;
import com.movingservice.order.OrderResponses.PriceEstimate;
import com.movingservice.user.User;
import com.movingservice.user.UserResponse;
import com.movingservice.user.UserService;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class OrderService {

    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final CatalogService catalogService;
    private final FleetService fleetService;
    private final UserService userService;
    private final BigDecimal floorFee;
    private final BigDecimal depositPercent;

    public OrderService(
            OrderRepository orderRepository,
            PaymentRepository paymentRepository,
            CatalogService catalogService,
            FleetService fleetService,
            UserService userService,
            @Value("${app.pricing.floor-fee}") BigDecimal floorFee,
            @Value("${app.payment.deposit-percent}") BigDecimal depositPercent) {
        this.orderRepository = orderRepository;
        this.paymentRepository = paymentRepository;
        this.catalogService = catalogService;
        this.fleetService = fleetService;
        this.userService = userService;
        this.floorFee = floorFee;
        this.depositPercent = depositPercent;
    }

    @Transactional(readOnly = true)
    public PriceEstimate estimate(OrderRequests.Estimate request) {
        return price(request, activeVehicleType(request.vehicleTypeId()), activeExtraServices(request.extraServiceIds()));
    }

    @Transactional
    public OrderDetail create(String email, OrderRequests.Create request) {
        VehicleType vehicleType = activeVehicleType(request.vehicleTypeId());
        Set<ExtraService> extraServices = activeExtraServices(request.extraServiceIds());
        String note = request.note() == null ? "" : request.note().trim();

        Order order = new Order();
        order.setCustomer(userService.getByEmail(email));
        order.setPickupAddress(request.pickupAddress().trim());
        order.setDeliveryAddress(request.deliveryAddress().trim());
        order.setMovingTime(request.movingTime());
        order.setDistanceKm(request.distanceKm());
        order.setPickupFloor(request.pickupFloor());
        order.setDeliveryFloor(request.deliveryFloor());
        order.setVehicleType(vehicleType);
        order.setExtraServices(extraServices);
        order.setNote(note.isEmpty() ? null : note);
        order.setEstimatedPrice(price(request.toEstimate(), vehicleType, extraServices).total());
        return toDetail(orderRepository.save(order));
    }

    @Transactional(readOnly = true)
    public List<OrderDetail> listForCustomer(String email, Order.Status status) {
        Long customerId = userService.getByEmail(email).getId();
        List<Order> orders = status == null
                ? orderRepository.findByCustomerIdOrderByCreatedAtDescIdDesc(customerId)
                : orderRepository.findByCustomerIdAndStatusOrderByCreatedAtDescIdDesc(customerId, status);
        return orders.stream().map(this::toDetail).toList();
    }

    @Transactional(readOnly = true)
    public OrderDetail getForCustomer(String email, Long id) {
        return toDetail(ownedOrder(email, id));
    }

    @Transactional
    public OrderDetail cancelByCustomer(String email, Long id, String reason) {
        Order order = ownedOrder(email, id);
        if (order.getStatus() != Order.Status.PENDING) {
            throw ApiException.conflict("Chỉ hủy được đơn đang chờ xác nhận. Hãy liên hệ nhân viên để hủy đơn này.");
        }
        cancel(order, reason);
        return toDetail(order);
    }

    @Transactional(readOnly = true)
    public List<OrderDetail> listForStaff(Order.Status status) {
        List<Order> orders = status == null
                ? orderRepository.findAllByOrderByCreatedAtDescIdDesc()
                : orderRepository.findByStatusOrderByCreatedAtDescIdDesc(status);
        return orders.stream().map(this::toDetail).toList();
    }

    @Transactional(readOnly = true)
    public OrderDetail getForStaff(Long id) {
        return toDetail(getOrder(id));
    }

    @Transactional
    public OrderDetail confirm(Long id, OrderRequests.Confirm request) {
        Order order = getOrder(id);
        requireStatus(order, Order.Status.PENDING, "Chỉ xác nhận được đơn đang chờ xác nhận");
        if (request.finalPrice().stripTrailingZeros().scale() > 0) {
            throw ApiException.badRequest("Giá chốt phải là số nguyên");
        }
        order.setVehicle(fleetService.getAvailableVehicle(request.vehicleId()));
        order.setWorkers(new LinkedHashSet<>(fleetService.getAvailableWorkers(request.workerIds())));
        order.setFinalPrice(request.finalPrice());
        order.setStatus(Order.Status.CONFIRMED);
        return toDetail(order);
    }

    @Transactional
    public OrderDetail start(Long id) {
        Order order = getOrder(id);
        requireStatus(order, Order.Status.CONFIRMED, "Chỉ bắt đầu được đơn đã xác nhận");
        fleetService.markBusy(order.getVehicle(), order.getWorkers());
        order.setStatus(Order.Status.IN_PROGRESS);
        return toDetail(order);
    }

    @Transactional
    public OrderDetail complete(Long id) {
        Order order = getOrder(id);
        requireStatus(order, Order.Status.IN_PROGRESS, "Chỉ hoàn thành được đơn đang thực hiện");
        fleetService.markAvailable(order.getVehicle(), order.getWorkers());
        order.setStatus(Order.Status.COMPLETED);
        return toDetail(order);
    }

    @Transactional
    public OrderDetail cancelByStaff(Long id, String reason) {
        Order order = getOrder(id);
        if (order.getStatus() != Order.Status.PENDING && order.getStatus() != Order.Status.CONFIRMED) {
            throw ApiException.conflict("Chỉ hủy được đơn chưa bắt đầu thực hiện");
        }
        cancel(order, reason);
        return toDetail(order);
    }

    Order getOrder(Long id) {
        return orderRepository.findById(id).orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn"));
    }

    Order ownedOrder(String email, Long id) {
        User customer = userService.getByEmail(email);
        return orderRepository.findById(id)
                .filter(order -> order.getCustomer().getId().equals(customer.getId()))
                .orElseThrow(() -> ApiException.notFound("Không tìm thấy đơn"));
    }

    BigDecimal paidAmount(List<Payment> payments) {
        return payments.stream()
                .filter(payment -> payment.getStatus() == Payment.Status.SUCCESS)
                .map(Payment::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    BigDecimal depositAmount(Order order) {
        return order.getFinalPrice().multiply(depositPercent).divide(BigDecimal.valueOf(100), 0, RoundingMode.HALF_UP);
    }

    OrderDetail toDetail(Order order) {
        List<Payment> payments = paymentRepository.findByOrderIdOrderByCreatedAtDescIdDesc(order.getId());
        BigDecimal paid = paidAmount(payments);
        BigDecimal remaining = order.getFinalPrice() == null ? null : order.getFinalPrice().subtract(paid);
        boolean canDeposit = order.getFinalPrice() != null
                && paid.signum() == 0
                && order.getStatus() != Order.Status.PENDING
                && order.getStatus() != Order.Status.CANCELLED;
        return new OrderDetail(
                order.getId(),
                UserResponse.from(order.getCustomer()),
                order.getPickupAddress(),
                order.getDeliveryAddress(),
                order.getMovingTime(),
                order.getDistanceKm(),
                order.getPickupFloor(),
                order.getDeliveryFloor(),
                VehicleTypeResponse.from(order.getVehicleType()),
                order.getExtraServices().stream()
                        .sorted(Comparator.comparing(ExtraService::getId))
                        .map(ExtraServiceResponse::from)
                        .toList(),
                order.getNote(),
                order.getEstimatedPrice(),
                order.getFinalPrice(),
                order.getStatus(),
                order.getPaymentStatus(),
                paid,
                remaining,
                canDeposit ? depositAmount(order) : null,
                payments.stream().map(PaymentItem::from).toList(),
                order.getVehicle() == null ? null : VehicleResponse.from(order.getVehicle()),
                order.getWorkers().stream()
                        .sorted(Comparator.comparing(Worker::getId))
                        .map(WorkerResponse::from)
                        .toList(),
                order.getCancelReason(),
                order.getCreatedAt());
    }

    private void cancel(Order order, String reason) {
        order.setStatus(Order.Status.CANCELLED);
        order.setCancelReason(reason.trim());
    }

    private void requireStatus(Order order, Order.Status expected, String message) {
        if (order.getStatus() != expected) {
            throw ApiException.conflict(message);
        }
    }

    private VehicleType activeVehicleType(Long id) {
        return catalogService.findVehicleType(id)
                .filter(VehicleType::isActive)
                .orElseThrow(() -> ApiException.badRequest("Loại xe không tồn tại hoặc đã ngừng cung cấp"));
    }

    private Set<ExtraService> activeExtraServices(List<Long> ids) {
        Set<ExtraService> services = new LinkedHashSet<>();
        if (ids == null) {
            return services;
        }
        for (Long id : new LinkedHashSet<>(ids)) {
            ExtraService service;
            try {
                service = catalogService.getExtraService(id);
            } catch (ApiException e) {
                throw ApiException.badRequest("Dịch vụ kèm theo không tồn tại");
            }
            if (!service.isActive()) {
                throw ApiException.badRequest("Dịch vụ " + service.getName() + " đã ngừng cung cấp");
            }
            services.add(service);
        }
        return services;
    }

    private PriceEstimate price(OrderRequests.Estimate request, VehicleType vehicleType, Set<ExtraService> extraServices) {
        BigDecimal distanceFee = vehicleType.getPricePerKm()
                .multiply(BigDecimal.valueOf(request.distanceKm()))
                .setScale(0, RoundingMode.HALF_UP);
        BigDecimal floors = floorFee.multiply(BigDecimal.valueOf(request.pickupFloor() + request.deliveryFloor()));
        BigDecimal servicesFee = extraServices.stream()
                .map(ExtraService::getPrice)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal total = vehicleType.getBasePrice().add(distanceFee).add(floors).add(servicesFee);
        return new PriceEstimate(vehicleType.getBasePrice(), distanceFee, floors, servicesFee, total);
    }
}
