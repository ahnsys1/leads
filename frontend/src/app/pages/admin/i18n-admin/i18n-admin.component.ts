import { Component, OnInit, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../../core/api.service';
import { I18nService } from '../../../core/i18n.service';
import { TranslatePipe } from '../../../shared/translate.pipe';
import { TableSortState, sortIndicator, sortRows, toggleSort } from '../../../shared/table-sort';

@Component({
  selector: 'app-i18n-admin',
  standalone: true,
  imports: [CommonModule, FormsModule, TranslatePipe],
  template: `
    <div class="page-header">
      <div>
        <h1>{{ 'i18n.title' | t:'Lokalizace (i18n)' }}</h1>
        <div class="page-subtitle">{{ 'i18n.subtitle' | t:'Spravujte jazyky a překladové klíče přímo v databázi bez nutnosti rebuildu.' }}</div>
      </div>
      <div class="toolbar">
        <button class="btn" (click)="reloadApp()">Aplikovat překlady do UI</button>
      </div>
    </div>

    @if (error()) { <div class="alert alert-error">{{ error() }}</div> }
    @if (message()) { <div class="alert alert-success">{{ message() }}</div> }

    <div class="tabs">
      <button class="tab-btn" [class.active]="tab() === 'translations'" (click)="tab.set('translations')">Překladové klíče</button>
      <button class="tab-btn" [class.active]="tab() === 'languages'" (click)="tab.set('languages')">Jazyky</button>
    </div>

    @if (tab() === 'translations') {
      <div class="card mb-2">
        <div class="form-grid cols-4">
          <div class="field">
            <label>Filtr jazyka</label>
            <select [(ngModel)]="filterLang" (ngModelChange)="loadTranslations()">
              <option value="">Všechny jazyky</option>
              @for (l of languages(); track l.code) {
                <option [value]="l.code">{{ l.nativeName }} ({{ l.code }})</option>
              }
            </select>
          </div>
          <div class="field">
            <label>Hledat klíč nebo text</label>
            <input [(ngModel)]="search" (keyup.enter)="loadTranslations()" placeholder="dashboard." />
          </div>
          <div class="field" style="justify-content:flex-end">
            <button class="btn" (click)="loadTranslations()">Filtrovat</button>
          </div>
        </div>
      </div>

      <div class="card mb-2">
        <h3 class="mb-2">Přidat / aktualizovat překlad</h3>
        <div class="form-grid cols-4">
          <div class="field">
            <label>Jazyk</label>
            <select [(ngModel)]="newItem.languageCode">
              @for (l of languages(); track l.code) {
                <option [value]="l.code">{{ l.code }}</option>
              }
            </select>
          </div>
          <div class="field"><label>Klíč</label><input [(ngModel)]="newItem.translationKey" placeholder="dashboard.title" /></div>
          <div class="field"><label>Text</label><input [(ngModel)]="newItem.translationValue" placeholder="Přeložený text" /></div>
          <div class="field"><label>Kategorie</label><input [(ngModel)]="newItem.category" placeholder="COMMON" /></div>
        </div>
        <button class="btn btn-primary btn-sm mt-2" (click)="saveNew()">Uložit překlad</button>
      </div>

      <div class="card">
        <div class="table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th class="sortable" [class.sorted]="transSort()?.column === 'languageCode'" (click)="sortTrans('languageCode')">
                  Jazyk<span class="sort-indicator">{{ ind(transSort(), 'languageCode') }}</span>
                </th>
                <th class="sortable" [class.sorted]="transSort()?.column === 'category'" (click)="sortTrans('category')">
                  Kategorie<span class="sort-indicator">{{ ind(transSort(), 'category') }}</span>
                </th>
                <th class="sortable" [class.sorted]="transSort()?.column === 'translationKey'" (click)="sortTrans('translationKey')">
                  Klíč<span class="sort-indicator">{{ ind(transSort(), 'translationKey') }}</span>
                </th>
                <th class="sortable" [class.sorted]="transSort()?.column === 'translationValue'" (click)="sortTrans('translationValue')">
                  Hodnota<span class="sort-indicator">{{ ind(transSort(), 'translationValue') }}</span>
                </th>
                <th class="text-right">Akce</th>
              </tr>
            </thead>
            <tbody>
              @for (row of sortedRows(); track row.id) {
                <tr>
                  <td><span class="badge badge-blue">{{ row.languageCode }}</span></td>
                  <td><span class="badge">{{ row.category }}</span></td>
                  <td class="mono">{{ row.translationKey }}</td>
                  <td style="min-width:260px">
                    <input class="inline-edit" [(ngModel)]="row.translationValue" />
                  </td>
                  <td class="text-right">
                    <div class="flex gap-2" style="justify-content:flex-end">
                      <button class="btn btn-sm btn-primary" (click)="saveRow(row)">Uložit</button>
                      <button class="btn btn-sm btn-danger" (click)="removeRow(row.id)">Smazat</button>
                    </div>
                  </td>
                </tr>
              } @empty {
                <tr><td colspan="5" class="muted">Žádné překlady nenalezeny.</td></tr>
              }
            </tbody>
          </table>
        </div>
      </div>
    }

    @if (tab() === 'languages') {
      <div class="card mb-2">
        <h3 class="mb-2">Přidat jazyk</h3>
        <div class="form-grid cols-4">
          <div class="field"><label>Kód (ISO)</label><input [(ngModel)]="newLang.code" placeholder="de" /></div>
          <div class="field"><label>Název (EN)</label><input [(ngModel)]="newLang.name" placeholder="German" /></div>
          <div class="field"><label>Natívní název</label><input [(ngModel)]="newLang.nativeName" placeholder="Deutsch" /></div>
          <div class="field" style="justify-content:flex-end">
            <label class="inline-chk"><input type="checkbox" [(ngModel)]="newLang.isDefault" /> Výchozí jazyk</label>
          </div>
        </div>
        <button class="btn btn-primary btn-sm mt-2" (click)="saveLang()">Uložit jazyk</button>
      </div>

      <div class="card">
        <table class="data-table">
          <thead>
            <tr>
              <th class="sortable" [class.sorted]="langSort()?.column === 'code'" (click)="sortLangs('code')">
                Kód<span class="sort-indicator">{{ ind(langSort(), 'code') }}</span>
              </th>
              <th class="sortable" [class.sorted]="langSort()?.column === 'name'" (click)="sortLangs('name')">
                Název<span class="sort-indicator">{{ ind(langSort(), 'name') }}</span>
              </th>
              <th class="sortable" [class.sorted]="langSort()?.column === 'nativeName'" (click)="sortLangs('nativeName')">
                Natívní název<span class="sort-indicator">{{ ind(langSort(), 'nativeName') }}</span>
              </th>
              <th class="sortable" [class.sorted]="langSort()?.column === 'isDefault'" (click)="sortLangs('isDefault')">
                Výchozí<span class="sort-indicator">{{ ind(langSort(), 'isDefault') }}</span>
              </th>
              <th class="sortable" [class.sorted]="langSort()?.column === 'active'" (click)="sortLangs('active')">
                Aktivní<span class="sort-indicator">{{ ind(langSort(), 'active') }}</span>
              </th>
            </tr>
          </thead>
          <tbody>
            @for (l of sortedLanguages(); track l.code) {
              <tr>
                <td class="mono"><strong>{{ l.code }}</strong></td>
                <td>{{ l.name }}</td>
                <td>{{ l.nativeName }}</td>
                <td><span class="badge" [class.badge-green]="l.isDefault">{{ l.isDefault ? 'Ano' : 'Ne' }}</span></td>
                <td><span class="badge" [class.badge-green]="l.active">{{ l.active ? 'Ano' : 'Ne' }}</span></td>
              </tr>
            }
          </tbody>
        </table>
      </div>
    }
  `,
  styles: [`
    .inline-edit { width: 100%; padding: 6px 8px; border: 1px solid var(--border-strong); border-radius: 5px; font-size: 13px; }
    .inline-chk { display: inline-flex; align-items: center; gap: 6px; font-weight: 500; }
    .inline-chk input { width: auto; }
  `]
})
export class I18nAdminComponent implements OnInit {
  tab = signal<'translations' | 'languages'>('translations');
  languages = signal<any[]>([]);
  rows = signal<any[]>([]);
  transSort = signal<TableSortState | null>(null);
  langSort = signal<TableSortState | null>(null);
  sortedRows = computed(() => sortRows(this.rows(), this.transSort()));
  sortedLanguages = computed(() => sortRows(this.languages(), this.langSort()));
  filterLang = 'cs';

  ind(state: TableSortState | null, col: string): string { return sortIndicator(state, col); }
  sortTrans(col: string): void { this.transSort.set(toggleSort(this.transSort(), col)); }
  sortLangs(col: string): void { this.langSort.set(toggleSort(this.langSort(), col)); }
  search = '';
  error = signal('');
  message = signal('');

  newItem = { languageCode: 'cs', translationKey: '', translationValue: '', category: 'COMMON' };
  newLang = { code: '', name: '', nativeName: '', isDefault: false, active: true };

  constructor(private api: ApiService, private i18n: I18nService) {}

  async ngOnInit(): Promise<void> {
    await this.loadLanguages();
    await this.loadTranslations();
  }

  async loadLanguages(): Promise<void> {
    this.languages.set(await this.api.listLanguages(true));
  }

  async loadTranslations(): Promise<void> {
    this.rows.set(await this.api.listTranslations({ lang: this.filterLang, search: this.search }));
  }

  async saveNew(): Promise<void> {
    this.error.set('');
    try {
      await this.api.upsertTranslation(this.newItem);
      this.newItem.translationKey = '';
      this.newItem.translationValue = '';
      this.message.set('Překlad uložen.');
      await this.loadTranslations();
      await this.i18n.reloadCurrent();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení překladu selhalo.');
    }
  }

  async saveRow(row: any): Promise<void> {
    this.error.set('');
    try {
      await this.api.upsertTranslation({
        languageCode: row.languageCode,
        translationKey: row.translationKey,
        translationValue: row.translationValue,
        category: row.category
      });
      this.message.set(`Klíč „${row.translationKey}“ (${row.languageCode}) uložen.`);
      await this.i18n.reloadCurrent();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení selhalo.');
    }
  }

  async removeRow(id: string): Promise<void> {
    await this.api.deleteTranslation(id);
    await this.loadTranslations();
  }

  async saveLang(): Promise<void> {
    this.error.set('');
    try {
      await this.api.saveLanguage(this.newLang);
      this.newLang = { code: '', name: '', nativeName: '', isDefault: false, active: true };
      await this.loadLanguages();
      await this.i18n.init();
      this.message.set('Jazyk uložen.');
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení jazyka selhalo.');
    }
  }

  async reloadApp(): Promise<void> {
    await this.i18n.init();
    this.message.set('Překlady v UI byly obnoveny.');
  }
}
