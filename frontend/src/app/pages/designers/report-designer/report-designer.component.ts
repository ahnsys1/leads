import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../../core/api.service';
import { MetaEntityBundle } from '../../../core/models';
import { VersionHistoryComponent } from '../../../shared/version-history.component';

@Component({
  selector: 'app-report-designer',
  standalone: true,
  imports: [CommonModule, FormsModule, VersionHistoryComponent],
  template: `
    <div class="page-header">
      <div>
        <h1>Report Designer</h1>
        <div class="page-subtitle">Definujte vlastní reporty nad libovolnou entitou v metadatech.</div>
      </div>
      <div class="toolbar">
        <button class="btn" (click)="newReport()">+ Nový report</button>
        <button class="btn btn-primary" (click)="save(true)">Publikovat report</button>
      </div>
    </div>

    @if (error()) { <div class="alert alert-error">{{ error() }}</div> }
    @if (message()) { <div class="alert alert-success">{{ message() }}</div> }

    <div class="designer-grid">
      <div class="card list-panel">
        <h3 class="mb-2">Uložené reporty</h3>
        @for (r of reports(); track r.reportCode) {
          <button class="item-btn" [class.active]="reportCode === r.reportCode" (click)="select(r)">
            <strong>{{ r.name }}</strong>
            <div class="mono muted">{{ r.entityName }} · {{ r.metricType }} · v{{ r.currentVersion }}</div>
          </button>
        }
      </div>

      <div>
        <div class="card">
          <div class="form-grid cols-3">
            <div class="field"><label>Kód reportu</label><input [(ngModel)]="reportCode" /></div>
            <div class="field"><label>Název</label><input [(ngModel)]="name" /></div>
            <div class="field">
              <label>Entita</label>
              <select [(ngModel)]="entityName" (ngModelChange)="loadFields($event)">
                @for (e of entities(); track e.entityName) {
                  <option [value]="e.entityName">{{ e.displayName }}</option>
                }
              </select>
            </div>
            <div class="field">
              <label>Typ grafu</label>
              <select [(ngModel)]="chartType">
                <option value="BAR">BAR</option>
                <option value="PIE">PIE</option>
                <option value="KPI">KPI</option>
                <option value="TABLE">TABLE</option>
              </select>
            </div>
            <div class="field">
              <label>Seskupit podle pole</label>
              <select [(ngModel)]="groupByField">
                <option value="">-- bez seskupení --</option>
                @for (f of fields(); track f.fieldName) {
                  <option [value]="f.fieldName">{{ f.displayName }} ({{ f.fieldName }})</option>
                }
              </select>
            </div>
            <div class="field">
              <label>Metrika</label>
              <select [(ngModel)]="metricType">
                <option value="COUNT">COUNT</option>
                <option value="SUM">SUM</option>
                <option value="AVG">AVG</option>
              </select>
            </div>
            @if (metricType !== 'COUNT') {
              <div class="field">
                <label>Pole metriky</label>
                <select [(ngModel)]="metricField">
                  @for (f of fields(); track f.fieldName) {
                    <option [value]="f.fieldName">{{ f.displayName }} ({{ f.fieldName }})</option>
                  }
                </select>
              </div>
            }
          </div>
          <div class="field mt-2"><label>Popis</label><input [(ngModel)]="description" /></div>
        </div>

        @if (reportCode) {
          <div class="mt-2">
            <app-version-history
              artifactType="REPORT"
              [artifactKey]="reportCode"
              [refreshToken]="verRefresh()"
              (applied)="loadAll()">
            </app-version-history>
          </div>
        }
      </div>
    </div>
  `,
  styles: [`
    .designer-grid { display: grid; grid-template-columns: 260px 1fr; gap: 16px; align-items: start; }
    @media (max-width: 960px) { .designer-grid { grid-template-columns: 1fr; } }
    .list-panel { padding: 14px; display: flex; flex-direction: column; gap: 6px; }
    .item-btn { text-align: left; padding: 10px 12px; border-radius: 7px; border: 1px solid var(--border); background: #fff; cursor: pointer; }
    .item-btn.active { border-color: var(--primary); background: var(--primary-soft); }
  `]
})
export class ReportDesignerComponent implements OnInit {
  entities = signal<MetaEntityBundle[]>([]);
  reports = signal<any[]>([]);
  fields = signal<any[]>([]);
  verRefresh = signal(0);
  error = signal('');
  message = signal('');

  reportCode = '';
  name = '';
  description = '';
  entityName = 'lead';
  chartType = 'BAR';
  groupByField = 'status';
  metricType = 'COUNT';
  metricField = '';

  constructor(private api: ApiService) {}

  async ngOnInit(): Promise<void> {
    await this.loadAll();
  }

  async loadAll(): Promise<void> {
    const [ents, reps] = await Promise.all([this.api.listEntities(), this.api.listReports()]);
    this.entities.set(ents);
    this.reports.set(reps);
    if (reps.length) {
      await this.select(reps.find(r => r.reportCode === this.reportCode) ?? reps[0]);
    }
  }

  async select(r: any): Promise<void> {
    this.reportCode = r.reportCode;
    this.name = r.name;
    this.description = r.description ?? '';
    this.entityName = r.entityName;
    this.chartType = r.chartType;
    this.groupByField = r.groupByField ?? '';
    this.metricType = r.metricType;
    this.metricField = r.metricField ?? '';
    await this.loadFields(r.entityName);
    this.verRefresh.update(v => v + 1);
  }

  async loadFields(entityName: string): Promise<void> {
    const b = await this.api.getEntity(entityName);
    this.fields.set(b.fields);
  }

  newReport(): void {
    this.reportCode = 'rep_custom_' + Math.floor(Math.random() * 1000);
    this.name = 'Nový report';
    this.description = '';
    this.chartType = 'BAR';
    this.metricType = 'COUNT';
  }

  async save(publish: boolean): Promise<void> {
    this.error.set('');
    this.message.set('');
    try {
      const res = await this.api.saveReport({
        reportCode: this.reportCode,
        name: this.name,
        description: this.description,
        entityName: this.entityName,
        chartType: this.chartType,
        groupByField: this.groupByField,
        metricType: this.metricType,
        metricField: this.metricField
      }, publish);
      this.message.set(`Report uložen jako verze v${res.version.versionNumber}.`);
      await this.loadAll();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení reportu selhalo.');
    }
  }
}
