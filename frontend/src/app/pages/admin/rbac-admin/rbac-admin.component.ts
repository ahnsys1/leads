import { Component, OnInit, computed, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../../core/api.service';
import { AuthService } from '../../../core/auth.service';
import { TableSortState, sortIndicator, sortRows, toggleSort } from '../../../shared/table-sort';

@Component({
  selector: 'app-rbac-admin',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="page-header">
      <div>
        <h1>Role, moduly a oprávnění (RBAC)</h1>
        <div class="page-subtitle">Rozšiřitelný systém rolí: vytvářejte role a moduly, nastavujte matici CRUD + LIST a přiřazujte role uživatelům.</div>
      </div>
    </div>

    @if (error()) { <div class="alert alert-error">{{ error() }}</div> }
    @if (message()) { <div class="alert alert-success">{{ message() }}</div> }

    <div class="tabs">
      <button class="tab-btn" [class.active]="tab() === 'matrix'" (click)="tab.set('matrix')">Matice oprávnění (Role × Moduly)</button>
      <button class="tab-btn" [class.active]="tab() === 'users'" (click)="tab.set('users')">Uživatelé a role</button>
      <button class="tab-btn" [class.active]="tab() === 'modules'" (click)="tab.set('modules')">Moduly</button>
    </div>

    @if (tab() === 'matrix') {
      <div class="designer-grid">
        <div class="card">
          <h3 class="mb-2">Role</h3>
          @for (r of roles(); track r.id) {
            <button class="role-btn" [class.active]="selectedRole()?.id === r.id" (click)="selectRole(r)">
              <div>
                <strong>{{ r.name }}</strong>
                <div class="mono muted">{{ r.code }}</div>
              </div>
              @if (r.systemRole) { <span class="badge">SYS</span> }
            </button>
          }

          <div class="mt-3 pt-border">
            <h4 class="mb-2">+ Nová role</h4>
            <div class="field mb-2"><input [(ngModel)]="newRole.code" placeholder="Kód (např. SUPPORT)" /></div>
            <div class="field mb-2"><input [(ngModel)]="newRole.name" placeholder="Název role" /></div>
            <button class="btn btn-primary btn-sm" (click)="createRole()">Vytvořit roli</button>
          </div>
        </div>

        <div class="card">
          @if (selectedRole(); as role) {
            <div class="card-header">
              <div>
                <h3>Oprávnění pro roli: {{ role.name }} ({{ role.code }})</h3>
                <div class="page-subtitle">Přidávejte nebo ubírejte práva LIST / READ / CREATE / UPDATE / DELETE pro každý modul.</div>
              </div>
              <div class="toolbar">
                @if (!role.systemRole) {
                  <button class="btn btn-sm btn-danger" (click)="deleteRole(role.id)">Smazat roli</button>
                }
                <button class="btn btn-primary btn-sm" (click)="saveMatrix()">Uložit oprávnění</button>
              </div>
            </div>

            <div class="table-wrap">
              <table class="data-table">
                <thead>
                  <tr>
                    <th class="sortable" [class.sorted]="matrixSort()?.column === 'moduleName'" (click)="sortMatrix('moduleName')">
                      Modul<span class="sort-indicator">{{ ind(matrixSort(), 'moduleName') }}</span>
                    </th>
                    <th class="sortable" [class.sorted]="matrixSort()?.column === 'category'" (click)="sortMatrix('category')">
                      Kategorie<span class="sort-indicator">{{ ind(matrixSort(), 'category') }}</span>
                    </th>
                    <th class="text-center sortable" [class.sorted]="matrixSort()?.column === 'canList'" (click)="sortMatrix('canList')">
                      LIST<span class="sort-indicator">{{ ind(matrixSort(), 'canList') }}</span>
                    </th>
                    <th class="text-center sortable" [class.sorted]="matrixSort()?.column === 'canRead'" (click)="sortMatrix('canRead')">
                      READ<span class="sort-indicator">{{ ind(matrixSort(), 'canRead') }}</span>
                    </th>
                    <th class="text-center sortable" [class.sorted]="matrixSort()?.column === 'canCreate'" (click)="sortMatrix('canCreate')">
                      CREATE<span class="sort-indicator">{{ ind(matrixSort(), 'canCreate') }}</span>
                    </th>
                    <th class="text-center sortable" [class.sorted]="matrixSort()?.column === 'canUpdate'" (click)="sortMatrix('canUpdate')">
                      UPDATE<span class="sort-indicator">{{ ind(matrixSort(), 'canUpdate') }}</span>
                    </th>
                    <th class="text-center sortable" [class.sorted]="matrixSort()?.column === 'canDelete'" (click)="sortMatrix('canDelete')">
                      DELETE<span class="sort-indicator">{{ ind(matrixSort(), 'canDelete') }}</span>
                    </th>
                  </tr>
                </thead>
                <tbody>
                  @for (p of sortedMatrix(); track p.moduleId) {
                    <tr>
                      <td><strong>{{ p.moduleName }}</strong> <span class="mono muted">{{ p.moduleCode }}</span></td>
                      <td><span class="badge">{{ p.category }}</span></td>
                      <td class="text-center"><input type="checkbox" [(ngModel)]="p.canList" /></td>
                      <td class="text-center"><input type="checkbox" [(ngModel)]="p.canRead" /></td>
                      <td class="text-center"><input type="checkbox" [(ngModel)]="p.canCreate" /></td>
                      <td class="text-center"><input type="checkbox" [(ngModel)]="p.canUpdate" /></td>
                      <td class="text-center"><input type="checkbox" [(ngModel)]="p.canDelete" /></td>
                    </tr>
                  }
                </tbody>
              </table>
            </div>
          }
        </div>
      </div>
    }

    @if (tab() === 'users') {
      <div class="card mb-2">
        <h3 class="mb-2">Vytvořit uživatele</h3>
        <div class="form-grid cols-4">
          <div class="field"><label>Username</label><input [(ngModel)]="newUser.username" placeholder="jnovak" /></div>
          <div class="field"><label>Celé jméno</label><input [(ngModel)]="newUser.fullName" placeholder="Jan Novák" /></div>
          <div class="field"><label>E-mail</label><input [(ngModel)]="newUser.email" placeholder="novak@firma.cz" /></div>
          <div class="field"><label>Heslo</label><input type="password" [(ngModel)]="newUser.password" placeholder="Heslo123" /></div>
        </div>
        <button class="btn btn-primary btn-sm mt-2" (click)="createUser()">Přidat uživatele</button>
      </div>

      <div class="card">
        <h3 class="mb-2">Uživatelé a přiřazené role</h3>
        <div class="table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th class="sortable" [class.sorted]="userSort()?.column === 'username'" (click)="sortUsers('username')">
                  Uživatel<span class="sort-indicator">{{ ind(userSort(), 'username') }}</span>
                </th>
                <th class="sortable" [class.sorted]="userSort()?.column === 'fullName'" (click)="sortUsers('fullName')">
                  Jméno<span class="sort-indicator">{{ ind(userSort(), 'fullName') }}</span>
                </th>
                <th class="sortable" [class.sorted]="userSort()?.column === 'email'" (click)="sortUsers('email')">
                  E-mail<span class="sort-indicator">{{ ind(userSort(), 'email') }}</span>
                </th>
                <th class="sortable" [class.sorted]="userSort()?.column === 'roles'" (click)="sortUsers('roles')">
                  Přiřazené role<span class="sort-indicator">{{ ind(userSort(), 'roles') }}</span>
                </th>
              </tr>
            </thead>
            <tbody>
              @for (u of sortedUsers(); track u.id) {
                <tr>
                  <td class="mono"><strong>{{ u.username }}</strong></td>
                  <td>{{ u.fullName }}</td>
                  <td class="muted">{{ u.email }}</td>
                  <td>
                    <div class="flex flex-wrap gap-2">
                      @for (r of roles(); track r.id) {
                        <label class="role-chip" [class.checked]="u.roles.includes(r.code)">
                          <input type="checkbox" [checked]="u.roles.includes(r.code)" (change)="toggleUserRole(u, r.code)" />
                          {{ r.code }}
                        </label>
                      }
                    </div>
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      </div>
    }

    @if (tab() === 'modules') {
      <div class="card mb-2">
        <h3 class="mb-2">Přidat vlastní modul</h3>
        <div class="form-grid cols-4">
          <div class="field"><label>Kód modulu</label><input [(ngModel)]="newModule.code" placeholder="contracts" /></div>
          <div class="field"><label>Název modulu</label><input [(ngModel)]="newModule.name" placeholder="Smlouvy" /></div>
          <div class="field"><label>Kategorie</label><input [(ngModel)]="newModule.category" placeholder="CUSTOM" /></div>
          <div class="field"><label>Route</label><input [(ngModel)]="newModule.route" placeholder="/data/contract" /></div>
        </div>
        <button class="btn btn-primary btn-sm mt-2" (click)="createModule()">Vytvořit modul</button>
      </div>

      <div class="card">
        <div class="table-wrap">
          <table class="data-table">
            <thead>
              <tr>
                <th class="sortable" [class.sorted]="moduleSort()?.column === 'code'" (click)="sortModules('code')">
                  Kód<span class="sort-indicator">{{ ind(moduleSort(), 'code') }}</span>
                </th>
                <th class="sortable" [class.sorted]="moduleSort()?.column === 'name'" (click)="sortModules('name')">
                  Název<span class="sort-indicator">{{ ind(moduleSort(), 'name') }}</span>
                </th>
                <th class="sortable" [class.sorted]="moduleSort()?.column === 'category'" (click)="sortModules('category')">
                  Kategorie<span class="sort-indicator">{{ ind(moduleSort(), 'category') }}</span>
                </th>
                <th class="sortable" [class.sorted]="moduleSort()?.column === 'route'" (click)="sortModules('route')">
                  Route<span class="sort-indicator">{{ ind(moduleSort(), 'route') }}</span>
                </th>
                <th class="sortable" [class.sorted]="moduleSort()?.column === 'entityName'" (click)="sortModules('entityName')">
                  Entita<span class="sort-indicator">{{ ind(moduleSort(), 'entityName') }}</span>
                </th>
                <th class="text-right">Akce</th>
              </tr>
            </thead>
            <tbody>
              @for (m of sortedModules(); track m.id) {
                <tr>
                  <td class="mono">{{ m.code }}</td>
                  <td><strong>{{ m.name }}</strong></td>
                  <td><span class="badge">{{ m.category }}</span></td>
                  <td class="mono muted">{{ m.route }}</td>
                  <td class="mono">{{ m.entityName || '—' }}</td>
                  <td class="text-right">
                    @if (!m.systemModule) {
                      <button class="btn btn-sm btn-danger" (click)="deleteModule(m.id)">Smazat</button>
                    } @else {
                      <span class="badge">SYS</span>
                    }
                  </td>
                </tr>
              }
            </tbody>
          </table>
        </div>
      </div>
    }
  `,
  styles: [`
    .designer-grid { display: grid; grid-template-columns: 270px 1fr; gap: 16px; align-items: start; }
    @media (max-width: 960px) { .designer-grid { grid-template-columns: 1fr; } }
    .role-btn {
      width: 100%; display: flex; justify-content: space-between; align-items: center; text-align: left;
      padding: 10px 12px; border-radius: 7px; border: 1px solid var(--border); background: #fff;
      cursor: pointer; margin-bottom: 6px;
    }
    .role-btn.active { border-color: var(--primary); background: var(--primary-soft); }
    .pt-border { border-top: 1px solid var(--border); padding-top: 14px; }
    .text-center { text-align: center; }
    .role-chip {
      display: inline-flex; align-items: center; gap: 5px; padding: 3px 9px; border-radius: 999px;
      border: 1px solid var(--border-strong); font-size: 11px; font-weight: 600; cursor: pointer; background: #fff;
    }
    .role-chip.checked { background: var(--primary-soft); border-color: var(--primary); color: var(--primary); }
    .role-chip input { width: auto; margin: 0; }
  `]
})
export class RbacAdminComponent implements OnInit {
  tab = signal<'matrix' | 'users' | 'modules'>('matrix');
  roles = signal<any[]>([]);
  modules = signal<any[]>([]);
  users = signal<any[]>([]);
  selectedRole = signal<any>(null);
  matrix = signal<any[]>([]);
  matrixSort = signal<TableSortState | null>(null);
  userSort = signal<TableSortState | null>(null);
  moduleSort = signal<TableSortState | null>(null);
  sortedMatrix = computed(() => sortRows(this.matrix(), this.matrixSort()));
  sortedUsers = computed(() => sortRows(this.users(), this.userSort()));
  sortedModules = computed(() => sortRows(this.modules(), this.moduleSort()));
  error = signal('');
  message = signal('');

  ind(state: TableSortState | null, col: string): string { return sortIndicator(state, col); }
  sortMatrix(col: string): void { this.matrixSort.set(toggleSort(this.matrixSort(), col)); }
  sortUsers(col: string): void { this.userSort.set(toggleSort(this.userSort(), col)); }
  sortModules(col: string): void { this.moduleSort.set(toggleSort(this.moduleSort(), col)); }

  newRole = { code: '', name: '', description: '' };
  newUser = { username: '', fullName: '', email: '', password: '' };
  newModule = { code: '', name: '', category: 'CUSTOM', route: '/data/' };

  constructor(private api: ApiService, private auth: AuthService) {}

  async ngOnInit(): Promise<void> {
    await this.loadAll();
  }

  async loadAll(): Promise<void> {
    const [roles, mods, users] = await Promise.all([
      this.api.listRoles(),
      this.api.listModules(),
      this.api.listUsers()
    ]);
    this.roles.set(roles);
    this.modules.set(mods);
    this.users.set(users);
    if (roles.length) {
      const target = roles.find(r => r.id === this.selectedRole()?.id) ?? roles[0];
      await this.selectRole(target);
    }
  }

  async selectRole(role: any): Promise<void> {
    this.selectedRole.set(role);
    this.matrix.set(await this.api.getRolePermissions(role.id));
  }

  async createRole(): Promise<void> {
    this.error.set('');
    try {
      await this.api.createRole(this.newRole);
      this.newRole = { code: '', name: '', description: '' };
      this.message.set('Role byla vytvořena.');
      await this.loadAll();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Vytvoření role selhalo.');
    }
  }

  async deleteRole(id: string): Promise<void> {
    if (!confirm('Smazat tuto roli?')) return;
    try {
      await this.api.deleteRole(id);
      this.selectedRole.set(null);
      await this.loadAll();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Smazání role selhalo.');
    }
  }

  async saveMatrix(): Promise<void> {
    if (!this.selectedRole()) return;
    this.error.set('');
    try {
      await this.api.saveRolePermissions(this.selectedRole().id, this.matrix());
      await this.auth.refreshMe();
      this.message.set('Oprávnění role byla uložena.');
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Uložení oprávnění selhalo.');
    }
  }

  async createUser(): Promise<void> {
    this.error.set('');
    try {
      await this.api.createUser(this.newUser);
      this.newUser = { username: '', fullName: '', email: '', password: '' };
      this.message.set('Uživatel byl vytvořen.');
      await this.loadAll();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Vytvoření uživatele selhalo.');
    }
  }

  async toggleUserRole(user: any, roleCode: string): Promise<void> {
    const next = user.roles.includes(roleCode)
      ? user.roles.filter((r: string) => r !== roleCode)
      : [...user.roles, roleCode];
    try {
      await this.api.updateUserRoles(user.id, next);
      user.roles = next;
      this.message.set(`Role uživatele ${user.username} aktualizovány.`);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Změna rolí selhala.');
    }
  }

  async createModule(): Promise<void> {
    this.error.set('');
    try {
      await this.api.createModule(this.newModule);
      this.newModule = { code: '', name: '', category: 'CUSTOM', route: '/data/' };
      await this.auth.refreshMe();
      await this.loadAll();
      this.message.set('Modul byl vytvořen.');
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Vytvoření modulu selhalo.');
    }
  }

  async deleteModule(id: string): Promise<void> {
    if (!confirm('Smazat tento modul?')) return;
    try {
      await this.api.deleteModule(id);
      await this.auth.refreshMe();
      await this.loadAll();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Smazání modulu selhalo.');
    }
  }
}
