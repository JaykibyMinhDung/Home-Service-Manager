import { Component, input, output } from '@angular/core';

export interface FilterTab {
  value: string;
  label: string;
  count: number;
}

@Component({
  selector: 'app-filter-tabs',
  template: `
    <div class="filter-tabs">
      @for (tab of tabs(); track tab.value) {
        <button
          type="button"
          class="filter-tab"
          [class.active]="tab.value === active()"
          [attr.aria-pressed]="tab.value === active()"
          (click)="selected.emit(tab.value)"
        >
          {{ tab.label }}<span class="filter-count">{{ tab.count }}</span>
        </button>
      }
    </div>
  `,
})
export class FilterTabs {
  readonly tabs = input.required<FilterTab[]>();
  readonly active = input.required<string>();
  readonly selected = output<string>();
}
