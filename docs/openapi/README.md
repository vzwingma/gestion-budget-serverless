# Schémas OpenAPI versionnés (plan 014, ADR-015)

`<module>.json` = schéma OpenAPI généré par Quarkus (`quarkus.smallrye-openapi.store-schema-directory`), normalisé (`jq -S 'del(.info.version)'`).
Contrat consommé par l'IHM (génération des types TS). La CI (`build-on-master.yml`, « Contrôle de dérive ») échoue si le schéma généré diffère du fichier versionné.

Mise à jour après évolution d'un DTO/endpoint : `mvn package -f <module>/pom.xml` puis `jq -S 'del(.info.version)' <module>/target/openapi/openapi.json > docs/openapi/<module>.json`.
