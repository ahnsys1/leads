import { Component, OnDestroy, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, RouterModule } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { Subscription } from 'rxjs';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { DiscussionSocketService } from '../../core/discussion-socket.service';
import { MetaEntityBundle, MetaField } from '../../core/models';
import { TranslatePipe } from '../../shared/translate.pipe';
import { TableSortState, sortIndicator, toggleSort } from '../../shared/table-sort';
import { OpportunityChatModalComponent } from '../../shared/opportunity-chat-modal.component';

@Component({
  selector: 'app-entity-list',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule, TranslatePipe, OpportunityChatModalComponent],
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
          @if (searchFieldOptions().length > 0) {
            <div class="search-chips">
              @for (sf of searchFieldOptions(); track sf.fieldName) {
                <button type="button"
                        class="search-chip"
                        [class.selected]="selectedSearchFields().has(sf.fieldName)"
                        [attr.aria-pressed]="selectedSearchFields().has(sf.fieldName)"
                        (click)="toggleSearchField(sf.fieldName)">
                  <span>{{ sf.displayName }}</span>
                  @if (selectedSearchFields().has(sf.fieldName)) {
                    <span class="chip-close" aria-hidden="true">×</span>
                  }
                </button>
              }
            </div>
          }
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
                <th class="sortable"
                    [class.sorted]="sortState()?.column === col.fieldName"
                    (click)="sortBy(col.fieldName)">
                  {{ col.displayName }}<span class="sort-indicator">{{ indicator(col.fieldName) }}</span>
                </th>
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
                    @if (entityName() === 'opportunity' || entityName() === 'lead') {
                      <button type="button"
                              class="btn btn-sm"
                              [class.btn-chat-blue]="!hasUnreadChat(row.id)"
                              [class.btn-chat-red]="hasUnreadChat(row.id)"
                              (click)="openChat(row)">
                        💬 Diskuze
                        @if (unreadChatCount(row.id) > 0) {
                          <span>({{ unreadChatCount(row.id) }})</span>
                        }
                      </button>
                    }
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

    @if (activeChatTarget(); as target) {
      <app-opportunity-chat-modal
        [entityType]="target.type"
        [entityId]="target.id"
        [entityName]="target.name"
        (statusChanged)="onChatRead($event)"
        (close)="closeChat()">
      </app-opportunity-chat-modal>
    }
  `,
  styles: [`
    .search-chips { display: flex; flex-wrap: wrap; gap: 6px; align-items: center; }
    .search-chip {
      display: inline-flex; align-items: center; gap: 6px;
      padding: 6px 12px; border-radius: 999px;
      border: 1px solid var(--border-strong); background: #f8fafc; color: var(--text);
      font-size: 12px; font-weight: 500; line-height: 1;
      cursor: pointer; user-select: none;
      transition: background 0.15s, border-color 0.15s, color 0.15s;
    }
    .search-chip:hover { background: #e2e8f0; border-color: #94a3b8; }
    .search-chip.selected {
      background: var(--primary); color: #fff; border-color: var(--primary);
    }
    .search-chip.selected:hover { background: #1d4ed8; border-color: #1d4ed8; }
    .chip-close { font-size: 14px; line-height: 1; opacity: 0.85; }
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
export class EntityListComponent implements OnInit, OnDestroy {
  entityName = signal('');
  entity = signal<MetaEntityBundle | null>(null);
  screen = signal<any>(null);
  visibleFields = signal<MetaField[]>([]);
  searchFieldOptions = signal<MetaField[]>([]);
  selectedSearchFields = signal<Set<string>>(new Set());
  rows = signal<any[]>([]);
  total = signal(0);
  page = signal(0);
  pageSize = 20;
  search = '';
  error = signal('');
  sortState = signal<TableSortState | null>(null);
  chatStatusMap = signal<Record<string, { unreadCount: number; hasUnread: boolean }>>({});
  activeChatTarget = signal<{ type: 'lead' | 'opportunity'; id: string; name: string } | null>(null);
  private wsSub: Subscription | null = null;

  constructor(private route: ActivatedRoute, private api: ApiService, public auth: AuthService, private socket: DiscussionSocketService) {}

  cfg(): any {
    return this.screen()?.config ?? {};
  }

  ngOnInit(): void {
    this.route.paramMap.subscribe(async params => {
      const name = params.get('entityName') ?? 'lead';
      this.entityName.set(name);
      this.search = '';
      this.selectedSearchFields.set(new Set());
      await this.loadEntity(name);
      await this.reload(0);
      this.setupChatPolling();
    });
  }

  ngOnDestroy(): void {
    this.stopChatPolling();
  }

  hasUnreadChat(id: string): boolean {
    return !!this.chatStatusMap()[id]?.hasUnread;
  }

  unreadChatCount(id: string): number {
    return Number(this.chatStatusMap()[id]?.unreadCount || 0);
  }

  openChat(row: any): void {
    const type: 'lead' | 'opportunity' = this.entityName() === 'lead' ? 'lead' : 'opportunity';
    this.activeChatTarget.set({ type, id: String(row.id), name: String(row.name || row.title || row.id) });
  }

  closeChat(): void {
    this.activeChatTarget.set(null);
    void this.refreshChatStatuses();
  }

  onChatRead(_entityId: string): void {
    void this.refreshChatStatuses();
  }

  private setupChatPolling(): void {
    this.stopChatPolling();
    this.chatStatusMap.set({});
    if (this.entityName() === 'opportunity' || this.entityName() === 'lead') {
      void this.refreshChatStatuses();
      this.socket.connect();
      this.wsSub = this.socket.events$.subscribe(() => {
        void this.refreshChatStatuses();
      });
    }
  }

  private stopChatPolling(): void {
    if (this.wsSub) {
      this.wsSub.unsubscribe();
      this.wsSub = null;
      this.socket.disconnect();
    }
  }

  private async refreshChatStatuses(): Promise<void> {
    const entity = this.entityName();
    if (entity !== 'opportunity' && entity !== 'lead') return;
    const ids = this.rows().map(r => String(r.id)).filter(Boolean);
    if (!ids.length) {
      this.chatStatusMap.set({});
      return;
    }
    try {
      const map = await this.api.getDiscussionStatus(entity, ids);
      this.chatStatusMap.set(map);
    } catch {
      // Ignore transient poll errors
    }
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
      const configuredSearchFields: string[] | undefined = scr?.config?.search_fields;
      if (Array.isArray(configuredSearchFields) && configuredSearchFields.length > 0) {
        const orderedSearch = configuredSearchFields
          .map(col => meta.fields.find(f => f.fieldName === col))
          .filter((f): f is MetaField => !!f);
        this.searchFieldOptions.set(orderedSearch);
      } else if (!Array.isArray(configuredSearchFields) && !meta.systemEntity) {
        this.searchFieldOptions.set(meta.fields.filter(f => f.listVisible));
      } else {
        this.searchFieldOptions.set([]);
      }
      this.pageSize = Number(scr?.config?.pageSize || 20);
      this.sortState.set(scr?.config?.defaultSortBy
        ? { column: scr.config.defaultSortBy, dir: scr.config.defaultSortDir === 'asc' ? 'asc' : 'desc' }
        : null);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst metadata entity.');
    }
  }

  toggleSearchField(fieldName: string): void {
    const next = new Set(this.selectedSearchFields());
    if (next.has(fieldName)) next.delete(fieldName);
    else next.add(fieldName);
    this.selectedSearchFields.set(next);
    if (this.search.trim()) {
      void this.reload(0);
    }
  }

  indicator(col: string): string {
    return sortIndicator(this.sortState(), col);
  }

  async sortBy(col: string): Promise<void> {
    this.sortState.set(toggleSort(this.sortState(), col, 'asc'));
    await this.reload(0);
  }

  async reload(pageNo: number): Promise<void> {
    this.page.set(pageNo);
    try {
      const selected = Array.from(this.selectedSearchFields());
      const sort = this.sortState();
      const res = await this.api.listData(this.entityName(), {
        page: pageNo,
        size: this.pageSize,
        search: this.search,
        searchFields: selected.length > 0 ? selected : undefined,
        sortBy: sort?.column ?? this.cfg().defaultSortBy,
        sortDir: sort?.dir ?? (this.cfg().defaultSortDir || 'desc')
      });
      this.rows.set(res.content);
      this.total.set(res.totalElements);
      if (this.entityName() === 'opportunity' || this.entityName() === 'lead') {
        void this.refreshChatStatuses();
      }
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
