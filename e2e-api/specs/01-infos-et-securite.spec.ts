import { expect, test } from '../support/fixtures';
import { E2E_ENV, SERVICES } from '../support/env';

/**
 * Scénario 1 (AP 009) : disponibilité des 4 services (endpoint public `/_info`, version déployée)
 * et refus des appels non authentifiés.
 */
test.describe('Disponibilité et sécurité', () => {

    for (const service of SERVICES) {
        test(`/_info public du service ${service}`, async ({ apiAnonyme }) => {
            const reponse = await apiAnonyme.get(`${service}/v2/_info`);
            expect(reponse.status(), await reponse.text()).toBe(200);
            const info = await reponse.json() as { version?: string };
            expect(info.version).toBeTruthy();
            if (E2E_ENV.versionAttendue) {
                expect(info.version, 'la QUA doit exécuter la version qui vient d\'être déployée')
                    .toBe(E2E_ENV.versionAttendue);
            }
        });
    }

    test('appel sans jeton refusé (401)', async ({ apiAnonyme }) => {
        const reponse = await apiAnonyme.get('comptes/v2/tous');
        expect(reponse.status()).toBe(401);
    });

    test('appel avec un jeton invalide refusé (401)', async ({ apiAnonyme }) => {
        const reponse = await apiAnonyme.get('comptes/v2/tous', {
            headers: { Authorization: 'Bearer jeton.invalide.e2e' },
        });
        expect(reponse.status()).toBe(401);
    });
});
