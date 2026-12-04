import { Component, input } from '@angular/core';
import { MoneyPipe } from './money.pipe';

export interface PriceLine {
  label: string;
  note?: string;
  amount: number | null;
}

@Component({
  selector: 'app-price-summary',
  imports: [MoneyPipe],
  template: `
    <div class="price-summary">
      @for (line of lines(); track line.label) {
        <div class="price-line">
          <span>
            {{ line.label }}
            @if (line.note) {
              <span class="price-note">({{ line.note }})</span>
            }
          </span>
          <span>{{ line.amount | money }}</span>
        </div>
      }
      <div class="price-total">
        <span>{{ totalLabel() }}</span>
        <span class="amount">{{ total() | money }}</span>
      </div>
    </div>
  `,
})
export class PriceSummary {
  readonly lines = input<PriceLine[]>([]);
  readonly total = input.required<number | null>();
  readonly totalLabel = input('Giá ước tính');
}
