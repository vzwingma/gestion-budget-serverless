# ADR 015 — Contrat API : OpenAPI comme source des types TypeScript de l'IHM

---

**Date :** 2026-12-12
**Statut :** Acceptée (Gate #1 GO 👤, 2026-12-12 ; implémentation mergée : PR #280)
**Décideurs :** 🟠 ARCos + 👤 Développeur humain

---

## Contexte

Les 4 microservices exposent déjà un schéma OpenAPI (`quarkus-smallrye-openapi`, version = version applicative). L'IHM (`gestion-budget-ihm`) maintient à la main ~726 lignes de modèles TS : tout décalage de DTO n'est détecté qu'à l'exécution. Protobuf/gRPC-Web/Connect a été étudié (étude `etude-protobuf-vs-openapi`) : gain de performance invisible aux volumes de l'application, API Gateway REST sans gRPC/HTTP2, réécriture des 4 services + IHM + e2e Playwright + 2 CI.

## Décision

**Nous avons décidé de** conserver REST/JSON et d'utiliser le schéma OpenAPI généré par Quarkus comme source unique du contrat, dont l'IHM dérive ses types TypeScript (génération, pas de réécriture du transport). Protobuf est écarté.

## Alternatives Considérées

### Option B : OpenAPI → types TS générés ✅ Retenue
- **Avantages** : effort faible (~1-2 j), transport/e2e/sécurité inchangés, détection de décalage en CI (diff du schéma).
- **Inconvénients** : qualité du schéma dépendante des `@Schema` des DTO Java ; schéma par service (4 fichiers).

### Option C : Protobuf + Connect/gRPC-Web
- **Avantages** : contrat binaire fort, payload réduit.
- **Inconvénients** : incompatible API Gateway REST (sauf Connect JSON), effort de plusieurs semaines, binaire illisible, e2e à réécrire.

### Option A : statu quo
- **Avantages** : aucun coût. **Inconvénients** : décalages détectés tardivement.

## Conséquences

- Backend : schéma exporté de façon déterministe (build) et enrichi (`@Schema`, nullabilité, enums) ; check CI de dérive.
- IHM : types générés remplaçant progressivement les modèles manuels (cf. plan IHM 017, ADR IHM 011).
- Toute évolution de DTO reste couplée IHM ↔ backend (point d'attention existant).

## Mise en œuvre

Schémas versionnés dans `docs/openapi/`, contrôle de dérive en CI (`build-on-master.yml`), `@Schema` complétés. Voir `docs/ARCHITECTURE.md`, « Contrat OpenAPI versionné ».
