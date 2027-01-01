import { Component, ElementRef, EventEmitter, HostListener, Input, OnChanges, OnDestroy, Output, SimpleChanges, ViewChild, signal } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { Subscription } from 'rxjs';
import { ApiService } from '../core/api.service';
import { AuthService } from '../core/auth.service';
import { DiscussionSocketService } from '../core/discussion-socket.service';

@Component({
  selector: 'app-opportunity-chat-modal',
  standalone: true,
  imports: [CommonModule, FormsModule],
  template: `
    <div class="chat-backdrop" (click)="close.emit()">
      <div class="chat-dialog" role="dialog" aria-modal="true" (click)="$event.stopPropagation()">
        <div class="chat-header">
          <div>
            <h3>Sdílené diskuze ({{ entityType === 'lead' ? 'Lead' : 'Příležitost' }})</h3>
            <div class="chat-subtitle">{{ entityName || entityId }} · Diskuze jsou sdílené mezi leadem a příležitostí</div>
          </div>
          <button type="button" class="btn btn-sm" (click)="close.emit()">Zavřít ×</button>
        </div>

        @if (error()) { <div class="alert alert-error chat-alert">{{ error() }}</div> }

        <div class="chat-body">
          <aside class="threads-pane">
            <div class="threads-head">
              <strong>Diskuze ({{ discussions().length }})</strong>
              <button type="button" class="btn btn-sm btn-primary" (click)="toggleNewForm()">
                {{ showNewForm() ? 'Zrušit' : '+ Nová' }}
              </button>
            </div>

            @if (showNewForm()) {
              <form class="new-thread-form" (ngSubmit)="createThread()">
                <input name="newTitle"
                       [(ngModel)]="newTitle"
                       placeholder="Nadpis diskuze *"
                       maxlength="200" />
                <textarea rows="2"
                          name="newInitialMessage"
                          [(ngModel)]="newInitialMessage"
                          placeholder="První zpráva (volitelné)"></textarea>
                <button type="submit"
                        class="btn btn-sm btn-primary"
                        [disabled]="creating() || !newTitle.trim()">
                  {{ creating() ? 'Vytvářím…' : 'Vytvořit diskuzi' }}
                </button>
              </form>
            }

            <div class="threads-list">
              @for (d of discussions(); track d.id) {
                <button type="button"
                        class="thread-item"
                        [class.active]="selectedDiscussion()?.id === d.id"
                        [class.unread]="d.hasUnread"
                        (click)="selectDiscussion(d)">
                  <div class="thread-title-row">
                    <span class="thread-title">{{ d.title }}</span>
                    @if (d.unreadCount > 0) {
                      <span class="thread-unread-badge">{{ d.unreadCount }}</span>
                    }
                  </div>
                  <div class="thread-meta">
                    <span>{{ d.messageCount || 0 }} zpráv</span>
                    <span>· {{ d.createdBy }}</span>
                  </div>
                </button>
              } @empty {
                <div class="threads-empty muted">Zatím žádné diskuze. Vytvořte první tlačítkem <strong>+ Nová</strong>.</div>
              }
            </div>
          </aside>

          <section class="messages-pane">
            @if (selectedDiscussion(); as disc) {
              <div class="active-thread-bar">
                <div>
                  <strong>{{ disc.title }}</strong>
                  <span class="muted small"> · založil {{ disc.createdBy }}</span>
                </div>
                <span class="badge">{{ disc.messageCount || messages().length }} zpráv</span>
              </div>

              <div class="chat-messages" #messagesContainer>
                @for (m of messages(); track m.id) {
                  <div class="chat-msg" [class.mine]="isMine(m)">
                    <div class="chat-msg-meta">
                      <strong>{{ m.authorFullName || m.authorUsername }}</strong>
                      <span class="mono">{{ m.authorUsername }}</span>
                      <span>· {{ m.createdAt | date:'dd.MM.yyyy HH:mm:ss' }}</span>
                    </div>
                    <div class="chat-msg-body">{{ m.message }}</div>
                  </div>
                } @empty {
                  <div class="chat-empty muted">V této diskuzi zatím nejsou žádné zprávy.</div>
                }
              </div>

              <form class="chat-input-bar" (ngSubmit)="send()">
                <textarea rows="2"
                          name="draft"
                          [(ngModel)]="draft"
                          (keydown)="onKeyDown($event)"
                          placeholder="Napište zprávu… (Enter odešle, Shift+Enter nový řádek)"></textarea>
                <button type="submit" class="btn btn-primary" [disabled]="sending() || !draft.trim()">
                  {{ sending() ? 'Odesílám…' : 'Odeslat' }}
                </button>
              </form>
            } @else {
              <div class="chat-empty muted">Vyberte diskuzi vlevo nebo vytvořte novou s vlastním nadpisem.</div>
            }
          </section>
        </div>
      </div>
    </div>
  `,
  styles: [`
    .chat-backdrop {
      position: fixed; inset: 0; z-index: 1000;
      background: rgba(15, 23, 42, 0.45);
      display: flex; align-items: center; justify-content: center;
      padding: 16px;
    }
    .chat-dialog {
      width: min(960px, 100%);
      height: min(680px, 88vh);
      background: var(--surface);
      border: 1px solid var(--border);
      border-radius: 12px;
      box-shadow: 0 20px 50px rgba(15, 23, 42, 0.25);
      display: flex; flex-direction: column;
      overflow: hidden;
    }
    .chat-header {
      display: flex; justify-content: space-between; align-items: center; gap: 12px;
      padding: 14px 20px; border-bottom: 1px solid var(--border);
      background: var(--surface-alt);
    }
    .chat-subtitle { font-size: 12px; color: var(--text-muted); margin-top: 2px; }
    .chat-alert { margin: 10px 16px 0; }
    .chat-body { flex: 1; display: grid; grid-template-columns: 290px 1fr; min-height: 0; }
    @media (max-width: 720px) { .chat-body { grid-template-columns: 1fr; } }
    .threads-pane {
      border-right: 1px solid var(--border);
      background: #f8fafc;
      display: flex; flex-direction: column; min-height: 0;
    }
    .threads-head {
      display: flex; justify-content: space-between; align-items: center; gap: 8px;
      padding: 12px 14px; border-bottom: 1px solid var(--border);
    }
    .new-thread-form {
      padding: 10px 12px; border-bottom: 1px solid var(--border);
      background: #fff; display: flex; flex-direction: column; gap: 8px;
    }
    .new-thread-form input, .new-thread-form textarea {
      width: 100%; padding: 7px 9px; border: 1px solid var(--border-strong);
      border-radius: 6px; font-family: inherit; font-size: 12px;
    }
    .threads-list { flex: 1; overflow-y: auto; padding: 8px; display: flex; flex-direction: column; gap: 6px; }
    .thread-item {
      width: 100%; text-align: left; padding: 9px 10px;
      border-radius: 8px; border: 1px solid var(--border);
      background: #fff; cursor: pointer;
    }
    .thread-item:hover { background: #f1f5f9; }
    .thread-item.active { border-color: var(--primary); background: var(--primary-soft); }
    .thread-item.unread { border-color: var(--danger); }
    .thread-title-row { display: flex; justify-content: space-between; align-items: center; gap: 6px; }
    .thread-title { font-weight: 600; font-size: 13px; color: var(--text); overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
    .thread-unread-badge {
      background: var(--danger); color: #fff; border-radius: 999px;
      padding: 1px 7px; font-size: 11px; font-weight: 700; flex-shrink: 0;
    }
    .thread-meta { font-size: 11px; color: var(--text-muted); margin-top: 3px; display: flex; gap: 4px; }
    .threads-empty { padding: 14px 8px; font-size: 12px; text-align: center; }
    .messages-pane { display: flex; flex-direction: column; min-height: 0; }
    .active-thread-bar {
      display: flex; justify-content: space-between; align-items: center; gap: 8px;
      padding: 11px 18px; border-bottom: 1px solid var(--border);
    }
    .small { font-size: 12px; }
    .chat-messages {
      flex: 1; overflow-y: auto; padding: 16px 18px;
      display: flex; flex-direction: column; gap: 10px;
    }
    .chat-msg {
      max-width: 82%; align-self: flex-start;
      background: var(--surface-alt); border: 1px solid var(--border);
      border-radius: 10px; padding: 9px 12px;
    }
    .chat-msg.mine {
      align-self: flex-end;
      background: var(--primary-soft); border-color: #bfdbfe;
    }
    .chat-msg-meta {
      display: flex; flex-wrap: wrap; gap: 5px;
      font-size: 11px; color: var(--text-muted); margin-bottom: 4px;
    }
    .chat-msg-body { font-size: 13px; white-space: pre-wrap; word-break: break-word; color: var(--text); }
    .chat-empty { margin: auto; text-align: center; padding: 24px 16px; }
    .chat-input-bar {
      display: flex; gap: 10px; align-items: flex-end;
      padding: 12px 18px; border-top: 1px solid var(--border);
      background: var(--surface-alt);
    }
    .chat-input-bar textarea {
      flex: 1; resize: none; padding: 8px 10px;
      border: 1px solid var(--border-strong); border-radius: 8px;
      font-family: inherit; font-size: 13px; background: #fff;
    }
  `]
})
export class OpportunityChatModalComponent implements OnChanges, OnDestroy {
  @Input() entityType: 'lead' | 'opportunity' = 'opportunity';
  @Input({ required: true }) entityId!: string;
  @Input() entityName = '';
  @Output() close = new EventEmitter<void>();
  @Output() statusChanged = new EventEmitter<string>();

