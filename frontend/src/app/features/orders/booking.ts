import { Component, computed, effect, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { FormBuilder, ReactiveFormsModule, Validators } from '@angular/forms';
import { Router } from '@angular/router';
import { Subject, catchError, debounceTime, of, switchMap } from 'rxjs';
import { apiErrorMessage } from '../../core/api-error';
import { CatalogService } from '../../core/catalog.service';
import { ExtraService, PriceEstimate, VehicleType } from '../../core/models';
import { CheckItem, CheckList } from '../../shared/check-list';
import { FormField } from '../../shared/form-field';
import { PageHeader } from '../../shared/page-header';
import { PriceLine, PriceSummary } from '../../shared/price-summary';
import { SectionCard } from '../../shared/section-card';
import { EstimateInput, OrderService } from './order.service';

@Component({
  selector: 'app-booking',
  imports: [ReactiveFormsModule, CheckList, FormField, PageHeader, PriceSummary, SectionCard],
  templateUrl: './booking.html',
})
export class Booking {
  private readonly orders = inject(OrderService);
  private readonly catalog = inject(CatalogService);
  private readonly router = inject(Router);
  private readonly fb = inject(FormBuilder);

  protected readonly vehicleTypes = signal<VehicleType[]>([]);
  protected readonly extraServices = signal<ExtraService[]>([]);
  protected readonly selectedServices = signal<number[]>([]);
  protected readonly estimate = signal<PriceEstimate | null>(null);
  protected readonly pageError = signal('');
  protected readonly submitting = signal(false);
  protected readonly minMovingTime = localDateTimeValue(new Date());

  protected readonly form = this.fb.group({
    pickupAddress: ['', [Validators.required, Validators.maxLength(255)]],
    pickupFloor: [0 as number | null, [Validators.required, Validators.min(0)]],
    deliveryAddress: ['', [Validators.required, Validators.maxLength(255)]],
    deliveryFloor: [0 as number | null, [Validators.required, Validators.min(0)]],
    movingTime: ['', Validators.required],
    distanceKm: [null as number | null, [Validators.required, Validators.min(0.1)]],
    vehicleTypeId: [null as number | null, Validators.required],
    note: ['', Validators.maxLength(1000)],
  });

  protected readonly serviceItems = computed<CheckItem[]>(() =>
    this.extraServices().map((service) => ({
      value: service.id,
      label: service.name,
      note: `${service.price.toLocaleString('vi-VN')}đ`,
    })),
  );

  protected readonly priceLines = computed<PriceLine[]>(() => {
    const estimate = this.estimate();
    return [
      { label: 'Giá mở cửa', amount: estimate?.basePrice ?? null },
      { label: 'Quãng đường', amount: estimate?.distanceFee ?? null },
      { label: 'Phụ phí tầng', amount: estimate?.floorFee ?? null },
      { label: 'Dịch vụ kèm theo', amount: estimate?.servicesFee ?? null },
    ];
  });

  private readonly estimateRequests = new Subject<EstimateInput | null>();

  constructor() {
    this.catalog.vehicleTypes().subscribe({
      next: (items) => this.vehicleTypes.set(items),
      error: (error: unknown) => this.pageError.set(apiErrorMessage(error)),
    });
    this.catalog.extraServices().subscribe({
      next: (items) => this.extraServices.set(items),
      error: (error: unknown) => this.pageError.set(apiErrorMessage(error)),
    });

    this.estimateRequests
      .pipe(
        debounceTime(250),
        switchMap((input) =>
          input ? this.orders.estimate(input).pipe(catchError(() => of(null))) : of(null),
        ),
        takeUntilDestroyed(),
      )
      .subscribe((estimate) => this.estimate.set(estimate));

    this.form.valueChanges.pipe(takeUntilDestroyed()).subscribe(() => this.requestEstimate());
    effect(() => {
      this.selectedServices();
      this.requestEstimate();
    });
  }

  protected vehicleTypeLabel(type: VehicleType): string {
    return `${type.name} · ${type.basePrice.toLocaleString('vi-VN')}đ mở cửa · ${type.pricePerKm.toLocaleString('vi-VN')}đ mỗi km`;
  }

  protected submit(): void {
    const input = this.estimateInput();
    if (this.form.invalid || !input) {
      this.form.markAllAsTouched();
      return;
    }
    const value = this.form.getRawValue();
    this.submitting.set(true);
    this.pageError.set('');
    this.orders
      .create({
        ...input,
        pickupAddress: value.pickupAddress ?? '',
        deliveryAddress: value.deliveryAddress ?? '',
        movingTime: value.movingTime ?? '',
        note: value.note ?? '',
      })
      .subscribe({
        next: (order) => this.router.navigate(['/my-orders', order.id]),
        error: (error: unknown) => {
          this.pageError.set(apiErrorMessage(error));
          this.submitting.set(false);
        },
      });
  }

  private requestEstimate(): void {
    this.estimateRequests.next(this.estimateInput());
  }

  private estimateInput(): EstimateInput | null {
    const { distanceKm, pickupFloor, deliveryFloor, vehicleTypeId } = this.form.getRawValue();
    if (
      distanceKm == null || distanceKm <= 0 ||
      pickupFloor == null || pickupFloor < 0 ||
      deliveryFloor == null || deliveryFloor < 0 ||
      vehicleTypeId == null
    ) {
      return null;
    }
    return { distanceKm, pickupFloor, deliveryFloor, vehicleTypeId, extraServiceIds: this.selectedServices() };
  }
}

function localDateTimeValue(date: Date): string {
  const pad = (value: number) => String(value).padStart(2, '0');
  return `${date.getFullYear()}-${pad(date.getMonth() + 1)}-${pad(date.getDate())}T${pad(date.getHours())}:${pad(date.getMinutes())}`;
}
