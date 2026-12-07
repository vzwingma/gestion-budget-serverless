# Rapport Phase 5 — Plan 012 (DOCly) — T5.1, T5.2

**Agent :** DOCly · **Ni commit ni push · aucune suppression · `.claude/agents/*` intact · aucun skill créé.**

## Tâches

| Tâche | Statut | Résumé |
|---|---|---|
| T5.1 | ✅ | ADR-013 vérifiée vs code livré ; statut `Acceptée` conservé ; § Mise en œuvre complétée (« Réalisé ») : `EnTetesSecurite`, alias conservés, `ComptesAPIEnum.PARAM_ID_COMPTE` = nom nu, P-URL via faux aval JDK, 17 tests adaptateurs, Archify 0. ADR-009 non modifiée (aucune occurrence des anciens noms). |
| T5.2 | ✅ | `docs/ARCHITECTURE.md` (arbo couches, flux port → adaptateur → RestClient, nouvelle sous-section ADR-013, arbo `communs`/`comptes`/`utilisateurs`/`operations`, intégrations, résilience, cache, règle SPI), `.claude/CLAUDE.md` serverless (§ appels inter-services, § communs), skills `conventions-architect` / `-dev` / `-orchestrator` / `-doc`, `.claude/CLAUDE.md` workspace (contrat IHM ↔ backend), wiki `Conception-globale.md` (§ Appels inter-µServices). |

## Preuves

- Grep final (ARCHITECTURE.md, README, CLAUDE.md serverless + workspace, skills conventions, wiki serverless) : 0 occurrence des anciens noms (`IComptesServiceProvider`, `IParametragesServiceProvider`, `ComptesApiUrlEnum`, `ParametragesApiUrlEnum`, `api/metrics/MetricsLog`, `api/security/JwtSecurityContext`, `config/codec`).
- Occurrences restantes, volontaires : `docs/ARCHITECTURE.md` § résilience (note « anciennement `I*ServiceProvider`, renommés par l'ADR-013 ») ; ADR-013 (nomme les anciens noms par construction).
- Liens relatifs ajoutés vers `./adr/013-conformite-hexagonale-ports-sortants-noyau-transverse.md` : cible existante. Wiki : lien absolu GitHub, même schéma que les ADR-005/008 déjà liées.

## Notes

- Wiki `Conception-µS-Operations.md` : aucune mention des anciens noms, inchangé. Wiki IHM : inchangé (contrat HTTP identique).
- `.claude/plans/README.md` : statut global inchangé (Gate #4 à venir).
