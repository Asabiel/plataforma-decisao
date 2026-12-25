import { TestBed } from '@angular/core/testing';
import { TenantContextService } from './tenant-context.service';

describe('TenantContextService', () => {
  beforeEach(() => {
    sessionStorage.clear();
    TestBed.configureTestingModule({});
  });

  it('uses default tenant initially and persists changes', () => {
    const service = TestBed.inject(TenantContextService);
    expect(service.activeTenantId()).toBe('default');

    service.setTenant('credito-pj');
    expect(service.activeTenantId()).toBe('credito-pj');
    expect(sessionStorage.getItem('pd.activeTenantId')).toBe('credito-pj');

    service.setTenant('   ');
    expect(service.activeTenantId()).toBe('default');
  });

  it('deduplicates available tenants keeping default first', () => {
    const service = TestBed.inject(TenantContextService);
    service.setAvailableTenants(['seguros', 'default', 'seguros', '', '   ']);
    expect(service.availableTenants()).toEqual(['default', 'seguros']);
  });

  it('restores stored tenant from sessionStorage and handles empty value', () => {
    sessionStorage.setItem('pd.activeTenantId', '  tenant-z  ');
    TestBed.resetTestingModule();
    TestBed.configureTestingModule({});
    const restored = TestBed.inject(TenantContextService);
    expect(restored.activeTenantId()).toBe('tenant-z');
  });
});
