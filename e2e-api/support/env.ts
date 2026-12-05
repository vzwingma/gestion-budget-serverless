/**
 * Configuration des tests d'API (AP 009), lue depuis les variables d'environnement.
 * En CI : environnement GitHub `QUA` (secrets + variables). En local : export manuel.
 */
export const E2E_ENV = {
    /** URL de base de l'API Gateway QUA (préfixe commun des 4 services, ex. https://<api>/QUA) */
    apiUrl: (process.env.E2E_API_URL || 'http://localhost:3021').replace(/\/$/, ''),
    /** Clé API Gateway (en-tête X-Api-Key) */
    apiKey: process.env.E2E_API_KEY || '',
    oidcClientId: process.env.E2E_OIDC_CLIENT_ID || '',
    oidcClientSecret: process.env.E2E_OIDC_CLIENT_SECRET || '',
    /** Refresh token Google du compte de test dédié (secret) */
    googleRefreshToken: process.env.E2E_GOOGLE_REFRESH_TOKEN || '',
    /** id_token fourni directement (développement local) : court-circuite l'échange du refresh token */
    idToken: process.env.E2E_ID_TOKEN || '',
    /** Audience attendue par le backend (client OAuth `<OIDC_JWT_ID_APPUSERCONTENT>.apps.googleusercontent.com`) ; vide = non vérifiée */
    audienceAttendue: process.env.E2E_AUDIENCE_ATTENDUE || '',
    /** Libellé du compte bancaire dédié aux tests */
    compteLibelle: process.env.E2E_COMPTE_LIBELLE || 'Compte E2E',
    /** Version attendue des 4 services (CI : version QUA calculée par le build) ; vide = non vérifiée */
    versionAttendue: process.env.E2E_VERSION_ATTENDUE || '',
    runId: process.env.GITHUB_RUN_ID || `local-${Date.now()}`,
};

/** Préfixe des données créées par la suite : repérables et nettoyables en QUA */
export const PREFIXE_DONNEES_E2E = `[E2E-API] ${E2E_ENV.runId}`;

/** Les 4 microservices exposés par l'API Gateway */
export const SERVICES = ['parametres', 'utilisateurs', 'comptes', 'budgets'] as const;
