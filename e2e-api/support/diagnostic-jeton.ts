/**
 * Diagnostic de l'id_token du compte de test, aligné sur les contrôles du backend
 * (quarkus-oidc : audience ; JwtRolesAugmentor : issuer Google, email présent et vérifié).
 * Un 401 du backend sur un jeton « valide » vient presque toujours d'un de ces points.
 * Ne journalise ni le jeton ni l'email.
 */
const ISSUERS_GOOGLE = ['accounts.google.com', 'https://accounts.google.com'];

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
    const audiences = Array.isArray(claims.aud) ? claims.aud.map(String) : [String(claims.aud)];
    if (audienceAttendue && !audiences.includes(audienceAttendue)) {
        anomalies.push('audience ≠ client OAuth accepté par le backend : le refresh token et E2E_OIDC_CLIENT_ID '
            + 'doivent provenir du client OIDC_JWT_ID_APPUSERCONTENT (.apps.googleusercontent.com)');
    }
    if (anomalies.length > 0) {
        throw new Error(`id_token du compte de test refusé d'avance : ${anomalies.join(' ; ')}`);
    }
}
