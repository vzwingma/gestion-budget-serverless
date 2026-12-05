import fs from 'node:fs';
import { type APIRequestContext, expect, test as base } from '@playwright/test';
import { E2E_ENV } from './env';
import { FICHIER_JETON } from './global-setup';

/** En-têtes communs : clé API Gateway */
export function enTetesApiGateway(): Record<string, string> {
    return E2E_ENV.apiKey ? { 'X-Api-Key': E2E_ENV.apiKey } : {};
}

/**
 * Fixtures :
 * - `api` : contexte authentifié (Bearer id_token du compte de test + X-Api-Key) ;
 * - `apiAnonyme` : contexte sans jeton (clé API seule).
 */
export const test = base.extend<{ api: APIRequestContext; apiAnonyme: APIRequestContext }>({
    api: async ({ playwright }, use) => {
        const idToken = fs.readFileSync(FICHIER_JETON, 'utf-8');
        const contexte = await playwright.request.newContext({
            baseURL: E2E_ENV.apiUrl + '/',
            extraHTTPHeaders: { ...enTetesApiGateway(), Authorization: `Bearer ${idToken}` },
        });
        await use(contexte);
        await contexte.dispose();
    },
    apiAnonyme: async ({ playwright }, use) => {
        const contexte = await playwright.request.newContext({
            baseURL: E2E_ENV.apiUrl + '/',
            extraHTTPHeaders: enTetesApiGateway(),
        });
        await use(contexte);
        await contexte.dispose();
    },
});

export { expect };
