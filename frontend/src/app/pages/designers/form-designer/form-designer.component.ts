import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../../core/api.service';
import { MetaEntityBundle, MetaForm } from '../../../core/models';
import { VersionHistoryComponent } from '../../../shared/version-history.component';

@Component({
  selector: 'app-form-designer',
  standalone: true,
  imports: [CommonModule, FormsModule, VersionHistoryComponent],
  template: `
    <div class="page-header">
      <div>
        <h1>Form / UI Designer</h1>
        <div class="page-subtitle">Skládejte sekce, sloupce a vazební záložky z metadat tabulek s verzováním a rollbackem.</div>
      </div>
      <div class="toolbar">
        <button class="btn" (click)="newForm()">+ Nový formulář</button>
        <button class="btn" (click)="save(false)">Uložit jako DRAFT</button>
        <button class="btn btn-primary" (click)="save(true)">Publikovat novou verzi</button>
      </div>
    </div>

    @if (error()) { <div class="alert alert-error">{{ error() }}</div> }
    @if (message()) { <div class="alert alert-success">{{ message() }}</div> }

    <div class="designer-grid">
      <div class="card list-panel">
        <h3 class="mb-2">Existující formuláře</h3>
        @for (f of forms(); track f.formCode) {
          <button class="item-btn" [class.active]="formCode === f.formCode" (click)="selectForm(f)">
            <strong>{{ f.name }}</strong>
            <div class="mono muted">{{ f.entityName }} · v{{ f.currentVersion }}</div>
          </button>
        }
      </div>

      <div>
        <div class="card">
          <div class="form-grid cols-4">
            <div class="field"><label>Kód formuláře</label><input [(ngModel)]="formCode" placeholder="lead_custom" /></div>
            <div class="field">
              <label>Entita</label>
              <select [(ngModel)]="entityName" (ngModelChange)="loadEntityFields($event)">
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
            <input [(ngModel)]="changeSummary" placeholder="Např. Přidána sekce kvalifikace" />
          </div>
        </div>

        <div class="card">
          <div class="card-header">
            <h3>Sekce formuláře</h3>
            <button class="btn btn-sm" (click)="addSection()">+ Přidat sekci</button>
          </div>

          @for (sec of sections; track $index; let i = $index) {
            <div class="sec-box">
              <div class="form-grid cols-3 mb-2">
                <div class="field"><label>Název sekce</label><input [(ngModel)]="sec.title" /></div>
                <div class="field">
                  <label>Sloupců</label>
                  <select [(ngModel)]="sec.columns">
                    <option [ngValue]="1">1 sloupec</option>
                    <option [ngValue]="2">2 sloupce</option>
                    <option [ngValue]="3">3 sloupce</option>
                  </select>
                </div>
                <div class="field" style="justify-content:flex-end; align-items:flex-end">
                  <button class="btn btn-sm btn-danger" (click)="sections.splice(i, 1)">Odebrat sekci</button>
                </div>
              </div>

              <div class="chips">
                @for (f of entityFields(); track f.fieldName) {
                  <button type="button" class="chip" [class.selected]="sec.fields.includes(f.fieldName)"
                          (click)="toggleField(sec, f.fieldName)">
                    {{ f.displayName }} <span class="mono">({{ f.fieldName }})</span>
                  </button>
                }
              </div>
            </div>
          }
        </div>

        @if (formCode) {
          <div class="mt-2">
            <app-version-history
              artifactType="FORM"
              [artifactKey]="formCode"
              [refreshToken]="verRefresh()"
              (applied)="loadAll()">
            </app-version-history>
          </div>
        }
      </div>
    </div>
  `,
  styles: [`
    .designer-grid { display: grid; grid-template-columns: 260px 1fr; gap: 16px; align-items: start; }
    @media (max-width: 960px) { .designer-grid { grid-template-columns: 1fr; } }
    .list-panel { padding: 14px; display: flex; flex-direction: column; gap: 6px; }
    .item-btn {
      text-align: left; padding: 10px 12px; border-radius: 7px; border: 1px solid var(--border);
      background: #fff; cursor: pointer;
    }
    .item-btn.active { border-color: var(--primary); background: var(--primary-soft); }
    .sec-box { background: var(--surface-alt); border: 1px solid var(--border); border-radius: 8px; padding: 14px; margin-bottom: 12px; }
    .chips { display: flex; flex-wrap: wrap; gap: 6px; }
    .chip {
      padding: 5px 10px; border-radius: 999px; border: 1px solid var(--border-strong);
      background: #fff; font-size: 12px; cursor: pointer;
    }
    .chip.selected { background: var(--primary); color: #fff; border-color: var(--primary); }
    .inline-chk { display: inline-flex; align-items: center; gap: 6px; padding-top: 8px; font-weight: 500; }
    .inline-chk input { width: auto; }
  `]
})
export class FormDesignerComponent implements OnInit {
  entities = signal<MetaEntityBundle[]>([]);
  forms = signal<MetaForm[]>([]);
  entityFields = signal<any[]>([]);
  verRefresh = signal(0);
  error = signal('');
  message = signal('');

  formCode = '';
  entityName = 'lead';
  formName = '';
  isDefault = true;
  changeSummary = '';
  sections: Array<{ title: string; columns: number; fields: string[] }> = [];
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
    this.verRefresh.update(v => v + 1);
  }

  newForm(): void {
    this.formCode = this.entityName + '_form_' + Math.floor(Math.random() * 100);
    this.formName = 'Nový formulář';
    this.isDefault = false;
    this.sections = [{ title: 'Hlavní sekce', columns: 2, fields: [] }];
    this.relatedTabs = [];
  }

  async loadEntityFields(entityName: string): Promise<void> {
    const bundle = await this.api.getEntity(entityName);
    this.entityFields.set(bundle.fields);
  }

  addSection(): void {
    this.sections.push({ title: 'Nová sekce', columns: 2, fields: [] });
  }

  toggleField(sec: { fields: string[] }, fieldName: string): void {
    const idx = sec.fields.indexOf(fieldName);
    if (idx >= 0) sec.fields.splice(idx, 1);
    else sec.fields.push(fieldName);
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
