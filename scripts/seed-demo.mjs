// Tạo dữ liệu mẫu qua chính API của hệ thống, để có sẵn danh mục, xe, nhân sự và tài khoản thử.
// Chạy từ thư mục gốc dự án khi backend đang chạy:   node scripts/seed-demo.mjs
// Backend ở địa chỉ khác:                            BASE_URL=http://localhost:8090 node scripts/seed-demo.mjs
// Server đã đổi mật khẩu admin:                       thêm ADMIN_PASSWORD=... trước lệnh
// Chạy lại nhiều lần không sao: mục đã có sẽ được bỏ qua.
//
// Tài khoản ở đây chỉ dùng để thử trên máy cá nhân. Không dùng cho môi trường thật.

import { readFileSync } from 'node:fs';
import { dirname, join } from 'node:path';
import { fileURLToPath } from 'node:url';

const BASE_URL = process.env.BASE_URL ?? 'http://localhost:8090';
const root = dirname(dirname(fileURLToPath(import.meta.url)));

const TEST_PASSWORD = 'Thu@123456';
const STAFF = { fullName: 'Lê Thu Hà', email: 'nhanvien@moving.local', phone: '0904111222', password: TEST_PASSWORD };
const CUSTOMERS = [
  { fullName: 'Nguyễn Văn An', email: 'khacha@moving.local', phone: '0901234567', password: TEST_PASSWORD },
  { fullName: 'Trần Thị Bình', email: 'khachb@moving.local', phone: '0912345678', password: TEST_PASSWORD },
];

const VEHICLE_TYPES = [
  { name: 'Xe tải 500 kg', capacityKg: 500, basePrice: 200000, pricePerKm: 12000 },
  { name: 'Xe tải 1 tấn', capacityKg: 1000, basePrice: 300000, pricePerKm: 15000 },
  { name: 'Xe tải 2 tấn', capacityKg: 2000, basePrice: 500000, pricePerKm: 20000 },
];
const EXTRA_SERVICES = [
  { name: 'Đóng gói đồ đạc', description: 'Thùng, băng keo và công đóng gói', price: 200000 },
  { name: 'Tháo lắp nội thất', description: 'Giường, tủ, bàn, kệ', price: 300000 },
  { name: 'Tháo lắp điều hòa', description: 'Tháo ở nơi đi, lắp ở nơi đến', price: 400000 },
];
const VEHICLES = [
  { licensePlate: '29C-111.11', type: 'Xe tải 1 tấn' },
  { licensePlate: '29C-222.22', type: 'Xe tải 1 tấn' },
  { licensePlate: '29H-333.33', type: 'Xe tải 2 tấn' },
  { licensePlate: '29D-555.55', type: 'Xe tải 500 kg' },
];
const WORKERS = [
  { fullName: 'Đỗ Văn Hùng', phone: '0903111222', position: 'DRIVER' },
  { fullName: 'Ngô Thanh Sơn', phone: '0903222333', position: 'DRIVER' },
  { fullName: 'Lý Minh Tuấn', phone: '0903333444', position: 'PORTER' },
  { fullName: 'Vũ Đức Long', phone: '0903444555', position: 'PORTER' },
  { fullName: 'Hoàng Văn Nam', phone: '0903555666', position: 'PORTER' },
];

function adminAccount() {
  const text = readFileSync(join(root, 'backend/src/main/resources/application.properties'), 'utf8');
  const read = (key) => text.match(new RegExp(`^${key.replace(/\./g, '\\.')}=(.*)$`, 'm'))?.[1].trim();
  return { email: read('app.admin.email'), password: process.env.ADMIN_PASSWORD ?? read('app.admin.password') };
}

async function call(method, path, body, token) {
  const response = await fetch(BASE_URL + path, {
    method,
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: body ? JSON.stringify(body) : undefined,
  });
  const json = await response.json().catch(() => ({}));
  return { status: response.status, message: json.message, data: json.data };
}

async function create(label, path, body, token) {
  const result = await call('POST', path, body, token);
  if (result.status === 201) {
    console.log(`  + ${label}`);
  } else if (result.status === 409) {
    console.log(`  = ${label} (đã có)`);
  } else {
    throw new Error(`${label}: ${result.status} ${result.message ?? ''}`);
  }
}

const admin = adminAccount();
const login = await call('POST', '/api/auth/login', admin);
if (login.status !== 200) {
  throw new Error(`Không đăng nhập được bằng tài khoản admin (${login.status} ${login.message ?? ''}).`);
}
const token = login.data.token;

console.log('Loại xe');
for (const type of VEHICLE_TYPES) {
  await create(type.name, '/api/admin/vehicle-types', type, token);
}
console.log('Dịch vụ kèm theo');
for (const service of EXTRA_SERVICES) {
  await create(service.name, '/api/admin/extra-services', service, token);
}

const types = (await call('GET', '/api/vehicle-types?includeInactive=true', null, token)).data;
console.log('Xe');
for (const vehicle of VEHICLES) {
  const vehicleTypeId = types.find((type) => type.name === vehicle.type).id;
  await create(vehicle.licensePlate, '/api/admin/vehicles', { licensePlate: vehicle.licensePlate, vehicleTypeId }, token);
}

console.log('Đội vận chuyển');
const existingWorkers = (await call('GET', '/api/admin/workers', null, token)).data;
for (const worker of WORKERS) {
  if (existingWorkers.some((item) => item.fullName === worker.fullName)) {
    console.log(`  = ${worker.fullName} (đã có)`);
  } else {
    await create(worker.fullName, '/api/admin/workers', worker, token);
  }
}

console.log('Tài khoản');
await create(`Nhân viên ${STAFF.email}`, '/api/admin/staff', STAFF, token);
for (const customer of CUSTOMERS) {
  await create(`Khách hàng ${customer.email}`, '/api/auth/register', customer);
}

console.log('\nTài khoản để thử:');
console.log(`  Admin       ${admin.email}   (mật khẩu trong backend/src/main/resources/application.properties)`);
console.log(`  Nhân viên   ${STAFF.email}`);
for (const customer of CUSTOMERS) {
  console.log(`  Khách hàng  ${customer.email}`);
}
console.log('  Mật khẩu của nhân viên và khách hàng: hằng TEST_PASSWORD ở đầu file scripts/seed-demo.mjs');
