import { Injectable, signal, computed } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { Router } from '@angular/router';
import { firstValueFrom } from 'rxjs';
import { AuthState, ModulePermission, UserInfo } from './models';

const TOKEN_KEY = 'leads_platform_jwt';
export const API_BASE = 'http://localhost:8080/api';

@Injectable({ providedIn: 'root' })
export class AuthService {
  readonly user = signal<UserInfo | null>(null);
  readonly modules = signal<ModulePermission[]>([]);
  readonly permissions = signal<AuthState['permissions']>({});
  readonly loaded = signal(false);

  readonly isAuthenticated = computed(() => !!this.user() && !!this.getToken());
  readonly isAdmin = computed(() => this.user()?.roles?.includes('ADMIN') ?? false);

  constructor(private http: HttpClient, private router: Router) {}

  getToken(): string | null {
    return localStorage.getItem(TOKEN_KEY);
  }

  async login(username: string, password: string): Promise<void> {
    const res: any = await firstValueFrom(
      this.http.post(`${API_BASE}/auth/login`, { username, password })
    );
    localStorage.setItem(TOKEN_KEY, res.token);
    this.applyAuthState(res);
  }

  async ensureLoaded(): Promise<boolean> {
    if (!this.getToken()) {
      this.loaded.set(true);
      return false;
    }
    if (this.user()) {
      this.loaded.set(true);
      return true;
    }
    try {
      const res: any = await firstValueFrom(this.http.get(`${API_BASE}/auth/me`));
      this.applyAuthState(res);
      return true;
    } catch {
      this.clear();
      return false;
    }
  }

  async refreshMe(): Promise<void> {
    if (!this.getToken()) return;
    const res: any = await firstValueFrom(this.http.get(`${API_BASE}/auth/me`));
    this.applyAuthState(res);
  }

  can(moduleCode: string | undefined, action: 'list' | 'read' | 'create' | 'update' | 'delete'): boolean {
    if (this.isAdmin()) return true;
    if (!moduleCode) return false;
    return !!this.permissions()[moduleCode]?.[action];
  }

  logout(): void {
    this.clear();
    this.router.navigate(['/login']);
  }

  private applyAuthState(res: any): void {
    this.user.set(res.user ?? null);
    this.modules.set(res.modules ?? []);
    this.permissions.set(res.permissions ?? {});
    this.loaded.set(true);
  }

  private clear(): void {
    localStorage.removeItem(TOKEN_KEY);
    this.user.set(null);
    this.modules.set([]);
    this.permissions.set({});
    this.loaded.set(true);
  }
}
