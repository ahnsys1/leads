import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { RouterModule } from '@angular/router';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';

@Component({
  selector: 'app-groups',
  standalone: true,
  imports: [CommonModule, FormsModule, RouterModule],
  template: `
    <div class="page-header">
      <div>
        <h1>Skupiny uživatelů</h1>
        <div class="page-subtitle">Správa M:N vazeb: uživatelé ↔ skupiny ↔ leady.</div>
      </div>
    </div>

    @if (error()) { <div class="alert alert-error">{{ error() }}</div> }
    @if (message()) { <div class="alert alert-success">{{ message() }}</div> }

    <div class="groups-grid">
      <div class="card">
        <h3 class="mb-2">Skupiny ({{ groups().length }})</h3>
        @for (g of groups(); track g.id) {
          <button type="button" class="group-btn" [class.active]="selectedGroup()?.id === g.id" (click)="selectGroup(g.id)">
            <div>
              <strong>{{ g.name }}</strong>
              <div class="muted small">{{ g.members?.length || 0 }} uživatelů · {{ g.leadCount || 0 }} leadů</div>
            </div>
          </button>
        } @empty {
          <div class="muted small mb-2">Zatím nejsou vytvořeny žádné skupiny.</div>
        }

        @if (auth.can('groups', 'create')) {
          <div class="mt-3 pt-border">
            <h4 class="mb-2">+ Nová skupina</h4>
            <div class="field mb-2">
              <input [(ngModel)]="newGroup.name" placeholder="Název skupiny (např. Key Accounts)" />
            </div>
            <div class="field mb-2">
              <input [(ngModel)]="newGroup.description" placeholder="Popis (volitelné)" />
            </div>
            <button class="btn btn-primary btn-sm" (click)="createGroup()">Vytvořit skupinu</button>
          </div>
        }
      </div>

      <div class="card">
        @if (selectedGroup(); as group) {
          <div class="card-header">
            <div>
              <h3>{{ group.name }}</h3>
              <div class="page-subtitle">Upravte název, členy skupiny i přiřazené leady.</div>
            </div>
            @if (auth.can('groups', 'delete')) {
              <button class="btn btn-sm btn-danger" (click)="deleteGroup(group.id)">Smazat skupinu</button>
            }
          </div>

          <div class="form-grid cols-2 mb-3">
            <div class="field">
              <label>Název skupiny</label>
              <input [(ngModel)]="editGroup.name" [disabled]="!auth.can('groups', 'update')" />
            </div>
            <div class="field">
              <label>Popis</label>
              <input [(ngModel)]="editGroup.description" [disabled]="!auth.can('groups', 'update')" />
            </div>
          </div>
          @if (auth.can('groups', 'update')) {
            <button class="btn btn-sm btn-primary mb-3" (click)="saveGroupDetails()">Uložit údaje skupiny</button>
          }

          <div class="section-block">
            <div class="section-head">
              <h4>Členové skupiny (Uživatelé ↔ Skupina)</h4>
              @if (auth.can('groups', 'update')) {
                <button class="btn btn-sm btn-primary" (click)="saveMembers()">Uložit členy ({{ memberIds().size }})</button>
              }
            </div>
            <div class="chip-grid">
              @for (u of users(); track u.id) {
                <label class="chip-item" [class.checked]="memberIds().has(u.id)">
                  <input type="checkbox"
                         [disabled]="!auth.can('groups', 'update')"
                         [checked]="memberIds().has(u.id)"
                         (change)="toggleMember(u.id)" />
                  <span>
                    <strong>{{ u.fullName }}</strong>
                    <span class="mono muted"> ({{ u.username }})</span>
                  </span>
                </label>
              } @empty {
                <div class="muted small">Žádní aktivní uživatelé.</div>
              }
            </div>
          </div>

          <div class="section-block mt-3">
            <div class="section-head">
              <h4>Přiřazené leady (Skupina ↔ Leady)</h4>
              @if (auth.can('groups', 'update')) {
                <button class="btn btn-sm btn-primary" (click)="saveLeads()">Uložit leady ({{ leadIds().size }})</button>
              }
            </div>
            <div class="field lead-search">
              <label for="lead-search">Hledat leady</label>
              <div class="lead-search-controls">
                <input id="lead-search"
                       [(ngModel)]="leadSearch"
                       (keydown.enter)="searchLeads()"
                       placeholder="Název, firma, e-mail nebo číslo leadu" />
                <button class="btn btn-sm btn-primary"
                        (click)="searchLeads()"
                        [disabled]="searchingLeads()">
                  {{ searchingLeads() ? 'Hledám…' : 'Hledat' }}
                </button>
                @if (leadSearch) {
                  <button class="btn btn-sm" (click)="clearLeadSearch()" [disabled]="searchingLeads()">Zrušit hledání</button>
                }
              </div>
              <div class="muted small">Leady jsou řazeny od nejnovějších, 10 záznamů na stránku.</div>
            </div>
            <div class="lead-pagination" aria-label="Stránkování leadů">
              <button class="btn btn-sm"
                      (click)="goToLeadPage(leadPage() - 1)"
                      [disabled]="leadPage() === 0 || searchingLeads()">
                Novější
              </button>
              <span>Strana {{ leadPage() + 1 }} z {{ leadPageCount }} · {{ leadTotal() }} leadů</span>
              <button class="btn btn-sm"
                      (click)="goToLeadPage(leadPage() + 1)"
                      [disabled]="leadPage() + 1 >= leadPageCount || searchingLeads()">
                Starší
              </button>
            </div>
            <div class="table-wrap">
              <table class="data-table">
                <thead>
                  <tr>
                    <th style="width: 44px;"></th>
                    <th>Lead</th>
                    <th>Detail</th>
                  </tr>
                </thead>
                <tbody>
                  @for (l of allLeads(); track l.value) {
                    <tr>
                      <td>
                        <input type="checkbox"
                               [disabled]="!auth.can('groups', 'update')"
                               [checked]="leadIds().has(l.value)"
                               (change)="toggleLead(l.value)" />
                      </td>
                      <td><strong>{{ l.label }}</strong></td>
                      <td>
                        <a [routerLink]="['/data/lead', l.value]">Otevřít lead →</a>
                      </td>
                    </tr>
                  } @empty {
                    <tr><td colspan="3" class="muted">Žádné leady nenalezeny.</td></tr>
                  }
                </tbody>
              </table>
            </div>
          </div>
        } @else {
          <div class="muted">Vyberte skupinu vlevo nebo vytvořte novou.</div>
        }
      </div>
    </div>
  `,
  styles: [`
    .groups-grid { display: grid; grid-template-columns: 290px 1fr; gap: 16px; align-items: start; }
    @media (max-width: 960px) { .groups-grid { grid-template-columns: 1fr; } }
    .group-btn {
      width: 100%; display: flex; justify-content: space-between; align-items: center; text-align: left;
      padding: 10px 12px; border-radius: 7px; border: 1px solid var(--border); background: #fff;
      cursor: pointer; margin-bottom: 6px;
    }
    .group-btn.active { border-color: var(--primary); background: var(--primary-soft); }
    .small { font-size: 12px; }
    .pt-border { border-top: 1px solid var(--border); padding-top: 14px; }
    .section-block { border-top: 1px solid var(--border); padding-top: 14px; }
    .section-head { display: flex; justify-content: space-between; align-items: center; gap: 12px; margin-bottom: 10px; }
    .lead-search { margin-bottom: 10px; }
    .lead-search-controls { display: flex; gap: 8px; margin-bottom: 4px; }
    .lead-search-controls input { flex: 1; min-width: 0; }
    .lead-pagination { display: flex; justify-content: space-between; align-items: center; gap: 12px; margin-bottom: 8px; }
    .lead-pagination span { color: var(--text-muted); font-size: 12px; text-align: center; }
    .chip-grid { display: flex; flex-wrap: wrap; gap: 8px; }
    .chip-item {
      display: inline-flex; align-items: center; gap: 6px; padding: 6px 10px; border-radius: 8px;
      border: 1px solid var(--border-strong); background: #fff; font-size: 13px; cursor: pointer;
    }
    .chip-item.checked { background: var(--primary-soft); border-color: var(--primary); color: var(--primary); }
    .chip-item input { width: auto; margin: 0; }
  `]
})
export class GroupsComponent implements OnInit {
  groups = signal<any[]>([]);
  users = signal<any[]>([]);
  allLeads = signal<Array<{ value: string; label: string }>>([]);
  selectedGroup = signal<any>(null);
  memberIds = signal<Set<string>>(new Set());
  leadIds = signal<Set<string>>(new Set());
  leadPage = signal(0);
  leadTotal = signal(0);
  searchingLeads = signal(false);
  error = signal('');
  message = signal('');

