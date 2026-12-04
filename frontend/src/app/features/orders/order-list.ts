import { computed, signal } from '@angular/core';
import { ORDER_STATUSES, Order, orderCode } from '../../core/models';
import { FilterTab } from '../../shared/filter-tabs';
import { badgeLabel } from '../../shared/status-badge';

export const ALL_ORDERS = 'ALL';

/** Trạng thái của một danh sách đơn có lọc theo trạng thái, dùng chung cho màn của khách và của nhân viên. */
export class OrderListState {
  readonly orders = signal<Order[]>([]);
  readonly loading = signal(true);
  readonly error = signal('');
  readonly filter = signal(ALL_ORDERS);

  readonly tabs = computed<FilterTab[]>(() => {
    const orders = this.orders();
    return [
      { value: ALL_ORDERS, label: 'Tất cả', count: orders.length },
      ...ORDER_STATUSES.map((status) => ({
        value: status,
        label: badgeLabel('order', status),
        count: orders.filter((order) => order.status === status).length,
      })),
    ];
  });

  readonly visible = computed(() => {
    const filter = this.filter();
    return filter === ALL_ORDERS ? this.orders() : this.orders().filter((order) => order.status === filter);
  });

  readonly code = orderCode;
}
