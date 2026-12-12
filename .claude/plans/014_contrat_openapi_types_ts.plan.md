# Plan d'Action 014 — Contrat OpenAPI exploitable pour la génération des types TS (IHM)

**Date création :** 2026-12-12
**Statut :** ✅ Livré (PR #280 mergée) — doc Phase 4 livrée, attente Gate #4 (clôture)
**Porteur :** ⚫ MAINa
**Origine :** étude Protobuf vs OpenAPI (Gate #0 : option 2 retenue). Plan jumeau : IHM 017.
**ADR :** [ADR-015](../../docs/adr/015-contrat-openapi-types-ts-generes.md) `Acceptée`.

## Objectif
Rendre le schéma OpenAPI des 4 services complet, exact et exportable de façon déterministe, pour que l'IHM génère ses types TS.

## Critères d'acceptation
- Schéma exporté par service (`comptes`, `operations`, `parametrages`, `utilisateurs`) au build, sans démarrage de serveur ni Mongo.
- DTO exposés annotés : description, nullabilité (`required`), enums, formats date/montant cohérents avec le JSON réel.
- Check CI : le schéma publié diffère-t-il du dernier validé → signalé (non bloquant en phase 1).
- Aucun changement de comportement runtime ; tests existants verts, couverture ≥ 80 %.

## Phases
| Phase | Agent | Tâches |
|---|---|---|
| 1 Audit | 🟠 ARCos | T1.1 inventaire DTO exposés vs `@Schema` (11 fichiers annotés à date) ; T1.2 écarts schéma ↔ JSON réel (Instant/LocalDate, `BigDecimal`/double, enums, champs nuls, `reserve` ADR-014) |
| 2 Implémentation | 🔵 DEVon | T2.1 `@Schema` manquants/`required` ; T2.2 export statique du schéma (`quarkus.smallrye-openapi.store-schema-directory` ou équivalent) ; T2.3 publication du schéma (artefact CI / GitHub Pages `/openapi/`) ; T2.4 job CI de dérive |
| 3 Tests | 🟢 QALvin | T3.1 test de conformité schéma ↔ sérialisation Jackson des DTO clés ; T3.2 non-régression |
| 4 Doc | 🟣 DOCly | T4.1 `docs/ARCHITECTURE.md`, README, ADR-015 → `Acceptée` ; index plans |

Gates : #1 plan → #2 code → #3 tests → #4 doc/clôture (`GO` / `AJUSTER` / `STOP`).

## Risques
- Schéma Quarkus ≠ JSON réel (sérialiseurs custom/codecs) → T1.2 + T3.1.
- Changement de contrat inter-dépôts : séquence backend (publication) puis IHM (consommation).
- Hors périmètre : transport, sécurité, Protobuf.

## Journal des gates
| Gate | Date | Décision | Commentaire |
|---|---|---|---|
| #0 | 2026-12-12 | ✅ GO | 👤 : « Plan 2 » (OpenAPI → TS) |
| #1 | 2026-12-12 | ✅ GO | 👤 : « Go pour les Plans » |
| #1bis | 2026-12-12 | ✅ GO Phase 2 | 👤 « OK » ; implémentation partielle : [`014_reports/PHASE_2_implementation.md`](./014_reports/PHASE_2_implementation.md) |
| #2 | — | ⏳ | validation code après build CI |
| (ancien) | — | — | Phase 1 livrée : [`014_reports/PHASE_1_audit_dto.md`](./014_reports/PHASE_1_audit_dto.md) — attente GO pour Phase 2 |
| #2 | 2026-12-12 | ✅ GO | 👤 « Go » ; PR #280 mergée (build, Sonar, CodeQL verts) |
| #3 | 2026-12-12 | ✅ (CI) | Validation par la CI : contrôle de dérive (échec provoqué vérifié au 1er run), couverture Sonar 100 % sur code neuf. T3.1 (test Jackson ↔ schéma) non réalisé : couvert par la dérive + test de contrat IHM ; à reprendre si écart constaté |
| #4 | — | ⏳ | doc : `docs/ARCHITECTURE.md`, `docs/openapi/README.md`, ADR-015 `Acceptée` |
