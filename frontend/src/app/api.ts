import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, tap } from 'rxjs';

export interface Account {
  id: string;
  currency: string;
  balance: number;
}

export interface Notification {
  transferId: string;
  message: string;
  createdAt: string;
}

@Injectable({ providedIn: 'root' })
export class Api {
  private readonly http = inject(HttpClient);
  /** Kept in memory only: reloading the page logs the user out. */
  readonly token = signal('');

  register(email: string, password: string): Observable<unknown> {
    return this.http.post('/api/auth/register', { email, password });
  }

  login(email: string, password: string): Observable<{ accessToken: string }> {
    return this.http
      .post<{ accessToken: string }>('/api/auth/login', { email, password })
      .pipe(tap((answer) => this.token.set(answer.accessToken)));
  }

  isAdmin(): boolean {
    const payload = this.token().split('.')[1];
    if (!payload) return false;
    return JSON.parse(atob(payload.replace(/-/g, '+').replace(/_/g, '/'))).roles?.includes('ADMIN') ?? false;
  }

  accounts(): Observable<Account[]> {
    return this.http.get<Account[]>('/api/accounts', { headers: this.headers() });
  }

  openAccount(currency: string): Observable<Account> {
    return this.http.post<Account>('/api/accounts', { currency }, { headers: this.headers() });
  }

  notifications(): Observable<Notification[]> {
    return this.http.get<Notification[]>('/api/notifications', { headers: this.headers() });
  }

  send(key: string, fromAccountId: string, toAccountId: string, amount: string): Observable<unknown> {
    const headers = this.headers().set('Idempotency-Key', key);
    return this.http.post('/api/transfers', { fromAccountId, toAccountId, amount }, { headers });
  }

  deposit(accountId: string, amount: string): Observable<Account> {
    const path = `/api/admin/accounts/${encodeURIComponent(accountId)}/deposits`;
    return this.http.post<Account>(path, { amount }, { headers: this.headers() });
  }

  private headers(): HttpHeaders {
    return new HttpHeaders({ Authorization: `Bearer ${this.token()}` });
  }
}
