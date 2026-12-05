/**
 * Diagnostic de l'id_token du compte de test, aligné sur les contrôles du backend
 * (quarkus-oidc : audience ; JwtRolesAugmentor : issuer Google, email présent et vérifié).
 * Un 401 du backend sur un jeton « valide » vient presque toujours d'un de ces points.
 * Ne journalise ni le jeton ni l'email.
 */
const ISSUERS_GOOGLE = ['accounts.google.com', 'https://accounts.google.com'];
const SUFFIXE_CLIENT_GOOGLE = '.apps.googleusercontent.com';

/** Client ID sans suffixe Google ni espaces (comparaison de l'audience du jeton) */
function normaliserClientId(valeur: string): string {
    const v = valeur.trim();
    return v.endsWith(SUFFIXE_CLIENT_GOOGLE) ? v.slice(0, -SUFFIXE_CLIENT_GOOGLE.length) : v;
}

function apercu(valeur: string | undefined): string {
    const v = normaliserClientId(valeur ?? '');
    return `${v.slice(0, 8)}… (${v.length} car.)`;
}

export function verifierJeton(idToken: string, audienceAttendue: string): void {
    const segments = idToken.split('.');
    if (segments.length !== 3) {
        throw new Error('id_token invalide : format JWT attendu');
    }
    const claims = JSON.parse(Buffer.from(segments[1], 'base64url').toString('utf-8')) as Record<string, unknown>;
    const anomalies: string[] = [];
    if (!ISSUERS_GOOGLE.includes(String(claims.iss))) {
        anomalies.push(`issuer inattendu (${String(claims.iss)})`);
    }
    if (!claims.email) {
        anomalies.push("claim email absent (scope 'email' manquant au consentement ?)");
    }
    if (claims.email_verified !== true && claims.email_verified !== 'true') {
        anomalies.push('email non vérifié');
    }
    // Le backend ajoute lui-même le suffixe Google (quarkus.oidc.token.audience=${OIDC_JWT_ID_APPUSERCONTENT}.apps.googleusercontent.com) :
    // un secret saisi avec suffixe ou espaces produit une audience impossible et un 401 sur tous les appels.
    if (audienceAttendue !== audienceAttendue.trim() || audienceAttendue.trim().endsWith(SUFFIXE_CLIENT_GOOGLE)) {
        anomalies.push('le secret OIDC_JWT_ID_APPUSERCONTENT doit contenir le client ID SANS le suffixe '
            + `'${SUFFIXE_CLIENT_GOOGLE}' ni espaces (le backend ajoute le suffixe : audience attendue invalide → 401)`);
    }
    const audiences = Array.isArray(claims.aud) ? claims.aud.map(String) : [String(claims.aud)];
    const attendue = normaliserClientId(audienceAttendue);
    if (attendue && !audiences.map(normaliserClientId).includes(attendue)) {
        // Les client IDs OAuth sont publics (présents dans le bundle de l'IHM) : préfixes affichés pour le diagnostic
        anomalies.push(`audience (${apercu(audiences[0])}) ≠ client OAuth accepté par le backend (${apercu(attendue)}) : `
            + 'le refresh token et E2E_OIDC_CLIENT_ID doivent provenir du client OIDC_JWT_ID_APPUSERCONTENT');
    }
    if (anomalies.length > 0) {
        throw new Error(`id_token du compte de test refusé d'avance : ${anomalies.join(' ; ')}`);
    }
}