  @ViewChild('messagesContainer') messagesContainer?: ElementRef<HTMLDivElement>;

  discussions = signal<any[]>([]);
  selectedDiscussion = signal<any | null>(null);
  messages = signal<any[]>([]);
  showNewForm = signal(false);
  creating = signal(false);
  sending = signal(false);
  error = signal('');

  newTitle = '';
  newInitialMessage = '';
  draft = '';

  private wsSub: Subscription | null = null;
  private lastMsgCount = 0;

  constructor(private api: ApiService, public auth: AuthService, private socket: DiscussionSocketService) {}

  ngOnChanges(changes: SimpleChanges): void {
    if ((changes['entityId'] || changes['entityType']) && this.entityId) {
      this.stopSocket();
      this.selectedDiscussion.set(null);
      this.messages.set([]);
      this.lastMsgCount = 0;
      void this.refreshAll(true);
      this.socket.connect();
      this.wsSub = this.socket.events$.subscribe(event => {
        if (event.type === 'DISCUSSION_CREATED' || event.type === 'MESSAGE_CREATED') {
          void this.refreshAll(false);
        }
      });
    }
  }

  ngOnDestroy(): void {
    this.stopSocket();
  }

  @HostListener('document:keydown.escape')
  onEscape(): void {
    this.close.emit();
  }

