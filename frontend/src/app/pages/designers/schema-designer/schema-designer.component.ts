import { Component, ElementRef, OnInit, ViewChild, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../../core/api.service';
import { AuthService } from '../../../core/auth.service';
import { MetaEntityBundle } from '../../../core/models';
import { VersionHistoryComponent } from '../../../shared/version-history.component';
import { TableSortState, sortIndicator, sortRows, toggleSort } from '../../../shared/table-sort';

@Component({
  selector: 'app-schema-designer',
  standalone: true,
  imports: [CommonModule, FormsModule, VersionHistoryComponent],
  template: `
    <div class="page-header">
      <div>
        <h1>Schema Designer (DB & Metadata)</h1>
        <div class="page-subtitle">Navrhujte tabulky, sloupce, vazby a validační pravidla. Nasazení provede bezpečný PostgreSQL DDL a uloží verzi.</div>
      </div>
      <div class="toolbar">
        <button class="btn" (click)="showNewEntity.set(!showNewEntity()); showRenameEntity.set(false); showDeleteConfirm.set(false)">+ Nová tabulka / entita</button>
        @if (selected()) {
          <button class="btn" (click)="openRename()">✎ Přejmenovat / Upravit</button>
          @if (!selected()!.systemEntity) {
            <button class="btn btn-danger" (click)="openDelete()">Smazat entitu</button>
          }
          <button class="btn btn-primary" (click)="deploy()">Nasadit do PostgreSQL (DDL + Verze)</button>
        }
      </div>
    </div>

    @if (error()) { <div class="alert alert-error">{{ error() }}</div> }
    @if (message()) { <div class="alert alert-success">{{ message() }}</div> }

    @if (showRenameEntity() && selected(); as ent) {
      <div class="card mb-2">
        <h3 class="mb-2">Přejmenovat / upravit entitu: {{ ent.displayName }}</h3>
        <div class="form-grid cols-4">
          <div class="field">
            <label>Kód entity {{ ent.systemEntity ? '(systémová – zamčeno)' : '' }}</label>
            <input [(ngModel)]="renameForm.entityName" [disabled]="ent.systemEntity" />
          </div>
          <div class="field">
            <label>Název tabulky (DB) {{ ent.systemEntity ? '(systémová – zamčeno)' : '' }}</label>
            <input [(ngModel)]="renameForm.tableName" [disabled]="ent.systemEntity" />
          </div>
          <div class="field">
            <label>Zobrazovaný název</label>
            <input [(ngModel)]="renameForm.displayName" />
          </div>
          <div class="field">
            <label>Množné číslo</label>
            <input [(ngModel)]="renameForm.pluralName" />
          </div>
        </div>
        <div class="field mt-2">
          <label>Popis</label>
          <input [(ngModel)]="renameForm.description" />
        </div>
        <div class="toolbar mt-2">
          <button class="btn btn-primary btn-sm" (click)="saveRename()">Uložit změny</button>
          <button class="btn btn-sm" (click)="showRenameEntity.set(false)">Zrušit</button>
        </div>
      </div>
    }

    @if (showDeleteConfirm() && selected(); as ent) {
      <div class="card mb-2 delete-box">
        <h3 class="mb-2" style="color:var(--danger)">Smazat entitu „{{ ent.displayName }}“ ({{ ent.entityName }})?</h3>
        <p class="muted" style="margin:0 0 10px">
          Odstraní metadata entity, její pole, vazby, validační pravidla, formuláře, workflow, reporty, obrazovky i vlastní RBAC modul.
        </p>
        <label class="inline-chk mb-2">
          <input type="checkbox" [(ngModel)]="dropPhysicalTable" />
          Smazat také fyzickou tabulku <strong class="mono">{{ ent.tableName }}</strong> v PostgreSQL (DROP TABLE)
        </label>
        <div class="toolbar mt-2">
          <button class="btn btn-danger btn-sm" (click)="confirmDelete()">Potvrdit smazání</button>
          <button class="btn btn-sm" (click)="showDeleteConfirm.set(false)">Zrušit</button>
        </div>
      </div>
    }

    @if (showNewEntity()) {
      <div class="card mb-2">
        <h3 class="mb-2">Nová vlastní tabulka / entita</h3>
        <div class="form-grid cols-4">
          <div class="field">
            <label>Kód entity (např. contract)</label>
            <input [(ngModel)]="newEntity.entityName" placeholder="contract" />
          </div>
          <div class="field">
            <label>Název tabulky (DB)</label>
            <input [(ngModel)]="newEntity.tableName" placeholder="contracts" />
          </div>
          <div class="field">
            <label>Zobrazovaný název</label>
            <input [(ngModel)]="newEntity.displayName" placeholder="Smlouva" />
          </div>
          <div class="field">
            <label>Množné číslo</label>
            <input [(ngModel)]="newEntity.pluralName" placeholder="Smlouvy" />
          </div>
        </div>
        <div class="toolbar mt-2">
          <button class="btn btn-primary btn-sm" (click)="createEntity()">Vytvořit entitu + RBAC modul</button>
          <button class="btn btn-sm" (click)="showNewEntity.set(false)">Zrušit</button>
        </div>
      </div>
    }

    <div class="designer-grid">
      <div class="card entity-list">
        <h3 class="mb-2">Registrované tabulky</h3>
        @for (e of entities(); track e.entityName) {
          <button class="ent-btn" [class.active]="selected()?.entityName === e.entityName" (click)="select(e.entityName)">
            <div>
              <strong>{{ e.displayName }}</strong>
              <div class="mono muted">{{ e.tableName }} · v{{ e.currentVersion }}</div>
            </div>
            <span class="badge" [class.badge-green]="e.deployed" [class.badge-amber]="!e.deployed">
              {{ e.deployed ? 'DB' : 'DRAFT' }}
            </span>
          </button>
        }
      </div>

      <div>
        @if (selected(); as ent) {
          <div class="card">
            <div class="tabs">
              <button class="tab-btn" [class.active]="tab() === 'fields'" (click)="tab.set('fields')">Sloupce ({{ ent.fields.length }})</button>
              <button class="tab-btn" [class.active]="tab() === 'relations'" (click)="tab.set('relations')">Vazby ({{ ent.relations.length }})</button>
              <button class="tab-btn" [class.active]="tab() === 'validations'" (click)="tab.set('validations')">Validační pravidla ({{ ent.validations.length }})</button>
              <button class="tab-btn" [class.active]="tab() === 'versions'" (click)="tab.set('versions')">Verze & Rollback</button>
            </div>

            @if (tab() === 'fields') {
              <div class="table-wrap">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th class="sortable" [class.sorted]="fieldSort()?.column === 'fieldName'" (click)="sortFields('fieldName')">
                        Pole<span class="sort-indicator">{{ ind(fieldSort(), 'fieldName') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="fieldSort()?.column === 'dataType'" (click)="sortFields('dataType')">
                        Typ<span class="sort-indicator">{{ ind(fieldSort(), 'dataType') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="fieldSort()?.column === 'displayName'" (click)="sortFields('displayName')">
                        Popisek<span class="sort-indicator">{{ ind(fieldSort(), 'displayName') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="fieldSort()?.column === 'nullable'" (click)="sortFields('nullable')">
                        Null<span class="sort-indicator">{{ ind(fieldSort(), 'nullable') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="fieldSort()?.column === 'indexed'" (click)="sortFields('indexed')">
                        Index<span class="sort-indicator">{{ ind(fieldSort(), 'indexed') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="fieldSort()?.column === 'listVisible'" (click)="sortFields('listVisible')">
                        Seznam<span class="sort-indicator">{{ ind(fieldSort(), 'listVisible') }}</span>
                      </th>
                      <th class="text-right">Akce</th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (f of sortedFields(); track f.id) {
                      <tr [class.editing-row]="editingFieldName() === f.fieldName">
                        <td class="mono">{{ f.fieldName }}</td>
                        <td><span class="badge badge-blue">{{ f.dataType }}</span></td>
                        <td>{{ f.displayName }}</td>
                        <td>{{ f.nullable ? 'Ano' : 'Ne' }}</td>
                        <td>{{ f.indexed ? 'Ano' : '—' }}</td>
                        <td>{{ f.listVisible ? 'Ano' : '—' }}</td>
                        <td class="text-right">
                          <div class="flex gap-2" style="justify-content:flex-end">
                            <button class="btn btn-sm" (click)="editField(f)">Upravit</button>
                            <button class="btn btn-sm btn-danger" (click)="deleteField(f.id!)">Odebrat</button>
                          </div>
                        </td>
                      </tr>
                    }
                  </tbody>
                </table>
              </div>

              <div #fieldEditor class="add-box mt-3" [class.editing-box]="!!editingFieldName()">
                <div class="flex justify-between items-center mb-2">
                  <h4>{{ editingFieldName() ? 'Upravit sloupec: ' + editingFieldName() : 'Přidat / upravit sloupec' }}</h4>
                  @if (editingFieldName()) {
                    <button class="btn btn-sm" (click)="cancelEditField()">Zrušit úpravu</button>
                  }
                </div>
                <div class="form-grid cols-4">
                  <div class="field">
                    <label>Název pole</label>
                    <input [(ngModel)]="newField.fieldName" [disabled]="!!editingFieldName()" placeholder="priority" />
                  </div>
                  <div class="field"><label>Popisek</label><input #displayNameInput [(ngModel)]="newField.displayName" placeholder="Priorita" /></div>
                  <div class="field">
                    <label>Datový typ</label>
                    <select [(ngModel)]="newField.dataType">
                      <option value="STRING">STRING</option>
                      <option value="TEXT">TEXT</option>
                      <option value="INTEGER">INTEGER</option>
                      <option value="BIGINT">BIGINT</option>
                      <option value="DECIMAL">DECIMAL</option>
                      <option value="BOOLEAN">BOOLEAN</option>
                      <option value="DATE">DATE</option>
                      <option value="EMAIL">EMAIL</option>
                      <option value="PHONE">PHONE</option>
                      <option value="URL">URL</option>
                      <option value="ENUM">ENUM</option>
                      <option value="UUID_REF">UUID_REF</option>
                    </select>
                  </div>
                  <div class="field"><label>Délka</label><input type="number" [(ngModel)]="newField.length" placeholder="200" /></div>
                </div>
                <div class="form-grid cols-3 mt-2">
                  <div class="field"><label>Enum hodnoty (čárkou)</label><input [(ngModel)]="enumCsv" placeholder="LOW,MEDIUM,HIGH" /></div>
                  <div class="field"><label>Výchozí hodnota</label><input [(ngModel)]="newField.defaultValue" /></div>
                  <div class="field"><label>Pořadí</label><input type="number" [(ngModel)]="newField.sortOrder" placeholder="100" /></div>
                </div>
                <div class="flex flex-wrap items-center mt-2">
                  <label class="inline-chk"><input type="checkbox" [(ngModel)]="newField.nullable" /> Nullable</label>
                  <label class="inline-chk"><input type="checkbox" [(ngModel)]="newField.uniqueValue" /> Unikátní</label>
                  <label class="inline-chk"><input type="checkbox" [(ngModel)]="newField.indexed" /> Indexovat</label>
                  <label class="inline-chk"><input type="checkbox" [(ngModel)]="newField.listVisible" /> Zobrazit v seznamu</label>
                  <label class="inline-chk"><input type="checkbox" [(ngModel)]="newField.formVisible" /> Zobrazit ve formuláři</label>
                  <label class="inline-chk"><input type="checkbox" [(ngModel)]="newField.readOnly" /> Pouze pro čtení</label>
                  <label class="inline-chk"><input type="checkbox" [(ngModel)]="newField.readOnlyOnUpdate" /> Read-only po vytvoření</label>
                </div>
                <div class="toolbar mt-2">
                  <button class="btn btn-primary btn-sm" (click)="addField()">
                    {{ editingFieldName() ? 'Uložit změny' : 'Uložit pole' }}
                  </button>
                  @if (editingFieldName()) {
                    <button class="btn btn-sm" (click)="cancelEditField()">Zrušit</button>
                  }
                </div>
              </div>
            }

            @if (tab() === 'relations') {
              <div class="table-wrap">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th class="sortable" [class.sorted]="relSort()?.column === 'name'" (click)="sortRels('name')">
                        Název vazby<span class="sort-indicator">{{ ind(relSort(), 'name') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="relSort()?.column === 'relationType'" (click)="sortRels('relationType')">
                        Typ<span class="sort-indicator">{{ ind(relSort(), 'relationType') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="relSort()?.column === 'sourceEntityName'" (click)="sortRels('sourceEntityName')">
                        Zdroj<span class="sort-indicator">{{ ind(relSort(), 'sourceEntityName') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="relSort()?.column === 'targetEntityName'" (click)="sortRels('targetEntityName')">
                        Cíl<span class="sort-indicator">{{ ind(relSort(), 'targetEntityName') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="relSort()?.column === 'mapping'" (click)="sortRels('mapping')">
                        Mapování (FK / Join tabulka)<span class="sort-indicator">{{ ind(relSort(), 'mapping') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="relSort()?.column === 'displayLabel'" (click)="sortRels('displayLabel')">
                        Popisek<span class="sort-indicator">{{ ind(relSort(), 'displayLabel') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="relSort()?.column === 'onDelete'" (click)="sortRels('onDelete')">
                        On Delete<span class="sort-indicator">{{ ind(relSort(), 'onDelete') }}</span>
                      </th>
                      <th class="text-right">Akce</th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (r of sortedRels(); track r.id) {
                      <tr>
                        <td class="mono">{{ r.name }}</td>
                        <td>
                          <span class="badge" [ngClass]="relationBadgeClass(r.relationType)">
                            {{ relationShortLabel(r.relationType) }} · {{ r.relationType }}
                          </span>
                        </td>
                        <td>{{ r.sourceEntityName }}</td>
                        <td>{{ r.targetEntityName }}</td>
                        <td class="mono small">
                          @if (r.relationType === 'MANY_TO_MANY') {
                            {{ r.joinTable }} ({{ r.joinSourceColumn }} ↔ {{ r.joinTargetColumn }})
                          } @else if (r.relationType === 'ONE_TO_MANY') {
                            {{ r.sourceEntityName }}.{{ r.sourceColumn }} → {{ r.targetEntityName }}.{{ r.targetColumn }}
                          } @else {
                            {{ r.sourceEntityName }}.{{ r.sourceColumn }} → {{ r.targetEntityName }}.{{ r.targetColumn }}
                          }
                        </td>
                        <td>
                          {{ r.displayLabel }}
                          @if (r.inverseLabel) {
                            <span class="muted small"> / {{ r.inverseLabel }}</span>
                          }
                        </td>
                        <td>{{ r.onDeleteAction }}</td>
                        <td class="text-right">
                          <button class="btn btn-sm btn-danger" (click)="deleteRelation(r.id!)">Smazat</button>
                        </td>
                      </tr>
                    } @empty {
                      <tr><td colspan="8" class="muted">Zatím žádné vazby.</td></tr>
                    }
                  </tbody>
                </table>
              </div>

              <div class="add-box mt-3">
                <h4 class="mb-2">Přidat vazbu z entity „{{ ent.entityName }}“</h4>
                <div class="form-grid cols-4">
                  <div class="field">
                    <label>Typ vazby</label>
                    <select [(ngModel)]="newRel.relationType" (ngModelChange)="onRelationTypeChange()">
                      <option value="MANY_TO_ONE">N:1 (MANY_TO_ONE)</option>
                      <option value="ONE_TO_MANY">1:N (ONE_TO_MANY)</option>
                      <option value="ONE_TO_ONE">1:1 (ONE_TO_ONE)</option>
                      <option value="MANY_TO_MANY">M:N (MANY_TO_MANY)</option>
                    </select>
                  </div>
                  <div class="field">
                    <label>Cílová tabulka</label>
                    <select [(ngModel)]="newRel.targetEntityName" (ngModelChange)="onRelationTargetChange()">
                      @for (e of entities(); track e.entityName) {
                        <option [value]="e.entityName">{{ e.displayName }} ({{ e.entityName }})</option>
                      }
                    </select>
                  </div>
                  <div class="field">
                    <label>Název vazby (volitelné)</label>
                    <input [(ngModel)]="newRel.name" placeholder="auto" />
                  </div>
                  <div class="field">
                    <label>Popisek (zobrazen na „{{ ent.entityName }}“)</label>
                    <input [(ngModel)]="newRel.displayLabel" placeholder="např. Firma / Kontakty / Skupiny" />
                  </div>
                </div>

                @if (newRel.relationType === 'MANY_TO_ONE' || newRel.relationType === 'ONE_TO_ONE') {
                  <div class="form-grid cols-3 mt-2">
                    <div class="field">
                      <label>FK sloupec v „{{ ent.entityName }}“</label>
                      <input [(ngModel)]="newRel.sourceColumn" placeholder="account_id" />
                    </div>
                    <div class="field">
                      <label>Popisek opačné strany (volitelné)</label>
                      <input [(ngModel)]="newRel.inverseLabel" placeholder="např. Navázané záznamy" />
                    </div>
                    <div class="field">
                      <label>On Delete</label>
                      <select [(ngModel)]="newRel.onDeleteAction">
                        <option value="SET NULL">SET NULL</option>
                        <option value="CASCADE">CASCADE</option>
                        <option value="RESTRICT">RESTRICT</option>
                      </select>
                    </div>
                  </div>
                } @else if (newRel.relationType === 'ONE_TO_MANY') {
                  <div class="form-grid cols-3 mt-2">
                    <div class="field">
                      <label>FK sloupec v cílové tabulce „{{ newRel.targetEntityName }}“</label>
                      <input [(ngModel)]="newRel.targetColumn" [placeholder]="ent.entityName + '_id'" />
                    </div>
                    <div class="field">
                      <label>Popisek opačné strany (na cíli)</label>
                      <input [(ngModel)]="newRel.inverseLabel" [placeholder]="ent.displayName" />
                    </div>
                    <div class="field">
                      <label>On Delete</label>
                      <select [(ngModel)]="newRel.onDeleteAction">
                        <option value="SET NULL">SET NULL</option>
                        <option value="CASCADE">CASCADE</option>
                        <option value="RESTRICT">RESTRICT</option>
                      </select>
                    </div>
                  </div>
                } @else if (newRel.relationType === 'MANY_TO_MANY') {
                  <div class="form-grid cols-4 mt-2">
                    <div class="field">
                      <label>Spojovací tabulka (join_table)</label>
                      <input [(ngModel)]="newRel.joinTable" [placeholder]="ent.entityName + '_' + newRel.targetEntityName" />
                    </div>
                    <div class="field">
                      <label>Sloupec zdroje ({{ ent.entityName }})</label>
                      <input [(ngModel)]="newRel.joinSourceColumn" [placeholder]="ent.entityName + '_id'" />
                    </div>
                    <div class="field">
                      <label>Sloupec cíle ({{ newRel.targetEntityName }})</label>
                      <input [(ngModel)]="newRel.joinTargetColumn" [placeholder]="newRel.targetEntityName + '_id'" />
                    </div>
                    <div class="field">
                      <label>Popisek opačné strany</label>
                      <input [(ngModel)]="newRel.inverseLabel" [placeholder]="ent.pluralName" />
                    </div>
                  </div>
                }

                <button class="btn btn-primary btn-sm mt-2" (click)="addRelation()">Přidat vazbu</button>
              </div>
            }

            @if (tab() === 'validations') {
              <div class="table-wrap">
                <table class="data-table">
                  <thead>
                    <tr>
                      <th class="sortable" [class.sorted]="valSort()?.column === 'fieldName'" (click)="sortVals('fieldName')">
                        Pole<span class="sort-indicator">{{ ind(valSort(), 'fieldName') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="valSort()?.column === 'ruleType'" (click)="sortVals('ruleType')">
                        Pravidlo<span class="sort-indicator">{{ ind(valSort(), 'ruleType') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="valSort()?.column === 'ruleValue'" (click)="sortVals('ruleValue')">
                        Hodnota<span class="sort-indicator">{{ ind(valSort(), 'ruleValue') }}</span>
                      </th>
                      <th class="sortable" [class.sorted]="valSort()?.column === 'errorMessage'" (click)="sortVals('errorMessage')">
                        Chybová hláška<span class="sort-indicator">{{ ind(valSort(), 'errorMessage') }}</span>
                      </th>
                      <th class="text-right">Akce</th>
                    </tr>
                  </thead>
                  <tbody>
                    @for (v of sortedVals(); track v.id) {
                      <tr>
                        <td class="mono">{{ v.fieldName }}</td>
                        <td><span class="badge badge-amber">{{ v.ruleType }}</span></td>
                        <td class="mono">{{ v.ruleValue || '—' }}</td>
                        <td>{{ v.errorMessage }}</td>
                        <td class="text-right">
                          <button class="btn btn-sm btn-danger" (click)="deleteValidation(v.id!)">Smazat</button>
                        </td>
                      </tr>
                    } @empty {
                      <tr><td colspan="5" class="muted">Žádná pravidla.</td></tr>
                    }
                  </tbody>
                </table>
              </div>

              <div class="add-box mt-3">
                <h4 class="mb-2">Přidat validační pravidlo (UI + Backend)</h4>
                <div class="form-grid cols-4">
                  <div class="field">
                    <label>Pole</label>
                    <select [(ngModel)]="newRule.fieldName">
                      @for (f of ent.fields; track f.fieldName) {
                        <option [value]="f.fieldName">{{ f.displayName }} ({{ f.fieldName }})</option>
                      }
                    </select>
                  </div>
                  <div class="field">
                    <label>Typ pravidla</label>
                    <select [(ngModel)]="newRule.ruleType">
                      <option value="REQUIRED">REQUIRED</option>
                      <option value="MIN_LENGTH">MIN_LENGTH</option>
                      <option value="MAX_LENGTH">MAX_LENGTH</option>
                      <option value="MIN">MIN</option>
                      <option value="MAX">MAX</option>
                      <option value="EMAIL">EMAIL</option>
                      <option value="REGEX">REGEX</option>
                      <option value="UNIQUE">UNIQUE</option>
                    </select>
                  </div>
                  <div class="field"><label>Hodnota (nepovinné)</label><input [(ngModel)]="newRule.ruleValue" placeholder="např. 3 nebo ^[0-9]{8}$" /></div>
                  <div class="field"><label>Chybová hláška</label><input [(ngModel)]="newRule.errorMessage" placeholder="Pole nesmí být prázdné." /></div>
                </div>
                <button class="btn btn-primary btn-sm mt-2" (click)="addValidation()">Přidat pravidlo</button>
              </div>
            }

            @if (tab() === 'versions') {
              <app-version-history
                artifactType="ENTITY"
                [artifactKey]="ent.entityName"
                [refreshToken]="verRefresh()"
                (applied)="reloadSelected()">
              </app-version-history>
            }
          </div>

          @if (ddlLog().length > 0) {
            <div class="card mt-2">
              <h4 class="mb-2">Výsledek posledního DDL nasazení</h4>
              <pre class="ddl-box">{{ ddlLog().join('\n') }}</pre>
            </div>
          }
        }
      </div>
    </div>
  `,
  styles: [`
    .designer-grid { display: grid; grid-template-columns: 270px 1fr; gap: 16px; align-items: start; }
    @media (max-width: 960px) { .designer-grid { grid-template-columns: 1fr; } }
    .entity-list { padding: 14px; display: flex; flex-direction: column; gap: 6px; }
    .ent-btn {
      display: flex; justify-content: space-between; align-items: center; text-align: left;
      padding: 10px 12px; border-radius: 7px; border: 1px solid var(--border); background: #fff; cursor: pointer;
    }
    .ent-btn.active { border-color: var(--primary); background: var(--primary-soft); }
    .add-box { background: var(--surface-alt); border: 1px solid var(--border); border-radius: 8px; padding: 14px; }
    .editing-box { border-color: var(--primary); background: var(--primary-soft); }
    .editing-row td { background: var(--primary-soft); }
    .inline-chk { display: inline-flex; align-items: center; gap: 6px; margin-right: 14px; font-weight: 500; }
    .inline-chk input { width: auto; }
    .ddl-box { background: #0f172a; color: #86efac; padding: 12px; border-radius: 8px; margin: 0; font-size: 12px; }
    .delete-box { border-color: #fecaca; background: #fffafa; }
  `]
})
export class SchemaDesignerComponent implements OnInit {
  @ViewChild('fieldEditor') fieldEditor?: ElementRef<HTMLElement>;
  @ViewChild('displayNameInput') displayNameInput?: ElementRef<HTMLInputElement>;

  entities = signal<MetaEntityBundle[]>([]);
  selected = signal<MetaEntityBundle | null>(null);
  tab = signal<'fields' | 'relations' | 'validations' | 'versions'>('fields');
  fieldSort = signal<TableSortState | null>(null);
  relSort = signal<TableSortState | null>(null);
  valSort = signal<TableSortState | null>(null);
  sortedFields = computed(() => sortRows(this.selected()?.fields || [], this.fieldSort()));
  sortedRels = computed(() => sortRows(this.selected()?.relations || [], this.relSort(), {
    mapping: (r: any) => r.joinTable || r.sourceColumn || r.targetColumn || ''
  }));
  sortedVals = computed(() => sortRows(this.selected()?.validations || [], this.valSort()));

  ind(state: TableSortState | null, col: string): string { return sortIndicator(state, col); }
  sortFields(col: string): void { this.fieldSort.set(toggleSort(this.fieldSort(), col)); }
  sortRels(col: string): void { this.relSort.set(toggleSort(this.relSort(), col)); }
  sortVals(col: string): void { this.valSort.set(toggleSort(this.valSort(), col)); }
  showNewEntity = signal(false);
  showRenameEntity = signal(false);
  showDeleteConfirm = signal(false);
  editingFieldName = signal<string | null>(null);
  dropPhysicalTable = false;
  ddlLog = signal<string[]>([]);
  verRefresh = signal(0);
  error = signal('');
  message = signal('');

  newEntity = { entityName: '', tableName: '', displayName: '', pluralName: '' };
  renameForm = { entityName: '', tableName: '', displayName: '', pluralName: '', description: '' };
  newField: any = this.emptyField();
  enumCsv = '';
  newRel = {
    name: '',
    targetEntityName: 'account',
    sourceColumn: '',
    targetColumn: '',
    joinTable: '',
    joinSourceColumn: '',
    joinTargetColumn: '',
    displayLabel: '',
    inverseLabel: '',
    onDeleteAction: 'SET NULL',
    relationType: 'MANY_TO_ONE'
  };
  newRule = { fieldName: '', ruleType: 'REQUIRED', ruleValue: '', errorMessage: '' };

  constructor(private api: ApiService, private auth: AuthService) {}

  async ngOnInit(): Promise<void> {
    await this.loadEntities();
    const list = this.entities();
    if (list.length) await this.select(list[0].entityName);
  }

  async loadEntities(): Promise<void> {
    this.entities.set(await this.api.listEntities());
  }

  async select(name: string): Promise<void> {
    const bundle = await this.api.getEntity(name);
    this.selected.set(bundle);
    this.ddlLog.set([]);
    this.cancelEditField();
    if (bundle.fields.length) this.newRule.fieldName = bundle.fields[0].fieldName;
  }

  async reloadSelected(): Promise<void> {
    if (this.selected()) {
      await this.select(this.selected()!.entityName);
      await this.loadEntities();
    }
  }

  async createEntity(): Promise<void> {
    this.error.set('');
    try {
      const created = await this.api.createEntity(this.newEntity);
      this.showNewEntity.set(false);
      this.newEntity = { entityName: '', tableName: '', displayName: '', pluralName: '' };
      await this.loadEntities();
      await this.auth.refreshMe();
      await this.select(created.entityName);
      this.message.set(`Entita „${created.displayName}“ a její RBAC modul byly vytvořeny. Nezapomeňte nasadit DDL.`);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Vytvoření entity selhalo.');
    }
  }

  openRename(): void {
    const ent = this.selected();
    if (!ent) return;
    this.renameForm = {
      entityName: ent.entityName,
      tableName: ent.tableName,
      displayName: ent.displayName,
      pluralName: ent.pluralName,
      description: ent.description ?? ''
    };
    this.showNewEntity.set(false);
    this.showDeleteConfirm.set(false);
    this.showRenameEntity.set(true);
  }

  async saveRename(): Promise<void> {
    const ent = this.selected();
    if (!ent) return;
    this.error.set('');
    this.message.set('');
    try {
      const updated = await this.api.updateEntity(ent.entityName, this.renameForm);
      this.showRenameEntity.set(false);
      await this.loadEntities();
      await this.auth.refreshMe();
      await this.select(updated.entityName);
      this.verRefresh.update(v => v + 1);
      this.message.set(`Entita „${updated.displayName}“ (${updated.entityName}) byla úspěšně aktualizována.`);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Přejmenování entity selhalo.');
    }
  }

  openDelete(): void {
    this.dropPhysicalTable = false;
    this.showNewEntity.set(false);
    this.showRenameEntity.set(false);
    this.showDeleteConfirm.set(true);
  }

  async confirmDelete(): Promise<void> {
    const ent = this.selected();
    if (!ent) return;
    this.error.set('');
    this.message.set('');
    try {
      await this.api.deleteEntity(ent.entityName, this.dropPhysicalTable);
      this.showDeleteConfirm.set(false);
      await this.loadEntities();
      await this.auth.refreshMe();
      const list = this.entities();
      if (list.length) {
        await this.select(list[0].entityName);
      } else {
        this.selected.set(null);
      }
      this.message.set(`Entita „${ent.displayName}“ byla smazána${this.dropPhysicalTable ? ' včetně fyzické tabulky' : ''}.`);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Smazání entity selhalo.');
    }
  }

  emptyField(): any {
    return {
      fieldName: '',
      displayName: '',
      dataType: 'STRING',
      length: 200,
      nullable: true,
      uniqueValue: false,
      indexed: false,
      listVisible: true,
      formVisible: true,
      readOnly: false,
      readOnlyOnUpdate: false,
      sortOrder: 100,
      defaultValue: ''
    };
  }

  editField(f: any): void {
    this.editingFieldName.set(f.fieldName);
    this.newField = {
      fieldName: f.fieldName,
      columnName: f.columnName || f.fieldName,
      displayName: f.displayName,
      dataType: f.dataType || 'STRING',
      length: f.length ?? null,
      nullable: f.nullable !== false,
      uniqueValue: !!f.uniqueValue,
      indexed: !!f.indexed,
      listVisible: f.listVisible !== false,
      formVisible: f.formVisible !== false,
      readOnly: !!f.readOnly,
      readOnlyOnUpdate: !!f.readOnlyOnUpdate,
      sortOrder: f.sortOrder ?? 100,
      defaultValue: f.defaultValue ?? ''
    };
    this.enumCsv = Array.isArray(f.enumOptions) ? f.enumOptions.join(', ') : '';
    this.error.set('');
    this.message.set('');
    setTimeout(() => {
      this.fieldEditor?.nativeElement.scrollIntoView({ behavior: 'smooth', block: 'center' });
      this.displayNameInput?.nativeElement.focus({ preventScroll: true });
    });
  }

  cancelEditField(): void {
    this.editingFieldName.set(null);
    this.newField = this.emptyField();
    this.enumCsv = '';
  }

  async addField(): Promise<void> {
    if (!this.selected()) return;
    this.error.set('');
    const wasEditing = !!this.editingFieldName();
    const payload = { ...this.newField };
    if (payload.dataType === 'ENUM' && this.enumCsv.trim()) {
      payload.enumOptions = this.enumCsv.split(',').map(s => s.trim()).filter(Boolean);
    } else if (payload.dataType !== 'ENUM') {
      payload.enumOptions = null;
    }
    try {
      const updated = await this.api.saveField(this.selected()!.entityName, payload);
      this.selected.set(updated);
      this.cancelEditField();
      this.message.set(
        wasEditing
          ? 'Sloupec byl aktualizován v metadatech. Pro aplikaci změn do PostgreSQL klikněte na „Nasadit do PostgreSQL“.'
          : 'Sloupec uložen do metadat. Pro aplikaci do PostgreSQL klikněte na „Nasadit do PostgreSQL“.'
      );
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení pole selhalo.');
    }
  }

  async deleteField(id: string): Promise<void> {
    if (!this.selected()) return;
    this.selected.set(await this.api.deleteField(this.selected()!.entityName, id));
  }

  relationShortLabel(type: string): string {
    switch (type) {
      case 'ONE_TO_ONE': return '1:1';
      case 'ONE_TO_MANY': return '1:N';
      case 'MANY_TO_ONE': return 'N:1';
      case 'MANY_TO_MANY': return 'M:N';
      default: return type;
    }
  }

  relationBadgeClass(type: string): string {
    switch (type) {
      case 'ONE_TO_ONE': return 'badge-green';
      case 'ONE_TO_MANY': return 'badge-blue';
      case 'MANY_TO_ONE': return 'badge-amber';
      case 'MANY_TO_MANY': return 'badge-purple';
      default: return '';
    }
  }

  onRelationTypeChange(): void {
    const src = this.selected()?.entityName || '';
    const tgt = this.newRel.targetEntityName || '';
    if (this.newRel.relationType === 'ONE_TO_MANY') {
      this.newRel.targetColumn = src ? `${src}_id` : '';
      this.newRel.sourceColumn = 'id';
    } else if (this.newRel.relationType === 'MANY_TO_MANY') {
      this.newRel.joinTable = src && tgt ? `${src}_${tgt}` : '';
      this.newRel.joinSourceColumn = src ? `${src}_id` : '';
      this.newRel.joinTargetColumn = tgt ? `${tgt}_id` : '';
      this.newRel.onDeleteAction = 'CASCADE';
    } else {
      this.newRel.sourceColumn = tgt ? `${tgt}_id` : '';
      this.newRel.targetColumn = 'id';
    }
  }

  onRelationTargetChange(): void {
    this.onRelationTypeChange();
  }

  async addRelation(): Promise<void> {
    if (!this.selected()) return;
    this.error.set('');
    try {
      const updated = await this.api.createRelation({
        ...this.newRel,
        sourceEntityName: this.selected()!.entityName
      });
      this.selected.set(updated);
      this.newRel.name = '';
      this.newRel.sourceColumn = '';
      this.newRel.targetColumn = '';
      this.newRel.joinTable = '';
      this.newRel.joinSourceColumn = '';
      this.newRel.joinTargetColumn = '';
      this.newRel.displayLabel = '';
      this.newRel.inverseLabel = '';
      this.message.set('Vazba přidána do metadat. Pro aplikaci změn do PostgreSQL klikněte na „Nasadit do PostgreSQL“.');
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Vytvoření vazby selhalo.');
    }
  }

  async deleteRelation(relationId: string): Promise<void> {
    if (!this.selected()) return;
    if (!confirm('Opravdu odebrat tuto vazbu z metadat?')) return;
    this.error.set('');
    try {
      const updated = await this.api.deleteRelation(relationId);
      this.selected.set(updated);
      this.message.set('Vazba byla odebrána z metadat.');
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Smazání vazby selhalo.');
    }
  }

  async addValidation(): Promise<void> {
    if (!this.selected()) return;
    this.error.set('');
    try {
      const updated = await this.api.saveValidation(this.selected()!.entityName, this.newRule);
      this.selected.set(updated);
      this.newRule.ruleValue = '';
      this.newRule.errorMessage = '';
      this.message.set('Validační pravidlo uloženo (platí pro UI i backend).');
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení pravidla selhalo.');
    }
  }

  async deleteValidation(id: string): Promise<void> {
    if (!this.selected()) return;
    this.selected.set(await this.api.deleteValidation(this.selected()!.entityName, id));
  }

  async deploy(): Promise<void> {
    if (!this.selected()) return;
    this.error.set('');
    this.message.set('');
    try {
      const res = await this.api.deployEntity(this.selected()!.entityName, 'Manuální nasazení ze Schema Designeru');
      this.selected.set(res.entity);
      this.ddlLog.set(res.ddlLog ?? []);
      this.verRefresh.update(v => v + 1);
      await this.loadEntities();
      this.message.set(`Nasazeno do PostgreSQL jako verze v${res.version.versionNumber}.`);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'DDL nasazení selhalo.');
    }
  }
}
