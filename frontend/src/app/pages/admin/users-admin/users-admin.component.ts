import { Component, OnInit, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../../core/api.service';
import { AuthService } from '../../../core/auth.service';
import { TableSortState, sortIndicator, sortRows, toggleSort } from '../../../shared/table-sort';

@Component({
  selector: 'app-users-admin',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="page-header">
      <div>
        <h1>Správa uživatelů</h1>
        <div class="page-subtitle">Vytvářejte a upravujte uživatelské účty, nastavujte role, resetujte hesla a aktivujte či deaktivujte přístupy.</div>
      </div>
      <div class="toolbar">
        @if (auth.can('users_admin', 'create')) {
          <button class="btn btn-primary" (click)="openCreate()">+ Nový uživatel</button>
        }
      </div>
    </div>

    @if (error()) { <div class="alert alert-error">{{ error() }}</div> }
    @if (message()) { <div class="alert alert-success">{{ message() }}</div> }

    @if (showForm()) {
      <div class="card mb-2">
        <div class="card-header">
          <h3>{{ editingUser() ? 'Upravit uživatele: ' + editingUser()!.username : 'Nový uživatel' }}</h3>
          <button class="btn btn-sm" (click)="closeForm()">Zavřít</button>
        </div>

        <div class="form-grid cols-4">
          <div class="field">
            <label>Uživatelské jméno *</label>
            <input [(ngModel)]="form.username" [disabled]="!!editingUser()" placeholder="jnovak" />
          </div>
          <div class="field">
            <label>Celé jméno *</label>
            <input [(ngModel)]="form.fullName" placeholder="Jan Novák" />
          </div>
          <div class="field">
            <label>E-mail *</label>
            <input type="email" [(ngModel)]="form.email" placeholder="novak@firma.cz" />
          </div>
          @if (!editingUser()) {
            <div class="field">
              <label>Heslo (min. 6 znaků) *</label>
              <input type="password" [(ngModel)]="form.password" placeholder="Heslo123" />
            </div>
          } @else {
            <div class="field">
              <label>Stav účtu</label>
              <label class="checkbox-row">
                <input type="checkbox"
                       [(ngModel)]="form.active"
                       [disabled]="isSelf(editingUser())" />
                <span>{{ form.active ? 'Aktivní' : 'Neaktivní' }}</span>
              </label>
            </div>
          }
        </div>

        <div class="field mt-2">
          <label>Role</label>
          <div class="flex flex-wrap gap-2">
            @for (r of roles(); track r.id) {
              <label class="role-chip" [class.checked]="form.roles.includes(r.code)">
                <input type="checkbox" [checked]="form.roles.includes(r.code)" (change)="toggleFormRole(r.code)" />
                <span>{{ r.name }}</span>
                <span class="mono muted small">({{ r.code }})</span>
              </label>
            }
          </div>
        </div>

        <div class="toolbar mt-2">
          <button class="btn btn-primary btn-sm" (click)="saveForm()" [disabled]="saving()">
            {{ saving() ? 'Ukládám…' : (editingUser() ? 'Uložit změny' : 'Vytvořit uživatele') }}
          </button>
          <button class="btn btn-sm" (click)="closeForm()">Zrušit</button>
        </div>
      </div>
    }

    @if (passwordUser(); as pu) {
      <div class="card mb-2">
        <div class="card-header">
          <h3>Změnit heslo pro uživatele: {{ pu.username }}</h3>
          <button class="btn btn-sm" (click)="closePassword()">Zavřít</button>
        </div>
        <div class="form-grid cols-3">
          <div class="field">
            <label>Nové heslo (min. 6 znaků) *</label>
            <input type="password" [(ngModel)]="newPassword" placeholder="Zadejte nové heslo" />
          </div>
          <div class="field">
            <label>Potvrzení hesla *</label>
            <input type="password" [(ngModel)]="newPasswordConfirm" placeholder="Zopakujte nové heslo" />
          </div>
        </div>
        <div class="toolbar mt-2">
          <button class="btn btn-primary btn-sm" (click)="savePassword()" [disabled]="saving()">Uložit heslo</button>
          <button class="btn btn-sm" (click)="closePassword()">Zrušit</button>
        </div>
      </div>
    }

    <div class="card">
      <div class="card-header">
        <div class="filters-row">
          <input class="search-input"
                 type="text"
                 [(ngModel)]="searchText"
                 (keydown.enter)="loadUsers()"
                 placeholder="Hledat podle jména, username nebo e-mailu…" />
          <button class="btn" (click)="loadUsers()">Hledat</button>
          <select class="status-select" [ngModel]="statusFilter()" (ngModelChange)="statusFilter.set($event)">
            <option value="ALL">Všichni ({{ users().length }})</option>
            <option value="ACTIVE">Aktivní ({{ activeCount() }})</option>
            <option value="INACTIVE">Neaktivní ({{ inactiveCount() }})</option>
          </select>
        </div>
      </div>

      <div class="table-wrap">
        <table class="data-table">
          <thead>
            <tr>
              <th class="sortable" [class.sorted]="sortState()?.column === 'username'" (click)="sortBy('username')">
                Uživatelské jméno<span class="sort-indicator">{{ ind('username') }}</span>
              </th>
              <th class="sortable" [class.sorted]="sortState()?.column === 'fullName'" (click)="sortBy('fullName')">
                Celé jméno<span class="sort-indicator">{{ ind('fullName') }}</span>
              </th>
              <th class="sortable" [class.sorted]="sortState()?.column === 'email'" (click)="sortBy('email')">
                E-mail<span class="sort-indicator">{{ ind('email') }}</span>
              </th>
              <th class="sortable" [class.sorted]="sortState()?.column === 'roles'" (click)="sortBy('roles')">
                Role<span class="sort-indicator">{{ ind('roles') }}</span>
              </th>
              <th class="sortable" [class.sorted]="sortState()?.column === 'active'" (click)="sortBy('active')">
                Stav<span class="sort-indicator">{{ ind('active') }}</span>
              </th>
              <th class="sortable" [class.sorted]="sortState()?.column === 'createdAt'" (click)="sortBy('createdAt')">
                Vytvořeno<span class="sort-indicator">{{ ind('createdAt') }}</span>
              </th>
              <th class="text-right">Akce</th>
            </tr>
          </thead>
          <tbody>
            @for (u of filteredUsers(); track u.id) {
              <tr [class.inactive-row]="!u.active">
                <td class="mono">
                  <strong>{{ u.username }}</strong>
                  @if (isSelf(u)) {
                    <span class="badge badge-blue ml-1">vy</span>
                  }
                </td>
                <td>{{ u.fullName }}</td>
                <td class="muted">{{ u.email }}</td>
                <td>
                  <div class="flex flex-wrap gap-2">
                    @for (code of u.roles; track code) {
                      <span class="badge">{{ code }}</span>
                    } @empty {
                      <span class="muted small">Bez role</span>
                    }
                  </div>
                </td>
                <td>
                  <span class="badge" [class.badge-green]="u.active" [class.badge-amber]="!u.active">
                    {{ u.active ? 'Aktivní' : 'Neaktivní' }}
                  </span>
                </td>
                <td class="muted">{{ u.createdAt | date:'dd.MM.yyyy' }}</td>
                <td class="text-right">
                  <div class="actions-row">
                    @if (auth.can('users_admin', 'update')) {
                      <button class="btn btn-sm" (click)="openEdit(u)">Upravit</button>
                      <button class="btn btn-sm" (click)="openPassword(u)">Heslo</button>
                      <button class="btn btn-sm"
                              [disabled]="isSelf(u)"
                              [title]="isSelf(u) ? 'Nelze deaktivovat vlastní účet' : (u.active ? 'Deaktivovat' : 'Aktivovat')"
                              (click)="toggleActive(u)">
                        {{ u.active ? 'Deaktivovat' : 'Aktivovat' }}
                      </button>
                    }
                    @if (auth.can('users_admin', 'delete')) {
                      <button class="btn btn-sm btn-danger"
                              [disabled]="isSelf(u)"
                              [title]="isSelf(u) ? 'Nelze smazat vlastní účet' : 'Smazat uživatele'"
                              (click)="removeUser(u)">
                        Smazat
                      </button>
                    }
                  </div>
                </td>
              </tr>
            } @empty {
              <tr><td colspan="7" class="muted">Žádní uživatelé neodpovídají filtru.</td></tr>
            }
          </tbody>
        </table>
      </div>
    </div>
  `,
  styles: [`
    .filters-row { display: flex; flex-wrap: wrap; gap: 10px; align-items: center; }
    .search-input, .status-select {
      padding: 8px 11px;
      border: 1px solid var(--border-strong);
      border-radius: var(--radius-sm);
      background: var(--surface);
      color: var(--text);
      font-size: 13px;
      font-family: inherit;
      outline: none;
    }
    .search-input:focus, .status-select:focus {
      border-color: var(--primary);
      box-shadow: 0 0 0 3px rgba(37, 99, 235, 0.12);
    }
    .search-input { min-width: 280px; }
    .status-select { min-width: 150px; cursor: pointer; }
    .checkbox-row { display: inline-flex; align-items: center; gap: 8px; font-weight: 500; padding-top: 8px; cursor: pointer; }
    .checkbox-row input { width: auto; }
    .role-chip {
      display: inline-flex; align-items: center; gap: 6px; padding: 4px 10px; border-radius: 999px;
      border: 1px solid var(--border-strong); font-size: 12px; font-weight: 600; cursor: pointer; background: #fff;
    }
    .role-chip.checked { background: var(--primary-soft); border-color: var(--primary); color: var(--primary); }
    .role-chip input { width: auto; margin: 0; }
    .actions-row { display: inline-flex; gap: 6px; justify-content: flex-end; flex-wrap: wrap; }
    .inactive-row td { opacity: 0.72; }
    .ml-1 { margin-left: 4px; }
  `]
})
export class UsersAdminComponent implements OnInit {
  users = signal<any[]>([]);
  roles = signal<any[]>([]);
  statusFilter = signal<'ALL' | 'ACTIVE' | 'INACTIVE'>('ALL');
  showForm = signal(false);
  editingUser = signal<any | null>(null);
  passwordUser = signal<any | null>(null);
  saving = signal(false);
  error = signal('');
  message = signal('');

  searchText = '';
  newPassword = '';
  newPasswordConfirm = '';
  form = {
    username: '',
    fullName: '',
    email: '',
    password: '',
    active: true,
    roles: [] as string[]
  };

  readonly activeCount = computed(() => this.users().filter(u => u.active).length);
  readonly inactiveCount = computed(() => this.users().filter(u => !u.active).length);
  sortState = signal<TableSortState | null>(null);
  readonly filteredUsers = computed(() => {
    const f = this.statusFilter();
    const list = f === 'ACTIVE'
      ? this.users().filter(u => u.active)
      : f === 'INACTIVE'
        ? this.users().filter(u => !u.active)
        : this.users();
    return sortRows(list, this.sortState());
  });

  ind(col: string): string { return sortIndicator(this.sortState(), col); }
  sortBy(col: string): void { this.sortState.set(toggleSort(this.sortState(), col)); }

  constructor(private api: ApiService, public auth: AuthService) {}

  async ngOnInit(): Promise<void> {
    await Promise.all([this.loadRoles(), this.loadUsers()]);
  }

  isSelf(user: any): boolean {
    const current = this.auth.user()?.username;
    return !!current && !!user?.username && current.toLowerCase() === String(user.username).toLowerCase();
  }

  async loadRoles(): Promise<void> {
    try {
      this.roles.set(await this.api.listAdminUserRoles());
    } catch {
      this.roles.set([]);
    }
  }

  async loadUsers(): Promise<void> {
    try {
      this.users.set(await this.api.listAdminUsers(this.searchText));
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst seznam uživatelů.');
    }
  }

  openCreate(): void {
    this.error.set('');
    this.message.set('');
    this.passwordUser.set(null);
    this.editingUser.set(null);
    this.form = { username: '', fullName: '', email: '', password: '', active: true, roles: [] };
    this.showForm.set(true);
  }

  openEdit(user: any): void {
    this.error.set('');
    this.message.set('');
    this.passwordUser.set(null);
    this.editingUser.set(user);
    this.form = {
      username: user.username,
      fullName: user.fullName,
      email: user.email,
      password: '',
      active: !!user.active,
      roles: [...(user.roles || [])]
    };
    this.showForm.set(true);
  }

  closeForm(): void {
    this.showForm.set(false);
    this.editingUser.set(null);
  }

  toggleFormRole(roleCode: string): void {
    this.form.roles = this.form.roles.includes(roleCode)
      ? this.form.roles.filter(r => r !== roleCode)
      : [...this.form.roles, roleCode];
  }

  async saveForm(): Promise<void> {
    this.error.set('');
    this.message.set('');
    this.saving.set(true);
    try {
      const editing = this.editingUser();
      if (editing) {
        await this.api.updateAdminUser(editing.id, {
          fullName: this.form.fullName,
          email: this.form.email,
          active: this.form.active,
          roles: this.form.roles
        });
        this.message.set(`Uživatel ${editing.username} byl aktualizován.`);
      } else {
        await this.api.createAdminUser(this.form);
        this.message.set(`Uživatel ${this.form.username} byl vytvořen.`);
      }
      this.closeForm();
      await this.loadUsers();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení uživatele selhalo.');
    } finally {
      this.saving.set(false);
    }
  }

  openPassword(user: any): void {
    this.error.set('');
    this.message.set('');
    this.showForm.set(false);
    this.newPassword = '';
    this.newPasswordConfirm = '';
    this.passwordUser.set(user);
  }

  closePassword(): void {
    this.passwordUser.set(null);
    this.newPassword = '';
    this.newPasswordConfirm = '';
  }

  async savePassword(): Promise<void> {
    const user = this.passwordUser();
    if (!user) return;
    if (this.newPassword !== this.newPasswordConfirm) {
      this.error.set('Hesla se neshodují.');
      return;
    }
    this.error.set('');
    this.message.set('');
    this.saving.set(true);
    try {
      await this.api.resetAdminUserPassword(user.id, this.newPassword);
      this.message.set(`Heslo uživatele ${user.username} bylo změněno.`);
      this.closePassword();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Změna hesla selhala.');
    } finally {
      this.saving.set(false);
    }
  }

  async toggleActive(user: any): Promise<void> {
    this.error.set('');
    this.message.set('');
    try {
      await this.api.updateAdminUser(user.id, {
        fullName: user.fullName,
        email: user.email,
        active: !user.active,
        roles: user.roles || []
      });
      this.message.set(user.active
        ? `Uživatel ${user.username} byl deaktivován.`
        : `Uživatel ${user.username} byl aktivován.`);
      await this.loadUsers();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Změna stavu uživatele selhala.');
    }
  }

  async removeUser(user: any): Promise<void> {
    if (!confirm(`Opravdu smazat uživatele „${user.username}“?`)) return;
    this.error.set('');
    this.message.set('');
    try {
      await this.api.deleteAdminUser(user.id);
      this.message.set(`Uživatel ${user.username} byl smazán.`);
      await this.loadUsers();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Smazání uživatele selhalo.');
    }
  }
}