  toggleNewForm(): void {
    this.showNewForm.set(!this.showNewForm());
    this.error.set('');
  }

  isMine(msg: any): boolean {
    const me = this.auth.user()?.username;
    return !!me && msg?.authorUsername === me;
  }

  onKeyDown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      void this.send();
    }
  }

  async refreshAll(autoSelectFirst: boolean): Promise<void> {
    try {
      const list = await this.api.listDiscussions(this.entityType, this.entityId);
      this.discussions.set(list);

      const current = this.selectedDiscussion();
      if (current) {
        const updated = list.find(d => d.id === current.id);
        if (updated) {
          this.selectedDiscussion.set(updated);
          await this.loadMessages(updated.id, true);
        }
      } else if (autoSelectFirst && list.length > 0) {
        await this.selectDiscussion(list[0]);
      }
      this.statusChanged.emit(this.entityId);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst diskuze.');
    }
  }

  async selectDiscussion(disc: any): Promise<void> {
    this.selectedDiscussion.set(disc);
    this.lastMsgCount = 0;
    this.error.set('');
    await this.loadMessages(disc.id, true);
    this.discussions.set(this.discussions().map(d =>
      d.id === disc.id ? { ...d, unreadCount: 0, hasUnread: false } : d
    ));
    this.statusChanged.emit(this.entityId);
  }

  async createThread(): Promise<void> {
    const title = this.newTitle.trim();
    if (!title) return;
    this.creating.set(true);
    this.error.set('');
    try {
      const created = await this.api.createDiscussion(this.entityType, this.entityId, title, this.newInitialMessage);
      this.newTitle = '';
      this.newInitialMessage = '';
      this.showNewForm.set(false);
      await this.refreshAll(false);
      await this.selectDiscussion(created);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Vytvoření diskuze selhalo.');
    } finally {
      this.creating.set(false);
    }
  }

  async loadMessages(discussionId: string, markRead: boolean): Promise<void> {
    try {
      const list = await this.api.getDiscussionMessages(discussionId, markRead);
      const changed = list.length !== this.lastMsgCount;
      this.messages.set(list);
      if (changed) {
        this.lastMsgCount = list.length;
        setTimeout(() => this.scrollToBottom(), 30);
      }
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Nepodařilo se načíst zprávy diskuze.');
    }
  }

  async send(): Promise<void> {
    const disc = this.selectedDiscussion();
    const text = this.draft.trim();
    if (!disc || !text) return;
    this.sending.set(true);
    this.error.set('');
    try {
      await this.api.postDiscussionMessage(disc.id, text);
      this.draft = '';
      await this.refreshAll(false);
      setTimeout(() => this.scrollToBottom(), 30);
    } catch (e: any) {
      this.error.set(e?.error?.error ?? 'Odeslání zprávy selhalo.');
    } finally {
      this.sending.set(false);
    }
  }

  private scrollToBottom(): void {
    const el = this.messagesContainer?.nativeElement;
    if (el) el.scrollTop = el.scrollHeight;
  }

  private stopSocket(): void {
    if (this.wsSub) {
      this.wsSub.unsubscribe();
      this.wsSub = null;
      this.socket.disconnect();
    }
  }
}
