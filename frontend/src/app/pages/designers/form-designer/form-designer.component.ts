import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import {
  CdkDrag,
  CdkDragDrop,
  CdkDragHandle,
  CdkDragPlaceholder,
  CdkDropList,
  moveItemInArray,
  transferArrayItem
} from '@angular/cdk/drag-drop';
import { ApiService } from '../../../core/api.service';
import { MetaEntityBundle, MetaField, MetaForm, MetaValidationRule } from '../../../core/models';
import { VersionHistoryComponent } from '../../../shared/version-history.component';

interface DesignerSection {
  title: string;
  columns: number;
  fields: string[];
}

@Component({
  selector: 'app-form-designer',
  standalone: true,
  imports: [
    CommonModule,
    FormsModule,
    CdkDropList,
    CdkDrag,
    CdkDragHandle,
    CdkDragPlaceholder,
    VersionHistoryComponent
  ],
  template: `
    <div class="page-header">
      <div>
        <h1>Form / UI Designer (Drag &amp; Drop)</h1>
        <div class="page-subtitle">Přetahujte pole z tabulky do sekcí, měňte pořadí polí i celých sekcí a ukládejte verzované šablony.</div>
      </div>
      <div class="toolbar">
        <button class="btn" [class.btn-primary]="previewMode()" (click)="previewMode.set(!previewMode())">
          {{ previewMode() ? '← Zpět do návrhu' : '👁 Náhled formuláře' }}
        </button>
        <button class="btn" (click)="newForm()">+ Nový formulář</button>
        <button class="btn" (click)="save(false)">Uložit DRAFT</button>
        <button class="btn btn-primary" (click)="save(true)">Publikovat novou verzi</button>
      </div>
    </div>

    @if (error()) { <div class="alert alert-error">{{ error() }}</div> }
    @if (message()) { <div class="alert alert-success">{{ message() }}</div> }

    <div class="top-grid">
      <div class="card list-panel">
        <h3 class="mb-2">Existující formuláře</h3>
        @for (f of forms(); track f.formCode) {
          <button class="item-btn" [class.active]="formCode === f.formCode" (click)="selectForm(f)">
            <strong>{{ f.name }}</strong>
            <div class="mono muted">{{ f.entityName }} · v{{ f.currentVersion }}</div>
          </button>
        }
      </div>

      <div class="card">
        <div class="form-grid cols-4">
          <div class="field"><label>Kód formuláře</label><input [(ngModel)]="formCode" placeholder="lead_custom" /></div>
          <div class="field">
            <label>Entita</label>
            <select [(ngModel)]="entityName" (ngModelChange)="onEntityChange($event)">
              @for (e of entities(); track e.entityName) {
                <option [value]="e.entityName">{{ e.displayName }} ({{ e.entityName }})</option>
              }
            </select>
          </div>
          <div class="field"><label>Název</label><input [(ngModel)]="formName" placeholder="Můj formulář" /></div>
          <div class="field">
            <label>Výchozí pro entitu</label>
            <label class="inline-chk"><input type="checkbox" [(ngModel)]="isDefault" /> Používat jako výchozí</label>
          </div>
        </div>
        <div class="field mt-2">
          <label>Popis změny (pro verzi)</label>
          <input [(ngModel)]="changeSummary" placeholder="Např. Přeuspořádání polí pomocí Drag & Drop" />
        </div>
      </div>
    </div>

    @if (!previewMode()) {
      <div class="dnd-workspace mt-3">
        <aside class="card palette">
          <div class="card-header">
            <h3>Paleta polí</h3>
            <span class="badge">{{ availableFields.length }}</span>
          </div>
          <div class="muted small mb-2">Přetáhněte pole do libovolné sekce vpravo.</div>

          <div class="palette-list"
               cdkDropList
               id="palette-list"
               [cdkDropListData]="availableFields"
               [cdkDropListConnectedTo]="sectionDropIds"
               [cdkDropListSortingDisabled]="true"
               [cdkDropListEnterPredicate]="isFieldDrag"
               (cdkDropListDropped)="dropToPalette($event)">
            @for (fn of availableFields; track fn) {
              <div class="drag-field palette-item" cdkDrag [cdkDragData]="fn">
                <div class="drag-placeholder" *cdkDragPlaceholder></div>
                <span class="drag-grip">⠿</span>
                <div class="drag-body">
                  <div class="drag-label">
                    {{ fieldMeta(fn)?.displayName || fn }}
                    @if (isRequired(fn)) { <span class="req-star">*</span> }
                  </div>
                  <div class="drag-meta">
                    <span class="mono">{{ fn }}</span>
                    <span class="badge badge-blue">{{ fieldMeta(fn)?.dataType || 'STRING' }}</span>
                  </div>
                </div>
              </div>
            } @empty {
              <div class="empty-zone">Všechna pole jsou umístěna ve formuláři.</div>
            }
          </div>
        </aside>

        <section class="canvas">
          <div class="card-header mb-2">
            <h3>Plátno formuláře ({{ sections.length }} sekcí)</h3>
            <button class="btn btn-sm btn-primary" (click)="addSection()">+ Přidat sekci</button>
          </div>

          <div class="sections-stack"
               cdkDropList
               id="sections-list"
               [cdkDropListData]="sections"
               [cdkDropListEnterPredicate]="isSectionDrag"
               (cdkDropListDropped)="dropSection($event)">
            @for (sec of sections; track sec; let i = $index) {
              <div class="card sec-card" cdkDrag [cdkDragData]="sec">
                <div class="sec-placeholder" *cdkDragPlaceholder></div>

                <div class="sec-head">
                  <span class="sec-handle" cdkDragHandle title="Přetáhnout sekci">⋮⋮</span>
                  <input class="sec-title-input" [(ngModel)]="sec.title" placeholder="Název sekce" />
                  <select class="sec-col-select" [(ngModel)]="sec.columns">
                    <option [ngValue]="1">1 sloupec</option>
                    <option [ngValue]="2">2 sloupce</option>
                    <option [ngValue]="3">3 sloupce</option>
                  </select>
                  <button class="btn btn-sm btn-danger" (click)="removeSection(i)">Odebrat sekci</button>
                </div>

                <div class="sec-dropzone"
                     [ngClass]="'cols-' + (sec.columns || 2)"
                     cdkDropList
                     [id]="'section-' + i"
                     [cdkDropListData]="sec.fields"
                     [cdkDropListConnectedTo]="connectedToForSection(i)"
                     [cdkDropListOrientation]="'mixed'"
                     [cdkDropListEnterPredicate]="isFieldDrag"
                     (cdkDropListDropped)="dropField($event)">
                  @for (fn of sec.fields; track fn) {
                    <div class="drag-field placed-item" cdkDrag [cdkDragData]="fn">
                      <div class="drag-placeholder" *cdkDragPlaceholder></div>
                      <span class="drag-grip">⠿</span>
                      <div class="drag-body">
                        <div class="drag-label">
                          {{ fieldMeta(fn)?.displayName || fn }}
                          @if (isRequired(fn)) { <span class="req-star">*</span> }
                        </div>
                        <div class="drag-meta">
                          <span class="mono">{{ fn }}</span>
                          <span class="badge">{{ fieldMeta(fn)?.dataType || 'STRING' }}</span>
                        </div>
                      </div>
                      <button type="button" class="remove-btn" title="Vrátit do palety" (click)="removeFieldFromSection(sec, fn)">×</button>
                    </div>
                  } @empty {
                    <div class="empty-zone empty-wide">Přetáhněte sem pole z palety nebo z jiné sekce</div>
                  }
                </div>
              </div>
            } @empty {
              <div class="card empty-zone">Zatím žádné sekce. Klikněte na „+ Přidat sekci“.</div>
            }
          </div>
        </section>
      </div>
    } @else {
      <div class="mt-3">
        @for (sec of sections; track $index) {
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
                      <textarea rows="2" disabled [placeholder]="f.fieldName"></textarea>
                    } @else if (f.dataType === 'BOOLEAN') {
                      <label class="inline-chk"><input type="checkbox" disabled /> Ano / Ne</label>
                    } @else if (f.dataType === 'ENUM' || f.dataType === 'UUID_REF') {
                      <select disabled><option>-- {{ f.dataType }} --</option></select>
                    } @else {
                      <input disabled [placeholder]="f.dataType + ' (' + f.fieldName + ')'" />
                    }
                  </div>
                }
              }
            </div>
          </div>
        }
      </div>
    }

    @if (formCode) {
      <div class="mt-3">
        <app-version-history
          artifactType="FORM"
          [artifactKey]="formCode"
          [refreshToken]="verRefresh()"
          (applied)="loadAll()">
        </app-version-history>
      </div>
    }
  `,
  styles: [`
    .top-grid { display: grid; grid-template-columns: 270px 1fr; gap: 16px; align-items: start; }
    .dnd-workspace { display: grid; grid-template-columns: 290px 1fr; gap: 16px; align-items: start; }
    @media (max-width: 1024px) {
      .top-grid, .dnd-workspace { grid-template-columns: 1fr; }
    }
    .list-panel { padding: 14px; display: flex; flex-direction: column; gap: 6px; }
    .item-btn {
      text-align: left; padding: 10px 12px; border-radius: 7px; border: 1px solid var(--border);
      background: #fff; cursor: pointer;
    }
    .item-btn.active { border-color: var(--primary); background: var(--primary-soft); }
    .small { font-size: 12px; }
    .inline-chk { display: inline-flex; align-items: center; gap: 6px; padding-top: 8px; font-weight: 500; }
    .inline-chk input { width: auto; }

    .palette { position: sticky; top: 16px; padding: 16px; }
    .palette-list { display: flex; flex-direction: column; gap: 8px; min-height: 120px; }

    .sections-stack { display: flex; flex-direction: column; gap: 14px; }
    .sec-card { padding: 14px 16px; border: 1px solid var(--border-strong); }
    .sec-head {
      display: flex; align-items: center; gap: 10px; margin-bottom: 12px; flex-wrap: wrap;
    }
    .sec-handle {
      cursor: grab; color: #94a3b8; font-size: 18px; line-height: 1; padding: 2px 4px; user-select: none;
    }
    .sec-handle:active { cursor: grabbing; }
    .sec-title-input {
      flex: 1; min-width: 180px; padding: 7px 10px; font-weight: 600; font-size: 14px;
      border: 1px solid var(--border-strong); border-radius: 6px;
    }
    .sec-col-select {
      padding: 6px 10px; border: 1px solid var(--border-strong); border-radius: 6px; font-size: 12px; background: #fff;
    }

    .sec-dropzone {
      display: grid; gap: 10px; min-height: 68px; padding: 10px;
      background: var(--surface-alt); border: 2px dashed var(--border-strong); border-radius: 8px;
    }
    .sec-dropzone.cdk-drop-list-dragging,
    .sec-dropzone.cdk-drop-list-receiving { border-color: var(--primary); background: var(--primary-soft); }
    .empty-zone {
      padding: 18px 12px; text-align: center; font-size: 12px; color: var(--text-muted);
      border: 1px dashed var(--border-strong); border-radius: 8px; background: #f8fafc;
    }
    .empty-wide { grid-column: 1 / -1; }

    .drag-field {
      display: flex; align-items: center; gap: 8px; padding: 9px 10px;
      background: #fff; border: 1px solid var(--border-strong); border-radius: 7px;
      box-shadow: 0 1px 2px rgba(15, 23, 42, 0.05); cursor: grab;
      transition: box-shadow 0.15s, border-color 0.15s;
    }
    .drag-field:hover { border-color: var(--primary); box-shadow: 0 3px 8px rgba(37, 99, 235, 0.12); }
    .drag-field:active { cursor: grabbing; }
    .drag-grip { color: #94a3b8; font-size: 15px; user-select: none; }
    .drag-body { flex: 1; min-width: 0; }
    .drag-label { font-size: 13px; font-weight: 600; color: var(--text); white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
    .drag-meta { display: flex; align-items: center; gap: 6px; margin-top: 2px; font-size: 11px; color: var(--text-muted); }
    .remove-btn {
      width: 24px; height: 24px; border-radius: 6px; border: 1px solid transparent;
      background: transparent; color: #94a3b8; font-size: 18px; line-height: 1; cursor: pointer;
    }
    .remove-btn:hover { background: var(--danger-soft); color: var(--danger); }

    .cdk-drag-preview {
      box-shadow: 0 10px 25px rgba(15, 23, 42, 0.18); border-radius: 7px; opacity: 0.95;
    }
    .cdk-drag-animating { transition: transform 180ms cubic-bezier(0, 0, 0.2, 1); }
    .drag-placeholder {
      background: #dbeafe; border: 2px dashed var(--primary); border-radius: 7px; min-height: 48px;
    }
    .sec-placeholder {
      background: #dbeafe; border: 2px dashed var(--primary); border-radius: 10px; min-height: 90px;
    }
  `]
})
export class FormDesignerComponent implements OnInit {
  entities = signal<MetaEntityBundle[]>([]);
  forms = signal<MetaForm[]>([]);
  entityFields = signal<MetaField[]>([]);
  validations = signal<MetaValidationRule[]>([]);
  availableFields: string[] = [];
  sectionDropIds: string[] = [];
  verRefresh = signal(0);
  previewMode = signal(false);
  error = signal('');
  message = signal('');

