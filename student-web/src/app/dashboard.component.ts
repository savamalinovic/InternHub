import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { Router, RouterLink } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService } from './auth.service';

@Component({
  selector: 'app-dashboard',
  standalone: true,
  imports: [RouterLink],
  template: `
    <section class="workspace">
      <div class="workspace-heading">
        <div><p class="eyebrow"><span></span> STUDENT PORTAL</p><h1>Welcome, <em>{{ auth.user()?.username }}.</em></h1><p>Your student workspace on InternHub.</p></div>
        <button class="secondary" type="button" (click)="logout()" [disabled]="pending()">{{ pending() ? 'Signing out…' : 'Sign out' }}</button>
      </div>
      @if (error()) { <p class="alert" role="alert">{{ error() }}</p> }
      <p><a routerLink="/cv">Edit your CV</a> · <a routerLink="/cv/preview">Preview saved CV</a></p>
      <div class="dashboard-actions"><a routerLink="/internships"><strong>Find an internship</strong><span>Search available practices by title, company and technology.</span></a><a routerLink="/recommendations"><strong>AI recommendations</strong><span>Explore up to five opportunities matched to your saved CV.</span></a><a routerLink="/applications"><strong>My applications</strong><span>Follow pending, accepted and rejected applications.</span></a><a routerLink="/practices"><strong>My practices</strong><span>Keep a weekly diary and review company and faculty feedback.</span></a></div>
      <div class="workspace-card">
        <p class="section-label">YOUR ACCOUNT</p>
        <h2>{{ message() || 'Student workspace' }}</h2>
        <dl><div><dt>Username</dt><dd>{{ auth.user()?.username }}</dd></div><div><dt>Role</dt><dd>{{ auth.user()?.role }}</dd></div></dl>
      </div>
    </section>
  `
})
export class DashboardComponent {
  readonly auth = inject(AuthService);
  private readonly http = inject(HttpClient);
  private readonly router = inject(Router);
  readonly message = signal('');
  readonly error = signal('');
  readonly pending = signal(false);

  constructor() {
    this.http.get<{ message: string }>('/api/student/dashboard').subscribe({
      next: response => this.message.set(response.message),
      error: (error: HttpErrorResponse) => this.handleError(error)
    });
  }

  logout(): void {
    if (this.pending()) return;
    this.error.set('');
    this.pending.set(true);
    this.auth.logout().pipe(finalize(() => this.pending.set(false))).subscribe({
      next: () => void this.router.navigateByUrl('/login'),
      error: (error: HttpErrorResponse) => this.handleError(error)
    });
  }

  private handleError(error: HttpErrorResponse): void {
    if (error.status === 401) {
      this.auth.clear();
      this.message.set('');
      void this.router.navigate(['/login'], { queryParams: { expired: '1' } });
    } else {
      this.error.set('The service is unavailable. Please try again.');
    }
  }
}
