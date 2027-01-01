import { Component, OnDestroy, OnInit, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute, Router, RouterModule } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { Subscription } from 'rxjs';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { DiscussionSocketService } from '../../core/discussion-socket.service';
import { MetaEntityBundle, MetaField, MetaForm, MetaRelation, MetaValidationRule } from '../../core/models';
import { ManyToManyPickerComponent } from '../../shared/many-to-many-picker.component';
import { OpportunityDocumentsComponent } from '../../shared/opportunity-documents.component';
import { OpportunityChatModalComponent } from '../../shared/opportunity-chat-modal.component';
import { TableSortState, sortIndicator, sortRows, toggleSort } from '../../shared/table-sort';

@Component({
  selector: 'app-entity-form',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule, ManyToManyPickerComponent, OpportunityDocumentsComponent, OpportunityChatModalComponent],
  template: `
    <div class="page-header">
      <div>
        <h1>{{ isNew() ? 'Nový záznam: ' : 'Detail: ' }}{{ entity()?.displayName || entityName() }}</h1>
        <div class="page-subtitle">
          Formulář a validace generovány z metadat
          @if (activeForm()) {
            · Šablona: <strong>{{ activeForm()!.name }}</strong> (v{{ activeForm()!.currentVersion }})
          }
        </div>
      </div>
      <div class="toolbar">
        <a [routerLink]="['/data', entityName()]" class="btn">← Zpět na seznam</a>
        @if (!isNew() && (entityName() === 'opportunity' || entityName() === 'lead')) {
          <button type="button"
                  class="btn"
                  [class.btn-chat-blue]="!chatHasUnread()"
                  [class.btn-chat-red]="chatHasUnread()"
                  (click)="openChat()">
            💬 Diskuze
            @if (chatUnreadCount() > 0) {
              <span>({{ chatUnreadCount() }})</span>
            }
          </button>
        }
        @if (!isNew() && entityName() === 'lead' && !model()['converted'] && auth.can('opportunities', 'create')) {
          <button class="btn btn-success" (click)="convertLead()">Převést na Firmu + Kontakt + Příležitost</button>
        }
        @if (!isNew() && auth.can(entity()?.moduleCode, 'delete')) {
          <button class="btn btn-danger" (click)="remove()">Smazat</button>
        }
      </div>
    </div>

    @if (error()) {
      <div class="alert alert-error">{{ error() }}</div>
    }
    @if (message()) {
      <div class="alert alert-success">{{ message() }}</div>
    }

    @if (entity()) {
      <form (ngSubmit)="save()" novalidate>
        @for (sec of sections(); track sec.title) {
          <div class="card">
            <h3 class="mb-2">{{ sec.title }}</h3>
            <div class="form-grid" [ngClass]="'cols-' + (sec.columns || 2)">
              @for (fn of sec.fields; track fn) {
                @if (fieldMeta(fn); as f) {
                  <div class="field">
                    <label>
                      {{ f.displayName }}
                      @if (isRequired(fn)) { <span class="req-star">*</span> }
                    </label>

                    @if (f.dataType === 'TEXT') {
                      <textarea rows="3"
                                [name]="fn"
                                [disabled]="isFieldReadOnly(f) || !canEdit()"
                                [class.invalid]="!!fieldErrors()[fn]"
                                [(ngModel)]="model()[fn]"></textarea>
                    } @else if (f.dataType === 'BOOLEAN') {
                      <label class="checkbox-row">
                        <input type="checkbox"
                               [name]="fn"
                               [disabled]="isFieldReadOnly(f) || !canEdit()"
                               [(ngModel)]="model()[fn]" />
                        <span>{{ model()[fn] ? 'Ano' : 'Ne' }}</span>
                      </label>
                    } @else if (f.dataType === 'ENUM') {
                      <select [name]="fn"
                              [disabled]="isFieldReadOnly(f) || !canEdit()"
                              [class.invalid]="!!fieldErrors()[fn]"
                              [(ngModel)]="model()[fn]">
                        <option value="">-- vyberte --</option>
                        @for (opt of (f.enumOptions || []); track opt) {
                          <option [value]="opt">{{ opt }}</option>
                        }
                      </select>
                    } @else if (f.dataType === 'UUID_REF') {
                      <div class="ref-row">
                        <select [name]="fn"
                                [disabled]="isFieldReadOnly(f) || !canEdit()"
                                [class.invalid]="!!fieldErrors()[fn]"
                                [(ngModel)]="model()[fn]">
                          <option value="">-- bez vazby --</option>
                          @for (opt of lookups()[fn] || []; track opt.value) {
                            <option [value]="opt.value">{{ opt.label }}</option>
                          }
                        </select>
                        @if (refRelationForField(fn); as rel) {
                          <span class="badge" [ngClass]="rel.relationType === 'ONE_TO_ONE' ? 'badge-green' : 'badge-amber'">
                            {{ rel.relationType === 'ONE_TO_ONE' ? '1:1' : 'N:1' }}
                          </span>
                          @if (model()[fn]) {
                            <a class="btn btn-sm" [routerLink]="['/data', rel.targetEntityName, model()[fn]]" title="Otevřít propojený záznam">↗</a>
                          }
                        }
                      </div>
                    } @else {
                      <input [type]="inputType(f.dataType)"
                             [name]="fn"
                             [disabled]="isFieldReadOnly(f) || !canEdit()"
                             [class.invalid]="!!fieldErrors()[fn]"
                             [(ngModel)]="model()[fn]" />
                    }

                    @if (fieldErrors()[fn]) {
                      <div class="field-error">{{ fieldErrors()[fn] }}</div>
                    }
                  </div>
                }
              }
            </div>
          </div>
        }

        @if (canEdit()) {
          <div class="toolbar mt-3">
            <button type="submit" class="btn btn-primary" [disabled]="saving()">
              {{ saving() ? 'Ukládám…' : 'Uložit záznam' }}
            </button>
            <a [routerLink]="['/data', entityName()]" class="btn">Zrušit</a>
          </div>
        }
      </form>

      @if (!isNew() && (entityName() === 'opportunity' || entityName() === 'lead')) {
        <div class="card mt-3">
          <div class="card-header">
            <div>
              <h3>Skupiny s přístupem (oprávnění)</h3>
              <div class="page-subtitle">
                @if (entityName() === 'opportunity') {
                  @if ((model()['stage_code'] || '').toUpperCase() === 'WON' || (model()['stage_code'] || '').toUpperCase() === 'LOST') {
                    Vyhraná/prohraná příležitost — vidí ji pouze admin, vlastník a přiřazené skupiny (včetně zděděných z leadu).
                  } @else {
                    Otevřená příležitost — vidí ji všechny skupiny. Přiřazení určuje přístup po jejím výhře/prohře.
                  }
                } @else {
                  @if ((model()['status'] || '').toUpperCase() === 'DISQUALIFIED' || (model()['status'] || '').toUpperCase() === 'WON' || (model()['status'] || '').toUpperCase() === 'LOST') {
                    Uzavřený lead — vidí jej pouze admin, vlastník a přiřazené skupiny.
                  } @else {
                    Otevřený lead — vidí jej všechny skupiny. Po konverzi se přiřazené skupiny automaticky přenesou na příležitost.
                  }
                }
              </div>
            </div>
            @if (canEdit()) {
              <button type="button" class="btn btn-sm btn-primary" (click)="saveAssignedGroups()">
                Uložit skupiny ({{ selectedGroupIds().size }})
              </button>
            }
          </div>
          <div class="flex flex-wrap gap-2">
            @for (g of allGroups(); track g.id) {
              <label class="group-chip" [class.checked]="selectedGroupIds().has(g.id)">
                <input type="checkbox"
                       [disabled]="!canEdit()"
                       [checked]="selectedGroupIds().has(g.id)"
                       (change)="toggleAssignedGroup(g.id)" />
                <strong>{{ g.name }}</strong>
                <span class="muted small">({{ g.members?.length || 0 }} uživatelů)</span>
              </label>
            } @empty {
              <span class="muted">Zatím nejsou vytvořeny žádné skupiny.</span>
            }
          </div>
        </div>
      }

      @if (!isNew() && entityName() === 'opportunity') {
        <app-opportunity-documents
          [opportunityId]="recordId()"
          [canEdit]="canEdit()">
        </app-opportunity-documents>
      }

      @if (!isNew() && manyToManyRelations().length > 0) {
        @for (rel of manyToManyRelations(); track rel.name) {
          <app-many-to-many-picker
            [entityName]="entityName()"
            [recordId]="recordId()"
            [relation]="rel"
            [canEdit]="canEdit()">
          </app-many-to-many-picker>
        }
      }

      @if (!isNew() && relatedTabs().length > 0) {
        <div class="card mt-3">
          <div class="tabs">
            @for (tab of relatedTabs(); track tab.entityName + ':' + tab.relationField; let i = $index) {
              <button type="button" class="tab-btn" [class.active]="activeTab() === i" (click)="selectTab(i)">
                {{ tab.label }}
                <span class="badge ml-1" [ngClass]="tab.relationType === 'ONE_TO_ONE' ? 'badge-green' : 'badge-blue'">
                  {{ tab.relationType === 'ONE_TO_ONE' ? '1:1' : '1:N' }}
                </span>
                ({{ relatedRows()[i]?.length || 0 }})
              </button>
            }
          </div>
          @if (relatedTabs()[activeTab()]; as tab) {
            <div class="table-wrap">
              <table class="data-table">
                <thead>
                  <tr>
                    <th class="sortable" [class.sorted]="relatedSort()?.column === 'id'" (click)="sortRelated('id')">
                      ID<span class="sort-indicator">{{ ind('id') }}</span>
                    </th>
                    <th class="sortable" [class.sorted]="relatedSort()?.column === 'label'" (click)="sortRelated('label')">
                      Název / Předmět<span class="sort-indicator">{{ ind('label') }}</span>
                    </th>
                    <th class="sortable" [class.sorted]="relatedSort()?.column === 'status'" (click)="sortRelated('status')">
                      Stav<span class="sort-indicator">{{ ind('status') }}</span>
                    </th>
                    <th class="sortable" [class.sorted]="relatedSort()?.column === 'date'" (click)="sortRelated('date')">
                      Datum<span class="sort-indicator">{{ ind('date') }}</span>
                    </th>
                  </tr>
                </thead>
                <tbody>
                  @for (r of sortedRelatedRows(); track r.id) {
                    <tr>
                      <td class="mono">{{ (r.id + '').slice(0, 8) }}…</td>
                      <td>
                        <a [routerLink]="['/data', tab.entityName, r.id]">
                          <strong>{{ r.subject || r.name || r.full_name || r.title || r.id }}</strong>
                        </a>
                      </td>
                      <td><span class="badge">{{ r.status || r.stage_code || '—' }}</span></td>
                      <td class="muted">{{ r.due_date || r.expected_close || (r.created_at | date:'dd.MM.yyyy') }}</td>
                    </tr>
                  } @empty {
                    <tr><td colspan="4" class="muted">Žádné navázané záznamy.</td></tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </div>
      }
    }

    @if (chatOpen() && !isNew() && (entityName() === 'opportunity' || entityName() === 'lead')) {
      <app-opportunity-chat-modal
        [entityType]="entityName() === 'lead' ? 'lead' : 'opportunity'"
        [entityId]="recordId()"
        [entityName]="model()['name'] || model()['title'] || recordId()"
        (statusChanged)="onChatRead()"
        (close)="closeChat()">
      </app-opportunity-chat-modal>
    }
  `,
  styles: [`
    .checkbox-row { display: inline-flex; align-items: center; gap: 8px; font-weight: 500; padding-top: 6px; cursor: pointer; }
    .checkbox-row input { width: auto; }
    .ref-row { display: flex; align-items: center; gap: 6px; }
    .ref-row select { flex: 1; min-width: 0; }
    .ml-1 { margin-left: 4px; }
    .small { font-size: 12px; }
    .group-chip {
      display: inline-flex; align-items: center; gap: 6px; padding: 6px 10px; border-radius: 8px;
      border: 1px solid var(--border-strong); background: #fff; font-size: 13px; cursor: pointer;
    }
    .group-chip.checked { background: var(--primary-soft); border-color: var(--primary); color: var(--primary); }
    .group-chip input { width: auto; margin: 0; }
  `]
})
export class EntityFormComponent implements OnInit, OnDestroy {
  entityName = signal('');
  recordId = signal('new');
  isNew = signal(true);
  entity = signal<MetaEntityBundle | null>(null);
  activeForm = signal<MetaForm | null>(null);
  model = signal<Record<string, any>>({});
  fieldErrors = signal<Record<string, string>>({});
  lookups = signal<Record<string, Array<{ value: string; label: string }>>>({});
  relatedTabs = signal<Array<{ entityName: string; relationField: string; label: string; relationType?: string }>>([]);
  relatedRows = signal<Record<number, any[]>>({});
  manyToManyRelations = signal<MetaRelation[]>([]);
  activeTab = signal(0);
  relatedSort = signal<TableSortState | null>(null);
  sortedRelatedRows = computed(() => sortRows(this.relatedRows()[this.activeTab()] || [], this.relatedSort(), {
    label: (r: any) => r.subject || r.name || r.full_name || r.title || r.id,
    status: (r: any) => r.status || r.stage_code || '',
    date: (r: any) => r.due_date || r.expected_close || r.created_at || ''
  }));
  saving = signal(false);
  error = signal('');
  message = signal('');
  chatOpen = signal(false);
  chatHasUnread = signal(false);
  chatUnreadCount = signal(0);
  allGroups = signal<any[]>([]);
  selectedGroupIds = signal<Set<string>>(new Set());
  private wsSub: Subscription | null = null;

