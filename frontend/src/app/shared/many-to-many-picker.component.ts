import { Component, Input, OnChanges, SimpleChanges, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { ApiService } from '../core/api.service';
import { MetaRelation } from '../core/models';
import { TableSortState, sortIndicator, sortRows, toggleSort } from './table-sort';

@Component({
  selector: 'app-many-to-many-picker',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  template: `
    <div class="card mt-3">
      <div class="card-header">
        <div>
          <div class="title-row">
            <h3>{{ label }}</h3>
            <span class="badge badge-purple">M:N</span>
          </div>
          <div class="page-subtitle">
            Spojovací tabulka <span class="mono">{{ relation.joinTable }}</span>
            · Vlevo vyhledejte a zaškrtněte záznamy, vpravo vidíte aktuálně přiřazený seznam.
          </div>
        </div>
        @if (canEdit) {
          <button type="button" class="btn btn-sm btn-primary" (click)="save()" [disabled]="saving()">
            {{ saving() ? 'Ukládám…' : 'Uložit vazby (' + assignedIds().size + ')' }}
          </button>
        }
      </div>

      @if (error()) { <div class="alert alert-error">{{ error() }}</div> }
      @if (message()) { <div class="alert alert-success">{{ message() }}</div> }

      <div class="mn-grid">
        <!-- LEFT: Search + pagination + selectable list -->
        <div class="mn-panel">
          <h4 class="mb-2">Vyhledat a přidat ({{ otherEntityName }})</h4>
          <div class="mn-search-controls">
            <input [(ngModel)]="searchText"
                   (keydown.enter)="onSearch()"
                   placeholder="Hledat v záznamech…" />
            <button type="button" class="btn btn-sm btn-primary" (click)="onSearch()" [disabled]="loadingList()">
              {{ loadingList() ? 'Hledám…' : 'Hledat' }}
            </button>
            @if (searchText) {
              <button type="button" class="btn btn-sm" (click)="clearSearch()" [disabled]="loadingList()">Zrušit</button>
            }
          </div>

          <div class="mn-pagination">
            <button type="button" class="btn btn-sm" (click)="goToPage(page() - 1)" [disabled]="page() === 0 || loadingList()">
              Předchozí
            </button>
            <span>Strana {{ page() + 1 }} z {{ pageCount }} · {{ total() }} záznamů</span>
            <button type="button" class="btn btn-sm" (click)="goToPage(page() + 1)" [disabled]="page() + 1 >= pageCount || loadingList()">
              Další
            </button>
          </div>

          <div class="table-wrap">
            <table class="data-table">
              <thead>
                <tr>
                  <th style="width: 40px;"></th>
                  <th class="sortable" [class.sorted]="sortState()?.column === 'label'" (click)="sortBy('label')">
                    Záznam<span class="sort-indicator">{{ ind('label') }}</span>
                  </th>
                  <th style="width: 90px;">Detail</th>
                </tr>
              </thead>
              <tbody>
                @for (row of sortedCandidates(); track row.id) {
                  <tr [class.selected-row]="assignedIds().has(row.id)">
                    <td>
                      <input type="checkbox"
                             [disabled]="!canEdit"
                             [checked]="assignedIds().has(row.id)"
                             (change)="toggle(row)" />
                    </td>
                    <td><strong>{{ row.label }}</strong></td>
                    <td>
                      <a [routerLink]="['/data', otherEntityName, row.id]">Otevřít →</a>
                    </td>
                  </tr>
                } @empty {
                  <tr><td colspan="3" class="muted">Žádné záznamy nenalezeny.</td></tr>
                }
              </tbody>
            </table>
          </div>
        </div>

        <!-- RIGHT: Currently assigned list -->
        <div class="mn-panel mn-assigned">
          <div class="assigned-head">
            <h4>Přiřazené položky ({{ assignedItems().length }})</h4>
          </div>
          <div class="assigned-list">
            @for (item of assignedItems(); track item.id) {
              <div class="assigned-item">
                <a [routerLink]="['/data', otherEntityName, item.id]" class="assigned-link">
                  <strong>{{ item.label }}</strong>
                  <span class="mono muted">{{ item.id.slice(0, 8) }}…</span>
                </a>
                @if (canEdit) {
                  <button type="button" class="btn-remove" title="Odebrat vazbu" (click)="remove(item.id)">×</button>
                }
              </div>
            } @empty {
              <div class="muted small empty-assigned">Zatím nejsou přiřazeny žádné položky. Vyberte je vlevo a klikněte na „Uložit vazby“.</div>
            }
          </div>
        </div>
      </div>
    </div>
  `,
  styles: [`
    .title-row { display: flex; align-items: center; gap: 8px; }
    .mn-grid { display: grid; grid-template-columns: 1.2fr 0.8fr; gap: 16px; align-items: start; }
    @media (max-width: 960px) { .mn-grid { grid-template-columns: 1fr; } }
    .mn-panel { background: var(--surface-alt); border: 1px solid var(--border); border-radius: 8px; padding: 12px; }
    .mn-search-controls { display: flex; gap: 8px; margin-bottom: 8px; }
    .mn-search-controls input { flex: 1; min-width: 0; }
    .mn-pagination { display: flex; justify-content: space-between; align-items: center; gap: 8px; margin-bottom: 8px; }
    .mn-pagination span { color: var(--text-muted); font-size: 12px; text-align: center; }
    .selected-row td { background: var(--primary-soft); }
    .assigned-head { display: flex; justify-content: space-between; align-items: center; margin-bottom: 8px; }
    .assigned-list { display: flex; flex-direction: column; gap: 6px; max-height: 440px; overflow-y: auto; }
    .assigned-item {
      display: flex; justify-content: space-between; align-items: center; gap: 8px;
      padding: 8px 10px; border-radius: 7px; border: 1px solid var(--border); background: #fff;
    }
    .assigned-link { display: flex; flex-direction: column; text-decoration: none; color: inherit; min-width: 0; }
    .assigned-link strong { white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .assigned-link .mono { font-size: 11px; }
    .btn-remove {
      border: 1px solid var(--border-strong); background: #fff; color: var(--danger);
      width: 26px; height: 26px; border-radius: 6px; cursor: pointer; font-size: 16px; line-height: 1;
      flex-shrink: 0;
    }
    .btn-remove:hover { background: #fef2f2; border-color: var(--danger); }
    .empty-assigned { padding: 12px 4px; }
  `]
})
export class ManyToManyPickerComponent implements OnChanges {
  @Input({ required: true }) entityName!: string;
  @Input({ required: true }) recordId!: string;
  @Input({ required: true }) relation!: MetaRelation;
  @Input() canEdit = false;

  candidates = signal<Array<{ id: string; label: string }>>([]);
  sortState = signal<TableSortState | null>(null);
  sortedCandidates = computed(() => sortRows(this.candidates(), this.sortState()));
  assignedItems = signal<Array<{ id: string; label: string }>>([]);

  ind(col: string): string { return sortIndicator(this.sortState(), col); }
  sortBy(col: string): void { this.sortState.set(toggleSort(this.sortState(), col)); }
  assignedIds = signal<Set<string>>(new Set());
  page = signal(0);
  total = signal(0);
  loadingList = signal(false);
  saving = signal(false);
  error = signal('');
  message = signal('');

  searchText = '';
  otherDisplayField = 'name';
  readonly pageSize = 10;

  get isSourceSide(): boolean {
    return this.relation.sourceEntityName === this.entityName;
  }

  get otherEntityName(): string {
    return this.isSourceSide ? this.relation.targetEntityName : this.relation.sourceEntityName;
  }

  get label(): string {
    return this.isSourceSide
      ? this.relation.displayLabel
      : (this.relation.inverseLabel || this.relation.sourcePluralName || this.relation.sourceEntityName);
  }

  get pageCount(): number {
    return Math.max(1, Math.ceil(this.total() / this.pageSize));
  }

  constructor(private api: ApiService) {}

  ngOnChanges(changes: SimpleChanges): void {
    if (this.entityName && this.recordId && this.relation?.name) {
      if (changes['entityName'] || changes['recordId'] || changes['relation']) {
        this.searchText = '';
        this.page.set(0);
        void this.loadAll();
      }
    }
  }

  async loadAll(): Promise<void> {
    this.error.set('');
    this.message.set('');
    try {
      const res = await this.api.getManyToManyLinks(this.entityName, this.recordId, this.relation.name);
      this.otherDisplayField = res.otherDisplayField || this.otherDisplayField;
      const items = res.items || [];
      this.assignedItems.set(items);
      this.assignedIds.set(new Set(items.map(i => i.id)));
      await this.loadPage(this.page(), this.searchText);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst vazby M:N.');
    }
  }

  async onSearch(): Promise<void> {
    await this.loadPage(0, this.searchText);
  }

  async clearSearch(): Promise<void> {
    this.searchText = '';
    await this.loadPage(0, '');
  }

  async goToPage(p: number): Promise<void> {
    if (p < 0 || p >= this.pageCount) return;
    await this.loadPage(p, this.searchText);
  }

  private async loadPage(p: number, search: string): Promise<void> {
    this.loadingList.set(true);
    try {
      const res = await this.api.listData(this.otherEntityName, {
        page: p,
        size: this.pageSize,
        search,
        sortBy: 'created_at',
        sortDir: 'desc'
      });
      const rows = (res.content || []).map((r: any) => ({
        id: String(r.id),
        label: String(r[this.otherDisplayField] ?? r.name ?? r.title ?? r.full_name ?? r.subject ?? r.id)
      }));
      this.candidates.set(rows);
      this.page.set(res.page);
      this.total.set(res.totalElements);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst seznam záznamů.');
    } finally {
      this.loadingList.set(false);
    }
  }

  toggle(row: { id: string; label: string }): void {
    const ids = new Set(this.assignedIds());
    const items = [...this.assignedItems()];
    if (ids.has(row.id)) {
      ids.delete(row.id);
      this.assignedItems.set(items.filter(i => i.id !== row.id));
    } else {
      ids.add(row.id);
      items.push({ id: row.id, label: row.label });
      items.sort((a, b) => a.label.localeCompare(b.label, 'cs'));
      this.assignedItems.set(items);
    }
    this.assignedIds.set(ids);
  }

  remove(id: string): void {
    const ids = new Set(this.assignedIds());
    ids.delete(id);
    this.assignedIds.set(ids);
    this.assignedItems.set(this.assignedItems().filter(i => i.id !== id));
  }

  async save(): Promise<void> {
    this.saving.set(true);
    this.error.set('');
    this.message.set('');
    try {
      const res = await this.api.updateManyToManyLinks(
        this.entityName,
        this.recordId,
        this.relation.name,
        Array.from(this.assignedIds())
      );
      const items = res.items || [];
      this.assignedItems.set(items);
      this.assignedIds.set(new Set(items.map(i => i.id)));
      this.message.set('Vazby byly uloženy.');
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení vazeb selhalo.');
    } finally {
      this.saving.set(false);
    }
  }
}