  formCode = '';
  entityName = 'lead';
  formName = '';
  isDefault = true;
  changeSummary = '';
  sections: DesignerSection[] = [];
  relatedTabs: any[] = [];

  constructor(private api: ApiService) {}

  async ngOnInit(): Promise<void> {
    await this.loadAll();
  }

  async loadAll(): Promise<void> {
    const [ents, forms] = await Promise.all([this.api.listEntities(), this.api.listForms()]);
    this.entities.set(ents);
    this.forms.set(forms);
    if (forms.length) {
      const current = forms.find(f => f.formCode === this.formCode) ?? forms[0];
      await this.selectForm(current);
    } else if (ents.length) {
      await this.loadEntityFields(ents[0].entityName);
    }
  }

  async selectForm(f: MetaForm): Promise<void> {
    this.formCode = f.formCode;
    this.entityName = f.entityName;
    this.formName = f.name;
    this.isDefault = f.isDefault;
    this.sections = (f.layout?.sections ?? []).map(s => ({
      title: s.title,
      columns: s.columns ?? 2,
      fields: [...(s.fields ?? [])]
    }));
    this.relatedTabs = [...(f.layout?.relatedTabs ?? [])];
    await this.loadEntityFields(f.entityName);
    this.recomputeAvailable();
    this.verRefresh.update(v => v + 1);
  }

