import { HttpErrorResponse } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';
import { AbstractControl, FormBuilder, ReactiveFormsModule, ValidationErrors, Validators } from '@angular/forms';
import { ActivatedRoute, Router } from '@angular/router';
import { finalize } from 'rxjs';
import { AuthService } from './auth.service';

function passwordBytes(control: AbstractControl<string>): ValidationErrors | null {
  return new TextEncoder().encode(control.value).length > 72 ? { passwordBytes: true } : null;
}

@Component({
  selector: 'app-login',
  standalone: true,
  imports: [ReactiveFormsModule],
  template: `
    <section class="login-layout">
      <div class="intro">
        <p class="eyebrow"><span></span> STUDENT PORTAL</p>
        <h1>Your next chapter<br>starts <em>here.</em></h1>
        <p>Sign in to access your student workspace on InternHub.</p>
      </div>
      <div class="panel">
        <p class="section-label">WELCOME BACK</p>
        <h2>Sign in</h2>
        <p class="panel-copy">Enter your student account details to continue.</p>
        @if (message()) { <p class="alert" role="alert">{{ message() }}</p> }
        <form [formGroup]="form" (ngSubmit)="submit()" novalidate>
          <label for="username">Username</label>
          <input id="username" formControlName="username" autocomplete="username" maxlength="100" [attr.aria-invalid]="invalid('username')">
          @if (invalid('username')) { <p class="field-error">Enter your username (up to 100 characters).</p> }
          <label for="password">Password</label>
          <input id="password" type="password" formControlName="password" autocomplete="current-password" maxlength="128" [attr.aria-invalid]="invalid('password')">
          <p class="field-help">Passwords must be no more than 72 UTF-8 bytes.</p>
          @if (invalid('password')) { <p class="field-error">Enter a password of up to 128 characters and 72 UTF-8 bytes.</p> }
          <button type="submit" [disabled]="pending()">{{ pending() ? 'Signing in…' : 'Sign in' }} <span aria-hidden="true">↗</span></button>
        </form>
      </div>
    </section>
  `
})
export class LoginComponent {
  private readonly fb = inject(FormBuilder).nonNullable;
  private readonly auth = inject(AuthService);
  private readonly router = inject(Router);
  private readonly route = inject(ActivatedRoute);
  readonly pending = signal(false);
  readonly message = signal(this.route.snapshot.queryParamMap.has('expired')
    ? 'Your session has expired. Please sign in again.'
    : this.route.snapshot.queryParamMap.has('unavailable') ? 'The service is unavailable. Please try again.' : '');
  readonly form = this.fb.group({
    username: ['', [Validators.required, Validators.maxLength(100)]],
    password: ['', [Validators.required, Validators.maxLength(128), passwordBytes]]
  });

  invalid(field: 'username' | 'password'): boolean {
    const control = this.form.controls[field];
    return control.invalid && (control.touched || control.dirty);
  }

  submit(): void {
    if (this.pending()) return;
    if (this.form.invalid) {
      this.form.markAllAsTouched();
      return;
    }
    this.message.set('');
    this.pending.set(true);
    const { username, password } = this.form.getRawValue();
    this.auth.login(username, password).pipe(finalize(() => this.pending.set(false))).subscribe({
      next: () => {
        this.form.controls.password.reset();
        void this.router.navigateByUrl('/dashboard');
      },
      error: (error: HttpErrorResponse) => {
        this.auth.clear();
        this.message.set(error.status === 401
          ? 'Unable to sign in with those credentials.'
          : error.status === 400 ? 'Check your account details and try again.'
            : 'The service is unavailable. Please try again.');
      }
    });
  }
}
