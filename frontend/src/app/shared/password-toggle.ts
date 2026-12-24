import { Component, input, signal } from '@angular/core';

/**
 * Nút con mắt để hiện hoặc ẩn mật khẩu đang nhập. Đặt ngay sau ô mật khẩu, trong cùng một
 * `input-group`, và truyền ô đó vào `target`:
 *
 *   <div class="input-group">
 *     <input #pw type="password" class="form-control" formControlName="password" />
 *     <button appPasswordToggle [target]="pw"></button>
 *   </div>
 */
@Component({
  selector: 'button[appPasswordToggle]',
  host: {
    type: 'button',
    class: 'btn btn-outline-secondary password-toggle',
    '[attr.aria-label]': 'label()',
    '[attr.title]': 'label()',
    '[attr.aria-pressed]': 'shown()',
    '(click)': 'toggle()',
  },
  template: `
    <svg width="20" height="20" viewBox="0 0 16 16" fill="none" stroke="currentColor" stroke-width="1.2" aria-hidden="true">
      <path d="M1 8s2.6-4.5 7-4.5S15 8 15 8s-2.6 4.5-7 4.5S1 8 1 8z" stroke-linejoin="round" />
      <circle cx="8" cy="8" r="2" />
      @if (shown()) {
        <path d="M2.5 2.5l11 11" stroke-linecap="round" />
      }
    </svg>
  `,
})
export class PasswordToggle {
  readonly target = input.required<HTMLInputElement>();

  protected readonly shown = signal(false);

  protected label(): string {
    return this.shown() ? 'Ẩn mật khẩu' : 'Hiện mật khẩu';
  }

  protected toggle(): void {
    this.shown.update((shown) => !shown);
    this.target().type = this.shown() ? 'text' : 'password';
  }
}
