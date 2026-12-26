import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { MetaEntityBundle, MetaField } from '../../core/models';
import { TranslatePipe } from '../../shared/translate.pipe';

@Component({
  selector: 'app-entity-list',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule, TranslatePipe],
  template: `
    <div class="page-header">
      <div>
        <h1>{{ screen()?.title || entity()?.pluralName || entityName() }}</h1>
        <div class="page-subtitle">
          {{ screen()?.subtitle || entity()?.description || '' }}
          @if (entity()) {
            · <span class="mono">{{ entity()!.tableName }}</span> · v{{ entity()!.currentVersion }}
          }
        </div>
      </div>
      <div class="toolbar">
        @if (cfg().showSearch !== false) {
          <input class="search-input" type="text" [(ngModel)]="search" (keyup.enter)="reload(0)" [placeholder]="'common.search' | t:'Hledat…'" />
          <button class="btn" (click)="reload(0)">{{ 'common.search_btn' | t:'Hledat' }}</button>
        }
        @if (cfg().showNewButton !== false && auth.can(entity()?.moduleCode, 'create')) {
          <a [routerLink]="['/data', entityName(), 'new']" class="btn btn-primary">{{ 'common.new_record' | t:'+ Nový záznam' }}</a>
        }
        @if (auth.can('screen_designer', 'update')) {
          <a routerLink="/designers/screens" [queryParams]="{ code: 'list_' + entityName() }" class="btn btn-sm">
            ⚙ {{ 'common.customize_screen' | t:'Upravit obrazovku' }}
          </a>
        }
      </div>
    </div>

    @if (error()) {
      <div class="alert alert-error">{{ error() }}</div>
    }

    <div class="card">
      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              @for (col of visibleFields(); track col.fieldName) {
                <th>{{ col.displayName }}</th>
              }
              <th class="text-right">{{ 'common.actions' | t:'Akce' }}</th>
            </tr>
          </thead>
          <tbody>
            @for (row of rows(); track row.id) {
              <tr>
                @for (col of visibleFields(); track col.fieldName) {
                  <td>
                    @if (col.dataType === 'BOOLEAN') {
                      <span class="badge" [class.badge-green]="row[col.fieldName]" [class.badge-red]="!row[col.fieldName]">
                        {{ row[col.fieldName] ? ('common.yes' | t:'Ano') : ('common.no' | t:'Ne') }}
                      </span>
                    } @else if (col.dataType === 'ENUM') {
                      <span class="badge badge-blue">{{ row[col.fieldName] }}</span>
                    } @else if (col.fieldName === entity()?.displayField) {
                      <a [routerLink]="['/data', entityName(), row.id]"><strong>{{ row[col.fieldName] }}</strong></a>
                    } @else {
                      {{ formatValue(row[col.fieldName], col) }}
                    }
                  </td>
                }
                <td class="text-right">
                  <div class="flex gap-2" style="justify-content:flex-end">
                    <a class="btn btn-sm" [routerLink]="['/data', entityName(), row.id]">{{ 'common.detail' | t:'Detail' }}</a>
                    @if (cfg().showDeleteButton !== false && auth.can(entity()?.moduleCode, 'delete')) {
                      <button class="btn btn-sm btn-danger" (click)="remove(row)">{{ 'common.delete' | t:'Smazat' }}</button>
                    }
                  </div>
                </td>
              </tr>
            } @empty {
              <tr><td [attr.colspan]="visibleFields().length + 1" class="muted">{{ 'common.no_records' | t:'Žádné záznamy nenalezeny.' }}</td></tr>
            }
          </tbody>
        </table>
      </div>

      <div class="pager">
        <span class="muted">{{ 'common.total_records' | t:'Celkem záznamů' }}: {{ total() }} · {{ 'common.page' | t:'Stránka' }} {{ page() + 1 }}</span>
        <div class="flex gap-2">
          <button class="btn btn-sm" [disabled]="page() === 0" (click)="reload(page() - 1)">{{ 'common.prev' | t:'← Předchozí' }}</button>
          <button class="btn btn-sm" [disabled]="(page() + 1) * pageSize >= total()" (click)="reload(page() + 1)">{{ 'common.next' | t:'Další →' }}</button>
        </div>
      </div>
    </div>
  `,
  styles: [`
    .search-input {
      padding: 7px 11px; border: 1px solid var(--border-strong); border-radius: 6px;
      font-size: 13px; width: 220px; background: #fff;
    }
    .pager {
      display: flex; justify-content: space-between; align-items: center;
      margin-top: 14px; padding-top: 12px; border-top: 1px solid var(--border); font-size: 12px;
    }
  `]
})
export class EntityListComponent implements OnInit {
  entityName = signal('');
  entity = signal<MetaEntityBundle | null>(null);
  screen = signal<any>(null);
  visibleFields = signal<MetaField[]>([]);
  rows = signal<any[]>([]);
  total = signal(0);
  page = signal(0);
  pageSize = 20;
  search = '';
  error = signal('');

  constructor(private route: ActivatedRoute, private api: ApiService, public auth: AuthService) {}

  cfg(): any {
    return this.screen()?.config ?? {};
  }

  ngOnInit(): void {
    this.route.paramMap.subscribe(async params => {
      const name = params.get('entityName') ?? 'lead';
      this.entityName.set(name);
      this.search = '';
      await this.loadEntity(name);
      await this.reload(0);
    });
  }

  async loadEntity(name: string): Promise<void> {
    this.error.set('');
    try {
      const [meta, scr] = await Promise.all([
        this.api.getEntity(name),
        this.api.getScreen('list_' + name).catch(() => null)
      ]);
      this.entity.set(meta);
      this.screen.set(scr);
      const customCols: string[] | undefined = scr?.config?.columns;
      if (customCols?.length) {
        const ordered = customCols
          .map(col => meta.fields.find(f => f.fieldName === col))
          .filter((f): f is MetaField => !!f);
        this.visibleFields.set(ordered.length ? ordered : meta.fields.filter(f => f.listVisible).slice(0, 8));
      } else {
        this.visibleFields.set(meta.fields.filter(f => f.listVisible).slice(0, 8));
      }
      this.pageSize = Number(scr?.config?.pageSize || 20);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst metadata entity.');
    }
  }

  async reload(pageNo: number): Promise<void> {
    this.page.set(pageNo);
    try {
      const res = await this.api.listData(this.entityName(), {
        page: pageNo,
        size: this.pageSize,
        search: this.search,
        sortBy: this.cfg().defaultSortBy,
        sortDir: this.cfg().defaultSortDir || 'desc'
      });
      this.rows.set(res.content);
      this.total.set(res.totalElements);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst záznamy.');
    }
  }

  async remove(row: any): Promise<void> {
    if (!confirm('Opravdu chcete záznam smazat?')) return;
    try {
      await this.api.deleteRecord(this.entityName(), row.id);
      await this.reload(this.page());
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Smazání selhalo.');
    }
  }

  formatValue(val: any, col: MetaField): string {
    if (val === null || val === undefined || val === '') return '—';
    if (col.dataType === 'DECIMAL') {
      const n = Number(val);
      return Number.isFinite(n) ? n.toLocaleString('cs-CZ') : String(val);
    }
    if (col.dataType === 'UUID_REF') {
      return String(val).slice(0, 8) + '…';
    }
    return String(val);
  }
}
