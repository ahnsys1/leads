import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { ActivatedRoute } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../../core/api.service';
import { MetaEntityBundle } from '../../../core/models';
import { VersionHistoryComponent } from '../../../shared/version-history.component';
import { TranslatePipe } from '../../../shared/translate.pipe';
import { TableSortState, sortIndicator, sortRows, toggleSort } from '../../../shared/table-sort';

@Component({
  selector: 'app-screen-designer',
  standalone: true,
  imports: [CommonModule, FormsModule, VersionHistoryComponent, TranslatePipe],
  template: `
    <div class="page-header">
      <div>
        <h1>{{ 'screen_designer.title' | t:'Screen Designer' }}</h1>
        <div class="page-subtitle">{{ 'screen_designer.subtitle' | t:'Kustomizujte dashboard, pipeline, seznamy entit i reporty s verzováním a rollbackem.' }}</div>
      </div>
      <div class="toolbar">
        <button class="btn" (click)="save(false)">Uložit DRAFT</button>
        <button class="btn btn-primary" (click)="save(true)">Publikovat novou verzi</button>
      </div>
    </div>

    @if (error()) { <div class="alert alert-error">{{ error() }}</div> }
    @if (message()) { <div class="alert alert-success">{{ message() }}</div> }

    <div class="designer-grid">
      <div class="card list-panel">
        <h3 class="mb-2">Obrazovky v DB</h3>
        @for (s of screens(); track s.screenCode) {
          <button class="item-btn" [class.active]="screenCode === s.screenCode" (click)="selectScreen(s)">
            <div class="flex justify-between items-center">
              <strong>{{ s.title }}</strong>
              <span class="badge badge-blue">{{ s.screenType }}</span>
            </div>
            <div class="mono muted">{{ s.screenCode }} · v{{ s.currentVersion }}</div>
          </button>
        }
      </div>

      <div>
        @if (screenCode) {
          <div class="card">
            <div class="form-grid cols-4">
              <div class="field"><label>Kód obrazovky</label><input [(ngModel)]="screenCode" readonly /></div>
              <div class="field"><label>Typ</label><input [(ngModel)]="screenType" readonly /></div>
              <div class="field"><label>Nadpis</label><input [(ngModel)]="title" /></div>
              <div class="field"><label>i18n klíč nadpisu</label><input [(ngModel)]="titleKey" placeholder="dashboard.title" /></div>
            </div>
            <div class="form-grid cols-2 mt-2">
              <div class="field"><label>Podnadpis</label><input [(ngModel)]="subtitle" /></div>
              <div class="field"><label>i18n klíč podnadpisu</label><input [(ngModel)]="subtitleKey" placeholder="dashboard.subtitle" /></div>
            </div>
            <div class="field mt-2">
              <label>Popis změny (pro verzi)</label>
              <input [(ngModel)]="changeSummary" placeholder="Např. Úprava sloupců seznamu nebo skrytí widgetu" />
            </div>
          </div>

          @if (screenType === 'DASHBOARD') {
            <div class="card">
              <h3 class="mb-2">Nastavení Dashboardu</h3>
              <div class="form-grid cols-2 mb-2">
                <label class="inline-chk"><input type="checkbox" [(ngModel)]="config.showKpiRow" /> Zobrazit řádek KPI karet</label>
                <div class="field">
                  <label>Počet sloupců panelů</label>
                  <select [(ngModel)]="config.columns">
                    <option [ngValue]="1">1 sloupec</option>
                    <option [ngValue]="2">2 sloupce</option>
                  </select>
                </div>
              </div>
              <h4 class="mb-2">Widgety</h4>
              <div class="table-wrap">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th class="text-center sortable" style="width:105px" [class.sorted]="widgetSort()?.column === 'visible'" (click)="sortWidgets('visible')">
                        Viditelný<span class="sort-indicator">{{ ind(widgetSort(), 'visible') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="widgetSort()?.column === 'id'" (click)="sortWidgets('id')">
                        ID widgetu<span class="sort-indicator">{{ ind(widgetSort(), 'id') }}</span>
                      </th>
                      <th class="sortable" style="width:110px" [class.sorted]="widgetSort()?.column === 'type'" (click)="sortWidgets('type')">
                        Typ<span class="sort-indicator">{{ ind(widgetSort(), 'type') }}</span>
                      </th>
                      <th class="sortable" style="width:110px" [class.sorted]="widgetSort()?.column === 'order'" (click)="sortWidgets('order')">
                        Pořadí<span class="sort-indicator">{{ ind(widgetSort(), 'order') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="widgetSort()?.column === 'titleKey'" (click)="sortWidgets('titleKey')">
                        i18n klíč<span class="sort-indicator">{{ ind(widgetSort(), 'titleKey') }}</span>
                      </th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (w of (config.widgets || []); track w.id) {
                      <tr>
                        <td class="text-center">
                          <input type="checkbox" [(ngModel)]="w.visible" />
                        </td>
                        <td class="mono"><strong>{{ w.id }}</strong></td>
                        <td><span class="badge badge-blue">{{ w.type }}</span></td>
                        <td>
                          <input class="cell-input" type="number" [(ngModel)]="w.order" placeholder="Pořadí" />
                        </td>
                        <td>
                          <input class="cell-input" [(ngModel)]="w.titleKey" placeholder="i18n klíč" />
                        </td>
                      </tr>
                    } @empty {
                      <tr><td colspan="5" class="muted">Žádné widgety.</td></tr>
                    }
                  </tbody>
                </table>
              </div>

              <h4 class="mt-3 mb-2">Tlačítka v hlavičce</h4>
              <div class="table-wrap">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th class="text-center sortable" style="width:105px" [class.sorted]="actionSort()?.column === 'visible'" (click)="sortScreenActions('visible')">
                        Viditelné<span class="sort-indicator">{{ ind(actionSort(), 'visible') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="actionSort()?.column === 'route'" (click)="sortScreenActions('route')">
                        Route<span class="sort-indicator">{{ ind(actionSort(), 'route') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="actionSort()?.column === 'labelKey'" (click)="sortScreenActions('labelKey')">
                        i18n klíč<span class="sort-indicator">{{ ind(actionSort(), 'labelKey') }}</span>
                      </th>
                      <th class="sortable" style="width:140px" [class.sorted]="actionSort()?.column === 'variant'" (click)="sortScreenActions('variant')">
                        Varianta<span class="sort-indicator">{{ ind(actionSort(), 'variant') }}</span>
                      </th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (a of (config.actions || []); track $index) {
                      <tr>
                        <td class="text-center">
                          <input type="checkbox" [(ngModel)]="a.visible" />
                        </td>
                        <td class="mono">{{ a.route }}</td>
                        <td>
                          <input class="cell-input" [(ngModel)]="a.labelKey" placeholder="i18n klíč" />
                        </td>
                        <td>
                          <select class="cell-input" [(ngModel)]="a.variant">
                            <option value="default">default</option>
                            <option value="primary">primary</option>
                          </select>
                        </td>
                      </tr>
                    } @empty {
                      <tr><td colspan="4" class="muted">Žádná tlačítka.</td></tr>
                    }
                  </tbody>
                </table>
              </div>
            </div>
          }

          @if (screenType === 'PIPELINE') {
            <div class="card">
              <h3 class="mb-2">Nastavení Kanban Pipeline</h3>
              <div class="form-grid cols-2">
                <label class="inline-chk"><input type="checkbox" [(ngModel)]="config.showStageSum" /> Zobrazit součet hodnoty fáze</label>
                <label class="inline-chk"><input type="checkbox" [(ngModel)]="config.showProbability" /> Zobrazit pravděpodobnost %</label>
                <label class="inline-chk"><input type="checkbox" [(ngModel)]="config.showOwner" /> Zobrazit vlastníka na kartě</label>
                <label class="inline-chk"><input type="checkbox" [(ngModel)]="config.showQuickMove" /> Zobrazit rychlý přesun fáze</label>
                <label class="inline-chk"><input type="checkbox" [(ngModel)]="config.showColorBorder" /> Barevný horní pruh fáze</label>
                <label class="inline-chk"><input type="checkbox" [(ngModel)]="config.showTableButton" /> Tlačítko „Tabulkový pohled“</label>
                <label class="inline-chk"><input type="checkbox" [(ngModel)]="config.showNewButton" /> Tlačítko „+ Nová příležitost“</label>
                <div class="field"><label>Minimální šířka sloupce (px)</label><input type="number" [(ngModel)]="config.cardMinWidth" /></div>
              </div>
            </div>
          }

          @if (screenType === 'LIST') {
            <div class="card">
              <h3 class="mb-2">Nastavení seznamu ({{ entityName }})</h3>
              <div class="form-grid cols-4 mb-2">
                <div class="field"><label>Záznamů na stránku</label><input type="number" [(ngModel)]="config.pageSize" /></div>
                <div class="field"><label>Výchozí řazení (sloupec)</label><input [(ngModel)]="config.defaultSortBy" /></div>
                <div class="field">
                  <label>Směr řazení</label>
                  <select [(ngModel)]="config.defaultSortDir">
                    <option value="asc">ASC</option>
                    <option value="desc">DESC</option>
                  </select>
                </div>
              </div>
              <div class="flex flex-wrap gap-3 mb-2">
                <label class="inline-chk"><input type="checkbox" [(ngModel)]="config.showSearch" /> Vyhledávání</label>
                <label class="inline-chk"><input type="checkbox" [(ngModel)]="config.showNewButton" /> Tlačítko „Nový záznam“</label>
                <label class="inline-chk"><input type="checkbox" [(ngModel)]="config.showDeleteButton" /> Tlačítko „Smazat“</label>
              </div>
              <h4 class="mb-2">Viditelné sloupce</h4>
              <div class="chips">
                @for (f of entityFields(); track f.fieldName) {
                  <button type="button" class="chip" [class.selected]="(config.columns || []).includes(f.fieldName)"
                          (click)="toggleColumn(f.fieldName)">
                    {{ f.displayName }} <span class="mono">({{ f.fieldName }})</span>
                  </button>
                }
              </div>
              <h4 class="mt-3 mb-2">Vyhledávatelná pole (<span class="mono">search_fields</span>)</h4>
              <div class="page-subtitle mb-2">Zobrazí se jako zaškrtávací pole vlevo od vyhledávání na stránce seznamu.</div>
              <div class="chips">
                @for (f of entityFields(); track f.fieldName) {
                  <button type="button" class="chip" [class.selected]="(config.search_fields || []).includes(f.fieldName)"
                          (click)="toggleSearchField(f.fieldName)">
                    {{ f.displayName }} <span class="mono">({{ f.fieldName }})</span>
                  </button>
                }
              </div>
            </div>
          }

          @if (screenType === 'REPORTS') {
            <div class="card">
              <h3 class="mb-2">Nastavení obrazovky Reportů</h3>
              <div class="form-grid cols-3">
                <div class="field">
                  <label>Počet sloupců</label>
                  <select [(ngModel)]="config.layoutColumns">
                    <option [ngValue]="1">1 sloupec</option>
                    <option [ngValue]="2">2 sloupce</option>
                    <option [ngValue]="3">3 sloupce</option>
                  </select>
                </div>
                <label class="inline-chk"><input type="checkbox" [(ngModel)]="config.showDescriptions" /> Zobrazit popisy reportů</label>
                <label class="inline-chk"><input type="checkbox" [(ngModel)]="config.showChartBadge" /> Zobrazit badge typu grafu</label>
              </div>
            </div>
          }

          <div class="card">
            <div class="card-header">
              <h3>Pokročilá JSON konfigurace</h3>
              <button class="btn btn-sm" (click)="syncJsonFromForm()">Obnovit JSON z formuláře</button>
            </div>
            <textarea rows="8" class="mono json-edit" [(ngModel)]="rawJson"></textarea>
          </div>

          <div class="mt-2">
            <app-version-history
              artifactType="SCREEN"
              [artifactKey]="screenCode"
              [refreshToken]="verRefresh()"
              (applied)="loadAll()">
            </app-version-history>
          </div>
        }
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
    .inline-chk { display: inline-flex; align-items: center; gap: 6px; font-weight: 500; cursor: pointer; }
    .inline-chk input { width: auto; }
    .text-center { text-align: center; }
    .cell-input {
      width: 100%; padding: 6px 8px; border: 1px solid var(--border-strong);
      border-radius: 5px; font-size: 13px; font-family: inherit; background: #fff;
    }
    .chips { display: flex; flex-wrap: wrap; gap: 6px; }
    .chip { padding: 5px 10px; border-radius: 999px; border: 1px solid var(--border-strong); background: #fff; font-size: 12px; cursor: pointer; }
    .chip.selected { background: var(--primary); color: #fff; border-color: var(--primary); }
    .json-edit { width: 100%; padding: 10px; border: 1px solid var(--border-strong); border-radius: 8px; background: #0f172a; color: #e2e8f0; }
  `]
})
export class ScreenDesignerComponent implements OnInit {
  screens = signal<any[]>([]);
  entityFields = signal<any[]>([]);
  widgetSort = signal<TableSortState | null>(null);
  actionSort = signal<TableSortState | null>(null);
  verRefresh = signal(0);

