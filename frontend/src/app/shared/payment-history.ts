import { DatePipe } from '@angular/common';
import { Component, input, output } from '@angular/core';
import { Order, PAYMENT_METHOD_LABELS, Payment } from '../core/models';
import { MoneyPipe } from './money.pipe';
import { StatusBadge } from './status-badge';

@Component({
  selector: 'app-payment-history',
  imports: [DatePipe, MoneyPipe, StatusBadge],
  template: `
    @let item = order();
    @if (item.finalPrice === null) {
      <p class="text-secondary mb-0">Thanh toán được sau khi đơn được xác nhận và có giá chốt.</p>
    } @else {
      <div class="payment-history">
        @for (payment of item.payments; track payment.id) {
          <div class="payment-row">
            <div>
              {{ methods[payment.method] }}
              <div class="payment-sub">{{ payment.paidAt ?? payment.createdAt | date: 'dd/MM/yyyy HH:mm' }}</div>
              @if (payment.recordedBy) {
                <div class="payment-sub">{{ payment.recordedBy }} ghi nhận</div>
              }
            </div>
            <div class="payment-side">
              <span class="payment-amount">{{ payment.amount | money }}</span>
              <app-status-badge kind="transaction" [value]="payment.status" />
              @if (deletable() && payment.method !== 'VNPAY') {
                <button type="button" class="btn btn-sm btn-outline-danger" (click)="deleteRequested.emit(payment)">
                  Xóa
                </button>
              }
            </div>
          </div>
        } @empty {
          <p class="text-secondary">Chưa có lần thanh toán nào.</p>
        }
        <div class="price-summary">
          <div class="price-line"><span>Giá chốt</span><span>{{ item.finalPrice | money }}</span></div>
          <div class="price-line"><span>Đã trả</span><span>{{ item.paidAmount | money }}</span></div>
          <div class="price-total">
            <span>Còn lại</span><span class="amount">{{ item.remainingAmount | money }}</span>
          </div>
        </div>
      </div>
    }
  `,
})
export class PaymentHistory {
  readonly order = input.required<Order>();
  readonly deletable = input(false);
  readonly deleteRequested = output<Payment>();

  protected readonly methods = PAYMENT_METHOD_LABELS;
}