  newGroup = { name: '', description: '' };
  editGroup = { name: '', description: '' };
  leadSearch = '';
  readonly leadPageSize = 10;

  get leadPageCount(): number {
    return Math.max(1, Math.ceil(this.leadTotal() / this.leadPageSize));
  }

  constructor(private api: ApiService, public auth: AuthService) {}

  async ngOnInit(): Promise<void> {
    await this.loadAll();
  }

  async loadAll(selectId?: string): Promise<void> {
    this.error.set('');
    try {
      const [groups, users] = await Promise.all([
        this.api.listGroups(),
        this.api.listGroupUsers().catch(() => [])
      ]);
      this.groups.set(groups);
      this.users.set(users);
      const targetId = selectId ?? this.selectedGroup()?.id ?? groups[0]?.id;
      if (targetId && groups.some(g => g.id === targetId)) {
        await this.selectGroup(targetId);
      } else {
        this.selectedGroup.set(null);
      }
      await this.loadLeadPage(this.leadPage(), this.leadSearch);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst skupiny.');
    }
  }

  async selectGroup(groupId: string): Promise<void> {
    this.error.set('');
    this.message.set('');
    try {
      const detail = await this.api.getGroup(groupId);
      this.selectedGroup.set(detail);
      this.editGroup = { name: detail.name || '', description: detail.description || '' };
      this.memberIds.set(new Set((detail.members || []).map((m: any) => m.id)));
      this.leadIds.set(new Set((detail.leads || []).map((l: any) => l.id)));
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst detail skupiny.');
    }
  }

