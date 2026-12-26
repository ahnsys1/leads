import { Component, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Router } from '@angular/router';
import { AuthService } from '../../core/auth.service';
import { I18nService } from '../../core/i18n.service';
import { TranslatePipe } from '../../shared/translate.pipe';

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [CommonModule, FormsModule, TranslatePipe],
  template: `
    <div class="login-page">
      <div class="login-card">
        <div class="login-brand">
          <div class="logo">LP</div>
          <div style="flex:1">
            <h1>{{ 'app.title' | t:'Leads Platform' }}</h1>
            <div class="muted">{{ 'login.subtitle' | t:'Rozšiřitelný metadata-driven CRM systém' }}</div>
          </div>
          @if (i18n.languages().length > 0) {
            <select class="lang-mini" [ngModel]="i18n.currentLang()" (ngModelChange)="i18n.setLanguage($event)">
              @for (l of i18n.languages(); track l.code) {
                <option [value]="l.code">{{ l.code.toUpperCase() }}</option>
              }
            </select>
          }
        </div>

        @if (error()) {
          <div class="alert alert-error">{{ error() }}</div>
        }

        <form (ngSubmit)="submit()" class="form-grid cols-1">
          <div class="field">
            <label>{{ 'login.username' | t:'Uživatelské jméno' }}</label>
            <input type="text" [(ngModel)]="username" name="username" placeholder="admin" required autocomplete="username" />
          </div>
          <div class="field">
            <label>{{ 'login.password' | t:'Heslo' }}</label>
            <input type="password" [(ngModel)]="password" name="password" placeholder="••••••" required autocomplete="current-password" />
          </div>
          <button type="submit" class="btn btn-primary" [disabled]="loading()" style="width:100%; padding:10px;">
            {{ loading() ? ('login.loading' | t:'Přihlašuji…') : ('login.submit' | t:'Přihlásit se') }}
          </button>
        </form>

        <div class="demo-box">
          <div class="demo-title">{{ 'login.demo_title' | t:'Demo účty' }}</div>
          <div class="demo-grid">
            <button type="button" class="btn btn-sm" (click)="fill('admin','admin123')">Admin</button>
            <button type="button" class="btn btn-sm" (click)="fill('manager','manager123')">Manager</button>
            <button type="button" class="btn btn-sm" (click)="fill('sales','sales123')">Sales</button>
            <button type="button" class="btn btn-sm" (click)="fill('analyst','analyst123')">Analyst</button>
          </div>
        </div>
      </div>
    </div>
  `,
  styles: [`
    .login-page {
      min-height: 100vh; display: flex; align-items: center; justify-content: center;
      background: linear-gradient(135deg, #0f172a 0%, #1e293b 100%); padding: 20px;
    }
    .login-card {
      width: 100%; max-width: 430px; background: #fff; border-radius: 14px;
      padding: 32px; box-shadow: 0 20px 50px rgba(0,0,0,0.28);
    }
    .login-brand { display: flex; align-items: center; gap: 12px; margin-bottom: 24px; }
    .lang-mini { padding: 4px 6px; border-radius: 6px; border: 1px solid var(--border-strong); font-size: 11px; font-weight: 600; }
    .logo {
      width: 42px; height: 42px; border-radius: 10px; background: var(--primary); color: #fff;
      display: flex; align-items: center; justify-content: center; font-weight: 700; font-size: 16px;
    }
    .demo-box { margin-top: 22px; padding-top: 16px; border-top: 1px solid var(--border); }
    .demo-title { font-size: 11px; font-weight: 600; text-transform: uppercase; color: var(--text-muted); margin-bottom: 8px; }
    .demo-grid { display: grid; grid-template-columns: repeat(2, 1fr); gap: 8px; }
  `]
})
export class LoginComponent {
  username = '';
  password = '';
  loading = signal(false);
  error = signal('');

  constructor(private auth: AuthService, public i18n: I18nService, private router: Router) {}

  fill(u: string, p: string): void {
    this.username = u;
    this.password = p;
  }

  async submit(): Promise<void> {
    this.error.set('');
    this.loading.set(true);
    try {
      await this.auth.login(this.username, this.password);
      this.router.navigate(['/dashboard']);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Přihlášení se nezdařilo.');
    } finally {
      this.loading.set(false);
    }
  }
}
