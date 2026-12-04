import { Component, computed, inject, signal } from '@angular/core';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { ActivatedRoute, RouterLink } from '@angular/router';
import { Observable, forkJoin } from 'rxjs';
import { apiErrorMessage } from '../../core/api-error';
import { Order, POSITION_LABELS, Payment, PaymentMethod, Vehicle, Worker, orderCode } from '../../core/models';
import { CheckItem, CheckList } from '../../shared/check-list';
import { CrewInfo } from '../../shared/crew-info';
import { Dialog } from '../../shared/dialog';
import { FormField } from '../../shared/form-field';
import { MoneyPipe } from '../../shared/money.pipe';
import { OrderInfo } from '../../shared/order-info';
import { OrderSteps } from '../../shared/order-steps';
import { PageHeader } from '../../shared/page-header';
import { PaymentHistory } from '../../shared/payment-history';
import { PriceSummary } from '../../shared/price-summary';
import { SectionCard } from '../../shared/section-card';
import { StatusBadge } from '../../shared/status-badge';
import { OrderService } from './order.service';

@Component({
  selector: 'app-staff-order-detail',
  imports: [
    ReactiveFormsModule,
    RouterLink,
    CheckList,
    CrewInfo,
    Dialog,
    FormField,
    MoneyPipe,
    OrderInfo,
    OrderSteps,
    PageHeader,
    PaymentHistory,
    PriceSummary,
    SectionCard,
    StatusBadge,
  ],
  templateUrl: './staff-order-detail.html',
})
export class StaffOrderDetail {
  private readonly orders = inject(OrderService);
  private readonly fb = inject(FormBuilder);
  private readonly id = Number(inject(ActivatedRoute).snapshot.paramMap.get('id'));

  protected readonly order = signal<Order | null>(null);
  protected readonly vehicles = signal<Vehicle[]>([]);
  protected readonly workers = signal<Worker[]>([]);
  protected readonly selectedWorkers = signal<number[]>([]);
  protected readonly pageError = signal('');
  protected readonly actionError = signal('');
  protected readonly paymentError = signal('');
  protected readonly dialogError = signal('');
  protected readonly busy = signal(false);
  protected readonly cancelOpen = signal(false);
  protected readonly deletingPayment = signal<Payment | null>(null);

  protected readonly code = orderCode(this.id);
  protected readonly heading = `Đơn ${this.code}`;

  protected readonly workerItems = computed<CheckItem[]>(() =>
    this.workers().map((worker) => ({
      value: worker.id,
      label: worker.fullName,
      note: POSITION_LABELS[worker.position],
    })),
  );

  protected readonly confirmForm = this.fb.group({
    finalPrice: [null as number | null, [Validators.required, Validators.min(1)]],
    vehicleId: [null as number | null, Validators.required],
  });

  protected readonly paymentForm = this.fb.group({
    amount: [null as number | null, [Validators.required, Validators.min(1)]],
    method: ['CASH' as PaymentMethod, Validators.required],
    note: ['', Validators.maxLength(255)],
  });

  protected readonly cancelForm = this.fb.group({
    reason: ['', [Validators.required, Validators.maxLength(500)]],
  });

  constructor() {
    this.orders.staffOrder(this.id).subscribe({
      next: (order) => this.show(order),
      error: (error: unknown) => this.pageError.set(apiErrorMessage(error)),
    });
  }

  protected confirm(): void {
    if (this.confirmForm.invalid) {
      this.confirmForm.markAllAsTouched();
      return;
    }
    if (this.selectedWorkers().length === 0) {
      this.actionError.set('Chọn ít nhất một nhân sự.');
      return;
    }
    const { finalPrice, vehicleId } = this.confirmForm.getRawValue();
    this.run(
      this.orders.confirm(this.id, {
        finalPrice: finalPrice ?? 0,
        vehicleId: vehicleId ?? 0,
        workerIds: this.selectedWorkers(),
      }),
    );
  }

  protected start(): void {
    this.run(this.orders.start(this.id));
  }

  protected complete(): void {
    this.run(this.orders.complete(this.id));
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
    this.orders.cancelByStaff(this.id, this.cancelForm.getRawValue().reason ?? '').subscribe({
      next: (order) => {
        this.busy.set(false);
        this.cancelOpen.set(false);
        this.show(order);
      },
      error: (error: unknown) => {
        this.dialogError.set(apiErrorMessage(error));
        this.busy.set(false);
      },
    });
  }

  protected recordPayment(): void {
    if (this.paymentForm.invalid) {
      this.paymentForm.markAllAsTouched();
      return;
    }
    const { amount, method, note } = this.paymentForm.getRawValue();
    this.busy.set(true);
    this.paymentError.set('');
    this.orders
      .recordPayment(this.id, { amount: amount ?? 0, method: method ?? 'CASH', note: note ?? '' })
      .subscribe({
        next: (order) => {
          this.busy.set(false);
          this.show(order);
        },
        error: (error: unknown) => {
          this.paymentError.set(apiErrorMessage(error));
          this.busy.set(false);
        },
      });
  }

  protected askDeletePayment(payment: Payment): void {
    this.dialogError.set('');
    this.deletingPayment.set(payment);
  }

  protected deletePayment(): void {
    const payment = this.deletingPayment();
    if (!payment) {
      return;
    }
    this.busy.set(true);
    this.dialogError.set('');
    this.orders.deletePayment(this.id, payment.id).subscribe({
      next: () => {
        this.deletingPayment.set(null);
        this.run(this.orders.staffOrder(this.id));
      },
      error: (error: unknown) => {
        this.dialogError.set(apiErrorMessage(error));
        this.busy.set(false);
      },
    });
  }

  private run(action: Observable<Order>): void {
    this.busy.set(true);
    this.actionError.set('');
    action.subscribe({
      next: (order) => {
        this.busy.set(false);
        this.show(order);
      },
      error: (error: unknown) => {
        this.actionError.set(apiErrorMessage(error));
        this.busy.set(false);
      },
    });
  }

  private show(order: Order): void {
    this.order.set(order);
    this.paymentForm.reset({ amount: order.remainingAmount, method: 'CASH', note: '' });
    if (order.status === 'PENDING') {
      this.confirmForm.reset({ finalPrice: order.estimatedPrice, vehicleId: null });
      this.selectedWorkers.set([]);
      forkJoin({
        vehicles: this.orders.availableVehicles(order.vehicleType.id),
        workers: this.orders.availableWorkers(),
      }).subscribe({
        next: ({ vehicles, workers }) => {
          this.vehicles.set(vehicles);
          this.workers.set(workers);
        },
        error: (error: unknown) => this.actionError.set(apiErrorMessage(error)),
      });
    }
  }
}
