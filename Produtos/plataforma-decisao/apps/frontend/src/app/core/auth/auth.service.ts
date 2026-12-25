import { HttpClient } from '@angular/common/http';
import { Injectable, computed, inject, signal } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import { ActorPrincipal, AuthConfigResponse, PlatformRole } from './auth.model';

const TOKEN_STORAGE_KEY = 'pd_access_token';
const LOCAL_ACTOR_KEY = 'pd_local_actor_id';

@Injectable({ providedIn: 'root' })
export class AuthService {
  private readonly http = inject(HttpClient);

  readonly securityEnabled = signal(false);
  readonly issuerUri = signal<string | null>(null);
  readonly clientId = signal<string | null>(null);
  readonly principal = signal<ActorPrincipal | null>(null);
  readonly initialized = signal(false);

  readonly isAuthenticated = computed(() => !this.securityEnabled() || this.principal() !== null);
  readonly actorId = computed(() => this.principal()?.actorId ?? 'portal-analyst');
  readonly roles = computed<readonly PlatformRole[]>(() => this.principal()?.roles ?? []);

  async initialize(): Promise<void> {
    if (this.initialized()) {
      return;
    }
    try {
      const config = await firstValueFrom(this.http.get<AuthConfigResponse>('/api/v1/auth/config'));
      this.securityEnabled.set(config.securityEnabled);
      this.issuerUri.set(config.issuerUri);
      this.clientId.set(config.clientId);
      if (!config.securityEnabled || this.getAccessToken()) {
        await this.refreshPrincipal();
      }
    } catch {
      this.securityEnabled.set(false);
    } finally {
      this.initialized.set(true);
    }
  }

  async refreshPrincipal(): Promise<ActorPrincipal | null> {
    try {
      const actor = await firstValueFrom(this.http.get<ActorPrincipal>('/api/v1/auth/me'));
      this.principal.set(actor);
      return actor;
    } catch {
      this.principal.set(null);
      return null;
    }
  }

  hasRole(required: PlatformRole): boolean {
    const current = this.roles();
    return current.includes('ADMIN') || current.includes(required);
  }

  hasAnyRole(required: readonly PlatformRole[]): boolean {
    return required.some((role) => this.hasRole(role));
  }

  getAccessToken(): string | null {
    try {
      return globalThis.sessionStorage?.getItem(TOKEN_STORAGE_KEY) ?? null;
    } catch {
      return null;
    }
  }

  setAccessToken(token: string | null): void {
    try {
      if (token) {
        globalThis.sessionStorage?.setItem(TOKEN_STORAGE_KEY, token);
      } else {
        globalThis.sessionStorage?.removeItem(TOKEN_STORAGE_KEY);
      }
    } catch {
      // sessionStorage pode estar indisponível em ambientes restritos
    }
  }

  getLocalActorHeader(): string | null {
    if (this.securityEnabled()) {
      return null;
    }
    try {
      return globalThis.localStorage?.getItem(LOCAL_ACTOR_KEY) ?? null;
    } catch {
      return null;
    }
  }

  setLocalActorHeader(actorId: string | null): void {
    try {
      if (actorId && actorId.trim().length > 0) {
        globalThis.localStorage?.setItem(LOCAL_ACTOR_KEY, actorId.trim());
      } else {
        globalThis.localStorage?.removeItem(LOCAL_ACTOR_KEY);
      }
    } catch {
      // localStorage indisponível
    }
  }
}
