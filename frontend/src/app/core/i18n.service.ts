import { Injectable, signal } from '@angular/core';
import { HttpClient } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import { API_BASE } from './auth.service';

export interface AppLanguage {
  code: string;
  name: string;
  nativeName: string;
  isDefault: boolean;
  active: boolean;
  sortOrder: number;
}

const LANG_KEY = 'leads_platform_lang';

@Injectable({ providedIn: 'root' })
export class I18nService {
  readonly languages = signal<AppLanguage[]>([]);
  readonly currentLang = signal<string>(localStorage.getItem(LANG_KEY) || 'cs');
  readonly messages = signal<Record<string, string>>({});
  readonly loaded = signal(false);

  constructor(private http: HttpClient) {}

  async init(): Promise<void> {
    try {
      const langs = await firstValueFrom(this.http.get<AppLanguage[]>(`${API_BASE}/i18n/languages`));
      this.languages.set(langs);
      const saved = localStorage.getItem(LANG_KEY);
      const validSaved = saved && langs.some(l => l.code === saved) ? saved : null;
      const defaultLang = langs.find(l => l.isDefault)?.code || langs[0]?.code || 'cs';
      await this.setLanguage(validSaved || defaultLang);
    } catch {
      this.loaded.set(true);
    }
  }

  async setLanguage(code: string): Promise<void> {
    const lang = code.trim().toLowerCase();
    this.currentLang.set(lang);
    localStorage.setItem(LANG_KEY, lang);
    try {
      const bundle = await firstValueFrom(
        this.http.get<{ language: string; messages: Record<string, string> }>(`${API_BASE}/i18n/bundle/${lang}`)
      );
      this.messages.set(bundle.messages ?? {});
    } catch {
      // Keep previous messages on transient error
    } finally {
      this.loaded.set(true);
    }
  }

  async reloadCurrent(): Promise<void> {
    await this.setLanguage(this.currentLang());
  }

  t(key: string | undefined | null, fallback?: string): string {
    if (!key) return fallback ?? '';
    const found = this.messages()[key];
    return found !== undefined && found !== '' ? found : (fallback ?? key);
  }
}