  async createGroup(): Promise<void> {
    this.error.set('');
    this.message.set('');
    if (!this.newGroup.name.trim()) {
      this.error.set('Zadejte název skupiny.');
      return;
    }
    try {
      const created = await this.api.createGroup({
        name: this.newGroup.name.trim(),
        description: this.newGroup.description.trim()
      });
      this.newGroup = { name: '', description: '' };
      this.message.set('Skupina byla vytvořena.');
      await this.loadAll(created.id);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Vytvoření skupiny selhalo.');
    }
  }

  async saveGroupDetails(): Promise<void> {
    const g = this.selectedGroup();
    if (!g) return;
    this.error.set('');
    this.message.set('');
    try {
      await this.api.updateGroup(g.id, {
        name: this.editGroup.name.trim(),
        description: this.editGroup.description.trim()
      });
      this.message.set('Údaje skupiny byly uloženy.');
      await this.loadAll(g.id);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení skupiny selhalo.');
    }
  }

  async deleteGroup(groupId: string): Promise<void> {
    if (!confirm('Opravdu smazat tuto skupinu? Vazby na uživatele a leady se odstraní automaticky.')) return;
    this.error.set('');
    this.message.set('');
    try {
      await this.api.deleteGroup(groupId);
      this.selectedGroup.set(null);
      this.message.set('Skupina byla smazána.');
      await this.loadAll();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Smazání skupiny selhalo.');
    }
  }

  toggleMember(userId: string): void {
    const next = new Set(this.memberIds());
    if (next.has(userId)) next.delete(userId);
    else next.add(userId);
    this.memberIds.set(next);
  }

  async saveMembers(): Promise<void> {
    const g = this.selectedGroup();
    if (!g) return;
    this.error.set('');
    this.message.set('');
    try {
      await this.api.updateGroupMembers(g.id, Array.from(this.memberIds()));
      this.message.set('Členové skupiny byli uloženi.');
      await this.loadAll(g.id);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení členů selhalo.');
    }
  }

  toggleLead(leadId: string): void {
    const next = new Set(this.leadIds());
    if (next.has(leadId)) next.delete(leadId);
    else next.add(leadId);
    this.leadIds.set(next);
  }

  async searchLeads(): Promise<void> {
    await this.loadLeadPage(0, this.leadSearch);
  }

  async goToLeadPage(page: number): Promise<void> {
    if (page < 0 || page >= this.leadPageCount) return;
    await this.loadLeadPage(page, this.leadSearch);
  }

  private async loadLeadPage(page: number, search: string): Promise<void> {
    this.error.set('');
    this.searchingLeads.set(true);
    try {
      const result = await this.api.listData('lead', {
        page,
        size: this.leadPageSize,
        search,
        sortBy: 'created_at',
        sortDir: 'desc'
      });
      this.allLeads.set(result.content.map((lead: any) => ({
        value: String(lead.id),
        label: String(lead.title ?? lead.id)
      })));
      this.leadPage.set(result.page);
      this.leadTotal.set(result.totalElements);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst leady.');
    } finally {
      this.searchingLeads.set(false);
    }
  }

  async clearLeadSearch(): Promise<void> {
    this.leadSearch = '';
    await this.searchLeads();
  }

  async saveLeads(): Promise<void> {
    const g = this.selectedGroup();
    if (!g) return;
    this.error.set('');
    this.message.set('');
    try {
      await this.api.updateGroupLeads(g.id, Array.from(this.leadIds()));
      this.message.set('Přiřazené leady byly uloženy.');
      await this.loadAll(g.id);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení leadů selhalo.');
    }
  }
}
