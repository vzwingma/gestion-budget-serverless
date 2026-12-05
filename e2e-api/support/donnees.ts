import { type APIRequestContext, expect } from '@playwright/test';
import { E2E_ENV } from './env';

export interface Compte { id: string; libelle: string; actif: boolean }
export interface Operation { id: string; libelle: string; valeur: number; etat: string }
export interface Budget { id: string; actif: boolean; idCompteBancaire: string; listeOperations: Operation[] }

/** Compte bancaire dédié aux tests (prérequis P2) */
export async function compteE2E(api: APIRequestContext): Promise<Compte> {
    const reponse = await api.get('comptes/v2/tous');
    expect(reponse.status(), await reponse.text()).toBe(200);
    const comptes = await reponse.json() as Compte[];
    const compte = comptes.find((c) => c.libelle === E2E_ENV.compteLibelle);
    expect(compte, `compte « ${E2E_ENV.compteLibelle} » absent : prérequis P2 du plan 009`).toBeDefined();
    return compte as Compte;
}

/** Budget du compte pour un mois donné (1-12) */
export async function budgetDuMois(api: APIRequestContext, idCompte: string, date: Date): Promise<Budget> {
    const reponse = await api.get('budgets/v2/query', {
        params: { idCompte, annee: date.getFullYear(), mois: date.getMonth() + 1 },
    });
    expect(reponse.status(), await reponse.text()).toBe(200);
    return await reponse.json() as Budget;
}