  ind(state: TableSortState | null, col: string): string { return sortIndicator(state, col); }
  sortWidgets(col: string): void {
    const next = toggleSort(this.widgetSort(), col);
    this.widgetSort.set(next);
    this.config.widgets = sortRows(this.config.widgets || [], next);
  }
  sortScreenActions(col: string): void {
    const next = toggleSort(this.actionSort(), col);
    this.actionSort.set(next);
    this.config.actions = sortRows(this.config.actions || [], next);
  }
  error = signal('');
  message = signal('');

  screenCode = '';
  screenType = '';
  entityName = '';
  title = '';
  subtitle = '';
  titleKey = '';
  subtitleKey = '';
  changeSummary = '';
  config: any = {};
  rawJson = '{}';

  constructor(private api: ApiService, private route: ActivatedRoute) {}

  async ngOnInit(): Promise<void> {
    await this.loadAll();
  }

  async loadAll(): Promise<void> {
    const list = await this.api.listScreens();
    this.screens.set(list);
    const qCode = this.route.snapshot.queryParamMap.get('code');
    const target = list.find(s => s.screenCode === (this.screenCode || qCode)) ?? list[0];
    if (target) {
      await this.selectScreen(target);
    }
  }

  async selectScreen(s: any): Promise<void> {
    this.screenCode = s.screenCode;
    this.screenType = s.screenType;
    this.entityName = s.entityName ?? '';
    this.title = s.title ?? '';
    this.subtitle = s.subtitle ?? '';
    this.titleKey = s.titleKey ?? '';
    this.subtitleKey = s.subtitleKey ?? '';
    this.config = JSON.parse(JSON.stringify(s.config ?? {}));
    this.syncJsonFromForm();

    if (this.entityName && this.screenType === 'LIST') {
      const b: MetaEntityBundle = await this.api.getEntity(this.entityName);
      this.entityFields.set(b.fields);
    } else {
      this.entityFields.set([]);
    }
    this.verRefresh.update(v => v + 1);
  }

