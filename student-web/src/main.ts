import { provideHttpClient } from '@angular/common/http';
import { bootstrapApplication } from '@angular/platform-browser';
import { provideRouter } from '@angular/router';
import { AppComponent } from './app/app.component';
import { authGuard } from './app/auth.guard';
import { DashboardComponent } from './app/dashboard.component';
import { CvComponent } from './app/cv.component';
import { LoginComponent } from './app/login.component';

bootstrapApplication(AppComponent, { providers: [provideHttpClient(), provideRouter([
  { path: 'login', component: LoginComponent },
  { path: 'cv', component: CvComponent, canActivate: [authGuard] },
  { path: 'cv/preview', component: CvComponent, canActivate: [authGuard] },
  { path: 'dashboard', component: DashboardComponent, canActivate: [authGuard] },
  { path: '', pathMatch: 'full', redirectTo: 'dashboard' },
  { path: '**', redirectTo: 'dashboard' }
])] }).catch((error: unknown) => console.error(error));
