import { randomUUID } from 'node:crypto';
import { expect, test } from '../support/fixtures';
import { type Budget, budgetDuMois, compteE2E } from '../support/donnees';
import { PREFIXE_DONNEES_E2E } from '../support/env';

interface SsCategorie { id: string; libelle: string; type?: string }
interface Categorie { id: string; libelle: string; listeSSCategories?: SsCategorie[] }

/**
 * Scénario 3 (AP 009) : création → modification → suppression d'une opération sur le budget
 * du mois courant du compte de test. Données préfixées `[E2E-API] <run id>` ; résidu toléré en cas d'échec (D3).
 */
test.describe('Opération : cycle de vie complet', () => {

    test('créer, modifier puis supprimer une opération', async ({ api }) => {
        const compte = await compteE2E(api);
        const budget = await budgetDuMois(api, compte.id, new Date());
        const categories = await (await api.get('parametres/v2/categories')).json() as Categorie[];
        const categorie = categories.find((c) => (c.listeSSCategories ?? []).length > 0);
        expect(categorie, 'au moins une catégorie avec sous-catégorie').toBeDefined();
        const ssCategorie = (categorie as Categorie).listeSSCategories![0];

        const libelle = `${PREFIXE_DONNEES_E2E} opération`;
        const maintenant = new Date().toISOString();
        const operation = {
            id: randomUUID(),
            libelle,
            valeur: -12.34,
            etat: 'PREVUE',
            typeOperation: 'DEPENSE',
            mensualite: { periode: 'PONCTUELLE' },
            categorie: { id: categorie!.id, libelle: categorie!.libelle },
            ssCategorie: { id: ssCategorie.id, libelle: ssCategorie.libelle, type: ssCategorie.type ?? 'ESSENTIEL' },
            autresInfos: { dateMaj: maintenant, dateOperation: null },
            statuts: [],
        };

        const creation = await api.post(`budgets/v2/${encodeURIComponent(budget.id)}/operations`, { data: operation });
        expect(creation.status(), await creation.text()).toBe(200);
        // L'identifiant client est écrasé par le backend : retrouver l'opération par son libellé
        const creee = (await creation.json() as Budget).listeOperations.find((o) => o.libelle === libelle);
        expect(creee, 'opération créée présente dans le budget retourné').toBeDefined();
        const idOperation = creee!.id;
        const urlOperation = `budgets/v2/${encodeURIComponent(budget.id)}/operations/${encodeURIComponent(idOperation)}`;

        await test.step('modification du libellé', async () => {
            const libelleModifie = `${libelle} modifiée`;
            const maj = await api.post(urlOperation, { data: { ...operation, ...creee, libelle: libelleModifie } });
            expect(maj.status(), await maj.text()).toBe(200);
            const modifiee = (await maj.json() as Budget).listeOperations.find((o) => o.id === idOperation);
            expect(modifiee?.libelle).toBe(libelleModifie);
        });

        await test.step('suppression', async () => {
            const suppression = await api.delete(urlOperation);
            expect(suppression.status(), await suppression.text()).toBe(200);
            const apres = await budgetDuMois(api, compte.id, new Date());
            expect(apres.listeOperations.some((o) => o.id === idOperation)).toBe(false);
        });
    });
});
