import { Component, EventEmitter, Input, OnChanges, Output, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ApiService } from '../core/api.service';
import { MetaVersion } from '../core/models';
import { TableSortState, sortIndicator, sortRows, toggleSort } from './table-sort';

@Component({
  selector: 'app-version-history',
  standalone: true,
  imports: [CommonModule],
  template: `
    <div class="card">
      <div class="card-header">
        <div>
          <h3>Historie verzí ({{ artifactType }}: <span class="mono">{{ artifactKey }}</span>)</h3>
          <div class="page-subtitle">Umožňuje vrátit se ke starší verzi nebo aktivovat novější návrh.</div>
        </div>
        <button class="btn btn-sm" (click)="load()">Obnovit</button>
      </div>

      @if (error()) {
        <div class="alert alert-error">{{ error() }}</div>
      }
      @if (message()) {
        <div class="alert alert-success">{{ message() }}</div>
      }

      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th class="sortable" [class.sorted]="sortState()?.column === 'versionNumber'" (click)="sortBy('versionNumber')">
                Verze<span class="sort-indicator">{{ ind('versionNumber') }}</span>
              </th>
              <th class="sortable" [class.sorted]="sortState()?.column === 'status'" (click)="sortBy('status')">
                Stav<span class="sort-indicator">{{ ind('status') }}</span>
              </th>
              <th class="sortable" [class.sorted]="sortState()?.column === 'changeSummary'" (click)="sortBy('changeSummary')">
                Popis změny<span class="sort-indicator">{{ ind('changeSummary') }}</span>
              </th>
              <th class="sortable" [class.sorted]="sortState()?.column === 'createdBy'" (click)="sortBy('createdBy')">
                Autor<span class="sort-indicator">{{ ind('createdBy') }}</span>
              </th>
              <th class="sortable" [class.sorted]="sortState()?.column === 'createdAt'" (click)="sortBy('createdAt')">
                Vytvořeno<span class="sort-indicator">{{ ind('createdAt') }}</span>
              </th>
              <th class="text-right">Akce</th>
            </tr>
          </thead>
          <tbody>
            @for (v of sortedVersions(); track v.id) {
              <tr>
                <td><strong>v{{ v.versionNumber }}</strong></td>
                <td>
                  <span class="badge"
                        [class.badge-green]="v.status === 'PUBLISHED'"
                        [class.badge-amber]="v.status === 'DRAFT'">
                    {{ v.status }}
                  </span>
                </td>
                <td>{{ v.changeSummary }}</td>
                <td class="muted">{{ v.createdBy }}</td>
                <td class="muted">{{ v.createdAt | date:'dd.MM.yyyy HH:mm' }}</td>
                <td class="text-right">
                  <div class="flex gap-2" style="justify-content:flex-end">
                    <button class="btn btn-sm" (click)="preview.set(preview()?.id === v.id ? null : v)">JSON</button>
                    @if (v.status !== 'PUBLISHED') {
                      <button class="btn btn-sm btn-primary" (click)="apply(v)">Aplikovat / Rollback</button>
                    }
                  </div>
                </td>
              </tr>
            } @empty {
              <tr><td colspan="6" class="muted">Zatím žádné verze.</td></tr>
            }
          </tbody>
        </table>
      </div>

      @if (preview()) {
        <div class="mt-2">
          <div class="flex justify-between items-center mb-2">
            <strong>Snapshot v{{ preview()!.versionNumber }}</strong>
            <button class="btn btn-sm" (click)="preview.set(null)">Zavřít</button>
          </div>
          <pre class="json-box">{{ preview()!.payload | json }}</pre>
        </div>
      }
    </div>
  `,
  styles: [`
    .json-box {
      background: #0f172a; color: #e2e8f0; padding: 12px; border-radius: 8px;
      max-height: 280px; overflow: auto; font-size: 11px; margin: 0;
    }
  `]
})
export class VersionHistoryComponent implements OnChanges {
  @Input({ required: true }) artifactType!: string;
  @Input({ required: true }) artifactKey!: string;
  @Input() refreshToken = 0;
  @Output() applied = new EventEmitter<void>();

  versions = signal<MetaVersion[]>([]);
  sortState = signal<TableSortState | null>(null);
  sortedVersions = computed(() => sortRows(this.versions(), this.sortState()));
  preview = signal<MetaVersion | null>(null);
  error = signal('');
  message = signal('');

  ind(col: string): string { return sortIndicator(this.sortState(), col); }
  sortBy(col: string): void { this.sortState.set(toggleSort(this.sortState(), col)); }

  constructor(private api: ApiService) {}

  ngOnChanges(): void {
    if (this.artifactType && this.artifactKey) {
      this.load();
    }
  }

  async load(): Promise<void> {
    this.error.set('');
    try {
      const data = await this.api.listVersions(this.artifactType, this.artifactKey);
      this.versions.set(data);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst verze.');
    }
  }

  async apply(v: MetaVersion): Promise<void> {
    this.error.set('');
    this.message.set('');
    try {
      await this.api.applyVersion(v.id);
      this.message.set(`Verze v${v.versionNumber} byla úspěšně aplikována.`);
      await this.load();
      this.applied.emit();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Aktivace verze selhala.');
    }
  }
}
