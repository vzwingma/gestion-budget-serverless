import fs from 'node:fs';
import path from 'node:path';
import { E2E_ENV } from './env';
import { verifierJeton } from './diagnostic-jeton';
import { obtenirIdToken } from './googleAuth';

/** Fichier du jeton partagé entre workers (non versionné) */
export const FICHIER_JETON = path.join(__dirname, '..', '.auth', 'id_token');

/** Obtient une seule fois l'id_token du compte de test pour toute l'exécution */
export default async function globalSetup(): Promise<void> {
    const idToken = await obtenirIdToken();
    verifierJeton(idToken, E2E_ENV.audienceAttendue);
    fs.mkdirSync(path.dirname(FICHIER_JETON), { recursive: true });
    fs.writeFileSync(FICHIER_JETON, idToken, { encoding: 'utf-8', mode: 0o600 });
}
