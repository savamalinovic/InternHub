import { HttpClient, HttpHeaders } from '@angular/common/http';
import { Injectable, inject, signal } from '@angular/core';
import { Observable, switchMap, tap } from 'rxjs';

export interface StudentUser {
  id: number;
  username: string;
  role: string;
}

interface CsrfToken {
  token: string;
  headerName: string;
}

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);
  readonly user = signal<StudentUser | null>(null);

  restore(): Observable<StudentUser> {
    return this.http.get<StudentUser>('/api/auth/me').pipe(tap(user => this.user.set(user)));
  }

  login(username: string, password: string): Observable<StudentUser> {
    return this.withCsrf(headers => this.http.post<StudentUser>('/api/auth/login',
      { username, password, role: 'STUDENT' }, { headers })).pipe(tap(user => this.user.set(user)));
  }

  logout(): Observable<void> {
    return this.withCsrf(headers => this.http.post<void>('/api/auth/logout', {}, { headers }))
      .pipe(tap(() => this.clear()));
  }

  clear(): void {
    this.user.set(null);
  }

  private withCsrf<T>(request: (headers: HttpHeaders) => Observable<T>): Observable<T> {
    return this.http.get<CsrfToken>('/api/auth/csrf').pipe(
      switchMap(csrf => request(new HttpHeaders().set(csrf.headerName, csrf.token)))
    );
  }
}
