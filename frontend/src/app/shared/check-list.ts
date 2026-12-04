import { Component, input, model } from '@angular/core';

export interface CheckItem<T = number> {
  value: T;
  label: string;
  note?: string;
}

@Component({
  selector: 'app-check-list',
  template: `
    <div class="check-list" [class.radio]="radio()" [attr.role]="radio() ? 'radiogroup' : 'group'">
      @for (item of items(); track item.value) {
        <button
          type="button"
          class="check-item"
          [class.checked]="isChecked(item.value)"
          [attr.role]="radio() ? 'radio' : 'checkbox'"
          [attr.aria-checked]="isChecked(item.value)"
          (click)="toggle(item.value)"
        >
          <span><span class="check-box"></span>{{ item.label }}</span>
          <span class="check-note">{{ item.note }}</span>
        </button>
      } @empty {
        <div class="text-secondary">{{ emptyText() }}</div>
      }
    </div>
  `,
})
export class CheckList<T = number> {
  readonly items = input.required<CheckItem<T>[]>();
  readonly selected = model<T[]>([]);
  readonly radio = input(false);
  readonly emptyText = input('Không có mục nào.');

  protected isChecked(value: T): boolean {
    return this.selected().includes(value);
  }

  protected toggle(value: T): void {
    if (this.radio()) {
      this.selected.set([value]);
      return;
    }
    const current = this.selected();
    this.selected.set(current.includes(value) ? current.filter((v) => v !== value) : [...current, value]);
  }
}
