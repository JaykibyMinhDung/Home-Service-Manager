import { Injectable, inject } from '@angular/core';
import { Observable } from 'rxjs';
import { ApiService } from '../../core/api.service';
import {
  Order,
  PaymentMethod,
  PaymentResult,
  PriceEstimate,
  Vehicle,
  VnpayLink,
  Worker,
} from '../../core/models';

export interface EstimateInput {
  distanceKm: number;
  pickupFloor: number;
  deliveryFloor: number;
  vehicleTypeId: number;
  extraServiceIds: number[];
}

export interface CreateOrderInput extends EstimateInput {
  pickupAddress: string;
  deliveryAddress: string;
  movingTime: string;
  note: string;
}

export interface ConfirmInput {
  finalPrice: number;
  vehicleId: number;
  workerIds: number[];
}

export interface RecordPaymentInput {
  amount: number;
  method: PaymentMethod;
  note: string;
}

export type VnpayPaymentType = 'DEPOSIT' | 'FULL';

@Injectable({ providedIn: 'root' })
export class OrderService {
  private readonly api = inject(ApiService);

  estimate(input: EstimateInput): Observable<PriceEstimate> {
    return this.api.post<PriceEstimate>('/api/orders/estimate', input);
  }

  create(input: CreateOrderInput): Observable<Order> {
    return this.api.post<Order>('/api/orders', input);
  }

  myOrders(): Observable<Order[]> {
    return this.api.get<Order[]>('/api/orders/my');
  }

  myOrder(id: number): Observable<Order> {
    return this.api.get<Order>(`/api/orders/${id}`);
  }

  cancelMine(id: number, reason: string): Observable<Order> {
    return this.api.post<Order>(`/api/orders/${id}/cancel`, { reason });
  }

  payWithVnpay(id: number, type: VnpayPaymentType): Observable<VnpayLink> {
    return this.api.post<VnpayLink>(`/api/orders/${id}/payments/vnpay`, { type });
  }

  vnpayReturn(params: Record<string, string>): Observable<PaymentResult> {
    return this.api.get<PaymentResult>('/api/payments/vnpay/return', params);
  }

  staffOrders(): Observable<Order[]> {
    return this.api.get<Order[]>('/api/staff/orders');
  }

  staffOrder(id: number): Observable<Order> {
    return this.api.get<Order>(`/api/staff/orders/${id}`);
  }

  confirm(id: number, input: ConfirmInput): Observable<Order> {
    return this.api.post<Order>(`/api/staff/orders/${id}/confirm`, input);
  }

  start(id: number): Observable<Order> {
    return this.api.post<Order>(`/api/staff/orders/${id}/start`, {});
  }

  complete(id: number): Observable<Order> {
    return this.api.post<Order>(`/api/staff/orders/${id}/complete`, {});
  }

  cancelByStaff(id: number, reason: string): Observable<Order> {
    return this.api.post<Order>(`/api/staff/orders/${id}/cancel`, { reason });
  }

  recordPayment(id: number, input: RecordPaymentInput): Observable<Order> {
    return this.api.post<Order>(`/api/staff/orders/${id}/payments`, input);
  }

  deletePayment(id: number, paymentId: number): Observable<void> {
    return this.api.delete(`/api/staff/orders/${id}/payments/${paymentId}`);
  }

  availableVehicles(vehicleTypeId: number): Observable<Vehicle[]> {
    return this.api.get<Vehicle[]>('/api/staff/vehicles/available', { vehicleTypeId });
  }

  availableWorkers(): Observable<Worker[]> {
    return this.api.get<Worker[]>('/api/staff/workers/available');
  }
}
