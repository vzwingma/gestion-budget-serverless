import { E2E_ENV } from './env';

const GOOGLE_TOKEN_ENDPOINT = 'https://oauth2.googleapis.com/token';

/**
 * Obtient un id_token Google du compte de test :
 * - E2E_ID_TOKEN s'il est fourni (développement local),
 * - sinon échange du refresh token (CI).
 * Ne journalise jamais les jetons.
 */
export async function obtenirIdToken(): Promise<string> {
    if (E2E_ENV.idToken) {
        return E2E_ENV.idToken;
    }
    const manquants = [
        ['E2E_GOOGLE_REFRESH_TOKEN', E2E_ENV.googleRefreshToken],
        ['E2E_OIDC_CLIENT_ID', E2E_ENV.oidcClientId],
        ['E2E_OIDC_CLIENT_SECRET', E2E_ENV.oidcClientSecret],
    ].filter(([, valeur]) => !valeur).map(([nom]) => nom);
    if (manquants.length > 0) {
        throw new Error(`Authentification e2e impossible : variable(s) manquante(s) ${manquants.join(', ')}`);
    }
    const reponse = await fetch(GOOGLE_TOKEN_ENDPOINT, {
        method: 'POST',
        headers: { 'Content-Type': 'application/x-www-form-urlencoded' },
        body: new URLSearchParams({
            grant_type: 'refresh_token',
            refresh_token: E2E_ENV.googleRefreshToken,
            client_id: E2E_ENV.oidcClientId,
            client_secret: E2E_ENV.oidcClientSecret,
        }),
    });
    if (!reponse.ok) {
        const detail = await reponse.text();
        throw new Error(`Échange du refresh token refusé par Google (HTTP ${reponse.status}) : ${detail}. `
            + 'Refresh token expiré ou révoqué ? Voir la procédure de renouvellement (e2e-api/README.md).');
    }
    const tokens = await reponse.json() as { id_token?: string };
    if (!tokens.id_token) {
        throw new Error("Réponse Google sans id_token : vérifier le scope 'openid' du consentement initial");
    }
    return tokens.id_token;
}
