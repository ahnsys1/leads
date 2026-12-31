import { Component, Input, OnChanges, SimpleChanges, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../core/api.service';
import { TableSortState, sortIndicator, sortRows, toggleSort } from './table-sort';

@Component({
  selector: 'app-opportunity-documents',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="card mt-3">
      <div class="card-header">
        <div>
          <h3>Dokumenty k příležitosti ({{ documents().length }})</h3>
          <div class="page-subtitle">Povolené formáty: <strong>.pdf</strong>, <strong>.docx</strong>, <strong>.pptx</strong> (max. 25 MB, uloženo přímo v PostgreSQL, řazeno podle data nahrání).</div>
        </div>
        <button type="button" class="btn btn-sm" (click)="load()" [disabled]="loading()">Obnovit</button>
      </div>

      @if (error()) { <div class="alert alert-error">{{ error() }}</div> }
      @if (message()) { <div class="alert alert-success">{{ message() }}</div> }

      @if (canEdit) {
        <div class="upload-box mb-2">
          <div class="form-grid cols-3">
            <div class="field">
              <label for="opp-doc-file">Soubor (.pdf, .docx, .pptx)</label>
              <input id="opp-doc-file"
                     type="file"
                     accept=".pdf,.docx,.pptx,application/pdf,application/vnd.openxmlformats-officedocument.wordprocessingml.document,application/vnd.openxmlformats-officedocument.presentationml.presentation"
                     (change)="onFileSelected($event)" />
            </div>
            <div class="field">
              <label for="opp-doc-desc">Popis dokumentu (co v něm je)</label>
              <input id="opp-doc-desc"
                     type="text"
                     [(ngModel)]="description"
                     placeholder="Např. Cenová nabídka pro Q1, technická specifikace…" />
            </div>
            <div class="field upload-btn-col">
              <label>&nbsp;</label>
              <button type="button"
                      class="btn btn-primary"
                      (click)="upload()"
                      [disabled]="uploading() || !selectedFile">
                {{ uploading() ? 'Nahrávám…' : 'Nahrát dokument' }}
              </button>
            </div>
          </div>
        </div>
      }

      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th class="sortable" [class.sorted]="sortState()?.column === 'fileName'" (click)="sortBy('fileName')">
                Název souboru<span class="sort-indicator">{{ ind('fileName') }}</span>
              </th>
              <th class="sortable" style="width:90px" [class.sorted]="sortState()?.column === 'fileExtension'" (click)="sortBy('fileExtension')">
                Typ<span class="sort-indicator">{{ ind('fileExtension') }}</span>
              </th>
              <th class="sortable" [class.sorted]="sortState()?.column === 'description'" (click)="sortBy('description')">
                Popis obsahu<span class="sort-indicator">{{ ind('description') }}</span>
              </th>
              <th class="sortable text-right" style="width:110px" [class.sorted]="sortState()?.column === 'fileSize'" (click)="sortBy('fileSize')">
                Velikost<span class="sort-indicator">{{ ind('fileSize') }}</span>
              </th>
              <th class="sortable" style="width:140px" [class.sorted]="sortState()?.column === 'uploadedBy'" (click)="sortBy('uploadedBy')">
                Nahrál<span class="sort-indicator">{{ ind('uploadedBy') }}</span>
              </th>
              <th class="sortable" style="width:160px" [class.sorted]="sortState()?.column === 'uploadedAt'" (click)="sortBy('uploadedAt')">
                Datum nahrání<span class="sort-indicator">{{ ind('uploadedAt') }}</span>
              </th>
              <th class="text-right" style="width:170px">Akce</th>
            </tr>
          </thead>
          <tbody>
            @for (doc of sortedDocuments(); track doc.id) {
              <tr>
                <td><strong>{{ doc.fileName }}</strong></td>
                <td>
                  <span class="badge" [ngClass]="extBadgeClass(doc.fileExtension)">
                    {{ (doc.fileExtension || '').toUpperCase() }}
                  </span>
                </td>
                <td>{{ doc.description || '—' }}</td>
                <td class="text-right mono muted">{{ formatSize(doc.fileSize) }}</td>
                <td class="muted">{{ doc.uploadedBy }}</td>
                <td class="muted">{{ doc.uploadedAt | date:'dd.MM.yyyy HH:mm' }}</td>
                <td class="text-right">
                  <div class="flex gap-2" style="justify-content:flex-end">
                    <button type="button" class="btn btn-sm" (click)="download(doc)">Stáhnout</button>
                    @if (canEdit) {
                      <button type="button" class="btn btn-sm btn-danger" (click)="remove(doc)">Smazat</button>
                    }
                  </div>
                </td>
              </tr>
            } @empty {
              <tr><td colspan="7" class="muted">K této příležitosti zatím nejsou nahrané žádné dokumenty.</td></tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `,
  styles: [`
    .upload-box {
      background: var(--surface-alt);
      border: 1px solid var(--border);
      border-radius: 8px;
      padding: 14px;
    }
    .upload-btn-col { justify-content: flex-end; }
  `]
})
export class OpportunityDocumentsComponent implements OnChanges {
  @Input({ required: true }) opportunityId!: string;
  @Input() canEdit = false;

  documents = signal<any[]>([]);
  sortState = signal<TableSortState | null>({ column: 'uploadedAt', dir: 'desc' });
  sortedDocuments = computed(() => sortRows<any>(this.documents(), this.sortState()));
  loading = signal(false);
  uploading = signal(false);
  error = signal('');
  message = signal('');

  selectedFile: File | null = null;
  description = '';

  constructor(private api: ApiService) {}

  ngOnChanges(changes: SimpleChanges): void {
    if (changes['opportunityId'] && this.opportunityId) {
      void this.load();
    }
  }

  ind(col: string): string { return sortIndicator(this.sortState(), col); }
  sortBy(col: string): void { this.sortState.set(toggleSort(this.sortState(), col, 'desc')); }

  onFileSelected(event: Event): void {
    this.error.set('');
    const input = event.target as HTMLInputElement;
    const file = input.files?.[0] ?? null;
    if (!file) {
      this.selectedFile = null;
      return;
    }
    const lower = file.name.toLowerCase();
    if (!lower.endsWith('.pdf') && !lower.endsWith('.docx') && !lower.endsWith('.pptx')) {
      this.error.set('Povoleny jsou pouze soubory .pdf, .docx a .pptx.');
      input.value = '';
      this.selectedFile = null;
      return;
    }
    this.selectedFile = file;
  }

  async load(): Promise<void> {
    this.loading.set(true);
    this.error.set('');
    try {
      const list = await this.api.listOpportunityDocuments(this.opportunityId);
      this.documents.set(list);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst dokumenty.');
    } finally {
      this.loading.set(false);
    }
  }

  async upload(): Promise<void> {
    if (!this.selectedFile) return;
    this.uploading.set(true);
    this.error.set('');
    this.message.set('');
    try {
      await this.api.uploadOpportunityDocument(this.opportunityId, this.selectedFile, this.description);
      this.selectedFile = null;
      this.description = '';
      const input = document.getElementById('opp-doc-file') as HTMLInputElement | null;
      if (input) input.value = '';
      this.message.set('Dokument byl uložen do databáze.');
      await this.load();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nahrání dokumentu selhalo.');
    } finally {
      this.uploading.set(false);
    }
  }

  async download(doc: any): Promise<void> {
    this.error.set('');
    try {
      const blob = await this.api.downloadOpportunityDocument(this.opportunityId, doc.id);
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = doc.fileName || 'dokument';
      a.click();
      URL.revokeObjectURL(url);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Stažení dokumentu selhalo.');
    }
  }

  async remove(doc: any): Promise<void> {
    if (!confirm(`Opravdu smazat dokument „${doc.fileName}“?`)) return;
    this.error.set('');
    this.message.set('');
    try {
      await this.api.deleteOpportunityDocument(this.opportunityId, doc.id);
      this.message.set('Dokument byl smazán.');
      await this.load();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Smazání dokumentu selhalo.');
    }
  }

  formatSize(bytes: number): string {
    const n = Number(bytes || 0);
    if (n < 1024) return `${n} B`;
    if (n < 1024 * 1024) return `${(n / 1024).toFixed(1)} KB`;
    return `${(n / (1024 * 1024)).toFixed(2)} MB`;
  }

  extBadgeClass(ext: string): string {
    switch ((ext || '').toLowerCase()) {
      case 'pdf': return 'badge-red';
      case 'docx': return 'badge-blue';
      case 'pptx': return 'badge-amber';
      default: return '';
    }
  }
}
