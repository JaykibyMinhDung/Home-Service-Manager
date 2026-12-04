import { DatePipe } from '@angular/common';
import { Component, inject } from '@angular/core';
import { RouterLink } from '@angular/router';
import { apiErrorMessage } from '../../core/api-error';
import { DataTable } from '../../shared/data-table';
import { FilterTabs } from '../../shared/filter-tabs';
import { MoneyPipe } from '../../shared/money.pipe';
import { PageHeader } from '../../shared/page-header';
import { StatusBadge } from '../../shared/status-badge';
import { OrderListState } from './order-list';
import { OrderService } from './order.service';

@Component({
  selector: 'app-my-orders',
  imports: [DatePipe, RouterLink, DataTable, FilterTabs, MoneyPipe, PageHeader, StatusBadge],
  templateUrl: './my-orders.html',
})
export class MyOrders {
  protected readonly list = new OrderListState();

  constructor() {
    inject(OrderService)
      .myOrders()
      .subscribe({
        next: (orders) => {
          this.list.orders.set(orders);
          this.list.loading.set(false);
        },
        error: (error: unknown) => {
          this.list.error.set(apiErrorMessage(error));
          this.list.loading.set(false);
        },
      });
  }
}
