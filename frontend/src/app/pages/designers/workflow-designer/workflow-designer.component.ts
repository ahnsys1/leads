import { Component, OnInit, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../../core/api.service';
import { MetaEntityBundle } from '../../../core/models';
import { VersionHistoryComponent } from '../../../shared/version-history.component';
import { TableSortState, sortIndicator, sortRows, toggleSort } from '../../../shared/table-sort';

@Component({
  selector: 'app-workflow-designer',
  standalone: true,
  imports: [CommonModule, FormsModule, VersionHistoryComponent],
  template: `
    <div class="page-header">
      <div>
        <h1>Workflow Designer</h1>
        <div class="page-subtitle">Automatizační pravidla (Trigger → Podmínky → Akce) ukládaná do PostgreSQL s verzováním a logem běhů.</div>
      </div>
      <div class="toolbar">
        <button class="btn" (click)="newWorkflow()">+ Nové workflow</button>
        <button class="btn" (click)="save(false)">Uložit DRAFT</button>
        <button class="btn btn-primary" (click)="save(true)">Publikovat workflow</button>
      </div>
    </div>

    @if (error()) { <div class="alert alert-error">{{ error() }}</div> }
    @if (message()) { <div class="alert alert-success">{{ message() }}</div> }

    <div class="designer-grid">
      <div class="card list-panel">
        <h3 class="mb-2">Workflow v DB</h3>
        @for (wf of workflows(); track wf.workflowCode) {
          <button class="item-btn" [class.active]="workflowCode === wf.workflowCode" (click)="select(wf)">
            <div class="flex justify-between items-center">
              <strong>{{ wf.name }}</strong>
              <span class="badge" [class.badge-green]="wf.active">{{ wf.active ? 'ON' : 'OFF' }}</span>
            </div>
            <div class="mono muted">{{ wf.entityName }} · {{ wf.triggerEvent }} · v{{ wf.currentVersion }}</div>
          </button>
        }
      </div>

      <div>
        <div class="card">
          <div class="form-grid cols-4">
            <div class="field"><label>Kód workflow</label><input [(ngModel)]="workflowCode" placeholder="wf_my_rule" /></div>
            <div class="field"><label>Název</label><input [(ngModel)]="name" /></div>
            <div class="field">
              <label>Entita</label>
              <select [(ngModel)]="entityName">
                @for (e of entities(); track e.entityName) {
                  <option [value]="e.entityName">{{ e.displayName }} ({{ e.entityName }})</option>
                }
              </select>
            </div>
            <div class="field">
              <label>Trigger</label>
              <select [(ngModel)]="triggerEvent">
                <option value="ON_CREATE">ON_CREATE</option>
                <option value="ON_UPDATE">ON_UPDATE</option>
                <option value="ON_STAGE_CHANGE">ON_STAGE_CHANGE</option>
                <option value="ON_CONVERT">ON_CONVERT</option>
                <option value="ON_DELETE">ON_DELETE</option>
              </select>
            </div>
          </div>
          <div class="form-grid cols-2 mt-2">
            <div class="field"><label>Popis</label><input [(ngModel)]="description" /></div>
            <div class="field" style="justify-content:flex-end">
              <label class="inline-chk"><input type="checkbox" [(ngModel)]="active" /> Aktivní</label>
            </div>
          </div>
        </div>

        <div class="card">
          <div class="card-header">
            <h3>1. Podmínky (AND)</h3>
            <button class="btn btn-sm" (click)="conditions.push({field:'',operator:'EQUALS',value:''})">+ Přidat podmínku</button>
          </div>
          <div class="table-wrap">
            <table class="data-table">
              <thead>
                <tr>
                  <th class="sortable" [class.sorted]="condSort()?.column === 'field'" (click)="sortConditions('field')">
                    Pole<span class="sort-indicator">{{ ind(condSort(), 'field') }}</span>
                  </th>
                  <th class="sortable" style="width:180px" [class.sorted]="condSort()?.column === 'operator'" (click)="sortConditions('operator')">
                    Operátor<span class="sort-indicator">{{ ind(condSort(), 'operator') }}</span>
                  </th>
                  <th class="sortable" [class.sorted]="condSort()?.column === 'value'" (click)="sortConditions('value')">
                    Hodnota<span class="sort-indicator">{{ ind(condSort(), 'value') }}</span>
                  </th>
                  <th class="text-right" style="width:100px">Akce</th>
                </tr>
              </thead>
              <tbody>
                @for (c of conditions; track $index; let i = $index) {
                  <tr>
                    <td>
                      <input class="cell-input" [(ngModel)]="c.field" placeholder="Pole (např. score)" />
                    </td>
                    <td>
                      <select class="cell-input" [(ngModel)]="c.operator">
                        <option value="EQUALS">EQUALS (=)</option>
                        <option value="NOT_EQUALS">NOT_EQUALS (!=)</option>
                        <option value="CONTAINS">CONTAINS</option>
                        <option value="GTE">GTE (>=)</option>
                        <option value="GT">GT (>)</option>
                        <option value="LTE">LTE (<=)</option>
                        <option value="LT">LT (<)</option>
                        <option value="IS_EMPTY">IS_EMPTY</option>
                        <option value="NOT_EMPTY">NOT_EMPTY</option>
                      </select>
                    </td>
                    <td>
                      <input class="cell-input" [(ngModel)]="c.value" placeholder="Hodnota" />
                    </td>
                    <td class="text-right">
                      <button class="btn btn-sm btn-danger" (click)="conditions.splice(i, 1)">Odebrat</button>
                    </td>
                  </tr>
                } @empty {
                  <tr><td colspan="4" class="muted">Bez podmínek — spustí se vždy při triggeru.</td></tr>
                }
              </tbody>
            </table>
          </div>
        </div>

        <div class="card">
          <div class="card-header">
            <h3>2. Akce</h3>
            <button class="btn btn-sm" (click)="actions.push({type:'CREATE_ACTIVITY',subject:'Úkol: {{title}}',activityType:'TASK',status:'PLANNED',daysOffset:1})">+ Přidat akci</button>
          </div>
          <div class="table-wrap">
            <table class="data-table">
              <thead>
                <tr>
                  <th class="sortable" style="width:185px" [class.sorted]="actionSort()?.column === 'type'" (click)="sortActions('type')">
                    Typ akce<span class="sort-indicator">{{ ind(actionSort(), 'type') }}</span>
                  </th>
                  <th class="sortable" [class.sorted]="actionSort()?.column === 'param'" (click)="sortActions('param')">
                    Parametr (Pole / Předmět / Zpráva)<span class="sort-indicator">{{ ind(actionSort(), 'param') }}</span>
                  </th>
                  <th class="sortable" style="width:200px" [class.sorted]="actionSort()?.column === 'val'" (click)="sortActions('val')">
                    Hodnota / Počet dní<span class="sort-indicator">{{ ind(actionSort(), 'val') }}</span>
                  </th>
                  <th class="text-right" style="width:100px">Akce</th>
                </tr>
              </thead>
              <tbody>
                @for (a of actions; track $index; let i = $index) {
                  <tr>
                    <td>
                      <select class="cell-input" [(ngModel)]="a.type">
                        <option value="SET_FIELD">SET_FIELD</option>
                        <option value="CREATE_ACTIVITY">CREATE_ACTIVITY</option>
                        <option value="LOG_EVENT">LOG_EVENT</option>
                      </select>
                    </td>
                    @if (a.type === 'SET_FIELD') {
                      <td><input class="cell-input" [(ngModel)]="a.field" placeholder="status" /></td>
                      <td><input class="cell-input" [(ngModel)]="a.value" placeholder="QUALIFIED" /></td>
                    } @else if (a.type === 'CREATE_ACTIVITY') {
                      <td><input class="cell-input" [(ngModel)]="a.subject" [placeholder]="subjectHint" /></td>
                      <td><input class="cell-input" type="number" [(ngModel)]="a.daysOffset" placeholder="Počet dní" /></td>
                    } @else {
                      <td><input class="cell-input" [(ngModel)]="a.message" placeholder="Zpráva do logu" /></td>
                      <td class="muted">—</td>
                    }
                    <td class="text-right">
                      <button class="btn btn-sm btn-danger" (click)="actions.splice(i, 1)">Odebrat</button>
                    </td>
                  </tr>
                } @empty {
                  <tr><td colspan="4" class="muted">Zatím žádné akce.</td></tr>
                }
              </tbody>
            </table>
          </div>
        </div>

        @if (workflowCode) {
          <div class="mt-2">
            <app-version-history
              artifactType="WORKFLOW"
              [artifactKey]="workflowCode"
              [refreshToken]="verRefresh()"
              (applied)="loadAll()">
            </app-version-history>
          </div>
        }

        <div class="card mt-2">
          <div class="card-header">
            <h3>Poslední běhy workflow</h3>
            <button class="btn btn-sm" (click)="loadExecutions()">Obnovit</button>
          </div>
          <div class="table-wrap">
            <table class="data-table">
              <thead>
                <tr>
                  <th class="sortable" [class.sorted]="execSort()?.column === 'workflowCode'" (click)="sortExecs('workflowCode')">
                    Workflow<span class="sort-indicator">{{ ind(execSort(), 'workflowCode') }}</span>
                  </th>
                  <th class="sortable" [class.sorted]="execSort()?.column === 'entityName'" (click)="sortExecs('entityName')">
                    Entita<span class="sort-indicator">{{ ind(execSort(), 'entityName') }}</span>
                  </th>
                  <th class="sortable" [class.sorted]="execSort()?.column === 'triggerEvent'" (click)="sortExecs('triggerEvent')">
                    Trigger<span class="sort-indicator">{{ ind(execSort(), 'triggerEvent') }}</span>
                  </th>
                  <th class="sortable" [class.sorted]="execSort()?.column === 'status'" (click)="sortExecs('status')">
                    Stav<span class="sort-indicator">{{ ind(execSort(), 'status') }}</span>
                  </th>
                  <th class="sortable" [class.sorted]="execSort()?.column === 'message'" (click)="sortExecs('message')">
                    Výsledek<span class="sort-indicator">{{ ind(execSort(), 'message') }}</span>
                  </th>
                  <th class="sortable" [class.sorted]="execSort()?.column === 'executedAt'" (click)="sortExecs('executedAt')">
                    Čas<span class="sort-indicator">{{ ind(execSort(), 'executedAt') }}</span>
                  </th>
                </tr>
              </thead>
              <tbody>
                @for (ex of sortedExecutions(); track ex.id) {
                  <tr>
                    <td class="mono">{{ ex.workflowCode }}</td>
                    <td>{{ ex.entityName }}</td>
                    <td><span class="badge">{{ ex.triggerEvent }}</span></td>
                    <td><span class="badge" [class.badge-green]="ex.status === 'SUCCESS'" [class.badge-red]="ex.status === 'FAILED'">{{ ex.status }}</span></td>
                    <td>{{ ex.message }}</td>
                    <td class="muted">{{ ex.executedAt | date:'dd.MM HH:mm:ss' }}</td>
                  </tr>
                } @empty {
                  <tr><td colspan="6" class="muted">Zatím žádný záznam spuštění.</td></tr>
                }
              </tbody>
            </table>
          </div>
        </div>
      </div>
    </div>
  `,
  styles: [`
    .designer-grid { display: grid; grid-template-columns: 270px 1fr; gap: 16px; align-items: start; }
    @media (max-width: 960px) { .designer-grid { grid-template-columns: 1fr; } }
    .list-panel { padding: 14px; display: flex; flex-direction: column; gap: 6px; }
    .item-btn {
      text-align: left; padding: 10px 12px; border-radius: 7px; border: 1px solid var(--border);
      background: #fff; cursor: pointer;
    }
    .item-btn.active { border-color: var(--primary); background: var(--primary-soft); }
    .inline-chk { display: inline-flex; align-items: center; gap: 6px; font-weight: 500; }
    .inline-chk input { width: auto; }
    .cell-input {
      width: 100%; padding: 6px 8px; border: 1px solid var(--border-strong);
      border-radius: 5px; font-size: 13px; font-family: inherit; background: #fff;
    }
  `]
})
export class WorkflowDesignerComponent implements OnInit {
  entities = signal<MetaEntityBundle[]>([]);
  workflows = signal<any[]>([]);
  executions = signal<any[]>([]);
  condSort = signal<TableSortState | null>(null);
  actionSort = signal<TableSortState | null>(null);
  execSort = signal<TableSortState | null>(null);
  sortedExecutions = computed(() => sortRows(this.executions(), this.execSort()));
  verRefresh = signal(0);

  ind(state: TableSortState | null, col: string): string { return sortIndicator(state, col); }
  sortConditions(col: string): void {
    const next = toggleSort(this.condSort(), col);
    this.condSort.set(next);
    this.conditions = sortRows(this.conditions, next);
  }
  sortActions(col: string): void {
    const next = toggleSort(this.actionSort(), col);
    this.actionSort.set(next);
    this.actions = sortRows(this.actions, next, {
      param: (a: any) => a.field ?? a.subject ?? a.message ?? '',
      val: (a: any) => a.value ?? a.daysOffset ?? ''
    });
  }
  sortExecs(col: string): void { this.execSort.set(toggleSort(this.execSort(), col)); }
  error = signal('');
  message = signal('');

  workflowCode = '';
  name = '';
  description = '';
  entityName = 'lead';
  triggerEvent = 'ON_CREATE';
  active = true;
  subjectHint = 'Follow-up: {{title}}';
  conditions: any[] = [];
  actions: any[] = [];

  constructor(private api: ApiService) {}

  async ngOnInit(): Promise<void> {
    await this.loadAll();
    await this.loadExecutions();
  }

  async loadAll(): Promise<void> {
    const [ents, wfs] = await Promise.all([this.api.listEntities(), this.api.listWorkflows()]);
    this.entities.set(ents);
    this.workflows.set(wfs);
    if (wfs.length) {
      const cur = wfs.find(w => w.workflowCode === this.workflowCode) ?? wfs[0];
      this.select(cur);
    }
  }

  async loadExecutions(): Promise<void> {
    this.executions.set(await this.api.listWorkflowExecutions(30));
  }

  select(wf: any): void {
    this.workflowCode = wf.workflowCode;
    this.name = wf.name;
    this.description = wf.description ?? '';
    this.entityName = wf.entityName;
    this.triggerEvent = wf.triggerEvent;
    this.active = !!wf.active;
    this.conditions = (wf.conditions ?? []).map((c: any) => ({ ...c }));
    this.actions = (wf.actions ?? []).map((a: any) => ({ ...a }));
    this.verRefresh.update(v => v + 1);
  }

  newWorkflow(): void {
    this.workflowCode = 'wf_custom_' + Math.floor(Math.random() * 1000);
    this.name = 'Nové workflow pravidlo';
    this.description = '';
    this.entityName = 'lead';
    this.triggerEvent = 'ON_CREATE';
    this.active = true;
    this.conditions = [];
    this.actions = [];
  }

  async save(publish: boolean): Promise<void> {
    this.error.set('');
    this.message.set('');
    try {
      const res = await this.api.saveWorkflow({
        workflowCode: this.workflowCode,
        name: this.name,
        description: this.description,
        entityName: this.entityName,
        triggerEvent: this.triggerEvent,
        active: this.active,
        conditions: this.conditions,
        actions: this.actions
      }, publish);
      this.message.set(`Workflow uloženo jako verze v${res.version.versionNumber} (${res.version.status}).`);
      await this.loadAll();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení workflow selhalo.');
    }
  }
}
