import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { TranslatePipe } from '../../shared/translate.pipe';

@Component({
  selector: 'app-reports',
  standalone: true,
  imports: [CommonModule, RouterModule, TranslatePipe],
  template: `
    <div class="page-header">
      <div>
        <h1>{{ screen()?.titleKey | t:(screen()?.title || 'Reporty') }}</h1>
        <div class="page-subtitle">{{ screen()?.subtitleKey | t:(screen()?.subtitle || '') }}</div>
      </div>
      <div class="toolbar">
        <a routerLink="/designers/reports" class="btn btn-primary">{{ 'reports.designer_btn' | t:'Report Designer' }}</a>
        @if (auth.can('screen_designer', 'update')) {
          <a routerLink="/designers/screens" [queryParams]="{ code: 'reports' }" class="btn btn-sm">
            ⚙ {{ 'common.customize_screen' | t:'Upravit obrazovku' }}
          </a>
        }
      </div>
    </div>

    @if (error()) {
      <div class="alert alert-error">{{ error() }}</div>
    }

    <div class="form-grid" [ngClass]="'cols-' + (cfg().layoutColumns || 2)">
      @for (r of results(); track r.reportCode) {
        <div class="card">
          <div class="card-header">
            <div>
              <h3>{{ r.name }}</h3>
              @if (cfg().showDescriptions !== false) {
                <div class="page-subtitle">{{ r.description }}</div>
              }
            </div>
            @if (cfg().showChartBadge !== false) {
              <span class="badge badge-purple">{{ r.chartType }} · {{ r.metricType }}</span>
            }
          </div>

          <div class="series">
            @for (row of r.series; track row.label) {
              <div class="series-row">
                <div class="series-top">
                  <strong>{{ row.label }}</strong>
                  <span>{{ row.value | number:'1.0-2' }}</span>
                </div>
                <div class="bar-bg">
                  <div class="bar-fill" [style.width.%]="pct(r, row.value)"></div>
                </div>
              </div>
            } @empty {
              <div class="muted">{{ 'reports.no_data' | t:'Žádná data' }}</div>
            }
          </div>
        </div>
      }
    </div>
  `,
  styles: [`
    .series { display: flex; flex-direction: column; gap: 10px; }
    .series-top { display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 4px; }
    .bar-bg { height: 9px; background: #e2e8f0; border-radius: 999px; overflow: hidden; }
    .bar-fill { height: 100%; background: var(--primary); border-radius: 999px; min-width: 2%; }
  `]
})
export class ReportsComponent implements OnInit {
  results = signal<any[]>([]);
  screen = signal<any>(null);
  error = signal('');

  constructor(private api: ApiService, public auth: AuthService) {}

  cfg(): any {
    return this.screen()?.config ?? {};
  }

  async ngOnInit(): Promise<void> {
    try {
      const [defs, scr] = await Promise.all([
        this.api.listReports(),
        this.api.getScreen('reports').catch(() => null)
      ]);
      this.screen.set(scr);
      const hidden: string[] = scr?.config?.hiddenReports ?? [];
      const visible = defs.filter(d => !hidden.includes(d.reportCode));
      const runs = await Promise.all(visible.map(d => this.api.runReport(d.reportCode)));
      this.results.set(runs);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst reporty.');
    }
  }

  pct(report: any, val: any): number {
    const max = Math.max(1, ...(report.series ?? []).map((x: any) => Number(x.value || 0)));
    return Math.min(100, Math.round((Number(val || 0) / max) * 100));
  }
}
