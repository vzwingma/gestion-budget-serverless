# Plan d'Action 004 — Revue architecture backend : sécurisation, fiabilisation, modernisation Quarkus/Mongo

**Date création :** 2026-10-25
**Statut :** 🏁 Clôturé (2026-12-01, T5.4) — Phases 0 à 5 et T4.6 ✅ (Gate #4 Phase 5 GO et Gate #3 T4.6 GO le 2026-12-01). Branches `docs/ap004-phase5-cadrage`, `test/ap004-t46`, `docs/ap004-phase5` à pousser et fusionner par le 👤 ; reste à la charge du 👤 : voir « Clôture du plan 004 »
**Porteur :** ⚫ MAINa
**ADR liés :** [ADR-005 — Authentification JWT via extension Quarkus](../../docs/adr/005-authentification-jwt-extension-quarkus.md) (`Acceptée` pour le principe ; choix final oidc / smallrye-jwt par essai Phase 0) · ADR-002 (migrations maison, maintenu) · ADR-004 (`Clock`, maintenu)

---

## Objectif global

Revue ARCos (2026-10-25) du backend `gestion-budget-serverless` : note globale ≈ 2,5/5. Base saine (hexagonal lisible,
Mutiny cohérent, natif Lambda opérationnel) mais faille d'authentification critique (JWT non signés acceptés,
fail-open sans clés, `iss` vérifié par `contains`), flux réactifs non fiables sous Lambda, aucun index Mongo,
appels inter-services sans timeout ni cache, 7 classes dupliquées ×4 modules.

Trajectoire retenue au Gate #0 : **Lot 0 hotfix immédiat, puis option A (gains rapides sans changement de contrat),
puis option B premier temps (modernisation sans changement de contrat)**. Option C (regroupement Lambdas) **exclue**
(4 Lambdas conservées).

