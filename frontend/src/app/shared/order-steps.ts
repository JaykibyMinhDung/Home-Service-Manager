import { Component, computed, input } from '@angular/core';
import { OrderStatus } from '../core/models';
import { badgeLabel } from './status-badge';

const STEPS: OrderStatus[] = ['PENDING', 'CONFIRMED', 'IN_PROGRESS', 'COMPLETED'];

@Component({
  selector: 'app-order-steps',
  template: `
    <ol class="order-steps">
      @for (step of steps(); track step.label) {
        <li [class.done]="step.state === 'done'" [class.current]="step.state === 'current'">
          {{ step.label }}
        </li>
      }
    </ol>
  `,
})
export class OrderSteps {
  readonly status = input.required<OrderStatus>();

  protected readonly steps = computed(() => {
    const status = this.status();
    const current = STEPS.indexOf(status);
    return STEPS.map((step, index) => ({
      label: badgeLabel('order', step),
      state:
        current < 0
          ? ''
          : status === 'COMPLETED' || index < current
            ? 'done'
            : index === current
              ? 'current'
              : '',
    }));
  });
}
