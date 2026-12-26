import { Component, computed } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { AuthService } from '../core/auth.service';
import { I18nService } from '../core/i18n.service';
import { ModulePermission } from '../core/models';
import { TranslatePipe } from '../shared/translate.pipe';

@Component({
  selector: 'app-shell',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule, TranslatePipe],
  template: `
    <div class="shell">
      <aside class="sidebar">
        <div class="brand">
          <div class="brand-logo">LP</div>
          <div>
            <div class="brand-title">{{ 'app.title' | t:'Leads Platform' }}</div>
            <div class="brand-sub">{{ 'app.subtitle' | t:'Metadata CRM' }}</div>
          </div>
        </div>

        <nav class="nav">
          @for (group of groups(); track group.category) {
            <div class="nav-group">
              <div class="nav-label">{{ ('nav.cat.' + group.category) | t:group.label }}</div>
              @for (m of group.items; track m.code) {
                <a class="nav-item" [routerLink]="m.route" routerLinkActive="active">
                  <span class="dot"></span>
                  <span>{{ ('nav.module.' + m.code) | t:m.name }}</span>
                </a>
              }
            </div>
          }
        </nav>

        <div class="sidebar-footer">
          @if (i18n.languages().length > 0) {
            <div class="lang-switch">
              <label>{{ 'common.language' | t:'Jazyk' }}</label>
              <select [ngModel]="i18n.currentLang()" (ngModelChange)="i18n.setLanguage($event)">
                @for (l of i18n.languages(); track l.code) {
                  <option [value]="l.code">{{ l.nativeName }} ({{ l.code }})</option>
                }
              </select>
            </div>
          }
          <div class="user-box">
            <div class="user-name">{{ auth.user()?.fullName }}</div>
            <div class="user-roles">{{ auth.user()?.roles?.join(', ') }}</div>
          </div>
          <button class="btn-logout" (click)="auth.logout()">{{ 'common.logout' | t:'Odhlásit' }}</button>
        </div>
      </aside>

      <main class="main">
        <div class="content">
          <router-outlet></router-outlet>
        </div>
      </main>
    </div>
  `,
  styles: [`
    .shell { display: flex; min-height: 100vh; }
    .sidebar {
      width: 248px; flex-shrink: 0; background: var(--sidebar-bg); color: var(--sidebar-text);
      display: flex; flex-direction: column; position: sticky; top: 0; height: 100vh; overflow-y: auto;
    }
    .brand { display: flex; align-items: center; gap: 10px; padding: 18px 16px; border-bottom: 1px solid #1e293b; }
    .brand-logo {
      width: 34px; height: 34px; border-radius: 8px; background: var(--primary); color: #fff;
      display: flex; align-items: center; justify-content: center; font-weight: 700; font-size: 13px;
    }
    .brand-title { font-weight: 600; color: #fff; font-size: 14px; }
    .brand-sub { font-size: 11px; color: #94a3b8; }
    .nav { flex: 1; padding: 12px 10px; display: flex; flex-direction: column; gap: 14px; }
    .nav-label {
      font-size: 10px; text-transform: uppercase; letter-spacing: 0.08em; color: #64748b;
      padding: 0 10px 6px; font-weight: 700;
    }
    .nav-item {
      display: flex; align-items: center; gap: 9px; padding: 8px 10px; border-radius: 7px;
      color: var(--sidebar-text); text-decoration: none; font-size: 13px; margin-bottom: 2px;
      transition: background 0.15s, color 0.15s;
    }
    .nav-item:hover { background: #1e293b; color: #fff; text-decoration: none; }
    .nav-item.active { background: var(--primary); color: #fff; font-weight: 500; }
    .dot { width: 6px; height: 6px; border-radius: 999px; background: currentColor; opacity: 0.7; }
    .sidebar-footer { padding: 14px; border-top: 1px solid #1e293b; display: flex; flex-direction: column; gap: 10px; }
    .lang-switch { display: flex; flex-direction: column; gap: 4px; }
    .lang-switch label { font-size: 10px; text-transform: uppercase; letter-spacing: 0.06em; color: #94a3b8; }
    .lang-switch select {
      width: 100%; padding: 6px 8px; border-radius: 6px; border: 1px solid #334155;
      background: #1e293b; color: #e2e8f0; font-size: 12px;
    }
    .user-name { color: #fff; font-weight: 600; font-size: 13px; }
    .user-roles { color: #94a3b8; font-size: 11px; margin-top: 2px; }
    .btn-logout {
      width: 100%; padding: 7px 10px; border-radius: 6px; border: 1px solid #334155;
      background: #1e293b; color: #e2e8f0; cursor: pointer; font-size: 12px;
    }
    .btn-logout:hover { background: #334155; }
    .main { flex: 1; min-width: 0; }
    .content { max-width: 1440px; margin: 0 auto; padding: 24px 28px; }
  `]
})
export class ShellComponent {
  private readonly labels: Record<string, string> = {
    CRM: 'Obchod a CRM',
    ANALYTICS: 'Analytika',
    DESIGNER: 'Designery (Metadata)',
    ADMIN: 'Administrace',
    CUSTOM: 'Vlastní moduly'
  };
  private readonly order = ['CRM', 'CUSTOM', 'ANALYTICS', 'DESIGNER', 'ADMIN'];

  readonly groups = computed(() => {
    const mods = this.auth.modules().filter(m => !!m.route && (m.canList || m.canRead));
    const map = new Map<string, ModulePermission[]>();
    for (const m of mods) {
      const cat = m.category || 'CUSTOM';
      if (!map.has(cat)) map.set(cat, []);
      map.get(cat)!.push(m);
    }
    return this.order
      .filter(cat => map.has(cat))
      .map(cat => ({ category: cat, label: this.labels[cat] ?? cat, items: map.get(cat)! }));
  });

  constructor(public auth: AuthService, public i18n: I18nService) {}
}
