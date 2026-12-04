export type Role = 'CUSTOMER' | 'STAFF' | 'ADMIN';

export interface ApiResponse<T> {
  status: number;
  message: string;
  data: T;
}

export interface User {
  id: number;
  fullName: string;
  email: string;
  phone: string;
  role: Role;
  active: boolean;
}

export interface AuthResponse {
  token: string;
  user: User;
}

export const ROLE_LABELS: Record<Role, string> = {
  CUSTOMER: 'Khách hàng',
  STAFF: 'Nhân viên',
  ADMIN: 'Quản trị viên',
};

export interface VehicleType {
  id: number;
  name: string;
  capacityKg: number;
  basePrice: number;
  pricePerKm: number;
  active: boolean;
}

export interface ExtraService {
  id: number;
  name: string;
  description: string | null;
  price: number;
  active: boolean;
}

export type VehicleStatus = 'AVAILABLE' | 'BUSY' | 'MAINTENANCE';

export interface Vehicle {
  id: number;
  licensePlate: string;
  vehicleType: VehicleType;
  status: VehicleStatus;
}

export type WorkerPosition = 'DRIVER' | 'PORTER';

export type WorkerStatus = 'AVAILABLE' | 'BUSY' | 'INACTIVE';

export interface Worker {
  id: number;
  fullName: string;
  phone: string;
  position: WorkerPosition;
  status: WorkerStatus;
}

export const POSITION_LABELS: Record<WorkerPosition, string> = {
  DRIVER: 'Tài xế',
  PORTER: 'Bốc xếp',
};

export type OrderStatus = 'PENDING' | 'CONFIRMED' | 'IN_PROGRESS' | 'COMPLETED' | 'CANCELLED';

export type PaymentStatus = 'UNPAID' | 'DEPOSITED' | 'PAID';

export type PaymentMethod = 'CASH' | 'TRANSFER' | 'VNPAY';

export type PaymentTransactionStatus = 'PENDING' | 'SUCCESS' | 'FAILED';

export const PAYMENT_METHOD_LABELS: Record<PaymentMethod, string> = {
  CASH: 'Tiền mặt',
  TRANSFER: 'Chuyển khoản',
  VNPAY: 'VNPay',
};

export interface Payment {
  id: number;
  amount: number;
  method: PaymentMethod;
  status: PaymentTransactionStatus;
  note: string | null;
  gatewayTxnNo: string | null;
  recordedBy: string | null;
  createdAt: string;
  paidAt: string | null;
}

export interface Order {
  id: number;
  customer: User;
  pickupAddress: string;
  deliveryAddress: string;
  movingTime: string;
  distanceKm: number;
  pickupFloor: number;
  deliveryFloor: number;
  vehicleType: VehicleType;
  extraServices: ExtraService[];
  note: string | null;
  estimatedPrice: number;
  finalPrice: number | null;
  status: OrderStatus;
  paymentStatus: PaymentStatus;
  paidAmount: number;
  remainingAmount: number | null;
  depositAmount: number | null;
  payments: Payment[];
  vehicle: Vehicle | null;
  workers: Worker[];
  cancelReason: string | null;
  createdAt: string;
}

export interface PriceEstimate {
  basePrice: number;
  distanceFee: number;
  floorFee: number;
  servicesFee: number;
  total: number;
}

export interface VnpayLink {
  paymentId: number;
  amount: number;
  paymentUrl: string;
}

export interface PaymentResult {
  success: boolean;
  orderId: number;
  amount: number;
  message: string;
}

export const ORDER_STATUSES: OrderStatus[] = ['PENDING', 'CONFIRMED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'];

export function orderCode(id: number): string {
  return `DH${String(id).padStart(4, '0')}`;
}