  ind(col: string): string { return sortIndicator(this.relatedSort(), col); }
  sortRelated(col: string): void { this.relatedSort.set(toggleSort(this.relatedSort(), col)); }

  constructor(
    private route: ActivatedRoute,
    private router: Router,
    private api: ApiService,
    public auth: AuthService,
    private socket: DiscussionSocketService
  ) {}

  ngOnInit(): void {
    this.route.paramMap.subscribe(async params => {
      const name = params.get('entityName') ?? 'lead';
      const id = params.get('id') ?? 'new';
      this.entityName.set(name);
      this.recordId.set(id);
      this.isNew.set(id === 'new');
      this.fieldErrors.set({});
      this.error.set('');
      this.message.set('');
      await this.loadAll(name, id);
      this.setupChatPolling();
    });
  }

  ngOnDestroy(): void {
    this.stopChatPolling();
  }

  openChat(): void {
    this.chatOpen.set(true);
  }

  closeChat(): void {
    this.chatOpen.set(false);
    void this.refreshChatStatus();
  }

  onChatRead(): void {
    void this.refreshChatStatus();
  }

  private setupChatPolling(): void {
    this.stopChatPolling();
    this.chatHasUnread.set(false);
    this.chatUnreadCount.set(0);
    if (!this.isNew() && (this.entityName() === 'opportunity' || this.entityName() === 'lead')) {
      void this.refreshChatStatus();
      this.socket.connect();
      this.wsSub = this.socket.events$.subscribe(() => {
        void this.refreshChatStatus();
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

  private async refreshChatStatus(): Promise<void> {
    const entity = this.entityName();
    if (this.isNew() || (entity !== 'opportunity' && entity !== 'lead') || !this.recordId()) return;
    try {
      const statusMap = await this.api.getDiscussionStatus(entity, [this.recordId()]);
      const st = statusMap[this.recordId()];
      this.chatHasUnread.set(!!st?.hasUnread);
      this.chatUnreadCount.set(Number(st?.unreadCount || 0));
    } catch {
      // Ignore transient poll errors
    }
  }

  private async loadAll(name: string, id: string): Promise<void> {
    try {
      const meta = await this.api.getEntity(name);
      this.entity.set(meta);
      const defForm = meta.forms?.find(f => f.isDefault) ?? meta.forms?.[0] ?? null;
      this.activeForm.set(defForm);

      // Build deduplicated related tabs from form layout + metadata (1:N, inverse N:1, inverse 1:1)
      const tabMap = new Map<string, { entityName: string; relationField: string; label: string; relationType?: string }>();
      for (const ft of (defForm?.layout?.relatedTabs ?? [])) {
        tabMap.set(`${ft.entityName}:${ft.relationField}`, { ...ft, relationType: 'ONE_TO_MANY' });
      }
      const mnRels: MetaRelation[] = [];
      for (const rel of meta.relations ?? []) {
        if (rel.relationType === 'MANY_TO_MANY') {
          mnRels.push(rel);
        } else if (rel.relationType === 'ONE_TO_MANY' && rel.sourceEntityName === name) {
          const key = `${rel.targetEntityName}:${rel.targetColumn}`;
          if (!tabMap.has(key)) {
            tabMap.set(key, {
              entityName: rel.targetEntityName,
              relationField: rel.targetColumn,
              label: rel.displayLabel || rel.targetPluralName || rel.targetEntityName,
              relationType: 'ONE_TO_MANY'
            });
          }
        } else if ((rel.relationType === 'MANY_TO_ONE' || rel.relationType === 'ONE_TO_ONE') && rel.targetEntityName === name) {
          const key = `${rel.sourceEntityName}:${rel.sourceColumn}`;
          if (!tabMap.has(key)) {
            tabMap.set(key, {
              entityName: rel.sourceEntityName,
              relationField: rel.sourceColumn,
              label: rel.inverseLabel || rel.sourcePluralName || rel.sourceEntityName,
              relationType: rel.relationType === 'ONE_TO_ONE' ? 'ONE_TO_ONE' : 'ONE_TO_MANY'
            });
          }
        }
      }
      this.relatedTabs.set(Array.from(tabMap.values()));
      this.manyToManyRelations.set(mnRels);
      this.activeTab.set(0);

      let record: Record<string, any> | null = null;
      if (id === 'new') {
        const defaults: Record<string, any> = {};
        for (const f of meta.fields) {
          if (f.defaultValue !== null && f.defaultValue !== undefined && f.defaultValue !== '') {
            defaults[f.fieldName] = f.dataType === 'BOOLEAN' ? f.defaultValue === 'true' : f.defaultValue;
          } else if (f.dataType === 'BOOLEAN') {
            defaults[f.fieldName] = false;
          } else {
            defaults[f.fieldName] = '';
          }
        }
        this.model.set(defaults);
      } else {
        record = await this.api.getRecord(name, id);
        this.model.set({ ...record });
      }

      // Load FK lookup dropdowns for MANY_TO_ONE and ONE_TO_ONE relations where this entity holds the FK
      const lookupMap: Record<string, Array<{ value: string; label: string }>> = {};
      for (const rel of meta.relations ?? []) {
        if ((rel.relationType === 'MANY_TO_ONE' || rel.relationType === 'ONE_TO_ONE')
            && rel.sourceEntityName === name && rel.targetEntityName) {
          const currentVal = record?.[rel.sourceColumn] ? String(record[rel.sourceColumn]) : undefined;
          lookupMap[rel.sourceColumn] = await this.api.lookup(rel.targetEntityName, undefined, currentVal);
        }
      }
      this.lookups.set(lookupMap);

      if (id !== 'new') {
        await this.loadRelatedTabs(id);
        await this.loadAssignedGroups(name, id);
      }
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst formulář.');
    }
  }

  refRelationForField(fieldName: string): MetaRelation | undefined {
    const name = this.entityName();
    return (this.entity()?.relations ?? []).find(
      r => (r.relationType === 'MANY_TO_ONE' || r.relationType === 'ONE_TO_ONE')
        && r.sourceEntityName === name
        && r.sourceColumn === fieldName
    );
  }

  private async loadAssignedGroups(entityName: string, id: string): Promise<void> {
    if (entityName !== 'lead' && entityName !== 'opportunity') {
      this.allGroups.set([]);
      this.selectedGroupIds.set(new Set());
      return;
    }
    try {
      const [groups, assigned] = await Promise.all([
        this.api.listGroups(),
        entityName === 'lead'
          ? this.api.getLeadGroups(id)
          : this.api.getOpportunityGroups(id)
      ]);
      this.allGroups.set(groups);
      this.selectedGroupIds.set(new Set((assigned || []).map((g: any) => String(g.id))));
    } catch {
      this.allGroups.set([]);
      this.selectedGroupIds.set(new Set());
    }
  }

  toggleAssignedGroup(groupId: string): void {
    const next = new Set(this.selectedGroupIds());
    if (next.has(groupId)) next.delete(groupId);
    else next.add(groupId);
    this.selectedGroupIds.set(next);
  }

  async saveAssignedGroups(): Promise<void> {
    const name = this.entityName();
    const id = this.recordId();
    if (this.isNew() || (name !== 'lead' && name !== 'opportunity')) return;
    this.error.set('');
    this.message.set('');
    try {
      const ids = Array.from(this.selectedGroupIds());
      if (name === 'lead') {
        await this.api.updateLeadGroups(id, ids);
      } else {
        await this.api.updateOpportunityGroups(id, ids);
      }
      this.message.set('Přiřazené skupiny (oprávnění) byly uloženy.');
      await this.loadAssignedGroups(name, id);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení skupin selhalo.');
    }
  }

  private async loadRelatedTabs(id: string): Promise<void> {
    const tabs = this.relatedTabs();
    const map: Record<number, any[]> = {};
    for (let i = 0; i < tabs.length; i++) {
      const t = tabs[i];
      try {
        const res = await this.api.listData(t.entityName, {
          size: 50,
          filters: { [t.relationField]: id }
        });
        map[i] = res.content;
      } catch {
        map[i] = [];
      }
    }
    this.relatedRows.set(map);
  }

  selectTab(i: number): void {
    this.activeTab.set(i);
  }

  sections(): Array<{ title: string; columns?: number; fields: string[] }> {
    const f = this.activeForm();
    if (f?.layout?.sections?.length) return f.layout.sections;
    const fields = (this.entity()?.fields ?? []).filter(x => x.formVisible).map(x => x.fieldName);
    return [{ title: 'Údaje záznamu', columns: 2, fields }];
  }

  fieldMeta(fieldName: string): MetaField | undefined {
    return this.entity()?.fields.find(f => f.fieldName === fieldName);
  }

  isRequired(fieldName: string): boolean {
    return (this.entity()?.validations ?? []).some(r => r.active && r.fieldName === fieldName && r.ruleType === 'REQUIRED');
  }

  isFieldReadOnly(field: MetaField): boolean {
    return field.readOnly || (!this.isNew() && !!field.readOnlyOnUpdate);
  }

  canEdit(): boolean {
    return this.isNew()
      ? this.auth.can(this.entity()?.moduleCode, 'create')
      : this.auth.can(this.entity()?.moduleCode, 'update');
  }

  inputType(dataType: string): string {
    switch (dataType) {
      case 'INTEGER':
      case 'BIGINT':
      case 'DECIMAL': return 'number';
      case 'DATE': return 'date';
      case 'EMAIL': return 'email';
      case 'URL': return 'url';
      default: return 'text';
    }
  }

  /** Client-side validation generated strictly from meta_validation_rules */
  private validateClient(): boolean {
    const rules: MetaValidationRule[] = this.entity()?.validations ?? [];
    const data = this.model();
    const errs: Record<string, string> = {};
    const emailRe = /^[^@\s]+@[^@\s]+\.[^@\s]+$/;

    for (const r of rules) {
      if (!r.active) continue;
      const raw = data[r.fieldName];
      const str = raw !== null && raw !== undefined ? String(raw).trim() : '';
      switch (r.ruleType) {
        case 'REQUIRED':
          if (!str) errs[r.fieldName] ??= r.errorMessage;
          break;
        case 'MIN_LENGTH':
          if (str && r.ruleValue && str.length < Number(r.ruleValue)) errs[r.fieldName] ??= r.errorMessage;
          break;
        case 'MAX_LENGTH':
          if (str && r.ruleValue && str.length > Number(r.ruleValue)) errs[r.fieldName] ??= r.errorMessage;
          break;
        case 'MIN':
          if (str && r.ruleValue && Number(str) < Number(r.ruleValue)) errs[r.fieldName] ??= r.errorMessage;
          break;
        case 'MAX':
          if (str && r.ruleValue && Number(str) > Number(r.ruleValue)) errs[r.fieldName] ??= r.errorMessage;
          break;
        case 'EMAIL':
          if (str && !emailRe.test(str)) errs[r.fieldName] ??= r.errorMessage;
          break;
        case 'REGEX':
          if (str && r.ruleValue && !new RegExp(r.ruleValue).test(str)) errs[r.fieldName] ??= r.errorMessage;
          break;
      }
    }
    this.fieldErrors.set(errs);
    return Object.keys(errs).length === 0;
  }

  async save(): Promise<void> {
    this.error.set('');
    this.message.set('');
    if (!this.validateClient()) {
      this.error.set('Opravte prosím zvýrazněná pole podle validačních pravidel.');
      return;
    }

    this.saving.set(true);
    try {
      const payload: Record<string, any> = {};
      for (const f of this.entity()?.fields ?? []) {
        if (this.isFieldReadOnly(f)) continue;
        payload[f.fieldName] = this.model()[f.fieldName];
      }
      if (this.isNew()) {
        const created = await this.api.createRecord(this.entityName(), payload);
        this.message.set('Záznam byl vytvořen.');
        this.router.navigate(['/data', this.entityName(), created.id]);
      } else {
        const updated = await this.api.updateRecord(this.entityName(), this.recordId(), payload);
        this.model.set({ ...updated });
        this.message.set('Změny byly uloženy.');
      }
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení selhalo.');
      if (e?.error?.fieldErrors) {
        this.fieldErrors.set(e.error.fieldErrors);
      }
    } finally {
      this.saving.set(false);
    }
  }

  async convertLead(): Promise<void> {
    if (!confirm('Převést lead na novou Firmu, Kontakt a Příležitost?')) return;
    this.error.set('');
    try {
      const res = await this.api.convertLead(this.recordId(), this.model()['title']);
      this.message.set(`Lead převeden! Vytvořena příležitost „${res.opportunityName}“.`);
      this.router.navigate(['/data/opportunity', res.opportunityId]);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Konverze leadu selhala.');
    }
  }

  async remove(): Promise<void> {
    if (!confirm('Opravdu smazat tento záznam?')) return;
    try {
      await this.api.deleteRecord(this.entityName(), this.recordId());
      this.router.navigate(['/data', this.entityName()]);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Smazání selhalo.');
    }
  }
}
