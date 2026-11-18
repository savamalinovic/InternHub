import { HttpErrorResponse } from '@angular/common/http';
import { inject } from '@angular/core';
import { CanActivateFn, Router } from '@angular/router';
import { catchError, map, of } from 'rxjs';
import { AuthService } from './auth.service';

export const authGuard: CanActivateFn = () => {
  const auth = inject(AuthService);
  const router = inject(Router);
  return auth.restore().pipe(
    map(user => {
      if (user.role === 'STUDENT') return true;
      auth.clear();
      return router.createUrlTree(['/login']);
    }),
    catchError((error: HttpErrorResponse) => {
      auth.clear();
      return of(router.createUrlTree(['/login'], {
        queryParams: error.status === 401 ? {} : { unavailable: '1' }
      }));
    })
  );
};
