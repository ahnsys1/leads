import { Component, OnInit, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { TranslatePipe } from '../../shared/translate.pipe';
import { TableSortState, sortIndicator, sortRows, toggleSort } from '../../shared/table-sort';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [CommonModule, RouterModule, TranslatePipe],
  template: `
    <div class="page-header">
      <div>
        <h1>{{ (screen()?.titleKey | t:(screen()?.title || 'Dashboard')) }}</h1>
        <div class="page-subtitle">{{ (screen()?.subtitleKey | t:(screen()?.subtitle || '')) }}</div>
      </div>
      <div class="toolbar">
        @for (act of visibleActions(); track act.route) {
          <a [routerLink]="act.route" class="btn" [class.btn-primary]="act.variant === 'primary'">
            {{ act.labelKey ? (act.labelKey | t:act.label) : act.label }}
          </a>
        }
        @if (auth.can('screen_designer', 'update')) {
          <a routerLink="/designers/screens" [queryParams]="{ code: 'dashboard' }" class="btn btn-sm">
            ⚙ {{ 'common.customize_screen' | t:'Upravit obrazovku' }}
          </a>
        }
      </div>
    </div>

    @if (error()) {
      <div class="alert alert-error">{{ error() }}</div>
    }

    @if (data()) {
      @if (kpiWidgets().length > 0) {
        <div class="kpi-grid">
          @for (w of kpiWidgets(); track w.id) {
            <div class="card kpi">
              <div class="kpi-label">{{ w.titleKey ? (w.titleKey | t:w.title) : w.title }}</div>
              @if (w.metricKey === 'openLeads') {
                <div class="kpi-val">{{ data()!.kpis.openLeads }}</div>
                <div class="kpi-sub">{{ data()!.kpis.totalLeads }} / {{ data()!.kpis.convertedLeads }}</div>
              } @else if (w.metricKey === 'pipelineValue') {
                <div class="kpi-val">{{ data()!.kpis.pipelineValue | number:'1.0-0' }} Kč</div>
                <div class="kpi-sub">{{ data()!.kpis.weightedPipeline | number:'1.0-0' }} Kč</div>
              } @else if (w.metricKey === 'wonValue') {
                <div class="kpi-val green">{{ data()!.kpis.wonValue | number:'1.0-0' }} Kč</div>
                <div class="kpi-sub">{{ data()!.kpis.totalOpportunities }}</div>
              } @else if (w.metricKey === 'plannedActivities') {
                <div class="kpi-val">{{ data()!.kpis.plannedActivities }}</div>
                <div class="kpi-sub">KPI</div>
              }
            </div>
          }
        </div>
      }

      @if (panelWidgets().length > 0) {
        <div class="form-grid mt-3" [ngClass]="'cols-' + (screen()?.config?.columns || 2)">
          @for (w of panelWidgets(); track w.id) {
            @if (w.type === 'FUNNEL') {
              <div class="card">
                <div class="card-header">
                  <h3>{{ w.titleKey ? (w.titleKey | t:'Pipeline podle fází') : w.title }}</h3>
                  <a routerLink="/reports" class="btn btn-sm">{{ 'dashboard.all_reports' | t:'Všechny reporty' }}</a>
                </div>
                <div class="funnel">
                  @for (s of data()!.stageBreakdown; track s.code) {
                    <div class="funnel-row">
                      <div class="funnel-meta">
                        <span class="stage-dot" [style.background]="s.color"></span>
                        <strong>{{ s.name }}</strong>
                        <span class="muted">({{ s.count }}×)</span>
                        <span class="funnel-val">{{ s.value | number:'1.0-0' }} Kč</span>
                      </div>
                      <div class="bar-bg">
                        <div class="bar-fill" [style.background]="s.color" [style.width.%]="barWidth(s.value)"></div>
                      </div>
                    </div>
                  }
                </div>
              </div>
            } @else if (w.type === 'AUDIT') {
              <div class="card">
                <div class="card-header">
                  <h3>{{ w.titleKey ? (w.titleKey | t:'Poslední audit log') : w.title }}</h3>
                </div>
                <div class="table-wrap">
                  <table class="data-table">
                    <thead>
                      <tr>
                        <th class="sortable" [class.sorted]="auditSort()?.column === 'username'" (click)="sortAudit('username')">
                          {{ 'dashboard.audit_user' | t:'Uživatel' }}<span class="sort-indicator">{{ ind('username') }}</span>
                        </th>
                        <th class="sortable" [class.sorted]="auditSort()?.column === 'action'" (click)="sortAudit('action')">
                          {{ 'dashboard.audit_action' | t:'Akce' }}<span class="sort-indicator">{{ ind('action') }}</span>
                        </th>
                        <th class="sortable" [class.sorted]="auditSort()?.column === 'entityName'" (click)="sortAudit('entityName')">
                          {{ 'dashboard.audit_entity' | t:'Entita' }}<span class="sort-indicator">{{ ind('entityName') }}</span>
                        </th>
                        <th class="sortable" [class.sorted]="auditSort()?.column === 'createdAt'" (click)="sortAudit('createdAt')">
                          {{ 'dashboard.audit_time' | t:'Čas' }}<span class="sort-indicator">{{ ind('createdAt') }}</span>
                        </th>
                      </tr>
                    </thead>
                    <tbody>
                      @for (a of sortedAudit(); track $index) {
                        <tr>
                          <td><strong>{{ a.username }}</strong></td>
                          <td><span class="badge badge-blue">{{ a.action }}</span></td>
                          <td class="mono">{{ a.entityName }}</td>
                          <td class="muted">{{ a.createdAt | date:'dd.MM HH:mm' }}</td>
                        </tr>
                      } @empty {
                        <tr><td colspan="4" class="muted">{{ 'dashboard.no_events' | t:'Zatím žádné události.' }}</td></tr>
                      }
                    </tbody>
                  </table>
                </div>
              </div>
            }
          }
        </div>
      }
    }
  `,
  styles: [`
    .kpi-grid { display: grid; grid-template-columns: repeat(auto-fit, minmax(220px, 1fr)); gap: 14px; }
    .kpi { padding: 18px; }
    .kpi-label { font-size: 12px; color: var(--text-muted); font-weight: 600; text-transform: uppercase; letter-spacing: 0.03em; }
    .kpi-val { font-size: 26px; font-weight: 700; margin: 6px 0 4px; color: var(--text); }
    .kpi-val.green { color: var(--success); }
    .kpi-sub { font-size: 12px; color: var(--text-muted); }
    .funnel { display: flex; flex-direction: column; gap: 12px; }
    .funnel-meta { display: flex; align-items: center; gap: 8px; margin-bottom: 5px; font-size: 13px; }
    .funnel-val { margin-left: auto; font-weight: 600; }
    .stage-dot { width: 10px; height: 10px; border-radius: 999px; }
    .bar-bg { height: 10px; background: #e2e8f0; border-radius: 999px; overflow: hidden; }
    .bar-fill { height: 100%; border-radius: 999px; transition: width 0.3s ease; min-width: 2%; }
  `]
})
export class DashboardComponent implements OnInit {
  data = signal<any>(null);
  screen = signal<any>(null);
  error = signal('');
  auditSort = signal<TableSortState | null>(null);
  sortedAudit = computed(() => sortRows<any>(this.data()?.recentAudit || [], this.auditSort()));
  private maxValue = 1;

