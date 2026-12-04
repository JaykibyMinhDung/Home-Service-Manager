package com.movingservice.order;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderRepository extends JpaRepository<Order, Long> {

    List<Order> findAllByOrderByCreatedAtDescIdDesc();

    List<Order> findByStatusOrderByCreatedAtDescIdDesc(Order.Status status);

    List<Order> findByCustomerIdOrderByCreatedAtDescIdDesc(Long customerId);

    List<Order> findByCustomerIdAndStatusOrderByCreatedAtDescIdDesc(Long customerId, Order.Status status);
}
