import { Injectable, inject, signal } from '@angular/core';
import { Socket, io } from 'socket.io-client';
import { environment } from '../../../environments/environment';
import { AuthService } from '../auth/auth.service';

export type ConnectionState = 'offline' | 'connecting' | 'online';

export interface OnlineUser {
  userId: string;
  name: string;
}

interface PresencePayload {
  onlineUsers: OnlineUser[];
}

interface GatewayError extends Error {
  data?: { code?: string };
}

const MAX_AUTH_RETRIES = 3;

/**
 * One Socket.IO connection per signed-in tab, opened by the shell and closed on logout.
 * The gateway verifies the same access token as the REST APIs. When the token expires the gateway
 * disconnects us; we refresh the token and reconnect.
 */
@Injectable({ providedIn: 'root' })
export class RealtimeService {
  private readonly auth = inject(AuthService);
  private socket: Socket | null = null;
  private refreshing = false;
  private authFailures = 0;

  readonly state = signal<ConnectionState>('offline');
  readonly onlineUsers = signal<OnlineUser[]>([]);

  connect(): void {
    if (this.socket) {
      return;
    }
    this.state.set('connecting');
    const options = {
      path: environment.realtimePath,
      transports: ['websocket'],
      reconnectionDelayMax: 10_000,
      // Called on every (re)connect, so a refreshed token is picked up automatically.
      auth: (callback: (data: object) => void) => callback({ token: this.auth.accessToken() ?? '' }),
    };
    const socket = environment.realtimeUrl ? io(environment.realtimeUrl, options) : io(options);

    socket.on('connect', () => {
      this.authFailures = 0;
      this.state.set('online');
    });
    socket.on('disconnect', (reason) => {
      this.state.set('offline');
      // The server closed the connection on purpose (token expired): it will not auto-reconnect.
      if (reason === 'io server disconnect') {
        this.reconnectWithFreshToken();
      }
    });
    socket.on('connect_error', (error: GatewayError) => {
      this.state.set('offline');
      const code = error.data?.code;
      if (code === 'INVALID_TOKEN' || code === 'AUTH_REQUIRED') {
        this.reconnectWithFreshToken();
      }
    });
    socket.on('session:ready', (payload: PresencePayload) => this.onlineUsers.set(payload.onlineUsers));
    socket.on('presence:update', (payload: PresencePayload) => this.onlineUsers.set(payload.onlineUsers));

    this.socket = socket;
  }

  disconnect(): void {
    if (this.socket) {
      this.socket.removeAllListeners();
      this.socket.disconnect();
      this.socket = null;
    }
    this.state.set('offline');
    this.onlineUsers.set([]);
  }

  /** Later features subscribe to their own events, e.g. on('job:progress', ...). */
  on<T>(event: string, handler: (payload: T) => void): () => void {
    this.socket?.on(event, handler);
    return () => this.socket?.off(event, handler);
  }

  private reconnectWithFreshToken(): void {
    if (this.refreshing || !this.socket) {
      return;
    }
    if (++this.authFailures > MAX_AUTH_RETRIES) {
      return; // stay offline instead of looping; REST calls keep working
    }
    this.refreshing = true;
    this.auth.refreshAccessToken().subscribe({
      next: () => {
        this.refreshing = false;
        this.socket?.connect();
      },
      error: () => {
        this.refreshing = false;
        this.auth.expireSession();
      },
    });
  }
}
