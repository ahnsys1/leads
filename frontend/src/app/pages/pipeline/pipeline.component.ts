import { Component, OnInit, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { RouterModule } from '@angular/router';
import { FormsModule } from '@angular/forms';
import { ApiService } from '../../core/api.service';
import { AuthService } from '../../core/auth.service';
import { TranslatePipe } from '../../shared/translate.pipe';

@Component({
  selector: 'app-pipeline',
  standalone: true,
  imports: [CommonModule, RouterModule, FormsModule, TranslatePipe],
  template: `
    <div class="page-header">
      <div>
        <h1>{{ screen()?.titleKey | t:(screen()?.title || 'Pipeline (Kanban)') }}</h1>
        <div class="page-subtitle">{{ screen()?.subtitleKey | t:(screen()?.subtitle || '') }}</div>
      </div>
      <div class="toolbar">
        @if (cfg().showTableButton !== false) {
          <a routerLink="/data/opportunity" class="btn">{{ 'pipeline.table_view' | t:'Tabulkový pohled' }}</a>
        }
        @if (cfg().showNewButton !== false) {
          <a routerLink="/data/opportunity/new" class="btn btn-primary">{{ 'pipeline.new_opp' | t:'+ Nová příležitost' }}</a>
        }
        @if (auth.can('screen_designer', 'update')) {
          <a routerLink="/designers/screens" [queryParams]="{ code: 'pipeline' }" class="btn btn-sm">
            ⚙ {{ 'common.customize_screen' | t:'Upravit obrazovku' }}
          </a>
        }
      </div>
    </div>

    @if (message()) {
      <div class="alert alert-success">{{ message() }}</div>
    }
    @if (error()) {
      <div class="alert alert-error">{{ error() }}</div>
    }

    <div class="board" [style.gridTemplateColumns]="'repeat(auto-fit, minmax(' + (cfg().cardMinWidth || 230) + 'px, 1fr))'">
      @for (s of stages(); track s.code) {
        <div class="column">
          <div class="col-head" [style.borderTopColor]="cfg().showColorBorder !== false ? s.color : '#cbd5e1'">
            <div class="flex justify-between items-center">
              <strong>{{ s.name }}</strong>
              <span class="badge">{{ itemsFor(s.code).length }}</span>
            </div>
            @if (cfg().showStageSum !== false || cfg().showProbability !== false) {
              <div class="col-sum">
                @if (cfg().showStageSum !== false) { {{ sumFor(s.code) | number:'1.0-0' }} Kč }
                @if (cfg().showStageSum !== false && cfg().showProbability !== false) { · }
                @if (cfg().showProbability !== false) { {{ s.probability }} % }
              </div>
            }
          </div>

          <div class="col-body">
            @for (opp of itemsFor(s.code); track opp.id) {
              <div class="deal-card">
                <a class="deal-title" [routerLink]="['/data/opportunity', opp.id]">{{ opp.name }}</a>
                <div class="deal-amount">{{ opp.amount | number:'1.0-0' }} {{ opp.currency || 'CZK' }}</div>
                @if (cfg().showOwner !== false || cfg().showProbability !== false) {
                  <div class="deal-meta">
                    <span>{{ cfg().showOwner !== false ? (opp.owner_username || '—') : '' }}</span>
                    <span>{{ cfg().showProbability !== false ? (opp.probability + ' %') : '' }}</span>
                  </div>
                }
                @if (cfg().showQuickMove !== false) {
                  <div class="deal-move">
                    <select [ngModel]="opp.stage_code" (ngModelChange)="moveStage(opp, $event)">
                      @for (st of stages(); track st.code) {
                        <option [value]="st.code">{{ st.name }}</option>
                      }
                    </select>
                  </div>
                }
              </div>
            } @empty {
              <div class="empty-col">{{ 'pipeline.empty_col' | t:'Žádné příležitosti' }}</div>
            }
          </div>
        </div>
      }
    </div>
  `,
  styles: [`
    .board { display: grid; grid-template-columns: repeat(auto-fit, minmax(230px, 1fr)); gap: 12px; align-items: start; }
    .column { background: #eef2f7; border-radius: 10px; border: 1px solid var(--border); overflow: hidden; }
    .col-head { background: #fff; padding: 12px; border-top: 4px solid var(--primary); border-bottom: 1px solid var(--border); }
    .col-sum { font-size: 12px; color: var(--text-muted); margin-top: 4px; }
    .col-body { padding: 10px; display: flex; flex-direction: column; gap: 10px; min-height: 160px; }
    .deal-card {
      background: #fff; border: 1px solid var(--border); border-radius: 8px; padding: 11px;
      box-shadow: 0 1px 2px rgba(15,23,42,0.05);
    }
    .deal-title { font-weight: 600; font-size: 13px; color: var(--text); display: block; margin-bottom: 6px; }
    .deal-amount { font-weight: 700; color: var(--primary); font-size: 14px; }
    .deal-meta { display: flex; justify-content: space-between; font-size: 11px; color: var(--text-muted); margin: 6px 0 8px; }
    .deal-move select {
      width: 100%; font-size: 11px; padding: 4px 6px; border: 1px solid var(--border-strong);
      border-radius: 5px; background: var(--surface-alt);
    }
    .empty-col { font-size: 12px; color: var(--text-muted); text-align: center; padding: 20px 6px; }
  `]
})
export class PipelineComponent implements OnInit {
  stages = signal<any[]>([]);
  opportunities = signal<any[]>([]);
  screen = signal<any>(null);
  error = signal('');
  message = signal('');

  constructor(private api: ApiService, public auth: AuthService) {}

  cfg(): any {
    return this.screen()?.config ?? {};
  }

  async ngOnInit(): Promise<void> {
    this.screen.set(await this.api.getScreen('pipeline').catch(() => null));
    await this.load();
  }

  async load(): Promise<void> {
    try {
      const [stRes, oppRes] = await Promise.all([
        this.api.listData('pipeline_stage', { size: 50, sortBy: 'sort_order', sortDir: 'asc' }),
        this.api.listData('opportunity', { size: 200 })
      ]);
      this.stages.set(stRes.content);
      this.opportunities.set(oppRes.content);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst pipeline.');
    }
  }

  itemsFor(stageCode: string): any[] {
    return this.opportunities().filter(o => o.stage_code === stageCode);
  }

  sumFor(stageCode: string): number {
    return this.itemsFor(stageCode).reduce((acc, o) => acc + Number(o.amount || 0), 0);
  }

  async moveStage(opp: any, newStage: string): Promise<void> {
    if (opp.stage_code === newStage) return;
    this.error.set('');
    this.message.set('');
    try {
      await this.api.updateRecord('opportunity', opp.id, { stage_code: newStage });
      this.message.set(`Příležitost „${opp.name}“ přesunuta do fáze ${newStage} (workflow vyhodnoceno).`);
      await this.load();
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Změna fáze selhala.');
    }
  }
}