  toggleColumn(fieldName: string): void {
    const cols: string[] = Array.isArray(this.config.columns) ? [...this.config.columns] : [];
    const idx = cols.indexOf(fieldName);
    if (idx >= 0) cols.splice(idx, 1);
    else cols.push(fieldName);
    this.config.columns = cols;
    this.syncJsonFromForm();
  }

  toggleSearchField(fieldName: string): void {
    const cols: string[] = Array.isArray(this.config.search_fields) ? [...this.config.search_fields] : [];
    const idx = cols.indexOf(fieldName);
    if (idx >= 0) cols.splice(idx, 1);
    else cols.push(fieldName);
    this.config.search_fields = cols;
    this.syncJsonFromForm();
  }

  syncJsonFromForm(): void {
    this.rawJson = JSON.stringify(this.config, null, 2);
  }

  async save(publish: boolean): Promise<void> {
    this.error.set('');
    this.message.set('');
    let parsedConfig = this.config;
    try {
      parsedConfig = JSON.parse(this.rawJson);
      this.config = parsedConfig;
    } catch {
      this.error.set('JSON konfigurace není platná.');
      return;
    }
    try {
      const res = await this.api.saveScreen({
        screenCode: this.screenCode,
        screenType: this.screenType,
        entityName: this.entityName || null,
        title: this.title,
        subtitle: this.subtitle,
        titleKey: this.titleKey || null,
        subtitleKey: this.subtitleKey || null,
        changeSummary: this.changeSummary || (publish ? 'Publikována nová verze obrazovky' : 'Uložen návrh obrazovky'),
        config: parsedConfig
      }, publish);
      this.changeSummary = '';
      this.message.set(`Obrazovka „${this.screenCode}“ uložena jako verze v${res.version.versionNumber} (${res.version.status}).`);
      await this.loadAll();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení obrazovky selhalo.');
    }
  }
}