  async onEntityChange(entityName: string): Promise<void> {
    await this.loadEntityFields(entityName);
    this.sections = [{ title: 'Hlavní sekce', columns: 2, fields: [] }];
    this.recomputeAvailable();
  }

  newForm(): void {
    this.formCode = this.entityName + '_form_' + Math.floor(Math.random() * 1000);
    this.formName = 'Nový formulář';
    this.isDefault = false;
    this.sections = [{ title: 'Hlavní sekce', columns: 2, fields: [] }];
    this.relatedTabs = [];
    this.previewMode.set(false);
    this.recomputeAvailable();
  }

  async loadEntityFields(entityName: string): Promise<void> {
    const bundle = await this.api.getEntity(entityName);
    this.entityFields.set(bundle.fields);
    this.validations.set(bundle.validations ?? []);
  }

  private recomputeAvailable(): void {
    const placed = new Set<string>();
    for (const sec of this.sections) {
      for (const fn of sec.fields) placed.add(fn);
    }
    this.availableFields = this.entityFields()
      .map(f => f.fieldName)
      .filter(fn => !placed.has(fn));
    this.sectionDropIds = this.sections.map((_, i) => `section-${i}`);
  }

  connectedToForSection(index: number): string[] {
    return ['palette-list', ...this.sectionDropIds.filter(id => id !== `section-${index}`)];
  }