**Hors périmètre** (décisions 👤 Gate #0) :
- Contrôle de propriété des données + rôle admin (S3 / ex-L8, changement de contrat) → second temps, plan dédié IHM + serverless.
- Montants `Double` → `BigDecimal`/`Decimal128` → plus tard, hors plan.
- Regroupement Lambdas (C / C') → exclu.
- Choix X-Ray/ADOT : évaluation seulement (Phase 3), pas de décision anticipée.

Contexte 👤 : application familiale, multi-utilisateurs. `ApiKeyRequired` + Usage Plan configurés manuellement console AWS (S6 → documenter, pas de changement infra obligatoire).

---

## Phase 0 — Hotfix sécurité JWT (Lot 0) — ✅ clôturée (Gate #4 GO 2026-10-26)

### Contexte
Faille S1/S2/S4/S5 exploitable aujourd'hui. Autorisation 👤 de lancer avant validation du plan complet.
Branche `fix/securite-jwt-lot0` (dépôt serverless), non commitée.

### Critères de réussite
- Jeton non signé, signature invalide, `iss` usurpé, jeton expiré → rejetés (tests automatisés).
- Aucun cache vide → fail-closed, **sans** provoquer d'indisponibilité de l'authentification (démarrage à froid, rotation de clés Google).
- Aucun jeton brut dans les logs.
- `mvn clean install` racine vert (hors 4 tests Mongo nécessitant Docker, préexistants).

### Tâches
#### T0.1 — Fail-closed signature + `iss` strict ✅ (DEVon)
- **Fichier(s) :** `communs/.../utils/security/JWTUtils.java`
- **Acceptation :** non signé / aucune clé → `false` ; `iss` ∈ {`accounts.google.com`, `https://accounts.google.com`}.

#### T0.2 — Cache JWKS thread-safe, TTL, chargement garanti ⚠️ à ajuster (DEVon)
- **Fichier(s) :** `communs/.../utils/security/JwksKeyCache.java` (nouveau), `IJwtSigningKeyService.java`, `*/api/override/JwtSecurityFilter.java`
- **Acceptation :** clés disponibles dès la 1re requête après cold start ; rotation `kid` prise en charge ; pas de blocage event loop ; single-flight + backoff sur échec.
- **Revue Gate #2 :** voir journal — `@Blocking` probablement inopérant sur filtre `@PreMatching`, pas de refresh sur `kid` inconnu, source Google uniquement via `/_info` de `parametrages`.

#### T0.3 — Expiration en UTC (`Instant`) ✅ (DEVon)
- **Fichier(s) :** `communs/.../data/model/jwt/JWTAuthToken.java`, `JWTUtils.java`

#### T0.4 — Plus de jetons dans les logs ✅ (DEVon)
- **Fichier(s) :** `JWTUtils.java`, `AbstractAPISecurityFilter.java`, `AbstractAPIInterceptors.java`

#### T0.6 — Bascule `quarkus-oidc` (Lot 6 avancé, décision 👤 Gate #2 AJUSTER) 🔵 (DEVon)
- **Contexte :** remplace le correctif renforcé maison de T0.2 (constats bloquants de revue). Implémente ADR-005.
- **Fichier(s) :** `pom.xml` (racine/modules), `*/src/main/resources/{dev,prod}/application.properties`, filtres sécurité `communs` + `*/api/override/JwtSecurityFilter.java`, `JwtSecurityContext`, `JWTUtils`, `IJwtSigningKeyService` et adaptateurs JWKS (retirés du chemin d'authentification, sans suppression de fichier sans accord 👤).
- **Implémenter :** `quarkus-oidc` mode `service`, `auth-server-url=https://accounts.google.com`, `client-id`/audience, rotation JWKS gérée par l'extension, identité/rôles via `SecurityIdentity` (+ augmentor si besoin), rejet non signé / `iss` / `aud` / `exp`, aucune donnée de jeton loggée, contrat API inchangé.
- **Repli :** si l'essai montre `quarkus-oidc` inadapté (natif, cold start, multi-issuer…) → `smallrye-jwt` et retour au gate avec la raison.
- **Acceptation :** `mvn clean install` racine vert (hors tests Mongo sans Docker) ; build natif CI vert ; `code-review` + `security-review` sans bloquant.

- **Compléments 👤 (2026-10-25) :**
  - Fichiers JWT maison devenus inutiles : **laissés en place jusqu'à la Phase 4** (suppression par le 👤 ou sur son ordre).
  - Collection Mongo `jwks_auth_signing_keys` + refresh `/_info` : **retirer** le refresh et tout usage de la collection dans la bascule si sans risque. Suppression de données/fichiers interdite aux agents → DEVon liste ce que le 👤 doit supprimer/dropper lui-même.
  - Tests existants adaptés à `quarkus-oidc` par DEVon (périmètre (a) de T0.5), pour garder le build vert.

#### T0.5 — Tests sécurité + configuration OIDC (QALvin, après GO Gate #2 ; (a) par DEVon dans T0.6)
- **(a) Tests existants adaptés** : `JwtTestSupport` ×4 → jetons signés avec clé de test via configuration OIDC de test (profil `%test`, JWKS/clé publique de test ou `quarkus-test-security-oidc`) ; ressources `*ResourceTest` vertes.
- **(b) Tests de sécurité** : jeton non signé, mal signé, `alg=none`, `iss` invalide (dont variantes `contains` : `evilaccounts.google.com`, `accounts.google.com.evil.com`), `exp` dépassé et borne, `aud` inconnu, `kid` inconnu, header `Authorization` absent / mal formé, rôles (accès autorisé / refusé), endpoints publics toujours accessibles, absence de jeton dans les logs.
- **(c) Fichiers maison laissés en place** : leurs tests restent verts ou sont explicitement marqués obsolètes (`@Disabled("Obsolète AP004 T0.6 — à supprimer Phase 4")`), sans suppression.
- **(d) Intégration démarrage à froid** si faisable : première requête authentifiée après démarrage (JWKS de test servi localement) acceptée ; échec de récupération JWKS → rejet (fail-closed) sans blocage.
- **Acceptation :** tous verts, couverture ≥ 80 % des classes de sécurité touchées ; preuve de détection de régression (ex. réintroduire l'acceptation non signée → test rouge).
- **Ancien périmètre (mécanique maison, conservé pour mémoire) :**
- Jeton `alg=none` / sans signature / signature invalide / `kid` inconnu ; `iss` `evilaccounts.google.com`, `accounts.google.com.evil.com` ; bornes `exp` (Clock figée) ; `JwksKeyCache` (concurrence, purge, TTL, cache vide) ; absence de jeton dans les logs ; test d'intégration filtre avec vrai service de clés ; mutualisation `JwtTestSupport` ×4.
- **Acceptation :** tous verts, couverture ≥ 80 % des classes touchées.

**Effort :** S (+ ajustement S/M). **Risque :** ÉLEVÉ (authentification de tout le backend) → validation QUA avant PROD.

---

#### T0.7 — IHM : traiter 401 comme 403 (déconnexion) — ➡️ **sortie du plan 004** (décision 👤 Gate #2 GO, 2026-10-25)
- **Déplacée vers** le plan IHM dédié `gestion-budget-ihm/.claude/plans/010_gestion_401_auth_oidc_backend.plan.md` (⏳ planifié, hors périmètre immédiat). **Prérequis bloquant pour la PROD** du Lot 0 serverless.
- Contenu d'origine conservé pour mémoire :
- **Contexte :** avec `quarkus-oidc`, un jeton absent ou invalide renvoie **401** au lieu de 403 (décision 👤 Gate #2 : adapter l'IHM, pas le backend). De même, les endpoints `@PermitAll` renvoient 401 si le jeton est invalide (auth proactive conservée, décision 👤).
- **Dépôt :** `gestion-budget-ihm` — `src/main/Services/ClientHTTP.service.ts` : déconnexion (`logOut()`) sur 401 comme sur 403 ; tests Vitest associés.
- **Déclencheur :** à planifier avant le déploiement PROD du Lot 0 (sinon un jeton expiré renvoie une erreur au lieu de déconnecter). Traçabilité : ce plan ou un plan IHM dédié, au choix du 👤.
- **Acceptation :** `npm run lint`, `npm run typecheck`, `npx vitest run` verts ; couverture ≥ 80 % sur le service.

## Phase 1 — Fiabilité fonctionnelle + MongoDB (Lots 1 et 2, option A) — ✅ clôturée (Gate #4 GO 2026-10-30, T1.6 GO 2026-10-31)

### Contexte
Cadrage détaillé ARCos (2026-10-26) sur le code de `master` (e08db1f). Options retenues au Gate #1 de phase :
**A3** (réservation atomique des migrations par version), **B2** (virement séquentiel avec compensation),
**C3** (libellés : `$group` côté serveur sur le libellé brut, puis normalisation Java en sommant les compteurs),
**timeouts Mongo dans le bloc Mongo existant** (placement D1). Deux défauts nouveaux sont intégrés :
**F4 sur comptes actifs neufs** (récursion jusqu'au timeout Lambda) et **F6b** (une version `ECHEC` ne peut jamais passer `SUCCES` : clé dupliquée, migration rejouée à chaque cold start).

- **Branche :** `feat/ap004-phase1-fiabilite-mongo`, créée depuis `origin/master`, sans le Lot 0. Push uniquement avec accord 👤 (`git push -u origin feat/ap004-phase1-fiabilite-mongo`, car l'upstream par défaut est `origin/master`).
- **Mise à jour 2026-10-26 :** la PR #220 (Lot 0) est **mergée** dans `master` (7a50e5d). La branche de Phase 1 est repartie de `master` (7a843cb, Lot 0 inclus) et le plan détaillé y a été repris (cherry-pick de d4524cb → eb51127). Le commit d4524cb n'avait pas été poussé sur #220.
- **Ordre de merge (décision 👤) :** #220 d'abord (✅ fait) → Phase 1 → CI → QUA Phase 1, après validation QUA du Lot 0.

### Règles de périmètre (rédigées avant le merge de #220, maintenues pour garder la sécurité hors Phase 1)
- Ne pas toucher : `communs/.../api/security/*`, `utils/security/*`, `*JwtSecurityFilter`, `RequestJWTHeaderFactory`, `AbstractAPIResource`, `RootAPIResource`, `JwsSigningKeysDatabaseAdaptor`, `IJwtSigningKey*`, `JWTAuthToken`, ni les lignes JWT de `BudgetService.java` (17-18, 53, 77-78, 616-622) et `UtilisateursService.java` (6-7, 25, 36-37, 104-110).
- `*/src/main/resources/{dev,prod}/application.properties` : insertion **uniquement dans le bloc Mongo** (après `quarkus.mongodb.database` / `metrics`), **jamais en fin de fichier**.
- Interdit de modifier : `*/src/test/resources/application.properties`, le `pom.xml` racine, les `*ResourceTest` existants. Configuration de test via `QuarkusTestProfile` ; dépendance éventuelle dans le pom du module.
- Docs (`docs/ARCHITECTURE.md`, index des plans) seulement après le merge de #220. Les nouveaux fichiers ADR (006/007) peuvent être créés sur la branche de Phase 1.

### Décisions 👤 (Gate #1 de phase)
| # | Sujet | Décision |
|---|---|---|
| Q3 | F3 compte inactif sans budget ce mois-là | **200 + dernier budget existant** (au lieu de 404). ⚠️ Changement de comportement visible par l'IHM, à tracer dans un plan IHM (voir T1.5) |
| Q4 | Gardes du virement | **406** si le compte de destination est clos, **400** si source = destination. ⚠️ Impact IHM à tracer dans un plan IHM (voir T1.5) |
| Q5 | Format des `_id` de budgets en PROD | Le 👤 lance lui-même la requête en lecture seule (commande ci-dessous). **T1.1b-ID, T1.1c et F3 bloqués tant que le résultat n'est pas connu** |
| Q6 | Utilisateur inconnu sur lastaccess | **404** (au lieu de 500 sur NPE) |
| Q7 | Tier Atlas / DocumentDB | **Inconnu.** Pool 10 par défaut (valeur ARCos), sans autre hypothèse. Mention « DocumentDB » d'`ARCHITECTURE.md` corrigée seulement après confirmation 👤 |
| Q8 | Timeouts REST client | **Phase 2** (hors Phase 1) |
| Q9 | F4, écart de plusieurs mois | Remplissage des mois intermédiaires conservé, **limite 24 mois** |
| Q10 | Index `utilisateurs.login` | **Non unique** dans V002 (index unique plus tard, après contrôle des doublons) |

#### Commande Q5, à lancer par le 👤 (mongosh, lecture seule, base PROD)
```javascript
// 0. Contrôle préalable du type stocké pour "mois" (attendu : nom d'enum Month, ex. "JANUARY")
db.budgets.findOne({}, { _id: 1, idCompteBancaire: 1, annee: 1, mois: 1 })

// 1. Nombre total de budgets
db.budgets.countDocuments({})

// 2. Budgets dont l'_id ne respecte pas <idCompteBancaire>_<AAAA>_<MM> (MM sur 2 chiffres)
db.budgets.aggregate([
  { $addFields: { _m: { $add: [ { $indexOfArray: [ ["JANUARY","FEBRUARY","MARCH","APRIL","MAY","JUNE","JULY","AUGUST","SEPTEMBER","OCTOBER","NOVEMBER","DECEMBER"], "$mois" ] }, 1 ] } } },
  { $addFields: { _idAttendu: { $concat: [ "$idCompteBancaire", "_", { $toString: "$annee" }, "_",
      { $cond: [ { $lt: ["$_m", 10] }, { $concat: ["0", { $toString: "$_m" }] }, { $toString: "$_m" } ] } ] } } },
  { $match: { $expr: { $ne: ["$_id", "$_idAttendu"] } } },
  { $facet: {
      total: [ { $count: "nbNonConformes" } ],
      exemples: [ { $project: { _id: 1, idCompteBancaire: 1, annee: 1, mois: 1, _idAttendu: 1 } }, { $limit: 20 } ]
  } }
])
```
- Si l'étape 0 montre un `mois` numérique, ne pas interpréter l'étape 2 : transmettre le résultat de l'étape 0 à MAINa, qui adaptera la requête.
- Résultat attendu pour débloquer : `nbNonConformes` absent ou 0. Sinon, exemples à transmettre : ARCos ajustera (repli sur la requête par champs pour les documents historiques, ou migration de normalisation).

### Critères de réussite
- F1-F4 et F6/F6b corrigés et couverts par des tests de non-régression.
- Requêtes `budgets` indexées (V002), sans exécution concurrente des migrations.
- Client Mongo avec timeouts inférieurs au timeout Lambda de 15 s.
- Contrat API inchangé (aucun `*APIEnum`, aucun DTO). Seuls changements de code HTTP : F3 (404 → 200), virement (406 / 400), utilisateur inconnu (500 → 404), compte actif neuf (timeout → 200 avec budget vierge).
- CI `build-on-all` verte sur la branche de phase (preuve des tests d'intégration Dev Services : pas de Docker sur les postes agents).

### Tâches

**Piste A — operations (séquentielle : `BudgetService` et `OperationDatabaseAdaptor` partagés)**

#### T1.1b — Dépôt opérations : tri, lecture par `_id`, dernier budget (DEVon)
- **Fichier(s) :** `operations/.../spi/OperationDatabaseAdaptor.java` (`:59-71`, `:95`, `:203`), `operations/.../business/ports/IOperationsRepository.java`
- **Implémenter :**
  - **T1.1b-tri (non bloqué) :** `find(query, Sort.by("_id"), params...)` en `:95` et `:203` (le tri était passé comme paramètre de requête et ignoré).
  - **T1.1b-ID (bloqué par Q5) :** `chargeBudgetMensuel` lu par `_id` ; nouvelle méthode `chargeDernierBudgetAvant(idCompte, mois, annee)` : 1 requête (filtre compte + borne `_id` ≤ M, tri `_id` descendant, premier résultat).
- **Acceptation :** tri appliqué (test d'intégration) ; « dernier budget ≤ M » en 1 seule requête.

#### T1.1d — Virement F2, option B2 (DEVon)
- **Fichier(s) :** `operations/.../business/BudgetService.java:502-568` + méthode de retrait / compensation dans le dépôt
- **Implémenter :** propagation de l'erreur (F2a) ; écritures **séquentielles** source puis cible, avec compensation de la source si l'écriture cible échoue (F2b) ; un seul `getCompteById(dest)` (F2c) ; plus de modification concurrente de `ligneOperation` (F2d) ; gardes **406** si destination close et **400** si source = destination (Q4) ; NPE évitée si le compte destination est `null`.
- **Acceptation :** échec de l'écriture cible → source restaurée en base + réponse non-2xx ; échec de compensation loggé en ERROR avec les 2 identifiants ; 1 appel REST destination.
- **Note :** réalisable avant T1.1c (indépendant de Q5), mais même fichier que T1.1c : exécution séquentielle.

#### T1.1c — F3 + F4 (DEVon) — ⏸️ bloqué par Q5 (via T1.1b-ID)
- **Fichier(s) :** `operations/.../business/BudgetService.java` (`:168-218`, `:232-252`, `:281-317`)
- **Implémenter :**
  - **F3 :** compte inactif, M absent → **200 + dernier budget ≤ M** (`actif=false`) en 1 appel dépôt ; aucun budget → 404.
  - **F4 :** compte actif → requête préalable « dernier budget ≤ M-1 » ; aucun budget → budget vierge, sans récursion ; écart de k mois → remplissage des mois intermédiaires conservé, **k ≤ 24** (au-delà : budget vierge + WARN) ; premier mois : solde précédent à 0, sans échec (`recalculSoldeAFinMoisPrecedent`).
- **Acceptation :** compte actif sans budget → nombre d'appels dépôt ≤ 3 ; tests des 4 cas F3/F4.

#### T1.2d — Libellés P3, option C3 (DEVon)
- **Fichier(s) :** `OperationDatabaseAdaptor.java:235-263`, `OperationsService.java:381-435`
- **Implémenter :** pipeline `$match idCompteBancaire` → `$unwind listeOperations` → `$group {_id:{libellé, catégorie, sous-catégorie}, n:{$sum:1}}` ; normalisation Java inchangée, en additionnant les compteurs (`nb += n`).
- **Acceptation :** **test de parité** : sortie identique à l'ancien algorithme sur un jeu de données (ex. `operations/src/test/resources/test/alignement-libelles.json`).

**Piste B — communs, migrations (parallèle à A)**

#### T1.2a — Verrou des migrations, option A3, + F6b (DEVon)
- **Fichier(s) :** `communs/.../migrations/{MongoMigrationRunner,MigrationRepository,MigrationRecord}.java`
- **Implémenter :** réservation `findOneAndUpdate({_id:V, $or:[{statut:ECHEC},{statut:EN_COURS, dateExecution < now-bail}]}, {$set:{statut:EN_COURS, owner, dateExecution}}, upsert)` ; E11000 = version déjà prise → version suivante ; finalisation `updateOne({_id:V, owner}, {$set:{statut}})` ; bail de 5 min (Clock injectée, ADR-004) ; nouvel état `EN_COURS` et champ `owner`.
- **Acceptation :** 2 runners concurrents → 1 seule exécution ; `ECHEC` → `SUCCES` possible ; `EN_COURS` périmé repris ; compatible natif.

#### T1.2b — Migration V002 : index (DEVon) — même PR que T1.2a (obligatoire)
- **Fichier(s) :** `communs/.../migrations/scripts/V002_AjoutIndexBudgetsUtilisateurs.java`
- **Implémenter :** `budgets {idCompteBancaire:1, annee:1, mois:1}` ; `utilisateurs {login:1}` **non unique** (Q10) ; index existants listés d'abord, création ignorée si la même clé existe déjà (quel que soit son nom).
- **Acceptation :** index présents après démarrage ; 2e exécution sans erreur ; index préexistant de même clé ignoré.

**Piste C — utilisateurs (parallèle)**

#### T1.1a — F1 lastAccess + utilisateur inconnu (DEVon)
- **Fichier(s) :** `utilisateurs/.../business/ports/IUtilisateursRepository.java`, `.../spi/UtilisateurDatabaseAdaptor.java`, `.../business/UtilisateursService.java` (corps de méthodes uniquement, hors lignes JWT)
- **Implémenter :** `Uni<Void> majDernierAcces(login, date)` avec `$set dernierAcces` ciblé, chaîné avant la réponse ; échec d'écriture → WARN, la réponse reste 200 ; utilisateur inconnu → **404** (Q6).
- **Acceptation :** `.subscribe()` absent de `utilisateurs/src/main` ; date persistée avant l'émission de la réponse (test) ; seul le champ `dernierAcces` écrit.

**Piste D — configuration (parallèle)**

#### T1.2c — Timeouts et pool Mongo (DEVon)
- **Fichier(s) :** les 8 `{comptes,operations,parametrages,utilisateurs}/src/main/resources/{dev,prod}/application.properties`, **dans le bloc Mongo**
- **Valeurs :** `server-selection-timeout=5S`, `connect-timeout=3S`, `read-timeout=8S`, `wait-queue-timeout=2S`, `max-pool-size=10` (Q7 : tier Atlas inconnu), `min-pool-size=0`, `max-connection-idle-time=60S`.
- **Acceptation :** valeurs lues au runtime (test de configuration via `QuarkusTestProfile` ou lecture `ConfigProvider`) ; aucune modification des test resources.

**Tests et documentation**

#### T1.3 — Tests Phase 1 (QALvin)
- **Implémenter :** nouvelles classes de test uniquement ; tests unitaires F1-F4 et F2 (échec partiel + compensation, gardes 406/400) ; tests d'intégration `@QuarkusTest` Dev Services (`OperationDatabaseAdaptorIT` : tri, `_id`, dernier budget, parité C3 ; concurrence du runner ; persistance lastAccess) ; correction de `BudgetServiceTest.java:199-217` (simulation `nullItem` erronée qui masquait F3) et de `UtilisateursServiceTest`.
- **Acceptation :** couverture ≥ 80 % des nouveaux chemins ; **run CI `build-on-all` vert** sur la branche de phase.

#### T1.4 — Documentation Phase 1 (DOCly)
- **ADR-006** « Réservation atomique par version des migrations MongoDB » (complète ADR-002) et **ADR-007** « Cohérence du virement : écriture séquentielle compensée » : créés en `Proposée` sur la branche de Phase 1 dès le lancement ; `Acceptée` au Gate #2 de phase si l'implémentation est conforme.
- Après le merge de #220 : `docs/ARCHITECTURE.md` (§ Migrations : `EN_COURS`, bail ; § Mongo : timeouts ; correction de la collection `operations` inexistante, les opérations étant stockées dans `budgets.listeOperations`). Mention DocumentDB corrigée **seulement après confirmation 👤** (Q7).

#### T1.5 — Traçabilité IHM (MAINa) ✅
- Plan IHM dédié à créer (comme le plan IHM 010) : F3 (404 → 200 avec un budget d'un mois antérieur, `actif=false`), virement (406 destination close, 400 vers soi-même), utilisateur inconnu (404). À synchroniser avec le plan IHM 010 (gestion du 401).
- **Réalisé :** plan IHM `011_impacts_ihm_phase1_backend.plan.md` (worktree IHM, commit par le 👤), lignes I1 à I6 + I2b/I2c/I2c bis/I2d.

#### T1.6 — Reliquat R5 : soldes et intervalle de budgets (DEVon) ✅
- **Contexte :** relevé par DOCly en T1.4 — `chargeSoldesBudgetMensuel` et `chargeIntervalleBudgets` enveloppaient encore toute erreur en `BudgetNotFoundException` (404).
- **Fichier(s) :** `operations/.../spi/OperationDatabaseAdaptor.java` + tests (adaptateur, `BudgetService`, `OperationsService`, `BudgetsResourceTest`).
- **Réalisé (cfdf0a9, branche `fix/ap004-r5-erreurs-mongo`, PR #226) :** erreur Mongo → remontée → 503 ; autre erreur technique → 500 ; absence → 200 + liste vide (contrat inchangé, décision 👤). +14 tests.

### Ordre et parallélisation
```
Piste A : T1.1b-tri → T1.1d → [Q5] → T1.1b-ID → T1.1c → T1.2d
Piste B : T1.2a → T1.2b
Piste C : T1.1a
Piste D : T1.2c
           ↘ T1.3 (QALvin, au fil des livraisons ; preuve CI) → Gate #2/#3 de phase → [merge #220 + rebase] → QUA → T1.4 docs
```

---

## Phase 2 — Mutualisation `communs` + appels inter-services (Lots 3 et 4) — ✅ clôturée (Gate #4 GO 2026-11-27 ; Gate #1 GO 2026-11-20, Gates #2 et #3 GO 2026-11-27)
## Phase 2 — Mutualisation `communs` + appels inter-services (Lots 3 et 4) — ✅ clôturée (Gate #4 GO 2026-11-27 ; Gate #1 GO 2026-11-20, Gates #2 et #3 GO 2026-11-27)

**ADR :** [ADR-009 — Mutualisation `communs` et résilience des appels inter-services](../../docs/adr/009-mutualisation-communs-et-resilience-appels-inter-services.md) (`Acceptée`)
**Branche :** `docs/ap004-phase2` pour le plan et l'ADR, depuis master 5ee159e. **Une seule PR pour toute la Phase 2** (décision 👤) : l'implémentation se poursuit sur cette branche, ou sur `feat/ap004-phase2` qui la reprend (choix à faire au Gate #1).

### Contexte (cadrage ARCos du 2026-11-20)
- **M1.** Les classes dupliquées sont des coquilles `@Provider` qui délèguent déjà à des classes abstraites de `communs`.
  - Vivantes et génériques : `JwtSecurityFilter` ×4, `APIExceptionsHandler` ×4, `SPIExceptionsHandler` ×4, filtres pre/post-matching de trace dans les 4 ressources.
  - Vivantes et propres à chaque module : `RootAPIResource` (chemin lié à `tenant-paths`, ADR-008) et `OpenAPIConfig` (titre propre, version « 21.1.0 » codée en dur).
  - Mortes, à traiter en T4.0 : `JwtReflectionConfig`, `JwsSigningKeysDatabaseAdaptor`.
- **M2.** Les 8 `application.properties` sont identiques à environ 80 % : Mongo, OIDC, CORS, logs, #55278, masquage `OidcProvider`.
  - Préfixes `rest-client-reactive.*` et `rest-client.*` mélangés.
  - Avec les profils Maven, les tests JVM tournent sur `dev/` et les tests natifs sur `prod/`.
- **P1.** Les appels `operations` → `comptes`/`parametrages` passent par l'API Gateway public.
  - Aucun timeout : défauts Quarkus de 15 s / 30 s, alors que la Lambda est limitée à 15 s.
  - Pas de `ResponseExceptionMapper` : erreur de l'aval → 500 probable. Le 404 n'est traduit que pour le virement.
  - L'appel à comptes est fait **après** la lecture Mongo dans `getBudgetAndCompteActif`, alors qu'il est parallélisable.

### Décisions 👤 (Gate #0, 2026-11-20)
| # | Sujet | Décision |
|---|---|---|
| Q1 | Mutualisation | **A3** : ne mutualiser que le vivant générique. Critère reformulé : 4 familles mutualisées, 2 classes spécifiques assumées, 2 mortes laissées à T4.0 |
| Q2 | Suppressions de fichiers | **Règle absolue : aucun agent ne supprime de fichier.** La liste exacte figure ci-dessous (T2.1, T2.3). Au Gate #2, MAINa pose la question au 👤 : il supprime lui-même, ou il approuve explicitement un mécanisme autorisé (ex. `git rm` en mode `ask`) |
| Q3 | Profils Quarkus | **B2 dans la Phase 2**, en plus de B1 |
| Q4 | Retry | **`quarkus-smallrye-fault-tolerance`** |
| Q5 | Codes HTTP | Validés : compte inconnu hors virement 500 → **404** ; panne ou timeout de l'aval 500 → **503**. Traçabilité IHM : voir T2.10 |
| Q6 | Cache | **D1** : catégories (modifiées à la main en base), TTL 1 h. Cache du compte reporté après la mesure |
| Q7 | Mesure | Lancée par le 👤 en QUA : 50 appels à chaud + 5 à froid. **Logs uniquement**, sans métriques détaillées API Gateway ni X-Ray |
| Q8 | Timeouts REST | Connexion 1,5 s, lecture 4 s, 1 retry restreint. Pire cas Mongo de 16 s **accepté** |
| Q9 | Découpage | **Une seule PR** pour toute la Phase 2, instrumentation et mesures avant/après comprises |
| Q10 | `OpenAPIConfig.version` | Aligner sur la version de l'application |

### Stratégie « une seule PR » et risque lié au SNAPSHOT `communs`
- **Ordre des commits dans la PR :**
  1. **T2.0 instrumentation.** Premier push : la PR verte se déploie en QUA, le 👤 fait la **mesure « avant »**.
  2. Mutualisation, configuration, résilience, cache, tests.
  3. Dernier push : déploiement QUA, le 👤 fait la **mesure « après »**.
- **Garde-fous SNAPSHOT :**
  - aucune autre PR serverless qui touche `communs` ne doit être ouverte pendant la Phase 2 ;
  - `build-communs` publie le SNAPSHOT avant les builds de modules (déjà en place) ;
  - **un test REST par module** vérifie les codes 404 / 406 / 503 / 401 et le log de trace unique, pour détecter un module qui aurait perdu ses mappers sans erreur de compilation ;
  - en local, toujours lancer `mvn clean install` depuis la racine, jamais un module seul contre un SNAPSHOT en cache.

### Critères de réussite
- Familles vivantes mutualisées : `grep` des `extends Abstract(APIExceptionsHandler|BDDExceptionsHandler|APISecurityFilter)` et des `@Server(Request|Response)Filter` dans les modules = 0 (après suppressions par le 👤).
- Configuration commune (B1) et un seul `application.properties` par module en profils Quarkus (B2). La configuration effective dev / test / prod est identique avant et après, hors corrections annoncées.
- Clients REST : timeouts 1,5 s / 4 s, 1 retry restreint, `ResponseExceptionMapper`. Aval lent → 503 en moins de 6 s.
- Cache des catégories : un seul appel HTTP pour 2 lectures dans la durée du TTL.
- `mvn clean install` vert dans `build-on-all` ; build natif des 4 services vert et QUA déployé.
- `*APIEnum` inchangés ; schéma OpenAPI identique (diff avant/après), hors `info.version` alignée.
- ~~`Init Duration` p95 dégradé de moins de 10 % ; p95 de création d'opération mesuré avant et après.~~ **Non réalisé, décision 👤 du 2026-11-22 (« continue sans faire la comparaison »)** : aucune mesure avant/après. L'instrumentation T2.0 reste en place pour un suivi ultérieur.

### Tâches

#### T2.0 — Instrumentation (DEVon) — premier commit de la PR ✅ (5bc90cb)
- **Fichiers :** `communs/.../api/AbstractAPIInterceptors.java` (heure de début au pre-matching, log INFO `[HTTP-METRIC] op=<Ressource.méthode> status durationMs cold`) ; `ClientRequestFilter`/`ClientResponseFilter` des 2 clients (`[REST-METRIC] client status durationMs`).
- **Acceptation :** aucun id, jeton ni corps dans les logs (`grep eyJ` vide) ; tests unitaires.

#### T2.1 — Mutualisation A3 (DEVon) ✅
- **Créer dans `communs` :**
  - `api/APIExceptionsHandler` (concret, `@Provider`) ;
  - `spi/SPIExceptionsHandler` (concret, `@Provider`) ;
  - `api/security/JwtSecurityFilter` (concret, `@Provider @PreMatching`) ;
  - `api/APITraceFilters` (`@ServerRequestFilter(preMatching = true)` et `@ServerResponseFilter`, qui délèguent à `AbstractAPIInterceptors`).
- **Retirer** les 2 méthodes de filtre de `BudgetsResource`, `ComptesResource`, `ParametragesResource` et `UtilisateursResource`. Ces ressources gardent `extends AbstractAPIInterceptors` pour `getAuthenticatedUser()`.
- **Fichiers à supprimer, par le 👤 (Q2) :**
  - `{comptes,operations,parametrages,utilisateurs}/src/main/java/.../api/override/JwtSecurityFilter.java` (4 fichiers)
  - `{…}/src/main/java/.../api/override/APIExceptionsHandler.java` (4 fichiers ; chemins exacts à lister par DEVon dans le handoff)
  - `{…}/src/main/java/.../spi/SPIExceptionsHandler.java` (4 fichiers)
  - `{comptes,parametrages,utilisateurs}/src/test/java/.../APIExceptionsHandlerTest.java` (3 fichiers, à déplacer d'abord vers `communs`)
- **Acceptation :** un `@QuarkusTest` REST par module prouve les codes 404, 406, 503 (Mongo) et 401, un log de trace **unique** (pas de doublon tant que les fichiers ne sont pas supprimés), et un `getAuthenticatedUser()` différent de ANONYME.

#### T2.2 — Configuration commune B1 (DEVon) ✅
- **Fichiers :** création de `communs/src/main/resources/META-INF/microprofile-config.properties`. Il reçoit le bloc Mongo, le bloc OIDC commun (avec `%dev,prod.auth-server-url`), CORS, #55278 et le masquage `OidcProvider`. Retirer les mêmes lignes des modules. Uniformiser `rest-client.*`.
- **Restent dans les modules :** `application.name`, ports, `tenant-paths` (ADR-008), catégorie de log, URL des clients REST, `jwt-signing-key-service` (T4.0).
- **Acceptation :** test `ConfigProvider` par module sur au moins 8 clés, masquage = ERROR compris ; log INFO au démarrage en QUA avec les valeurs effectives ; prise en compte en natif démontrée (build natif CI et smoke QUA).

#### T2.3 — Profils Quarkus B2 (DEVon) ✅ (exclusion `*MongoTest` du natif : retrait non appliqué, `ci-sans-mongo` toujours utilisé par les builds natifs)
- **Créer** un seul `src/main/resources/application.properties` par module, avec les profils `%dev`/`%prod`. **Retirer** les profils de ressources Maven `dev`/`native` des 4 `pom.xml`, en gardant le profil `native` pour la compilation native.
- **Fichiers à supprimer, par le 👤 (Q2) :** `{comptes,operations,parametrages,utilisateurs}/src/main/resources/{dev,prod}/application.properties` (8 fichiers).
- **Acceptation :** tableau de configuration effective dev / test / prod identique avant et après ; Dev Services de `communs` et `*MongoTest` verts (l'exclusion `*MongoTest` du natif est revue si elle n'est plus nécessaire) ; natif vert.

#### T2.4 — Erreurs de l'aval, timeouts, retry (DEVon) ✅ (écart : tout 4xx hors 404, 401 compris → 503 sans retry, décision 👤 Gate #2 ; intercepteur CDI pour les échecs de transport)
- **Fichiers :**
  - `communs/.../exceptions/ServiceDistantIndisponibleException.java` (→ 503 via le repli de `AbstractAPIExceptionsHandler`) ;
  - `operations/.../spi/ServicesDistantsResponseExceptionMapper.java`, enregistré par `@RegisterProvider` sur `IComptesServiceProvider` et `IParametragesServiceProvider` ;
  - timeouts `quarkus.rest-client."<client>".connect-timeout=1500` et `read-timeout=4000` ;
  - `quarkus-smallrye-fault-tolerance` dans `operations/pom.xml` : `@Retry(maxRetries=1, delay=200, jitter=…)` sur les lectures, uniquement pour la connexion refusée et les 502 / 503 / 504 / 429 ; pas de retry sur timeout, pas de `@CircuitBreaker`, pas de `@Fallback`.
- **Mapping :** 404 → `DataNotFoundException` (404) ; 401 → 401 ; 403 / 429 / 5xx / connexion / timeout → `ServiceDistantIndisponibleException` (503). La traduction manuelle de `BudgetService` (virement) devient redondante : à simplifier.
- **Acceptation :**
  - aval lent → 503 en moins de 6 s ;
  - 502 puis 200 → 1 retry puis 200 ;
  - read-timeout → aucun retry ;
  - 404 → 404 ;
  - 403 de l'aval → 503 ;
  - codes du virement (404 / 406 / 400) inchangés.

#### T2.5 — Parallélisation (DEVon) ✅
- **Fichier :** `BudgetService.getBudgetAndCompteActif` (lignes 149-169 environ). La lecture du compte (déduit de `idBudget`) et celle du budget partent en parallèle. Garde `budget.idCompteBancaire == idCompte`, sinon `DonneeCorrompueException` (500). Un 404 sur le budget reste prioritaire.

#### T2.6 — Cache des catégories, D1 (DEVon) ✅
- **Fichiers :** `operations/pom.xml` (`quarkus-cache`) ; `@CacheResult` sur `getCategories()` et `getSsCategorieParId(id)` ; `quarkus.cache.caffeine."categories".expire-after-write=1H` ; log au cache miss.
- **Acceptation :** 2 appels → 1 seul appel HTTP ; une erreur n'est pas mise en cache ; TTL respecté (test avec un TTL court).

#### T2.7 — `OpenAPIConfig.version` (DEVon) ✅
- Aligner la version sur celle de l'application (`quarkus.application.version`, ou `quarkus.smallrye-openapi.info-version`) dans les 4 modules, à la place de « 21.1.0 ».

#### T2.8 — Tests (QALvin) ✅ (PR #241 ; 74 tests ajoutés, 871 tests verts ; rapport [`004_reports/PHASE_2_TESTS_REPORT.md`](./004_reports/PHASE_2_TESTS_REPORT.md))
- Non-régression des 5 modules. Faux service aval sous forme de ressource JAX-RS de test dans `operations` (délai et statut pilotés), sans nouvelle dépendance.
- Tests : timeouts, retry (cas couverts et non couverts), mapper, parallélisation, cache, configuration effective, codes REST par module.
- **Acceptation :** couverture ≥ 80 % des nouvelles classes ; preuve de régression (sans le mapper, le test passe au rouge).

#### T2.9 — Mesure QUA (👤, avec analyse MAINa) — ❌ abandonnée (décision 👤 du 2026-11-22 : pas de comparaison avant/après)
- Requêtes CloudWatch Logs Insights :
  - `[HTTP-METRIC] op=BudgetsResource.createOperation` : p50, p95, max, en séparant chaud et froid ;
  - lignes `REPORT` : Duration et Init Duration.
- **Protocole :** même compte et même budget ; 50 POST à chaud, 1 par seconde ; 5 démarrages à froid forcés ; mesure avant (après T2.0) et après (fin de PR). Ne conclure qu'au-delà d'environ 20 % d'écart.

#### T2.10 — Traçabilité IHM (MAINa) ✅ partie serverless (DOCly, 2026-11-27) ; ajout au plan IHM 011 à faire par le 👤 / MAINa
- Codes visibles qui changent : compte inconnu hors virement → 404 ; panne ou timeout de l'aval → 503. Traçabilité dans le **plan IHM 011, Phase 2** (états d'erreur 503/404 de la page budget et du virement), plutôt que dans un nouveau plan (validé au Gate #1).
- Le plan IHM 011 est dans le dépôt IHM : il n'a pas pu être modifié depuis ce dépôt. **Texte exact à ajouter au plan IHM 011, Phase 2** (à adapter au format de tableau du plan) :

> **Impacts IHM — plan serverless 004, Phase 2 (ADR-009 `Acceptée`, code mergé sur `master` : PR #233, #234, #235 ; tests : #241).**
> Le service `operations` appelle `comptes` et `parametrages` avec des timeouts (1,5 s connexion / 4 s lecture) et un seul retry, uniquement sur connexion refusée ou réponse 429/502/503/504. Codes HTTP visibles par l'IHM :
>
> | Situation | Endpoints concernés | Avant | Maintenant |
> |---|---|---|---|
> | Compte inconnu (hors virement) | `GET /budgets/v2/query` ; création, modification et suppression d'opération (`POST` / `PUT` / `DELETE /budgets/v2/{idBudget}/operations…`) ; réinitialisation d'un budget | 500 | **404** |
> | Panne, connexion refusée ou timeout de `comptes` ou de `parametrages` (réponse en 503 en moins de 6 s) | mêmes endpoints, plus les lectures qui chargent les catégories (ex. libellés connus) | 500 | **503** |
> | Réponse inattendue de l'aval, **dont 401 et 403** | mêmes endpoints | 500 | **503** (jamais 401 ni 403 : l'IHM ne doit **pas** déconnecter l'utilisateur pour cette raison) |
> | Virement (`POST /budgets/v2/{idBudget}/operations/versCompte/{idCompte}`) : compte destination inconnu / clos / source = destination | | 404 / 406 / 400 | **inchangé** |
> | Virement : `comptes` en panne ou en timeout | | 500 | **503** (aucune écriture) |
> | Virement, **création** : l'id d'opération existe déjà sur le compte destination (PR #239) | | 500 | **409** (source compensée) ; cas attendu rare |
>
> À traiter côté IHM : (1) 503 → message « service momentanément indisponible, réessayer », sans déconnexion, sans retry automatique ; (2) 404 sur compte inconnu → message dédié distinct du budget introuvable ; (3) 409 sur création de virement → message « opération déjà existante » ; (4) aucune régression sur 401/403 (déconnexion, plan IHM 010). Tests Vitest associés ; `npm run lint`, `npm run typecheck` et `npx vitest run` verts.

- Réserve : « avant = 500 » reprend le texte de la décision Q5 (« 500 probable » dans le cadrage) ; le comportement exact avant la Phase 2 n'a pas été rejoué. Le cas 409 (création de virement) vient de la PR #239, hors Phase 2 ; sa fréquence réelle dépend de la génération des ids d'opération côté IHM, à vérifier par l'auteur du plan 011.

#### T2.11 — Documentation (DOCly) ✅ (2026-11-27, Gate #4 en attente)
- `docs/ARCHITECTURE.md` : version Quarkus 4.0.1 ; providers dans `communs` ; configuration commune et profils Quarkus ; appels inter-services (timeouts, retry, traduction des erreurs, parallélisation) ; cache des catégories ; codes HTTP (404 / 409 / 503) ; instrumentation `[HTTP-METRIC]` / `[REST-METRIC]` et requêtes Logs Insights ; tests (Docker, faux aval) ; index ADR.
- ADR-009 `Acceptée` + note de mise en œuvre (écarts) ; ADR-008 : revalidation Quarkus 4.0.1 (PR #241).
- `.claude/CLAUDE.md` du dépôt, `README.md` (version Quarkus), index des plans ; wiki backend `Conception-globale.md` (commit par le 👤).

### Ordre (une seule PR)
```
T2.0 → [push, QUA, mesure avant 👤] → (T2.1 ∥ T2.2) → T2.3 → (T2.4 ∥ T2.5) → T2.6 → T2.7 → revue → Gate #2 (dont suppressions 👤)
     → T2.8 → Gate #3 → [push, QUA, mesure après 👤] → T2.11 → Gate #4 → merge 👤
```

### Risques
| # | Risque | Parade |
|---|---|---|
| R1 | Un module construit contre un SNAPSHOT `communs` obsolète perd ses mappers sans erreur de compilation | Tests REST de codes par module ; une seule PR ; `mvn clean install` depuis la racine |
| R2 | Providers de `communs` non découverts en natif | Build natif CI + smoke QUA (404 / 406 / 503 / 401) |
| R3 | `microprofile-config.properties` d'un jar non lu au build natif | Test `ConfigProvider` + log des valeurs effectives en QUA |
| R4 | Une clé sans préfixe désactive Dev Services ou fait appeler Google pendant les tests | Préfixe `%dev,prod.` ; CI `build-on-all` |
| R5 | Le retry provoque des cold starts en cascade | Pas de retry sur timeout |
| R6 | Le masquage du jeton `OidcProvider` est perdu lors du déplacement de configuration | Test + `grep eyJ` sur les logs QUA |
| R7 | Les codes HTTP changent côté IHM | T2.10 |
| R8 | Pire cas Mongo à 16 s, au-delà des 15 s de la Lambda | Accepté par le 👤, hors périmètre |
| R9 | Surcoût au démarrage des extensions fault-tolerance / cache | Suivi d'`Init Duration` |
| R10 | Filtres en double tant que les fichiers ne sont pas supprimés | Test « log unique » ; suppressions par le 👤 avant le Gate #2

---

## Phases 3 + 4 — PR unique (décision 👤 Gate #0 Phase 3, 2026-11-28)

- **Branche** : `feat/ap004-phase3-4`, créée depuis `docs/ap004-phase3`, qui contient le commit de clôture de la Phase 2 (a8436b4) et ce plan. Base : origin/master 26e4a42 (Quarkus 4.0.1). **Une seule PR**, sans push intermédiaire non convenu.
- **SNAPSHOT `communs`** : aucune autre PR ne touche `communs` tant que celle-ci est ouverte. Toujours lancer `mvn clean install` depuis la racine. Les modules ne sont jamais construits seuls après une modification de `communs`.
- **Gates** : un seul Gate #2 (code des Phases 3 et 4), un seul #3, un seul #4.
- **Suppressions de fichiers et drop Mongo : 👤 uniquement.** Aucun agent ne lance `rm`, `git rm` ou `drop()`.

## Phase 3 — Observabilité par logs (Lot 5, ADR-010)

### Décisions Gate #0 (👤, 2026-11-28)
- **O1** : retrait d'OpenTelemetry. Les logs CloudWatch deviennent la source unique (`[HTTP-METRIC]`, `[REST-METRIC]`, `REPORT`, Logs Insights).
- **Corrélation `X-Amzn-Trace-Id`** : MDC `awsTraceId`, regex stricte, propagation par `operations`.
- **#55278 (P2)** : `quarkus.rest.jackson.optimization.enable-reflection-free-serializers=false` gardé **explicitement**, avec un commentaire mis à jour : corrigé en 3.37.2, et valeur par défaut `false` depuis 3.39.
- Abandonnés : T3.0 (mesure préalable), X-Ray (T3.2c). O4 (logs JSON) reporté.

### Critères de réussite
1. Plus aucune dépendance `quarkus-opentelemetry`, ni dans les poms (`mvn dependency:tree | grep -i opentelemetry` vide) ni dans l'image native.
2. Aucune propriété `quarkus.otel.*` ni `quarkus.mongodb.metrics.enabled`. Le format de log ne référence plus `traceId`/`spanId`/`parentId`.
3. Une requête IHM vers `operations` qui appelle `comptes` et `parametrages` porte le **même `awsTraceId`** dans les logs des 3 Lambdas (contrôle QUA par le 👤, Logs Insights).
4. Un en-tête `X-Amzn-Trace-Id` invalide (hors regex, CR/LF, > 256 caractères) est ignoré : MDC vide, aucune erreur, aucune propagation.
5. MDC nettoyé en fin de requête : aucune fuite d'une invocation à l'autre sur un conteneur Lambda réutilisé.
6. Build JVM + natif verts. `Init Duration` QUA notée avant/après (information, pas un critère bloquant).

### Tâches
#### T3.1 — ✅ Évaluation (ARCos, 2026-11-28) : options O1 / O1b / O2 / O3 / O4, retenue O1 + corrélation.
#### T3.2a — Retrait d'OTel + configuration (DEVon) — fichiers : `pom.xml` (racine, l. ~292-295), `communs/src/main/resources/META-INF/microprofile-config.properties` (l. 17 `mongodb.metrics`, l. 47-48 format, l. 71-74 commentaire #55278)
- Retirer la dépendance, la ligne `mongodb.metrics` et `traceId/parentId/spanId` du format. Ajouter `%X{awsTraceId}`.
- Vérifier : aucun import `io.opentelemetry` dans le code (grep), et tests de configuration (`CommunsConfigurationTest`, `ProfilsConfigurationTest`) mis à jour si nécessaire.
#### T3.2b — Corrélation (DEVon) — fichiers : `communs/…/api/AbstractAPIInterceptors.java`, `operations/…/operations/spi/RequestJWTHeaderFactory.java` (le fichier est dans `operations`, pas dans `communs` : correction relevée à l'implémentation ; la partie `operations` de T4.0-a a été faite en séquence avec T3.2b et T4.0-b)
- `preMatchingFilter` : lire `X-Amzn-Trace-Id` et en extraire `Root=`. Valider avec `^1-[0-9a-f]{8}-[0-9a-f]{24}$`. Si valide, `MDC.put("awsTraceId", root)`. Sinon, ignorer. Retrait du MDC dans le filtre de réponse.
- `RequestJWTHeaderFactory` : propager `X-Amzn-Trace-Id: Root=<awsTraceId>` si le MDC est renseigné, sans recopier l'en-tête entrant brut.
- **Séquentiel avec T4.0-b** (même fichier `RequestJWTHeaderFactory`).
#### T3.3 — Tests Phase 3 (QALvin, au sein de T4.3) : regex nominale, en-tête absent, invalide, injection CR/LF ; propagation vers le client REST ; nettoyage du MDC ; format de log sans OTel.
#### T3.5 — Documentation Phase 3 (DOCly, au sein de T4.5) : ADR-010 → `Acceptée` (au GO du Gate #1) ; `ARCHITECTURE.md` (observabilité, mentions OTel) ; notes dans ADR-001 / 003 / 009 ; plan 001 T8.1 clôturé ; requête Logs Insights de corrélation (wiki backend, commit par le 👤).

---

## Phase 4 — Modernisation sans changement de contrat (Lots 6 et 7, ADR-011)

Analyse ARCos du 2026-11-28 : options et recommandations ci-dessous, **toutes retenues au Gate #1 (GO 2026-11-28)**.

### Options (synthèse ARCos)
| Sujet | Options | Reco |
|---|---|---|
| Contexte sécurité (T4.0) | **J0** garder les modèles JWT maison (`JWTAuthToken`/`Payload`/`Header`) · **J1** contexte mince alimenté par `SecurityIdentity`, modèles maison supprimés, `IJwtSecurityContext` n'étend plus `SecurityContext` (supprime `isUserInRole` qui renvoie toujours `true`) · **J2** `SecurityIdentity` injecté directement dans les services | **J1** |
| Ports purs (T4.2-P) | **P1** ports purs complets + mappers entité ↔ domaine · **P2** ports purs partiels : les interfaces n'étendent plus `ReactivePanacheMongoRepository`, l'adaptateur `implements IXxxRepository, ReactivePanacheMongoRepository<X>`, `org.bson.Document` remplacé par le record `LibelleBrutOperations(libelle, categorieId, ssCategorieId, n)`, injection circulaire `OperationsService` → `IBudgetAppProvider` retirée · **P3** statu quo documenté | **P2** |
| Intégrité écritures (T4.2-V) | **V1** verrou optimiste seul · **V2** mises à jour ciblées seules · **V3** verrou optimiste + mises à jour ciblées pour compensation/admin + relance bornée + GET sans écriture dans le cas courant | **V3** |
| Hibernate Validator | introduire maintenant / reporter | **Reporter** (contrat inchangé, gain faible) |
| `@ConfigMapping` | migrer / abandonner | **Abandonné** (peu de propriétés, ADR-009 suffit) |
| Virement transactionnel | transaction multi-documents / compensation ADR-007 | **Retiré du critère** (ADR-007 : compensation ; V3 ferme R2 bis) |

### Critères de réussite
1. **T4.0** : plus aucun code JWT maison ni JWKS persistant (grep `JWTUtils|JwksKeyCache|IJwtSigningKey|JwksAuthKey|JwtValidationParams|JwsSigningKeysDatabaseAdaptor|JwtReflectionConfig|jwks_auth_signing_keys|refreshJwksSigningKeys|jwt-signing-key-service` vide dans `src/`). Avec J1 : `JWTAuthToken|JWTAuthPayload|JwtAuthHeader` vide aussi.
2. Authentification inchangée : jeton valide → 200 ; non signé, forgé ou expiré → 401 (tests T0.5 verts). `oidc.jwt.id.appusercontent` conservé.
3. **Ports purs (P2)** : aucun port de `business/ports` n'importe `io.quarkus.mongodb.panache` ou `org.bson` (grep vide).
4. **V3** :
   - 2 écritures concurrentes sur un même budget donnent un succès et une relance, ou un 409 « modification concurrente » ; jamais une opération perdue (test d'intégration Mongo réel) ;
   - un GET budget courant n'écrit plus (compteur d'écritures) sauf pour un nouveau budget ou un report de solde M-1 changé ;
   - V003 idempotente, avec un verrou ADR-006 ;
   - `version` absent du JSON de l'API (`@JsonIgnore`, test de sérialisation) ;
   - OpenAPI inchangé (diff `/q/openapi`).
5. Build JVM + natif verts ; couverture des classes touchées ≥ 80 % (branches) ; aucun test `@Disabled` ajouté.
6. **Drop `jwks_auth_signing_keys`** exécuté par le 👤 en QUA puis en PROD, **après** le déploiement du code qui n'utilise plus la collection.

### Tâches

#### T4.1 — ~~Spike auth standard + ADR-005~~ → avancé en Phase 0 (T0.6). Fait.

#### T4.0 — Nettoyage post-bascule OIDC
L'inventaire [`004_reports/PHASE_4_SUPPRESSIONS_A_FAIRE.md`](./004_reports/PHASE_4_SUPPRESSIONS_A_FAIRE.md) est **périmé** (anciens chemins `{dev,prod}`). L'inventaire de référence est celui ci-dessous, et DEVon met le fichier à jour en T4.0-a. Préfixe `C/` = `communs/src/main/java/io/github/vzwingma/finances/budget/services/communs/`.

**T4.0-a — Retouches modules (DEVon, parallélisable par module, sans modifier `communs`)**
| Module | Fichier : retouche |
|---|---|
| comptes | `ComptesService` : retirer `implements IJwtSigningKeyService`, l'injection et le getter (l. ~5-6, 25, 39, 41, 71) |
| operations | `BudgetService` : idem (l. ~18-19, 59, 83-84, 1013-1019) |
| utilisateurs | `UtilisateursService` : idem (l. ~6-7, 26, 38, 103) |
| parametrages | `ParametragesService` : idem + refresh JWKS (l. ~6-9, 30, 43-48, 58-74, 175-181) ; `IParametrageAppProvider:33` (`refreshJwksSigningKeys`) ; `application.properties:15-16` (`jwt-signing-key-service.url/.scope`) ; `CommunsConfigurationTest:89`, `ProfilsConfigurationTest:68,87` |
| ×4 | `JwtTestSupport` : autonome, plus de dépendance à `JWTUtils` |

**T4.0-b — Retouches `communs` (DEVon, séquentiel, après T3.2b)** : si J1, contexte de sécurité mince (`IJwtSecurityContext` sans `extends SecurityContext`, alimenté par `SecurityIdentity`) ; `JwtSecurityFilter` / `RequestJWTHeaderFactory` adaptés ; aucun usage restant des classes à supprimer.

**T4.0-e — JWKS Google injoignable → 503 (DEVon, `communs`, séquentiel avec T4.0-b ; décision Gate #1 Q8)**
- Un échec de récupération des clés OIDC (discovery ou JWKS indisponible, timeout) renvoie **503**, et non plus 500.
- Jeton invalide, forgé ou expiré : toujours **401**.
- Aucun détail technique dans le corps de la réponse.
- Le défaut 2 de la Phase 0 est levé ; les tests T0.5 correspondants sont adaptés en T4.3.

**T4.0-c — Suppressions de fichiers (👤 uniquement)** : point d'arrêt n° 1, après T4.0-a/b, **avant** T4.2. DEVon fournit la liste et le grep de contrôle ; le 👤 supprime ; DEVon relance `mvn clean install`.
| Catégorie | Fichiers |
|---|---|
| communs prod | `C/utils/security/JWTUtils.java`, `C/utils/security/JwksKeyCache.java`, `C/business/ports/IJwtSigningKeyService.java`, `C/business/ports/IJwtSigningKeyReadRepository.java`, `C/business/ports/IJwtSigningKeyWriteRepository.java`, `C/data/model/jwt/JwksAuthKey.java`, `C/data/model/jwt/JwksAuthKeys.java`, `C/data/model/jwt/JwtValidationParams.java` |
| communs prod (si J1) | `C/data/model/jwt/JWTAuthToken.java`, `JWTAuthPayload.java`, `JwtAuthHeader.java` |
| modules prod | `{comptes,operations,parametrages,utilisateurs}/…/spi/JwsSigningKeysDatabaseAdaptor.java` (×4) ; `{…}/config/JwtReflectionConfig.java` (×4) ; `parametrages/…/spi/IJwtAuthSigningKeyServiceProvider.java` |
| tests | `communs/…/utils/TestJWTUtils.java`, `communs/…/utils/security/TestJWTUtils.java` ; si J1 : `TestJwtModels.java` |

**T4.0-d — Drop de la collection `jwks_auth_signing_keys` (👤 uniquement)** : après déploiement QUA (puis PROD) du code sans JWKS persistant.
```javascript
use <nom_base>
db.jwks_auth_signing_keys.countDocuments()
db.jwks_auth_signing_keys.getIndexes()
// sauvegarde OBLIGATOIRE avant drop (Gate #1 Q6) : mongoexport --uri="<uri>" --db=<nom_base> --collection=jwks_auth_signing_keys --out=jwks_<env>.json
db.jwks_auth_signing_keys.drop()
db.getCollectionNames().includes("jwks_auth_signing_keys")   // attendu : false
```

#### T4.2-P — Ports purs P2 (DEVon)
- comptes, parametrages, utilisateurs : **en parallèle**, après T4.0-c. Les ports n'étendent plus Panache ; les adaptateurs `implements IXxxRepository, ReactivePanacheMongoRepository<X>` ; les services n'appellent que des méthodes déclarées par le port.
- operations : **séquentiel**, puis T4.2-V. Record `LibelleBrutOperations` à la place de `org.bson.Document` ; injection circulaire `OperationsService` → `IBudgetAppProvider` retirée.
- Contrôle : grep `io.quarkus.mongodb.panache|org.bson` dans `business/ports` vide.

#### T4.2-V — Intégrité des écritures `budgets` V3 (DEVon, séquentiel : `communs`, puis `operations`)
1. `communs` : `ModificationConcurrenteException extends ConflictException` (409, message distinct du 409 du virement). Mapping dans `APIExceptionsHandler`.
2. `operations` :
   - champ `long version` (`@JsonIgnore`) dans `BudgetMensuel` ;
   - `replaceOne({_id, version: v}, …version: v+1)` ; `insertOne` pour un nouveau budget (E11000 → conflit) ; `$inc version` sur les mises à jour ciblées (compensation ADR-007, admin `overrideLibelles`) ;
   - filtre tolérant `$or:[{version:0},{version:{$exists:false}}]` si `v == 0` ;
   - relance bornée (**2**) du cas d'usage complet sur conflit, puis 409 ;
   - GET (F5) : n'écrit plus que pour un nouveau budget ou un report de solde M-1 changé ; sur conflit, relit et sert, sans erreur.
3. Migration **V003 `InitVersionBudgets`** (ADR-006) : `updateMany({version:{$exists:false}}, {$set:{version:0}})`, idempotente. DEVon vérifie d'abord l'absence de `@Version` natif en Mongo Panache réactif pour Quarkus 4.0.1.

#### T4.3 — Tests Phases 3 + 4 (QALvin)
- T3.3 (ci-dessus).
- Non-régression auth : T0.5 complet.
- Contexte J1 : plus de `isUserInRole` toujours vrai.
- Adaptateurs P2 (Dev Services / Testcontainers ; profil `ci-sans-mongo` respecté).
- V3 :
  - concurrence réelle (2 écritures parallèles) ;
  - relance puis 409 ;
  - E11000 à la création ;
  - GET sans écriture ;
  - V003 rejouée sans effet ;
  - `version` hors JSON ;
  - diff OpenAPI vide.
- Couverture ≥ 80 % en branches sur les classes touchées.

#### T4.3-bis — Correctif `BUG-AP004-T4.3-OIDC-TIMEOUT` (DEVon, décision 👤 Q-D option 1, 2026-11-29)
- Discovery ou JWKS OIDC qui accepte la connexion TCP sans jamais répondre : le client attend sans limite et la Lambda atteint son timeout de 15 s, d'où un 504 de l'API Gateway.
- **Attendu** : 503 générique, renvoyé en moins de 15 s.
- Correctif par une propriété Quarkus 4.0.1 standard si elle existe (limite sur la requête du client OIDC). À défaut, une garde applicative.
- Retirer le `@Disabled` d'`OidcIndisponibleTimeoutTest`. Ce test doit passer en local avec `-Pci-sans-mongo`.

#### T4.6 — Dette : couverture `ParametragesService` (hors lot, tâche séparée, décision 👤 Q-E)
- Couverture des branches à 65,4 %, sous le seuil de 80 %. Branches non couvertes : l. 58, 63-64, 104, 111, 135, toutes antérieures au plan et hors du diff P2.
- Toléré pour la PR Phases 3+4. À traiter dans une initiative séparée (QALvin).
- **Cadrage détaillé (2026-12-01) : voir la section « Lot T4.6 » ci-dessous.**

#### T4.4 — Revue de sécurité ciblée (MAINa, avant Gate #2)
- Aucune voie d'authentification hors `quarkus-oidc`.
- En-tête de trace non réfléchi tel quel.
- Message du 409 sans fuite d'information.

#### T4.5 — Documentation (DOCly, après Gate #3) ✅ réalisée 2026-11-29 (Gate #4 en attente)
- ADR-011 passe en `Acceptée` (au GO du Gate #1).
- Notes dans ADR-005 (nettoyage fait) et ADR-007 (R2 / R2 bis fermés par V3).
- `ARCHITECTURE.md` : collections, version, 409, observabilité.
- Fichier `PHASE_4_SUPPRESSIONS_A_FAIRE.md` marqué comme réalisé.
- Traçabilité du nouveau 409 dans le plan IHM 011, via la session IHM.
- Wiki backend : commit par le 👤.

### Séquencement dans la PR unique
| # | Étape | Mode | Qui |
|---|---|---|---|
| 1 | T3.2a + T3.2b (communs, pom) | séquentiel | DEVon |
| 2 | T4.0-a (4 modules) | **parallèle** par module | DEVon |
| 3 | T4.0-b + T4.0-e (communs : J1, `RequestJWTHeaderFactory`, `JwtTestSupport`, JWKS → 503) | séquentiel, après 1 | DEVon |
| 4 | **T4.0-c : suppressions** | point d'arrêt | **👤** |
| 5 | T4.2-P comptes / parametrages / utilisateurs | **parallèle** | DEVon |
| 6 | T4.2-P operations, puis T4.2-V communs, puis operations (+ V003) | séquentiel | DEVon |
| 7 | T4.4 revue, puis **Gate #2** | — | MAINa / 👤 |
| 8 | T4.3 (dont T3.3), puis **Gate #3** | parallélisable par module | QALvin / 👤 |
| 9 | T4.5 (dont T3.5), puis **Gate #4** | — | DOCly / 👤 |
| 10 | Push / PR / QUA (V003 exécutée) / contrôle corrélation / **drop QUA** / merge / tag / PROD / **drop PROD** | — | **👤** |

Parallélisation limitée aux modules feuilles (`comptes`, `parametrages`, `utilisateurs`) : toute modification de `communs` est séquentielle et suivie d'un `mvn clean install` depuis la racine.

### Risques Phases 3 + 4
| # | Risque | Mitigation |
|---|---|---|
| R11 | Perte de corrélation si API Gateway n'envoie pas `X-Amzn-Trace-Id` | Contrôle QUA ; MDC vide sans erreur |
| R12 | Fuite MDC entre invocations Lambda | Nettoyage dans le filtre de réponse + test |
| R13 | Régression auth au retrait de J0 | T0.5 complet en non-régression |
| R14 | Nouveau 409 visible par l'IHM | Relance bornée ; message distinct ; plan IHM 011 |
| R15 | V003 non jouée avant le trafic | Filtre tolérant `version` absente |
| R16 | Drop de la collection avant déploiement | Ordre imposé (étape 10), drop par le 👤 seul |
| R17 | Conflit SNAPSHOT avec une autre PR `communs` | Aucune autre PR `communs` ouverte en parallèle |

---

## Lot T4.6 — Dette de couverture `ParametragesService` (QALvin) — ✅ terminé (Gate #1 GO, Gate #2 GO, Gate #3 GO 2026-12-01 ; branches 16/18 = 88,9 %, rapport [`T4_6_TESTS_REPORT.md`](./004_reports/T4_6_TESTS_REPORT.md))

### Mesure (MAINa, 2026-12-01, `master` 8197e02)
- Commande : `mvn -B -Psonar,ci-sans-mongo clean verify -pl parametrages -am` → BUILD SUCCESS ; communs 289 tests (1 ignoré), parametrages 83 tests, 0 échec.
- Rapport : `parametrages/target/jacoco-report/jacoco.xml`, classe `ParametragesService` :
  **branches 21/30 = 70,0 %** (Sonar au Gate #3 Phases 3+4 : 65,4 %), lignes 53/55 = 96,4 %, méthodes 11/11.

| Ligne | Code | Branches manquées | Atteignable par un test ? |
|---|---|---|---|
| 57 | `getListeSSCategories() != null && !isEmpty()` | 1/4 (cas `null`) | **Oui** : catégorie active avec liste `null` |
| 62 | `c.isActif() ? "v" : "X"` (log) | 1/2 (`"X"`) | **Non** : filtre `isActif` l. 58 en amont |
| 63 | `s.isActif() ? "v" : "X"` (log) | 1/2 (`"X"`) | **Non** : seules les sous-catégories actives sont clonées (l. 115) |
| 103 | `categorie != null && categorie.isActif()` | 2/4 | **Non** : `map` ne reçoit jamais `null`, filtre `isActif` l. 58 |
| 110 | liste `!= null && !isEmpty()` | 2/4 | **Non** : déjà garanti par le filtre l. 57 |
| 126 | `return null` | (ligne) | **Non** : code mort |
| 134 | `categorie != null && categorie.isActif()` | 2/4 | **Non** : filtre `isActif` l. 115 |
| 143 | `return null` | (ligne) | **Non** : code mort |

**Constat** : 8 des 9 branches manquées sont des gardes défensives **inatteignables** par l'API publique. Par les seuls tests,
le plafond est **22/30 = 73,3 %** : l'objectif ≥ 80 % est **inatteignable sans toucher au code de production** (ou sans
appeler les méthodes privées par réflexion, à proscrire). Décision 👤 requise (Q-T1).

### Options (Q-T1)
| Option | Contenu | Branches attendues | Agents | Effort / risque |
|---|---|---|---|---|
| **T-A** | Tests seuls (cas `null` l. 57 + nominal / erreurs / limites), dérogation documentée au seuil 80 % (code mort justifié) | 22/30 = 73,3 % | QALvin | XS / nul ; seuil non atteint |
| **T-B** (reco) | DEVon retire les gardes mortes (l. 103, 110, 126, 134, 143) sans changer le comportement observable, puis QALvin complète les tests | ≈ 16/18 = 88,9 % (ternaires de log conservés) | DEVon → Gate #2 → QALvin → Gate #3 | S / faible : comportement inchangé, à prouver par les tests existants verts avant et après |
| T-C | T-B + ternaires de log simplifiés (`"v"` constant ou log sans état) | ≈ 100 % | idem | S / faible ; modifie le format d'un log DEBUG |

### Périmètre de tests (QALvin, quelle que soit l'option)
- **Fichier :** `parametrages/src/test/java/io/github/vzwingma/finances/budget/serverless/business/ParametragesServiceTest.java` (complété, pas de nouvelle dépendance ; mocks Mockito du port `IParametragesRepository`).
- **Nominal :** plusieurs catégories actives, mélange de sous-catégories actives / inactives (seules les actives clonées, parent réinjecté) ; `getCategorieById` sur une catégorie et sur une sous-catégorie ; clonage défensif (modifier le résultat ne modifie pas la source).
- **Erreurs :** `chargeCategories()` en échec (`Multi` en erreur, ex. `MongoException`) → erreur propagée telle quelle par `getCategories` et `getCategorieById` (pas de `DataNotFoundException` à tort) ; id inconnu → `DataNotFoundException`.
- **Limites :** liste de sous-catégories **`null`** (branche l. 57) ; liste vide ; dépôt vide → liste vide et `getCategorieById` → `DataNotFoundException` ; catégorie dont toutes les sous-catégories sont inactives (catégorie retournée avec liste vide : comportement actuel à figer) ; id `null` (comportement actuel à figer, sans le modifier).
- **Acceptation :** tests verts (`mvn -B -Psonar,ci-sans-mongo clean verify -pl parametrages -am`) ; branches `ParametragesService` ≥ 80 % (T-B / T-C) ou 73,3 % + dérogation écrite (T-A) ; preuve de régression (ex. retrait du filtre `isActif` l. 58 → au moins un test rouge) ; aucun `@Disabled` ajouté.

#### T4.6a — Retrait des gardes mortes (DEVon, seulement si T-B ou T-C)
- **Fichier :** `parametrages/.../business/ParametragesService.java` uniquement (méthodes privées `cloneCategorie`, `cloneSsCategorie`, et ternaires de log si T-C).
- **Acceptation :** comportement observable inchangé ; 83 tests `parametrages` verts avant QALvin ; build racine `-Pci-sans-mongo` vert ; `code-review` sans bloquant.

#### T4.6b — Tests (QALvin) : périmètre ci-dessus. Rapport : `004_reports/T4_6_TESTS_REPORT.md`.

#### T4.6c — Messages CI `ci-sans-mongo` (DEVon, Q-P5, même branche `test/ap004-t46`)
- **Fichiers :** `.github/workflows/build-on-all.yml`, `build-on-master.yml`, `build-on-tags.yml` : lignes `echo "ci-sans-mongo: Surefire exclut …"` uniquement.
- **Implémenter :** lister les **8** classes exclues par le profil `ci-sans-mongo` du `pom.xml` racine (l. 114-123), sans autre changement de workflow.
- **Hors DEVon :** `renovate.json` inchangé (customManager retiré volontairement par le 👤, 89ad412) ; note factuelle dans le plan 002 par MAINa.
- **Acceptation :** `git diff` limité aux lignes `echo` ; 8 noms identiques à ceux du pom.

---

## Organisation T4.6 + Phase 5 (validée au Gate #1 du 2026-12-01)

| Lot | Branche (depuis `master`) | PR | Agents | Gates |
|---|---|---|---|---|
| Cadrage (ce commit) | `docs/ap004-phase5-cadrage` | à ouvrir par le 👤 (ou à fusionner dans le lot docs) | MAINa | #1 |
| T4.6 | `test/ap004-t46` | 1 PR (code éventuel + tests) | DEVon (T-B/C) puis QALvin | #2 (si T-B/C), #3 |
| Phase 5 | `docs/ap004-phase5` | 1 PR (docs seules) | DOCly | #4 Phase 5, puis clôture du plan |

- **Parallélisation** : T4.6 et Phase 5 touchent des fichiers **disjoints** (`parametrages/src/**` vs `docs/ARCHITECTURE.md`, `README.md`) → exécution en parallèle possible après le GO du Gate #1, sur 2 branches. Aucune dépendance au SNAPSHOT `communs` (T4.6 ne modifie pas `communs`).
- **Ordre de merge proposé** : PR T4.6 puis PR Phase 5 (si T4.6 change la structure décrite, DOCly ajuste ; sinon indifférent). La clôture du plan 004 (T5.4) se fait dans la PR Phase 5, après le merge de T4.6.
- **Alternative** : une seule branche / PR pour les deux lots (moins de PR, mais gates mélangés code / docs).

### Risques
| # | Risque | Parade |
|---|---|---|
| R18 | T-B modifie le comportement (null / inactif) | Gardes inatteignables démontrées ci-dessus ; tests existants verts avant / après ; preuve de régression |
| R19 | Écart JaCoCo local (70,0 %) vs Sonar (65,4 %) | Critère sur le rapport local **et** sur Sonar de la PR ; écart à expliquer au Gate #3 |
| R20 | Docs re-dérivent pendant la Phase 5 (autre PR qui touche les endpoints) | Inventaire E1-E25 revérifié par DOCly sur le `master` du jour |
| R21 | Correction des verbes HTTP mal comprise comme changement de contrat | Aucun changement de code : la doc s'aligne sur le code existant ; l'IHM appelle déjà les vrais verbes |

### Questions ouvertes (Gate #1)
- **Q-T1** : T-A, T-B (reco) ou T-C ?
- **Q-P1** : branches et PR : 2 branches parallèles (reco) ou une seule ?
- **Q-P2** : `README.md` inclus en Phase 5 (E25) ? (reco : oui)
- **Q-P3** : wiki backend dans la Phase 5 (DOCly prépare, commit par le 👤) ou hors plan ?
- **Q-P4** : blocage Sonar / Dev Services (E22) toujours observé ? (sinon retrait du paragraphe)
- **Q-P5** : messages `echo` des workflows et incohérence plan 002 / `renovate.json` : tâche DEVon en Phase 5, ticket séparé, ou ignorés ?

---

## Phase 5 — Documentation : correction complète de la dérive d'`ARCHITECTURE.md` (Lot 9, DOCly) — ✅ terminée (Gate #4 GO 2026-12-01)

### Contexte (cadrage MAINa du 2026-12-01, sur `master` 8197e02)
- Périmètre initial : dérive D1 (versions, collections, verbes HTTP, ADR 003-005, Micrometer, clé API console).
  **Déjà traité** au fil des phases : collections (Phase 1), ADR 003-005 et ADR-005 `Acceptée` (Phase 0),
  Micrometer et clé API console (T4.5), version Quarkus 4.0.1 (T2.11). **Reste** : verbes et chemins HTTP,
  structure des dossiers, variables d'environnement, tests / CI, plus les dérives nouvelles listées ci-dessous.
- Chaque écart ci-dessous a été vérifié dans le code, les `pom.xml`, le template SAM et les workflows (aucune version de mémoire).
- **Hors périmètre** : wiki backend / IHM (sauf décision 👤, Q-P3), code de production, tests, workflows CI.

### Inventaire des écarts (`docs/ARCHITECTURE.md`, sauf mention)
| # | Section (ligne) | Écrit | Constaté (source) |
|---|---|---|---|
| E1 | Stack (l. 206) | Mockito `5.x` | `mockito-core` **5.25.0** (`pom.xml` racine l. 314) |
| E2 | Stack (l. 192-209) | Tableau sans runtime Lambda ni Jackson ; ligne Netty | Dépendances directes du pom racine absentes : `quarkus-amazon-lambda-rest`, `quarkus-rest-jackson`, `quarkus-rest-client-jackson`, `quarkus-test-security`, `quarkus-jacoco` ; `testcontainers-mongodb` (`operations`, `utilisateurs`) ; plugins `jandex-maven-plugin` 1.2.3, surefire 3.6.1, compiler 3.16.0. Netty n'est pas une dépendance directe (transitive) |
| E3 | Mongo (l. 683-684) | « Quarkus 3.40.1 » | `wait-queue-timeout` **toujours absent** en 4.0.1 (vérifié dans le modèle de configuration de `quarkus-mongodb-client-4.0.1.jar`) → libellé à actualiser ; `maxTime` → `maxAwaitTime` non revérifié en 4.0.1 → mention « constaté en 3.40.1, non revérifié en 4.0.1 » |
| E4 | API `operations` (l. 266-278) | `GET /{idBudget}/soldes` | `GET /budgets/v2/soldes?idCompte&mois&annee` (`BudgetsResource` l. 108-115) |
| E5 | idem | absents | `GET /budgets/v2/{idBudget}` (l. 185) et `DELETE /budgets/v2/{idBudget}` (réinitialisation, l. 216) |
| E6 | idem | `PUT /{idBudget}/etat` | **`POST`** `/budgets/v2/{idBudget}/etat?actif=` (l. 284-290) |
| E7 | idem | `GET /{idBudget}/operations/{idOperation}` | **inexistant** |
| E8 | idem | `PUT /{idBudget}/operations/{idOperation}` | **`POST`** (l. 393-398) |
| E9 | idem | `POST /compte/{idCompte}/operations/libelles/override` (ressource budgets) | **inexistant** : seul l'admin l'expose |
| E10 | idem | `POST /budgets/v2/admin/{idCompte}/operations/libelles/override` | `/budgets/v2/admin/compte/{idCompte}/operations/libelles/override` (`OperationsAPIEnum.OPERATIONS_LIBELLES_OVERRIDE`) |
| E11 | API `utilisateurs` (l. 291) | `GET /utilisateurs/v2` (profil) | **inexistant** : seuls `/lastaccessdate` et `/preferences` |
| E12 | API (toutes) | `/_info` absent des tableaux ; rôle « – » pour `parametrages` | `GET <base>/_info` `@PermitAll` ×4 (`RootAPIResource`) ; catégories en `@PermitAll` explicite |
| E13 | Structure (l. 154, 159) | `UtilisateursDatabaseAdaptor`, `ComptesDatabaseAdaptor` | `UtilisateurDatabaseAdaptor`, `ComptesDatabaseAdaptator` (nom réel, faute comprise) |
| E14 | Structure (l. 105) | `AbstractAPIResource` « Endpoint GET /info » | `/_info` |
| E15 | Structure (l. 64, 122) | `api/spi/codecs/ComptePanacheCodec` | `communs/.../spi/codecs/ComptePanacheCodec` ; codecs modules : `comptes/business/model/RegisterPanacheCodecs`, `utilisateurs/config/codec/` |
| E16 | Structure `communs` | absents | `config/ApiEnumJsonCustomizer`, `config/ClockConfig` (ADR-004), package `migrations/` (`MongoMigrationRunner`, `MigrationRepository`, `MigrationRecord`, `MigrationReflectionConfig`, `scripts/V001…V003`), `data/abstrait/` |
| E17 | Structure `operations` | absents | `api/enums/ComptesApiUrlEnum`, `ParametragesApiUrlEnum` ; record `business/model/operation/LibelleBrutOperations` (P2) ; filtres `ComptesRestClientMetricsFilter`, `ParametragesRestClientMetricsFilter` |
| E18 | Hexagonal (l. 51-94) | Ports sans précision | **Ports purs P2** (ADR-011, Phase 4) non décrits : `IXxxRepository` n'étendent plus Panache, adaptateurs `implements IXxxRepository, ReactivePanacheMongoRepository<X>`, aucun `org.bson` / Panache dans `business/ports`, verrouillé par `PortsPursArchitectureTest` ×5 |
| E19 | Variables d'env. (l. 217-227) | `DATABASE_URL`, `DATABASE_NAME` variables Lambda | Ce sont des **paramètres SAM** (`DatabaseUrl`, `DatabaseName`) → `QUARKUS_MONGODB_CONNECTION_STRING` (suffixe `&ssl=true&authSource=admin&retryWrites=true&w=majority`) et `QUARKUS_MONGODB_DATABASE` (`sam.native.template.yaml` l. 47-53) ; `APP_CONFIG_URL_BACKENDS` posé sur `operations` seulement (l. 117) ; `DISABLE_SIGNAL_HANDLERS` absent du tableau ; défaut `%prod` de la base = `database` |
| E20 | Tests (l. 749-764, 771-775) | `ci-sans-mongo` exclut « exactement cinq classes » ; « ces cinq classes n'ont pas été validées » | **8 classes** (`pom.xml` l. 114-123 : + `TestV003InitVersionBudgetsMongo`, `BudgetVersionMongoTest`, `BudgetRestVersionMongoTest`) ; 23 tests Mongo verts en local au Gate #3 Phases 3+4 ; commandes Mongo réel à compléter |
| E21 | Tests (l. 789) | `-Dtest=BudgetServiceTest#testGetBudget` | méthode inexistante (ex. réel : `testGetBudgetActifSurCompteActif`) |
| E22 | Tests (l. 756-758) | blocage Sonar « à confirmer par un run CI complet avec Docker » | statut à confirmer par le 👤 (Q-P4) avant réécriture ou retrait |
| E23 | Déploiement (l. 860-884) | QUA / PROD seulement | `build-on-all.yml` : build JVM `-Pci-sans-mongo` sur toute branche hors `master`/`v**` ; Sonar : `install communs -DskipTests` puis `verify -Psonar,ci-sans-mongo` |
| E24 | Ressources (l. 948) | lien `.github/copilot-instructions.md` | **fichier absent** (`.github/` ne contient que `plans/`, `workflows/`) → lien cassé |
| E25 | `README.md` l. 153 | « Surefire exclut cinq classes » | 8 classes (même source que E20) |

**Sans écart (vérifié)** : Quarkus 4.0.1, Java 25 (`maven.compiler.release`), Mandrel `jdk-25` (workflows), version applicative 26.0.0-SNAPSHOT, Lombok 1.18.48, JaCoCo 0.8.16, `MemorySize` 256, `Timeout` 15, index ADR 001-011 (fichiers et statuts), `/_info` ADR-008, collections, timeouts Mongo, image `mongo:7.0`, base dev `v12-app-dev`, `renovate.json` sans `customManager` (le texte d'`ARCHITECTURE.md` est juste).

**Hors DOCly, signalés** : messages `echo` « ci-sans-mongo: Surefire exclut … » des 3 workflows (`build-on-all`, `build-on-master`, `build-on-tags`) qui ne listent que 5 classes (E20) ; plan 002 indique un `customManager` Renovate ajouté, absent de `renovate.json` (Q-P5).

**Point à confirmer par le 👤 (relevé par DOCly, Gate #4)** : `build-on-tags.yml` se déclenche sur **tout** tag (`tags: '*'`), pas seulement `v*`. Non modifié dans le plan 004.

### Critères de réussite
1. E1 à E25 corrigés, ou explicitement écartés par le 👤 au Gate #1 (trace dans le journal).
2. Chaque chemin et verbe HTTP d'`ARCHITECTURE.md` correspond à un `@Path` + verbe de `*Resource` / `*APIEnum` (contrôle croisé par MAINa au Gate #4).
3. Aucune version citée sans source dans un `pom.xml` / workflow / template SAM.
4. Liens relatifs d'`ARCHITECTURE.md` et `README.md` résolus (aucun fichier absent).
5. Aucune modification de code, de test ni de workflow ; wiki selon Q-P3.

### Tâches
#### T5.1 — Corriger `docs/ARCHITECTURE.md` (DOCly)
- **Fichier :** `docs/ARCHITECTURE.md` uniquement.
- **Couvrir :** E1 à E24 ; réécriture ciblée des sections concernées, sans refonte du reste.
- **Acceptation :** critères 1 à 4 ; diff limité aux sections listées.

#### T5.2 — Corriger `README.md` (DOCly)
- **Fichier :** `README.md` ; **Couvrir :** E25 et tout chemin / verbe HTTP éventuellement repris du tableau d'`ARCHITECTURE.md`.

#### T5.3 — Wiki backend (DOCly, **seulement si Q-P3 = oui** ; commit par le 👤)
- `gestion-budget-serverless.wiki` : pages citant les endpoints ou versions corrigés ; historique d'architecture (clôture plan 004).

#### T5.4 — Clôture du plan 004 (MAINa, après Gate #4 Phase 5)
- Statut du plan → 🏁 Clôturé, index `.claude/plans/README.md`, critère global 7 coché.

> ADR-005 → `Acceptée` : **fait** (Phase 0, 896e0bd). Aucun nouvel ADR (aucune décision d'architecture).

---

## Résumé par agent

| Agent | Phases | Livrables |
|---|---|---|
| 🔵 DEVon | 0, 1, 2, 3, 4 | Code + preuves `mvn clean install` |
| 🟢 QALvin | 0, 1, 2, 4 | Tests attaque JWT, non-régression, Dev Services, couverture ≥ 80 % |
| 🟠 ARCos | 3, 4 | Comparatif observabilité (fait), cadrage Phase 4 J/P/V (fait) |
| 🟣 DOCly | 5 (+ ADR-005) | ARCHITECTURE.md, ADR, wikis |

## Dépendances

```
Phase 0 (hotfix) ──► Phase 1 ──► Phase 2 ──► [Phase 3 + Phase 4 : PR unique] ──► Gate #1 (T4.6 + Phase 5)
                                                                                   ├──► T4.6 (DEVon si T-B/C → QALvin) ──┐
                                                                                   └──► Phase 5 (DOCly) ─────────────────┴──► clôture plan 004
```
Phases 3 et 4 dans une même PR, avec des gates communs (séquencement dans la section Phases 3 + 4).
Chaque phase : Gate #2 (code) → Gate #3 (tests) ; Gate #4 global en fin de plan. Republier `communs` avant les modules.

## Critères de succès globaux

1. Jeton non signé / forgé / expiré → 401 (test automatisé) ; aucune indisponibilité d'auth à la rotation des clés Google.
2. `grep "eyJ"` vide sur logs QUA.
3. Requêtes `budgets` en IXSCAN.
4. 0 classe dupliquée parmi les 7 listées.
5. p95 création d'opération QUA mesuré avant/après Phase 2.
6. Build natif + déploiement QUA verts à chaque phase ; contrat API inchangé.
7. ✅ `docs/ARCHITECTURE.md` aligné avec le code (Phase 5, E1-E25, Gate #4 GO 2026-12-01) ; ADR-005 `Acceptée` (statut final).

## Plan d'exécution

- Phase 0 : démarrée 2026-10-25 (autorisation 👤 Gate #0). Gate #2 en attente.
- Phase 1 : après GO Gate #1 + Gate #3 Phase 0 + validation QUA du hotfix.
- Phases suivantes : après Gate #3 de la phase précédente.

---

## Clôture du plan 004 (T5.4, 2026-12-01) — points restant à la charge du 👤

- **Fusion, dans l'ordre** : `docs/ap004-phase5-cadrage` → `test/ap004-t46` → `docs/ap004-phase5` (push et PR par le 👤 ; aucun agent ne pousse ni ne fusionne).
- **Tags PROD** : `build-on-tags.yml` se déclenche sur tout tag (`tags: '*'`), pas seulement `v*` : à confirmer (voulu ou à restreindre).
- **Plan 002** : décision sur son statut (clôturer, abandonner ou reprendre) ; `customManager` Renovate retiré par 89ad412 (note factuelle 17ffaad).
- **Wikis** : commit du wiki backend (`Conception-globale`, `Conception-µS-Operations`, `Conception-µS-Utilisateurs`, `Opérations-sur-AWS`) et du wiki IHM (`Historique-de-l'Architecture.md`).
- **Rappels des phases précédentes (hors agents)** : contrôles QUA (V003 avant trafic, corrélation `awsTraceId`, `kid` réel, cold start) ; drop `jwks_auth_signing_keys` QUA puis PROD après `mongoexport` ; plan IHM 010 (401) avant PROD ; textes 409 / 503 à reporter dans le plan IHM 011.

## 🚦 Journal des gates

| Gate | Date | Objet | Décision | Notes |
|---|---|---|---|---|
| #0 | 2026-10-25 | Choix trajectoire (revue ARCos) | ✅ GO | A puis B (B en 2 temps, contrat/propriété hors périmètre immédiat), pas de C ; Lot 0 autorisé avant Gate #1 ; montants Double hors plan ; observabilité à évaluer |
| #2 (Phase 0) | 2026-10-25 | Validation code hotfix JWT | 🔁 AJUSTER | code-review : 3 bloquants (`@Blocking` inopérant sur `@PreMatching`, pas de refresh sur `kid` inconnu, pas de backoff/single-flight). Décision 👤 : bascule immédiate `quarkus-oidc` (T0.6, Lot 6 avancé), repli `smallrye-jwt` si inadapté. Cache 1 h / 30 s validé si mécanisme maison reste nécessaire. security-review obligatoire avant re-présentation |
| #1 | 2026-10-25 | Validation plan 004 + ADR-005 | ✅ GO | ADR-005 → `Acceptée` (principe), choix final par essai. Commit par DEVon uniquement après GO explicite Gate #2 (commit `docs` séparé : plan, ADR, index). Aucun push sans accord. Déploiement QUA avant PROD + test de connexion réel après cold start |
| — | 2026-10-25 | Compléments 👤 Phase 0 | ℹ️ Décision | Fichiers JWT maison laissés jusqu'à Phase 4 ; collection `jwks_auth_signing_keys` + refresh `/_info` retirés de l'usage (drop/suppression par 👤) ; périmètre tests T0.5 (a)-(d) précisé |
| #2 (T0.6) | 2026-10-25 | Validation code bascule `quarkus-oidc` | 🔁 AJUSTER (léger) | security-review : 0 vulnérabilité ≥ 8/10. code-review : 10 constats. Décisions 👤 : 401 conservé, IHM adaptée (T0.7, non démarrée) ; discovery OIDC conservée + timeouts si compatibles, cold start mesuré en QUA ; 401 sur `@PermitAll` accepté ; suppressions Phase 4 par le 👤 (inventaire `PHASE_4_SUPPRESSIONS_A_FAIRE.md`). À corriger : email requis + `email_verified` dans `JwtRolesAugmentor` (+ test), `encodeJWT` sans padding, `@Deprecated` sur `IParametrageAppProvider.refreshJwksSigningKeys`. Aucun commit |
| #2 (T0.6) | 2026-10-25 | Validation code après ajustement | ✅ GO | Build SUCCESS (communs : 4 erreurs Mongo sans Docker, préexistantes ; autres modules verts) ; `TestJwtRolesAugmentor` 6/6 ; `connection-timeout=3S`, `connection-delay=4S`, discovery conservée. 2 commits DEVon (code + docs), sans push ni PR. T0.7 sortie vers le plan IHM 010. Suite : QALvin T0.5 (test e2e, cas `JsonValue` pour `email_verified`) |
| #3 (T0.5) | 2026-10-26 | Validation tests sécurité | 🔁 AJUSTER | 84 tests ajoutés, couverture sécurité ≥ 83 % en branches, régression détectée. Défaut 1 (jeton complet dans les logs `OidcProvider` WARN) → catégorie passée en ERROR (fix bc15842). Défaut 3 → augmentor durci (`JsonValue`/`JsonString`). **Défaut 2 conservé (décision 👤)** : JWKS injoignable → 500 au lieu de 401, limite connue (voir ci-dessous). Les 4 tests `@Disabled` BUG sont réactivés par QALvin |
| #3 (T0.5) | 2026-10-26 | Validation tests après ajustement | ✅ GO | BUILD SUCCESS, 0 échec, 0 test « BUG AP004 » ignoré (communs : 4 erreurs Mongo sans Docker, préexistantes). `JwtRolesAugmentor` : 100 % lignes / 97 % branches. Tests de fuite rouges sans le correctif. Commits bc15842, b8ff152, 783fc3a. Push et PR faits par le 👤 ; pas de merge, pas de PROD. Suite : DOCly, phase doc limitée à la Phase 0 |
| #4 (Phase 0) | 2026-10-26 | Validation doc + clôture Phase 0 | ✅ GO | `ARCHITECTURE.md` (sécurité, versions, ADR 003-005), ADR-005 `Acceptée` (896e0bd), rapport de tests harmonisé (f5dc86e). Wikis modifiés, commités par le 👤. Restent hors gate : merge PR #220, QUA (cold start, natif, `kid`), plan IHM 010 avant PROD. Phase 1 lancée en parallèle de la QUA, sur une branche distincte depuis `master`, sans toucher à la sécurité/OIDC |

| #1 (Phase 1) | 2026-10-26 | Cadrage Phase 1 (ARCos) + options | ✅ GO | Options A3 / B2 / C3 / timeouts dans le bloc Mongo. Q1 plan sur `fix/securite-jwt-lot0` ; Q2 #220 mergée d'abord, pas de QUA Phase 1 avant ; Q3 F3 → 200 ; Q4 406/400 ; Q5 requête PROD lancée par le 👤 (T1.1b-ID et T1.1c bloqués) ; Q6 404 ; Q7 tier Atlas inconnu (pool 10) ; Q8 REST en Phase 2 ; Q9 limite 24 mois ; Q10 index login non unique. ADR-006 et ADR-007 en `Proposée` |
| #2 (Phase 1) | 2026-10-26 | Code tâches non bloquées (1er passage) | 🔁 AJUSTER | Revue : dernierAcces/fuseau, compensation (perte de ligne), ordre des migrations, ECHEC sur finalisation, timeout V002, compensation pleine. Bail : limite documentée (ADR-006) ; 404 compte inconnu ; `wait-queue-timeout` abandonné (absent de Quarkus 3.40.1) ; plan IHM T1.5 (= IHM 011) |
| #2 (Phase 1) | 2026-10-29 | 2e passage | 🔁 AJUSTER | Points 1-4, 6. Point 5 (soldes depuis l'instantané) accepté = R2 (ADR-007) ; V002 : ECHEC + rejeu accepté (ADR-006) |
| #2 (Phase 1) | 2026-10-29 | 3e passage | 🔁 AJUSTER | Finalisation à 0 document → arrêt de chaîne ; virement `etat == null` → 400 avant écriture ; mineurs |
| Q5 | 2026-10-29 | Format des `_id` en PROD (requête 👤) | ℹ️ Résultat | `mois` stocké en texte ; 1023 budgets, tous `_id` string ; ex. `inglivretA_2014_12` ; 0 `_id` hors `/^.+_[0-9]{4}_[0-9]{2}$/` (1re requête `$facet` non concluante, refaite plus simple). **T1.1b-ID et T1.1c débloqués** |
| #2 (Phase 1) | 2026-10-29 | 4e passage (inclut T1.1b-ID + T1.1c) | 🔁 AJUSTER | Absence ≠ erreur technique (jamais de budget vierge sur erreur Mongo), lectures constantes pour un écart de k mois, garde `mois` null. Décisions 👤 : **repli défensif par champs retiré** ; écart > 24 mois → **solde du dernier budget repris** (vierge à 0 si nouveau compte) ; réinsertion `$push` **conservée** (cas résiduel documenté dans ADR-007) |
| #2 (Phase 1) | 2026-10-29 | 5e passage | 🔁 AJUSTER | Relecture de M-1 avant clôture, `DonneeCorrompueException` (500), log debug null-safe, mode dégradé sur M-1, R5 (404 absence / 503 Mongo) |
| #2 (Phase 1) | 2026-10-29 | 6e passage | 🔁 AJUSTER | Mode dégradé réservé à l'affichage (virement : échec + compensation), rattrapage limité aux `MongoException`, R10 : toute `MongoException` → 503, R2 bis accepté (ADR-007) |
| #2 (Phase 1) | 2026-10-30 | 7e passage | ✅ GO | BUILD SUCCESS ; revue sans régression ; `MongoClientException` générique → 503 et repli à 503 validés. Branche poussée par le 👤 |
| #3 (Phase 1) | 2026-10-30 | Validation tests T1.3 | ✅ GO | Tests d'intégration Mongo réels en CI (Testcontainers `mongo:7.0`) : migrations 9+15+3, operations 19/19, utilisateurs 3/3. `maxTime` inopérant retiré (limite : read-timeout 8 s). `*MongoTest` exclus des builds natifs master/tags (décision 👤). Couverture `OperationDatabaseAdaptor` 77,8 % (Sonar, acceptée) ; autres classes ≥ 84 % |
| — | 2026-10-30 | Merge et déploiement | ℹ️ | La PR #224 avait été mergée avant le correctif Testcontainers : le natif master était rouge et QUA non déployé. Corrigé par la PR #225 (Sonar OK ; #224 avait échoué sur `new_reliability_rating` = C). **Déploiement QUA sur PR** : après la relance du job natif Utilisateurs (`gh run rerun 41076750284 --failed`, échec passager de résolution Maven), « Deploy Lambda on QUA » est passé en success avant le merge de #225. C'est le **fonctionnement normal et voulu** du workflow `build-on-master.yml` : toute PR dont les builds natifs sont verts est déployée en QUA (confirmé par le 👤 le 2026-11-02 ; même comportement observé sur #226). Il n'avait été sauté au premier passage de #225 qu'à cause du job en échec. Q7 : MongoDB Atlas confirmé (tier non précisé) |
| #4 (Phase 1) | 2026-10-30 | Documentation + clôture Phase 1 | ✅ GO | `ARCHITECTURE.md` (migrations, MongoDB Atlas, collection `operations` corrigée, codes HTTP, CI), ADR-006/007 → `Acceptée`, renvoi ADR-002 → ADR-006 (3da2da2). Wikis backend et IHM modifiés (commit par le 👤). Écart R5 relevé → T1.6 |
| T1.6 | 2026-10-31 | Mini-gate reliquat R5 | ✅ GO | cfdf0a9 : `/soldes` et `/intervalles` erreur Mongo 404 → 503, autre erreur 404 → 500, absence 200 + `[]` conservée. BUILD SUCCESS, operations 178, 0 échec, +14 tests ; code-review low sans régression ; security : rien. PR #226 (merge par le 👤 après CI, avant la PR docs). **Phase 1 clôturée.** Contrôle QUA (logs `[MIGRATIONS]`, index) reporté par le 👤 |
| #0 (Phase 2) | 2026-11-20 | Cadrage Phase 2 (ARCos) | ✅ GO | A3, B1 + B2, C2 (fault-tolerance, 1 retry restreint, connexion 1,5 s / lecture 4 s), `ResponseExceptionMapper` (404 / 401 / 503), parallélisation, D1 (catégories, TTL 1 h). Codes HTTP 404 / 503 validés. Une seule PR. Mesure QUA par le 👤 (logs uniquement). `OpenAPIConfig.version` alignée. Suppressions de fichiers par le 👤 (question posée au Gate #2). ADR-009 `Proposée` |
| #1 (Phase 2) | 2026-11-20 | Validation du plan + ADR-009 | ✅ GO | ADR-009 → `Acceptée`. Branche d'implémentation `feat/ap004-phase2`, créée depuis `docs/ap004-phase2` (une seule PR, non poussée seule). T2.10 : traçabilité dans la Phase 2 du plan IHM 011. Ligne 405 d'`ARCHITECTURE.md` conservée. Retrait de l'exclusion `*MongoTest` du natif tenté en T2.3 (vérifié par la CI). **T2.0 seul**, puis arrêt : push, déploiement QUA et mesure « avant » par le 👤 avant T2.1 |
| T2.0 | 2026-11-20 | Instrumentation livrée | ℹ️ | 5bc90cb poussé par le 👤. **Décision 👤 : enchaîner T2.1 à T2.7 sans attendre la mesure « avant ». La baseline « avant » n'est PAS encore mesurée** : le 👤 la fera, ou décidera séparément, sur le déploiement QUA de 5bc90cb ou d'un équivalent. Si elle n'est jamais mesurée, la comparaison avant/après du p95 de T2.9 ne sera pas possible |
| #2 (Phase 2) | 2026-11-22 | Revue du code Phase 2 | 🔧 AJUSTER | Décisions 👤 : (1) **Docker obligatoire accepté** pour les tests de `parametrages` et `utilisateurs` (Dev Services MongoDB) ; (2) **4xx de l'aval → 503 sans retry** (401 compris : plus de `UserNotAuthorizedException` en sortie d'un client REST inter-services) ; (3) **suppressions de fichiers faites par le 👤 avant T2.8** (aucun agent ne supprime) ; (4) **CLAUDE.md mis à jour en T2.11**. Corrections DEVon : id de compte extrait par le suffixe `_AAAA_MM` depuis la fin (ids avec `_`) ; intercepteur et métriques HTTP sans réflexion (natif) avec repli ; copie défensive des catégories en cache ; catégorie de log des métriques fixée à INFO ; test `/q/openapi` (4 modules). |
| #2 (Phase 2) | 2026-11-27 | Validation code (2e passage) | ✅ GO | Corrections 1/2/4/6/7/8 + retrait du bloc resources + doublon REST-METRIC. Commit 4cfbc36 conservé tel quel. Code mergé sur master par le 👤 (PR #233/#234/#235) avant T2.8 ; master depuis en Quarkus 4.0.1 (#237, #240) et #239 |
| #3 (Phase 2) | 2026-11-27 | Validation tests T2.8 | ✅ GO | 74 tests ajoutés, 871 tests verts, couverture des classes de la Phase 2 ≥ 81 % branches, régression prouvée (mapper, retry). PR #241 mergée, CI verte sur Quarkus 4.0.1 (OIDC, Mongo, natif) |
| T2.10 / T2.11 | 2026-11-27 | Documentation Phase 2 | ℹ️ Réalisées, **Gate #4 en attente** | `ARCHITECTURE.md`, ADR-008 / ADR-009, `.claude/CLAUDE.md`, README, index, wiki backend `Conception-globale.md` (commit par le 👤). Traçabilité IHM : texte à ajouter au plan IHM 011 fourni en T2.10 |
| #4 (Phase 2) | 2026-11-27 | Documentation + clôture Phase 2 | ✅ GO | **Phase 2 clôturée.** Décision actée : exclusion `*MongoTest` (et tests de migration Mongo) maintenue en CI via le profil Maven `ci-sans-mongo` (commit 4de9e84 du 2026-11-23, compte 👤), donc le retrait tenté en T2.3 n'est pas appliqué, sans tâche DEVon. Le 409 du virement reste un cas rare (rejeu ou doublon) : l'IHM génère l'id d'opération côté client (uuid v7, `OperationDetailPage.extservices.ts:27`). PR docs et wiki backend poussés / commités par le 👤. Le texte T2.10 doit être injecté dans le plan IHM 011 via la session IHM |
| #0 (Phase 3) | 2026-11-28 | Cadrage observabilité (ARCos T3.1) | ✅ GO | O1 (retrait OTel) + corrélation `X-Amzn-Trace-Id` (MDC `awsTraceId`, regex stricte, propagation par operations) ; O4 reportée ; #55278 `false` explicite (P2) ; pas de T3.0 ; pas de X-Ray. **PR unique Phases 3 + 4** (`feat/ap004-phase3-4` depuis `docs/ap004-phase3`). ADR-010 `Proposée` |
| — | 2026-11-28 | Cadrage Phase 4 (ARCos) | ℹ️ | Reco J1 / P2 / V3 + V003 ; Hibernate Validator reporté ; `@ConfigMapping` abandonné ; virement transactionnel retiré. Inventaire des suppressions refait (ancien fichier périmé). ADR-011 `Proposée` |
| #1 (Phases 3 + 4) | 2026-11-28 | Validation du plan + ADR-010 / ADR-011 | ✅ GO | « ok pour tout » : Q1 J1 ; Q2 P2 ; Q3 V3, 2 relances, 409 « modification concurrente » accepté (trace IHM 011 à prévoir) ; Q4 V003 + filtre tolérant ; Q5 Hibernate Validator reporté, `@ConfigMapping` et virement transactionnel abandonnés ; Q6 drop `jwks_auth_signing_keys` QUA puis PROD après déploiement, par le 👤, **`mongoexport` avant : oui** ; Q7 suppressions en milieu de PR (après T4.0-a/b, avant T4.2) ; **Q8 JWKS Google injoignable → 503 dans ce lot** (T4.0-e, lève le défaut 2 de la Phase 0) ; Q9 GET sans écriture (cas courant) OK ; Q10 `overrideLibelles` : 409 après relance. ADR-010 / ADR-011 → `Acceptée`. Branche `feat/ap004-phase3-4` depuis `docs/ap004-phase3`. DEVon : étapes 1 à 3, puis arrêt au point n° 1 |
| T4.0-c | 2026-11-28 | Point d'arrêt n° 1 (suppressions) | ℹ️ Fait par le 👤 | 23 fichiers supprimés et commités par le 👤 (9ec230f), grep de contrôle vide. Décisions 👤 : **corps du 503 OIDC en texte brut (gardé)** ; **QALvin couvre en T4.3 la propagation MDC `awsTraceId` vers le client REST et le nettoyage du MDC après un 503 OIDC**, en plus de T3.3 |
| #2 (Phases 3 + 4) | 2026-11-28 | Validation code (étapes 1 à 6) | ✅ GO | Commits fbba1ee, dc9e69d, e65ae82, 9ec230f (👤), 8c6585b, c6f9f46, b58be83, 828da99. Build `-Pci-sans-mongo` vert, OpenAPI identique. Non vérifié : Mongo réel, V003, natif. Revue T4.4 : 0 bloquant (code-review medium : 1 important sur le plan, corrigé ; nits doc → T4.5). Décisions 👤 : **Q-A** relance `overrideLibelles` par budget OK ; **Q-B** GET budget inactif / premier mois sans écriture OK ; **Q-C** push de la branche par le 👤 (sans PR) après T4.3, **run CI vert natif + Mongo exigé avant Gate #3**. Suite : QALvin T4.3 |
| T4.3 | 2026-11-29 | Tests livrés (d01fcd7) | ℹ️ | 1002 tests, 0 échec (`-Pci-sans-mongo`), couverture ≥ 80 % en branches sur les classes touchées sauf `ParametragesService` (65 %, dette antérieure), régression prouvée. Tests Mongo non exécutés par QALvin en local (Docker absent) : branche poussée par le 👤 pour la CI. *(Décompte corrigé le 2026-11-29 : 23 tests Mongo, et non 25 : 4 V003 + 17 `BudgetVersionMongoTest` + 2 `BudgetRestVersionMongoTest`.)* Décisions 👤 : **Q-D** `BUG-AP004-T4.3-OIDC-TIMEOUT` corrigé dans ce lot (T4.3-bis) ; **Q-E** `ParametragesService` toléré, tâche séparée T4.6. Gate #3 après un run CI vert, natif et Mongo |
| #3 (Phases 3 + 4) | 2026-11-29 | Validation tests T4.3 | ✅ GO | Gate #3 Phases 3+4 : GO du user (2026-11-29), 23 tests Mongo locaux verts, CI native + sans Mongo verte sur 2e1b8a9 (PR #244). Suite : T4.5 (DOCly), puis Gate #4 |
| T4.5 | 2026-11-29 | Documentation Phases 3 + 4 | ℹ️ Réalisée, **Gate #4 en attente** | `ARCHITECTURE.md` (409 verrou optimiste, V003, OIDC 503, corrélation `awsTraceId`, mentions Micrometer / JWT maison corrigées), ADR-011 aligné (corps « Acceptée » + note de mise en œuvre), notes ADR-001 / 003 / 005 / 007 / 009, `PHASE_4_SUPPRESSIONS_A_FAIRE.md` marqué, plan 001 T8.1 clôturé, `.claude/CLAUDE.md`, wiki backend (commit par le 👤). Reste hors gate (👤) : V003 en QUA avant trafic, contrôle QUA de la corrélation, drop `jwks_auth_signing_keys` QUA puis PROD, texte 409 dans le plan IHM 011 |
| #4 (Phases 3 + 4) | 2026-12-01 (consigné) | Documentation + clôture Phases 3 + 4 | ✅ GO | Déclaré par le 👤 dans la demande de cadrage du 2026-12-01 (Gate #3 validé, Gate #4 clôturé, wiki commité). PR #244 / #246 mergées le 2026-11-29. Contrôles QUA et drop `jwks_auth_signing_keys` : 👤 uniquement, hors agents |
| — | 2026-12-01 | Cadrage T4.6 + Phase 5 (MAINa) | ℹ️ Gate #1 en attente | Branche `docs/ap004-phase5-cadrage` depuis master 8197e02. T4.6 : `ParametragesService` 21/30 branches (70,0 %) en local, 8 branches manquées sur 9 inatteignables (gardes mortes) → plafond 73,3 % par les tests seuls ; options T-A / T-B (reco) / T-C. Phase 5 : 25 écarts vérifiés (E1-E25), dont verbes et chemins HTTP, structure, variables d'environnement, `ci-sans-mongo` (8 classes et non 5), lien cassé. Questions Q-T1, Q-P1 à Q-P5. Aucun agent lancé |
| #1 (T4.6 + Phase 5) | 2026-12-01 | Validation du cadrage T4.6 + Phase 5 | ✅ GO | **Q-T1 = T-B** (DEVon retire les gardes mortes sans changer le comportement, ternaires de log conservés ; cible ≈ 88,9 % branches), puis QALvin. **Q-P1** : 2 branches parallèles `test/ap004-t46` et `docs/ap004-phase5`, créées depuis `docs/ap004-phase5-cadrage` (3385d7f + ce GO), le cadrage n'étant pas encore sur `master`. **Q-P2** : `README.md` inclus. **Q-P3** : wiki backend inclus (DOCly modifie, le 👤 commite). **Q-P4** : blocage Sonar / Dev Services (E22) n'est plus observé → paragraphe retiré. **Q-P5** : tâche DEVon **T4.6c** sur `test/ap004-t46` : `echo` des 3 workflows (8 classes) ; incohérence plan 002 / `renovate.json` constatée par MAINa : `customManager` ajouté (27d4d0e) puis **retiré par le 👤** (89ad412 « rollback renovate », 2026-07-08, avec le contrôle CI) → `renovate.json` non modifié, plan 002 corrigé factuellement (note), décision sur son statut au 👤 |
| #2 (T4.6) | 2026-12-01 | Validation code T4.6a + T4.6c | ✅ GO | `ParametragesService` : gardes mortes retirées (comportement inchangé), branches 21/30 → 15/18 ; `echo` des 3 workflows à 8 classes. `mvn -Pci-sans-mongo clean install` vert (communs 289, parametrages 83, utilisateurs 93, comptes 170, operations 394, 0 échec). Revue manuelle MAINa : 0 bloquant, sécurité sans objet. Commits 76c2199, 26581b9 (`test/ap004-t46`). **Q-D3** : Javadoc de `PortsPursArchitectureTest` ×5 (« ADR-010 / P2 » cité à tort) corrigée par DEVon sur la même branche, sans changement d'assertion. Suite : QALvin T4.6b |
| #4 (Phase 5) | 2026-12-01 | Documentation Phase 5 (T5.1-T5.3) | ✅ GO | E1-E25 corrigés (`ARCHITECTURE.md`, `README.md`), endpoints recontrôlés par MAINa contre `*Resource` / `*APIEnum`. **Q-D1** : corrections hors inventaire de DOCly conservées (Quarkus REST, ports de dev, Micrometer retiré du README, wiki `Conception-µS-Operations`, `Opérations-sur-AWS`, `Conception-globale`). **Q-D2** : entrée « Historique de l'Architecture » dans le wiki IHM (DOCly modifie, le 👤 commite). Wiki backend commité par le 👤. **Point à confirmer par le 👤** : `build-on-tags.yml` se déclenche sur tout tag (`tags: '*'`), et non `v*` comme l'indiquait l'ancienne doc ; rien changé dans ces PR. T5.4 (clôture du plan) après le Gate #3 de T4.6 |
| #3 (T4.6) | 2026-12-01 | Validation tests T4.6b | ✅ GO | `ParametragesServiceTest` 7 → 19 tests ; `parametrages` 95 tests, 0 échec ; `ParametragesService` branches **16/18 = 88,9 %**, lignes 50/50 (2 branches restantes = ternaires de log conservés, T-B) ; mutations `isActif` : 2 puis 5 tests rouges, code restauré ; `mvn -Pci-sans-mongo clean install` vert (communs 289, parametrages 95, utilisateurs 93, comptes 170, operations 394). Commits cdf01ae, ce233d3 (`test/ap004-t46`), rapport `004_reports/T4_6_TESTS_REPORT.md` |
| T5.4 | 2026-12-01 | Clôture du plan 004 | 🏁 Clôturé | Statut, critère global 7 et index mis à jour. Reste au 👤 : voir « Clôture du plan 004 » |

### ⚠️ Dette et limites connues (Phase 2)

- **Pire cas Mongo de 16 s accepté** (décision 👤, Q8) : il dépasse les 15 s de la Lambda ; hors périmètre de la Phase 2, aucun correctif prévu.
- **Risque : ajout futur d'une méthode de client REST sans la liaison d'intercepteur.** Une méthode de `IComptesServiceProvider` / `IParametragesServiceProvider` sans `@TraductionErreursServiceDistant` n'a ni traduction des timeouts et connexions refusées (donc pas de 503 typé ni de retry ciblé), ni `[REST-METRIC]` d'échec de transport. Aucun garde-fou automatique (test ou règle de build) à date : documenté dans `ARCHITECTURE.md` (sections Appels inter-services et Conventions) et dans la note de mise en œuvre de l'ADR-009.
- **Exclusion des `*MongoTest` du natif non retirée (décision actée au Gate #4, commit 4de9e84)** : le profil `ci-sans-mongo` est toujours utilisé par les builds natifs (master, tags) et exclut les 5 classes Mongo réelles ; Docker requis pour les `@QuarkusTest` hors `ci-sans-mongo` (Dev Services, décision 👤 Gate #2).
- **Exclusion des `*MongoTest` du natif non retirée (décision actée au Gate #4, commit 4de9e84)** : le profil `ci-sans-mongo` est toujours utilisé par les builds natifs (master, tags) et exclut les 5 classes Mongo réelles ; Docker requis pour les `@QuarkusTest` hors `ci-sans-mongo` (Dev Services, décision 👤 Gate #2).

- **`@OpenAPIDefinition` non appliquée au schéma généré** (tags, contact, licence absents de `/q/openapi`). Défaut **préexistant**, hors périmètre de la Phase 2 : à traiter dans un ticket séparé, ne pas corriger ici. Le test `OpenApiSchemaVersionTest` ne vérifie que `info.version`.

### ⚠️ Limites connues (Phase 1)

- **Agrégation des libellés (`OperationDatabaseAdaptor.getLibellesOperations`) bornée par le `quarkus.mongodb.read-timeout=8S` du client uniquement** : aucune limite côté serveur (`maxTime` retiré, car `AggregateOptions.maxTime` est appliqué comme `maxAwaitTime` par quarkus-mongodb-client 3.40.1 et n'envoie aucun `maxTimeMS`). Décision 👤 post-T1.3.

### ⚠️ Limites connues (Phase 0)

- **JWKS / discovery Google injoignable → HTTP 500** (pas 401). Le refus est appliqué et rien ne bloque (~2 s), mais l'IHM ne se déconnecte pas sur ce code. Décision 👤 Gate #3 : conservé, sans `ExceptionMapper`. À observer en QUA (logs, fréquence) et à réévaluer en Phase 4.
- **Masquage du jeton dans les logs par configuration uniquement** (`quarkus.log.category."io.quarkus.oidc.runtime.OidcProvider".level=ERROR`, 12 fichiers). Revérifier à chaque montée de version de quarkus-oidc (analyse bytecode heuristique en 3.40.1.1). Effet de bord : les WARN légitimes d'`OidcProvider` (jeton expiré…) ne sont plus visibles. Résiduel : `OidcUtils` WARN `Failed to decrypt a token: %s` (jetons JWE uniquement, non utilisés par Google id_token).
- **`kid` inconnu** : non testable avec `public-key` en test ; à vérifier en QUA avec le JWKS réel.
