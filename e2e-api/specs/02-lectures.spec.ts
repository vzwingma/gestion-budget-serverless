import { expect, test } from '../support/fixtures';
import { budgetDuMois, compteE2E } from '../support/donnees';

/**
 * Scénario 2 (AP 009) : lectures authentifiées du compte de test
 * (utilisateur, paramétrages, comptes, budget du mois courant, soldes, intervalles, libellés).
 */
test.describe('Lectures du compte de test', () => {

    test('utilisateur : préférences et dernière connexion', async ({ api }) => {
        const preferences = await api.get('utilisateurs/v2/preferences');
        expect(preferences.status(), await preferences.text()).toBe(200);
        const droits = (await preferences.json() as { droits?: Record<string, boolean> }).droits ?? {};
        expect(droits.DROIT_CREATE_OPERATION, 'droit DROIT_CREATE_OPERATION requis (prérequis P2)').toBe(true);
        expect(droits.DROIT_CLOTURE_BUDGET, 'droit DROIT_CLOTURE_BUDGET requis (prérequis P2)').toBe(true);

        const derniereConnexion = await api.get('utilisateurs/v2/lastaccessdate');
        expect(derniereConnexion.status(), await derniereConnexion.text()).toBe(200);
    });

    test('paramétrages : catégories non vides', async ({ api }) => {
        const reponse = await api.get('parametres/v2/categories');
        expect(reponse.status(), await reponse.text()).toBe(200);
        const categories = await reponse.json() as unknown[];
        expect(categories.length).toBeGreaterThan(0);
    });

    test('budget du mois courant, soldes, intervalles et libellés', async ({ api }) => {
        const compte = await compteE2E(api);
        const maintenant = new Date();

        const budget = await budgetDuMois(api, compte.id, maintenant);
        expect(budget.idCompteBancaire).toBe(compte.id);
        expect(budget.actif, 'le budget du mois courant du compte de test doit être ouvert').toBe(true);

        const soldes = await api.get('budgets/v2/soldes', {
            params: { idCompte: compte.id, annee: maintenant.getFullYear(), mois: maintenant.getMonth() + 1 },
        });
        expect(soldes.status(), await soldes.text()).toBe(200);

        const intervalles = await api.get('budgets/v2/intervalles', { params: { idCompte: compte.id } });
        expect(intervalles.status(), await intervalles.text()).toBe(200);

        const libelles = await api.get(`budgets/v2/compte/${encodeURIComponent(compte.id)}/operations/libelles`);
        expect(libelles.status(), await libelles.text()).toBe(200);
    });
});
