import { Component, OnInit, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../../core/api.service';
import { TableSortState, sortIndicator, sortRows, toggleSort } from '../../../shared/table-sort';

@Component({
  selector: 'app-deployments',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="page-header">
      <div>
        <h1>Verze a nasazení metadat</h1>
        <div class="page-subtitle">Export/import kompletního balíčku metadat (tabulky, formuláře, workflow, reporty) a historie nasazení.</div>
      </div>
      <div class="toolbar">
        <button class="btn btn-primary" (click)="exportBundle()">Exportovat metadata (JSON)</button>
      </div>
    </div>

    @if (error()) { <div class="alert alert-error">{{ error() }}</div> }
    @if (message()) { <div class="alert alert-success">{{ message() }}</div> }

    <div class="form-grid cols-2">
      <div class="card">
        <h3 class="mb-2">Import a nasazení balíčku</h3>
        <div class="field">
          <label>Vložte exportovaný JSON balíček metadat</label>
          <textarea rows="8" class="mono" [(ngModel)]="bundleJson" placeholder='{"forms":[...],"workflows":[...],"reports":[...]}'></textarea>
        </div>
        <button class="btn btn-primary btn-sm mt-2" (click)="importBundle()">Importovat a nasadit</button>
      </div>

      <div class="card">
        <h3 class="mb-2">Poslední nasazení</h3>
        <div class="table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th class="sortable" [class.sorted]="sortState()?.column === 'deploymentCode'" (click)="sortBy('deploymentCode')">
                  Kód<span class="sort-indicator">{{ ind('deploymentCode') }}</span>
                </th>
                <th class="sortable" [class.sorted]="sortState()?.column === 'deploymentType'" (click)="sortBy('deploymentType')">
                  Typ<span class="sort-indicator">{{ ind('deploymentType') }}</span>
                </th>
                <th class="sortable" [class.sorted]="sortState()?.column === 'status'" (click)="sortBy('status')">
                  Stav<span class="sort-indicator">{{ ind('status') }}</span>
                </th>
                <th class="sortable" [class.sorted]="sortState()?.column === 'summary'" (click)="sortBy('summary')">
                  Popis<span class="sort-indicator">{{ ind('summary') }}</span>
                </th>
                <th class="sortable" [class.sorted]="sortState()?.column === 'executedAt'" (click)="sortBy('executedAt')">
                  Čas<span class="sort-indicator">{{ ind('executedAt') }}</span>
                </th>
              </tr>
            </thead>
            <tbody>
              @for (d of sortedDeployments(); track d.id) {
                <tr>
                  <td class="mono">{{ d.deploymentCode }}</td>
                  <td><span class="badge badge-blue">{{ d.deploymentType }}</span></td>
                  <td><span class="badge badge-green">{{ d.status }}</span></td>
                  <td>{{ d.summary }}</td>
                  <td class="muted">{{ d.executedAt | date:'dd.MM HH:mm' }}</td>
                </tr>
              } @empty {
                <tr><td colspan="5" class="muted">Zatím žádná nasazení.</td></tr>
              }
            </tbody>
          </table>
        </div>
      </div>
    </div>
  `
})
export class DeploymentsComponent implements OnInit {
  deployments = signal<any[]>([]);
  sortState = signal<TableSortState | null>(null);
  sortedDeployments = computed(() => sortRows(this.deployments(), this.sortState()));
  bundleJson = '';

  ind(col: string): string { return sortIndicator(this.sortState(), col); }
  sortBy(col: string): void { this.sortState.set(toggleSort(this.sortState(), col)); }
  error = signal('');
  message = signal('');

  constructor(private api: ApiService) {}

  async ngOnInit(): Promise<void> {
    await this.load();
  }

  async load(): Promise<void> {
    this.deployments.set(await this.api.listDeployments());
  }

  async exportBundle(): Promise<void> {
    this.error.set('');
    try {
      const bundle = await this.api.exportBundle();
      this.bundleJson = JSON.stringify(bundle, null, 2);
      const blob = new Blob([this.bundleJson], { type: 'application/json' });
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `leads-metadata-bundle-${new Date().toISOString().slice(0, 10)}.json`;
      a.click();
      URL.revokeObjectURL(url);
      this.message.set('Balíček metadat byl exportován.');
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Export selhal.');
    }
  }

  async importBundle(): Promise<void> {
    this.error.set('');
    this.message.set('');
    try {
      const parsed = JSON.parse(this.bundleJson);
      const res = await this.api.importBundle(parsed);
      this.message.set(`Úspěšně nasazeno ${res.imported} artefaktů.`);
      await this.load();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? e?.message ?? 'Import balíčku selhal.');
    }
  }
}
