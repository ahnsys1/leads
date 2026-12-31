import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { TranslatePipe } from '../../shared/translate.pipe';
import { TableSortState, sortIndicator, sortRows, toggleSort } from '../../shared/table-sort';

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

          @if (!(r.series?.length)) {
            <div class="muted">{{ 'reports.no_data' | t:'Žádná data' }}</div>
          } @else {
            @switch (chartType(r)) {
              @case ('PIE') {
                <div class="pie-layout">
                  <div class="pie-chart" [style.background]="pieGradient(r)">
                    <div class="pie-hole">
                      <span class="pie-total-val">{{ total(r) | number:'1.0-2' }}</span>
                      <span class="pie-total-lbl">{{ r.metricType }}</span>
                    </div>
                  </div>
                  <div class="pie-legend">
                    @for (row of r.series; track row.label; let i = $index) {
                      <div class="pie-legend-row">
                        <span class="pie-swatch" [style.background]="sliceColor(i)"></span>
                        <span class="pie-label">{{ row.label }}</span>
                        <strong class="pie-val">{{ row.value | number:'1.0-2' }}</strong>
                        <span class="muted pie-pct">{{ sharePct(r, row.value) | number:'1.0-1' }} %</span>
                      </div>
                    }
                  </div>
                </div>
              }
              @case ('KPI') {
                <div class="kpi-view">
                  <div class="kpi-main">
                    <div class="kpi-value">{{ kpiValue(r) | number:'1.0-2' }}</div>
                    <div class="kpi-label">{{ kpiLabel(r) }}</div>
                  </div>
                  @if (r.series.length > 1) {
                    <div class="kpi-breakdown">
                      @for (row of r.series; track row.label) {
                        <div class="kpi-item">
                          <span class="muted">{{ row.label }}</span>
                          <strong>{{ row.value | number:'1.0-2' }}</strong>
                        </div>
                      }
                    </div>
                  }
                </div>
              }
              @case ('TABLE') {
                <div class="table-wrap">
                  <table class="data-table">
                    <thead>
                      <tr>
                        <th class="sortable" [class.sorted]="reportSort(r.reportCode)?.column === 'label'" (click)="sortReport(r.reportCode, 'label')">
                          Skupina<span class="sort-indicator">{{ ind(r.reportCode, 'label') }}</span>
                        </th>
                        <th class="text-right sortable" [class.sorted]="reportSort(r.reportCode)?.column === 'value'" (click)="sortReport(r.reportCode, 'value')">
                          Hodnota<span class="sort-indicator">{{ ind(r.reportCode, 'value') }}</span>
                        </th>
                        @if (showShare(r)) {
                          <th class="text-right sortable" [class.sorted]="reportSort(r.reportCode)?.column === 'share'" (click)="sortReport(r.reportCode, 'share')">
                            Podíl<span class="sort-indicator">{{ ind(r.reportCode, 'share') }}</span>
                          </th>
                        }
                      </tr>
                    </thead>
                    <tbody>
                      @for (row of sortedSeries(r); track row.label) {
                        <tr>
                          <td><strong>{{ row.label }}</strong></td>
                          <td class="text-right mono">{{ row.value | number:'1.0-2' }}</td>
                          @if (showShare(r)) {
                            <td class="text-right muted mono">{{ sharePct(r, row.value) | number:'1.0-1' }} %</td>
                          }
                        </tr>
                      }
                    </tbody>
                    @if (r.series.length > 1 && showShare(r)) {
                      <tfoot>
                        <tr>
                          <td><strong>Celkem</strong></td>
                          <td class="text-right mono"><strong>{{ total(r) | number:'1.0-2' }}</strong></td>
                          <td class="text-right muted mono">100 %</td>
                        </tr>
                      </tfoot>
                    }
                  </table>
                </div>
              }
              @default {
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
                  }
                </div>
              }
            }
          }
        </div>
      }
    </div>
  `,
  styles: [`
    .series { display: flex; flex-direction: column; gap: 10px; }
    .series-top { display: flex; justify-content: space-between; font-size: 13px; margin-bottom: 4px; }
    .bar-bg { height: 9px; background: #e2e8f0; border-radius: 999px; overflow: hidden; }
    .bar-fill { height: 100%; background: var(--primary); border-radius: 999px; min-width: 2%; }

    .pie-layout { display: flex; align-items: center; gap: 20px; flex-wrap: wrap; }
    .pie-chart {
      position: relative; width: 150px; height: 150px; border-radius: 50%; flex-shrink: 0;
      display: flex; align-items: center; justify-content: center;
      box-shadow: inset 0 0 0 1px rgba(15, 23, 42, 0.06);
    }
    .pie-hole {
      width: 78px; height: 78px; border-radius: 50%; background: var(--surface);
      display: flex; flex-direction: column; align-items: center; justify-content: center;
      box-shadow: 0 1px 2px rgba(15, 23, 42, 0.08); text-align: center; padding: 4px;
    }
    .pie-total-val { font-size: 15px; font-weight: 700; color: var(--text); line-height: 1.1; }
    .pie-total-lbl { font-size: 10px; font-weight: 600; color: var(--text-muted); margin-top: 2px; }
    .pie-legend { flex: 1; min-width: 170px; display: flex; flex-direction: column; gap: 7px; }
    .pie-legend-row { display: grid; grid-template-columns: 12px 1fr auto auto; align-items: center; gap: 8px; font-size: 13px; }
    .pie-swatch { width: 12px; height: 12px; border-radius: 3px; }
    .pie-label { overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .pie-val { font-variant-numeric: tabular-nums; }
    .pie-pct { font-size: 12px; min-width: 44px; text-align: right; font-variant-numeric: tabular-nums; }

    .kpi-view { display: flex; flex-direction: column; gap: 14px; }
    .kpi-main {
      background: var(--surface-alt); border: 1px solid var(--border); border-radius: 8px;
      padding: 18px 20px; text-align: center;
    }
    .kpi-value { font-size: 36px; font-weight: 700; color: var(--primary); line-height: 1.1; font-variant-numeric: tabular-nums; }
    .kpi-label { margin-top: 6px; font-size: 12px; font-weight: 600; color: var(--text-muted); text-transform: uppercase; letter-spacing: 0.04em; }
    .kpi-breakdown { display: flex; flex-wrap: wrap; gap: 8px; }
    .kpi-item {
      flex: 1; min-width: 110px; display: flex; justify-content: space-between; align-items: center; gap: 8px;
      padding: 7px 10px; border: 1px solid var(--border); border-radius: 6px; font-size: 12px;
      background: var(--surface);
    }

    tfoot td { border-top: 2px solid var(--border-strong); background: var(--surface-alt); }
  `]
})
export class ReportsComponent implements OnInit {
  private readonly palette = [
    '#2563eb', '#16a34a', '#d97706', '#7c3aed', '#dc2626',
    '#0891b2', '#ea580c', '#4f46e5', '#0d9488', '#db2777'
  ];

  results = signal<any[]>([]);
  screen = signal<any>(null);
  error = signal('');
  reportSorts = signal<Record<string, TableSortState>>({});

  reportSort(code: string): TableSortState | null {
    return this.reportSorts()[code] ?? null;
  }

  ind(code: string, col: string): string {
    return sortIndicator(this.reportSort(code), col);
  }

  sortReport(code: string, col: string): void {
    const next = { ...this.reportSorts() };
    next[code] = toggleSort(next[code] ?? null, col);
    this.reportSorts.set(next);
  }

  sortedSeries(report: any): any[] {
    return sortRows(report?.series || [], this.reportSort(report.reportCode), {
      share: (row: any) => this.sharePct(report, row.value)
    });
  }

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

  chartType(report: any): string {
    return String(report?.chartType || 'BAR').toUpperCase();
  }

  sliceColor(index: number): string {
    return this.palette[index % this.palette.length];
  }

  total(report: any): number {
    return (report?.series ?? []).reduce((sum: number, row: any) => sum + Math.max(0, Number(row.value || 0)), 0);
  }

  showShare(report: any): boolean {
    return String(report?.metricType || 'COUNT').toUpperCase() !== 'AVG';
  }

  sharePct(report: any, val: any): number {
    const sum = this.total(report);
    if (sum <= 0) return 0;
    return (Math.max(0, Number(val || 0)) / sum) * 100;
  }

  pieGradient(report: any): string {
    const rows = report?.series ?? [];
    const sum = this.total(report);
    if (sum <= 0) {
      return '#e2e8f0';
    }
    let acc = 0;
    const stops = rows.map((row: any, i: number) => {
      const v = Math.max(0, Number(row.value || 0));
      const start = (acc / sum) * 100;
      acc += v;
      const end = (acc / sum) * 100;
      return `${this.sliceColor(i)} ${start}% ${end}%`;
    });
    return `conic-gradient(${stops.join(', ')})`;
  }

  kpiValue(report: any): number {
    const rows = report?.series ?? [];
    if (rows.length === 1) {
      return Number(rows[0].value || 0);
    }
    if (String(report?.metricType || 'COUNT').toUpperCase() === 'AVG' && rows.length > 0) {
      const sum = rows.reduce((s: number, r: any) => s + Number(r.value || 0), 0);
      return sum / rows.length;
    }
    return this.total(report);
  }

  kpiLabel(report: any): string {
    const rows = report?.series ?? [];
    if (rows.length === 1) {
      return rows[0].label;
    }
    const metric = String(report?.metricType || 'COUNT').toUpperCase();
    return metric === 'AVG' ? 'Průměr' : 'Celkem';
  }

  pct(report: any, val: any): number {
    const max = Math.max(1, ...(report.series ?? []).map((x: any) => Number(x.value || 0)));
    return Math.min(100, Math.round((Number(val || 0) / max) * 100));
  }
}