  readonly isFieldDrag = (drag: CdkDrag): boolean => typeof drag.data === 'string';
  readonly isSectionDrag = (drag: CdkDrag): boolean => typeof drag.data === 'object' && drag.data !== null;

  fieldMeta(fieldName: string): MetaField | undefined {
    return this.entityFields().find(f => f.fieldName === fieldName);
  }

  isRequired(fieldName: string): boolean {
    return this.validations().some(r => r.active && r.fieldName === fieldName && r.ruleType === 'REQUIRED');
  }

  addSection(): void {
    this.sections.push({ title: 'Nová sekce', columns: 2, fields: [] });
    this.recomputeAvailable();
  }

  removeSection(index: number): void {
    this.sections.splice(index, 1);
    this.recomputeAvailable();
  }

  removeFieldFromSection(sec: DesignerSection, fieldName: string): void {
    const idx = sec.fields.indexOf(fieldName);
    if (idx >= 0) sec.fields.splice(idx, 1);
    this.recomputeAvailable();
  }

  dropSection(event: CdkDragDrop<DesignerSection[]>): void {
    moveItemInArray(this.sections, event.previousIndex, event.currentIndex);
    this.recomputeAvailable();
  }

  dropField(event: CdkDragDrop<string[]>): void {
    if (event.previousContainer === event.container) {
      moveItemInArray(event.container.data, event.previousIndex, event.currentIndex);
    } else {
      transferArrayItem(
        event.previousContainer.data,
        event.container.data,
        event.previousIndex,
        event.currentIndex
      );
      this.recomputeAvailable();
    }
  }

  dropToPalette(event: CdkDragDrop<string[]>): void {
    if (event.previousContainer === event.container) return;
    transferArrayItem(
      event.previousContainer.data,
      event.container.data,
      event.previousIndex,
      event.currentIndex
    );
    this.recomputeAvailable();
  }

  async save(publish: boolean): Promise<void> {
    this.error.set('');
    this.message.set('');
    try {
      const res = await this.api.saveForm({
        formCode: this.formCode,
        entityName: this.entityName,
        name: this.formName,
        isDefault: this.isDefault,
        changeSummary: this.changeSummary || (publish ? 'Publikována nová verze formuláře' : 'Uložen návrh formuláře'),
        layout: { columns: 2, sections: this.sections, relatedTabs: this.relatedTabs }
      }, publish);
      this.changeSummary = '';
      this.message.set(`Formulář uložen jako verze v${res.version.versionNumber} (${res.version.status}).`);
      await this.loadAll();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení formuláře selhalo.');
    }
  }
}
