import { DatePipe, DecimalPipe } from '@angular/common';
import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { Observable, forkJoin, switchMap } from 'rxjs';
import { Account, Api, Notification } from './api';

@Component({
  selector: 'app-root',
  imports: [FormsModule, DatePipe, DecimalPipe],
  templateUrl: './app.html',
})
export class App {
  protected readonly api = inject(Api);
  protected readonly accounts = signal<Account[]>([]);
  protected readonly notifications = signal<Notification[]>([]);
  protected readonly busy = signal(false);
  protected readonly message = signal('');
  protected readonly error = signal('');

  protected email = '';
  protected password = '';
  protected currency = 'MAD';
  protected from = '';
  protected to = '';
  protected amount = '';

  /** One key per transfer. It changes only when the form does, so trying again after an error is safe. */
  private transferKey = crypto.randomUUID();

  protected login(): void {
    this.run(this.api.login(this.email, this.password), '', () => {
      this.password = '';
      this.refresh();
    });
  }

  protected register(): void {
    const steps = this.api
      .register(this.email, this.password)
      .pipe(switchMap(() => this.api.login(this.email, this.password)));
    this.run(steps, '', () => {
      this.password = '';
      this.refresh();
    });
  }

  protected logout(): void {
    this.api.token.set('');
    this.accounts.set([]);
    this.notifications.set([]);
    this.message.set('');
    this.error.set('');
    this.from = this.to = this.amount = '';
    this.formChanged();
  }

  protected openAccount(): void {
    this.run(this.api.openAccount(this.currency), 'Account opened.', () => this.refresh());
  }

  protected formChanged(): void {
    this.transferKey = crypto.randomUUID();
  }

  protected send(): void {
    this.run(this.api.send(this.transferKey, this.from, this.to.trim(), this.amount), 'Money sent.', () => {
      this.amount = '';
      this.formChanged();
      this.refresh();
      // The notification comes through Kafka, a moment after the transfer.
      setTimeout(() => this.refresh(), 2000);
    });
  }

  protected deposit(): void {
    this.run(this.api.deposit(this.to.trim(), this.amount), 'Money added.', () => {
      this.amount = '';
      this.refresh();
    });
  }

  protected refresh(): void {
    if (!this.api.token()) return;
    forkJoin([this.api.accounts(), this.api.notifications()]).subscribe({
      next: ([accounts, notifications]) => {
        this.accounts.set(accounts);
        this.notifications.set(notifications);
        this.from ||= accounts[0]?.id ?? '';
      },
      error: (error) => this.show(error),
    });
  }

  private run(action: Observable<unknown>, success: string, done: () => void): void {
    this.busy.set(true);
    this.message.set('');
    this.error.set('');
    action.subscribe({
      next: () => {
        this.busy.set(false);
        this.message.set(success);
        done();
      },
      error: (error) => {
        this.busy.set(false);
        this.show(error);
      },
    });
  }

  private show(error: HttpErrorResponse): void {
    if (error.status === 401 && this.api.token()) {
      this.logout();
      this.error.set('Your session has ended, please log in again.');
      return;
    }
    this.error.set(error.error?.detail ?? 'The server is not answering. You can safely try again.');
  }
}
