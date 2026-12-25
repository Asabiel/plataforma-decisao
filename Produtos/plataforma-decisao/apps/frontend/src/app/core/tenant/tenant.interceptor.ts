import { HttpInterceptorFn } from '@angular/common/http';
import { inject } from '@angular/core';
import { TenantContextService } from './tenant-context.service';

export const TENANT_HEADER = 'X-Tenant-Id';

export const tenantInterceptor: HttpInterceptorFn = (req, next) => {
  if (!req.url.includes('/api/v1/') || req.headers.has(TENANT_HEADER)) {
    return next(req);
  }
  const tenantId = inject(TenantContextService).activeTenantId();
  return next(
    req.clone({
      setHeaders: {
        [TENANT_HEADER]: tenantId || 'default',
      },
    }),
  );
};
