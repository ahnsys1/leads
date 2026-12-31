import { Injectable, OnDestroy } from '@angular/core';
import { Subject } from 'rxjs';
import { API_BASE, AuthService } from './auth.service';

export interface DiscussionEvent {
  type: 'DISCUSSION_CREATED' | 'MESSAGE_CREATED' | 'DISCUSSION_READ';
  discussionId: string | null;
  leadId: string | null;
  opportunityId: string | null;
  authorUsername: string | null;
}

@Injectable({ providedIn: 'root' })
export class DiscussionSocketService implements OnDestroy {
  private readonly subject = new Subject<DiscussionEvent>();
  readonly events$ = this.subject.asObservable();

  private socket: WebSocket | null = null;
  private reconnectTimer: ReturnType<typeof setTimeout> | null = null;
  private refCount = 0;
  private intentionallyClosed = false;

  constructor(private auth: AuthService) {}

  connect(): void {
    this.refCount++;
    this.intentionallyClosed = false;
    if (this.socket && (this.socket.readyState === WebSocket.OPEN || this.socket.readyState === WebSocket.CONNECTING)) {
      return;
    }
    this.openSocket();
  }

  disconnect(): void {
    this.refCount = Math.max(0, this.refCount - 1);
    if (this.refCount > 0) return;
    this.intentionallyClosed = true;
    this.clearReconnect();
    if (this.socket) {
      this.socket.close();
      this.socket = null;
    }
  }

  ngOnDestroy(): void {
    this.intentionallyClosed = true;
    this.clearReconnect();
    if (this.socket) {
      this.socket.close();
      this.socket = null;
    }
  }

  private openSocket(): void {
    const token = this.auth.getToken();
    if (!token) return;

    const wsBase = API_BASE.replace(/^http/, 'ws').replace(/\/api$/, '');
    const url = `${wsBase}/ws/discussions?token=${encodeURIComponent(token)}`;
    const ws = new WebSocket(url);
    this.socket = ws;

    ws.onmessage = (msg: MessageEvent) => {
      try {
        const event = JSON.parse(String(msg.data)) as DiscussionEvent;
        this.subject.next(event);
      } catch {
        // Ignore malformed frame
      }
    };

    ws.onclose = () => {
      this.socket = null;
      if (!this.intentionallyClosed && this.refCount > 0) {
        this.clearReconnect();
        this.reconnectTimer = setTimeout(() => this.openSocket(), 2000);
      }
    };

    ws.onerror = () => {
      ws.close();
    };
  }

  private clearReconnect(): void {
    if (this.reconnectTimer) {
      clearTimeout(this.reconnectTimer);
      this.reconnectTimer = null;
    }
  }
}
