import { HttpClient } from '@angular/common/http';
import { Component, inject, signal } from '@angular/core';

interface SystemStatus {
  application: string;
  status: string;
  database: string;
}

@Component({
  selector: 'app-root',
  standalone: true,
  templateUrl: './app.component.html'
})
export class AppComponent {
  private readonly http = inject(HttpClient);
  readonly status = signal<'checking' | 'available' | 'unavailable'>('checking');
  readonly system = signal<SystemStatus | null>(null);

  constructor() {
    this.http.get<SystemStatus>('/api/system/status').subscribe({
      next: (system) => {
        this.system.set(system);
        this.status.set(system.status === 'UP' && system.database === 'UP' ? 'available' : 'unavailable');
      },
      error: () => this.status.set('unavailable')
    });
  }
}