  ind(col: string): string { return sortIndicator(this.auditSort(), col); }
  sortAudit(col: string): void { this.auditSort.set(toggleSort(this.auditSort(), col)); }

  constructor(private api: ApiService, public auth: AuthService) {}

  async ngOnInit(): Promise<void> {
    try {
      const [d, scr] = await Promise.all([
        this.api.dashboard(),
        this.api.getScreen('dashboard').catch(() => null)
      ]);
      this.maxValue = Math.max(1, ...((d.stageBreakdown ?? []).map((s: any) => Number(s.value || 0))));
      this.data.set(d);
      this.screen.set(scr);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst dashboard.');
    }
  }

  kpiWidgets(): any[] {
    const cfg = this.screen()?.config;
    if (cfg?.showKpiRow === false) return [];
    const list: any[] = cfg?.widgets ?? [
      { id: 'kpi_open_leads', type: 'KPI', titleKey: 'dashboard.kpi_open_leads', metricKey: 'openLeads', visible: true, order: 10 },
      { id: 'kpi_pipeline', type: 'KPI', titleKey: 'dashboard.kpi_pipeline', metricKey: 'pipelineValue', visible: true, order: 20 },
      { id: 'kpi_won', type: 'KPI', titleKey: 'dashboard.kpi_won', metricKey: 'wonValue', visible: true, order: 30 },
      { id: 'kpi_activities', type: 'KPI', titleKey: 'dashboard.kpi_activities', metricKey: 'plannedActivities', visible: true, order: 40 }
    ];
    return list.filter(w => w.type === 'KPI' && w.visible !== false).sort((a, b) => (a.order ?? 0) - (b.order ?? 0));
  }

  panelWidgets(): any[] {
    const list: any[] = this.screen()?.config?.widgets ?? [
      { id: 'funnel', type: 'FUNNEL', titleKey: 'dashboard.funnel_title', visible: true, order: 50 },
      { id: 'audit', type: 'AUDIT', titleKey: 'dashboard.audit_title', visible: true, order: 60 }
    ];
    return list.filter(w => w.type !== 'KPI' && w.visible !== false).sort((a, b) => (a.order ?? 0) - (b.order ?? 0));
  }

  visibleActions(): any[] {
    const list: any[] = this.screen()?.config?.actions ?? [
      { labelKey: 'dashboard.open_pipeline', route: '/pipeline', variant: 'default', visible: true },
      { labelKey: 'dashboard.new_lead', route: '/data/lead/new', variant: 'primary', visible: true }
    ];
    return list.filter(a => a.visible !== false);
  }

  barWidth(v: any): number {
    return Math.min(100, Math.round((Number(v || 0) / this.maxValue) * 100));
  }
}
