import { Component, input } from '@angular/core';
import { Order, POSITION_LABELS } from '../core/models';

@Component({
  selector: 'app-crew-info',
  template: `
    @let item = order();
    @if (item.vehicle; as vehicle) {
      <dl class="info-list">
        <dt>Xe</dt>
        <dd>{{ vehicle.licensePlate }} ({{ vehicle.vehicleType.name }})</dd>
        <dt>Đội vận chuyển</dt>
        <dd>
          @for (worker of item.workers; track worker.id) {
            <div>{{ worker.fullName }} ({{ positions[worker.position] }})</div>
          }
        </dd>
      </dl>
    } @else {
      <p class="text-secondary mb-0">
        Chưa phân công. Xe và đội sẽ hiện ở đây sau khi đơn được xác nhận.
      </p>
    }
  `,
})
export class CrewInfo {
  readonly order = input.required<Order>();
  protected readonly positions = POSITION_LABELS;
}
