import { Component, EventEmitter, Input, OnChanges, Output, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ApiService } from '../core/api.service';
import { MetaVersion } from '../core/models';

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
              <th>Verze</th>
              <th>Stav</th>
              <th>Popis změny</th>
              <th>Autor</th>
              <th>Vytvořeno</th>
              <th class="text-right">Akce</th>
            </tr>
          </thead>
          <tbody>
            @for (v of versions(); track v.id) {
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
  preview = signal<MetaVersion | null>(null);
  error = signal('');
  message = signal('');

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
