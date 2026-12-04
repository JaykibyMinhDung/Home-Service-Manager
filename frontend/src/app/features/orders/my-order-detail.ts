import { Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { apiErrorMessage } from '../../core/api-error';
import { Order, orderCode } from '../../core/models';
import { CheckItem, CheckList } from '../../shared/check-list';
import { CrewInfo } from '../../shared/crew-info';
import { Dialog } from '../../shared/dialog';
import { FormField } from '../../shared/form-field';
import { OrderInfo } from '../../shared/order-info';
import { OrderSteps } from '../../shared/order-steps';
import { PageHeader } from '../../shared/page-header';
import { PaymentHistory } from '../../shared/payment-history';
import { PriceSummary } from '../../shared/price-summary';
import { SectionCard } from '../../shared/section-card';
import { StatusBadge } from '../../shared/status-badge';
import { OrderService, VnpayPaymentType } from './order.service';

@Component({
  selector: 'app-my-order-detail',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    CheckList,
    CrewInfo,
    Dialog,
    FormField,
    OrderInfo,
    OrderSteps,
    PageHeader,
    PaymentHistory,
    PriceSummary,
    SectionCard,
    StatusBadge,
  ],
  templateUrl: './my-order-detail.html',
})
export class MyOrderDetail {
  private readonly orders = inject(OrderService);
  private readonly id = Number(inject(ActivatedRoute).snapshot.paramMap.get('id'));

  protected readonly order = signal<Order | null>(null);
  protected readonly pageError = signal('');
  protected readonly dialogError = signal('');
  protected readonly busy = signal(false);
  protected readonly cancelOpen = signal(false);
  protected readonly payOpen = signal(false);
  protected readonly payChoice = signal<VnpayPaymentType[]>([]);

  protected readonly cancelForm = inject(FormBuilder).group({
    reason: ['', [Validators.required, Validators.maxLength(500)]],
  });

  protected readonly code = orderCode(this.id);
  protected readonly heading = `Đơn ${this.code}`;

  protected readonly canPay = computed(() => {
    const order = this.order();
    return !!order && order.finalPrice !== null && (order.remainingAmount ?? 0) > 0 && order.status !== 'CANCELLED';
  });

  protected readonly payItems = computed<CheckItem<VnpayPaymentType>[]>(() => {
    const order = this.order();
    if (!order) {
      return [];
    }
    const items: CheckItem<VnpayPaymentType>[] = [];
    if (order.depositAmount !== null) {
      items.push({ value: 'DEPOSIT', label: 'Đặt cọc', note: money(order.depositAmount) });
    }
    items.push({ value: 'FULL', label: 'Trả đủ số còn lại', note: money(order.remainingAmount ?? 0) });
    return items;
  });

  constructor() {
    this.orders.myOrder(this.id).subscribe({
      next: (order) => this.order.set(order),
      error: (error: unknown) => this.pageError.set(apiErrorMessage(error)),
    });
  }

  protected openCancel(): void {
    this.cancelForm.reset({ reason: '' });
    this.dialogError.set('');
    this.cancelOpen.set(true);
  }

  protected cancel(): void {
    if (this.cancelForm.invalid) {
      this.cancelForm.markAllAsTouched();
      return;
    }
    this.busy.set(true);
    this.dialogError.set('');
    this.orders.cancelMine(this.id, this.cancelForm.getRawValue().reason ?? '').subscribe({
      next: (order) => {
        this.order.set(order);
        this.busy.set(false);
        this.cancelOpen.set(false);
      },
      error: (error: unknown) => {
        this.dialogError.set(apiErrorMessage(error));
        this.busy.set(false);
      },
    });
  }

  protected openPay(): void {
    this.payChoice.set([this.payItems()[0].value]);
    this.dialogError.set('');
    this.payOpen.set(true);
  }

  protected pay(): void {
    const type = this.payChoice()[0];
    if (!type) {
      return;
    }
    this.busy.set(true);
    this.dialogError.set('');
    this.orders.payWithVnpay(this.id, type).subscribe({
      next: (link) => window.location.assign(link.paymentUrl),
      error: (error: unknown) => {
        this.dialogError.set(apiErrorMessage(error));
        this.busy.set(false);
      },
    });
  }
}

function money(amount: number): string {
  return `${amount.toLocaleString('vi-VN')}đ`;
}
