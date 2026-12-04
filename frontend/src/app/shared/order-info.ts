import { DatePipe } from '@angular/common';
import { Component, input } from '@angular/core';
import { Order } from '../core/models';

@Component({
  selector: 'app-order-info',
  imports: [DatePipe],
  template: `
    @let item = order();
    <dl class="info-list">
      @if (showCustomer()) {
        <dt>Khách hàng</dt>
        <dd>{{ item.customer.fullName }} · {{ item.customer.phone }}</dd>
      }
      <dt>Nơi đi</dt>
      <dd>
        {{ item.pickupAddress }}
        <div class="info-sub">Tầng {{ item.pickupFloor }}</div>
      </dd>
      <dt>Nơi đến</dt>
      <dd>
        {{ item.deliveryAddress }}
        <div class="info-sub">Tầng {{ item.deliveryFloor }}</div>
      </dd>
      <dt>Thời gian chuyển</dt>
      <dd>{{ item.movingTime | date: 'HH:mm' }} ngày {{ item.movingTime | date: 'dd/MM/yyyy' }}</dd>
      <dt>Quãng đường</dt>
      <dd>{{ item.distanceKm.toLocaleString('vi-VN') }} km</dd>
      <dt>Loại xe</dt>
      <dd>{{ item.vehicleType.name }}</dd>
      <dt>Dịch vụ kèm theo</dt>
      <dd>{{ serviceNames() }}</dd>
      <dt>Ghi chú</dt>
      <dd>{{ item.note || 'Không có' }}</dd>
      @if (item.cancelReason) {
        <dt>Lý do hủy</dt>
        <dd>{{ item.cancelReason }}</dd>
      }
    </dl>
  `,
})
export class OrderInfo {
  readonly order = input.required<Order>();
  readonly showCustomer = input(false);

  protected serviceNames(): string {
    const names = this.order().extraServices.map((service) => service.name);
    return names.length ? names.join(', ') : 'Không có';
  }
}
