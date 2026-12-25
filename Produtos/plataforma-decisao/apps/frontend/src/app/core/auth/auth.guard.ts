import { inject } from '@angular/core';
import { CanActivateFn } from '@angular/router';
import { AuthService } from './auth.service';
import { PlatformRole } from './auth.model';

export const authGuard: CanActivateFn = async () => {
  const auth = inject(AuthService);
  await auth.initialize();
  return auth.isAuthenticated();
};

export function roleGuard(required: readonly PlatformRole[]): CanActivateFn {
  return async () => {
    const auth = inject(AuthService);
    await auth.initialize();
    if (!auth.securityEnabled()) {
      return true;
    }
    return auth.hasAnyRole(required);
  };
}
