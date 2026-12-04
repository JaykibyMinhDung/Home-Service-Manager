import { Component, inject, signal } from '@angular/core';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { apiErrorMessage } from '../../core/api-error';
import { PaymentResult as PaymentResultData, orderCode } from '../../core/models';
import { MoneyPipe } from '../../shared/money.pipe';
import { OrderService } from './order.service';

@Component({
  selector: 'app-payment-result',
  imports: [RouterLink, MoneyPipe],
  templateUrl: './payment-result.html',
})
export class PaymentResult {
  protected readonly result = signal<PaymentResultData | null>(null);
  protected readonly error = signal('');
  protected readonly loading = signal(true);
  protected readonly transactionNo: string;
  protected readonly code = orderCode;

  constructor() {
    const query = inject(ActivatedRoute).snapshot.queryParamMap;
    const params: Record<string, string> = {};
    for (const key of query.keys) {
      params[key] = query.get(key) ?? '';
    }
    this.transactionNo = params['vnp_TransactionNo'] ?? '';

    if (!params['vnp_TxnRef']) {
      this.error.set('Trang này chỉ mở được khi quay về từ cổng thanh toán VNPay.');
      this.loading.set(false);
      return;
    }
    inject(OrderService)
      .vnpayReturn(params)
      .subscribe({
        next: (result) => {
          this.result.set(result);
          this.loading.set(false);
        },
        error: (error: unknown) => {
          this.error.set(apiErrorMessage(error));
          this.loading.set(false);
        },
      });
  }
}
