# 📚 Harnais Claude Code — gestion-budget-serverless

Ce sous-arbre `.claude/` contient le harnais multi-agents du dépôt : agents, skills (procédures, conventions projet,
commandes), hooks et settings. Les Plans d'Action vivent dans `.claude/plans/`.

Il sert de point d'entrée pour comprendre **qui fait quoi** et **comment les agents se coordonnent**, sans surcharger
chaque `*.agent.md`.

---

## 📂 Structure

```
.claude/
├── agents/                 # 5 agents (copies locales du plugin + spécificités projet)
│   ├── Maina.agent.md      # Maître orchestrateur
│   ├── Arcos.agent.md      # Architecture (consulté par MAINa)
│   ├── Devon.agent.md      # Implémentation
│   ├── Qalvin.agent.md     # Tests
│   └── Docly.agent.md      # Documentation
├── skills/                 # 26 skills : procédures, conventions-<rôle>, commandes, outils (graphify, archify)
├── hooks/                  # guard.sh (copie locale, hook fourni par le plugin) + role-boundaries.conf (adapté au projet)
├── plans/                  # Plans d'Action + rapports + index
├── CHANGELOG.md            # Historique des versions des agents
├── PLANS.md                # Guide des Plans d'Action
├── README.md               # Ce fichier
├── CLAUDE.md               # Instructions du dépôt
└── settings.json           # permissions deny/ask + déclaration du plugin prisme
```

---

## 🔌 Plugin `prisme`

Le harnais générique est distribué par le plugin Claude Code `prisme` (marketplace `vzwingma`) : 5 agents
(`prisme:MAINa`…), skills génériques (hors `conventions-*`) et hook `guard.sh`. Ce dépôt en garde des
**copies locales alignées sur la version du plugin**, enrichies des spécificités projet (outils MCP, skills
`graphify-usage` / `archify-usage`, plans dans `.claude/plans/`). Restent propres au dépôt : `CLAUDE.md`,
`conventions-<rôle>`, `PLANS.md`, `hooks/role-boundaries.conf`, `docs/ARCHITECTURE.md`, `docs/adr/`.

Lancement : `claude --agent MAINa` (gates interactifs) ou `/maina <besoin>` ; agents en double (local + plugin) →
préférer le nom court (copie locale, spécificités projet). Audit du harnais : `/update-harness`.

Le plugin est déclaré dans `settings.json` (`extraKnownMarketplaces` → `vzwingma/prisme`, `enabledPlugins` →
`prisme@vzwingma`) ; il fournit le hook `PreToolUse` `guard.sh`, qui n'est donc plus déclaré localement.

---

## 📖 Fichiers cles

### Agents (`.claude/agents/`)

| Agent | Role | Quand l'utiliser |
|---|---|---|
| **Maina.agent.md** (⚫ MAINa) | Maitre orchestrateur + créateur Plan d'Action | "`/maina-help`", "`@MAINa /maina-help`", "orchestrer workflow complet" |
| **Arcos.agent.md** (🟠 ARC) | Expert architecture consulté par MAINa | "Analyse les options pour...", "Conçois architecture pour..." |
| **Devon.agent.md** (🔵 DEV) | Implementateur | "Implémente cette fonctionnalité" |
| **Qalvin.agent.md** (🟢 QUAL) | QA / tests | "Écris des tests pour..." |
| **Docly.agent.md** (🟣 DOC) | Documentation | "Mets à jour la documentation" |

Les agents restent focalises sur leurs instructions runtime. La vue transverse et la coordination sont documentees ici pour eviter la duplication.

<!-- claude-only -->
### Conventions projet (`.claude/skills/conventions-<rôle>/`)

| Skill | Agent | Rôle |
|---|---|---|
| `conventions-orchestrator` | ⚫ MAINa | Orchestration, gates humains, délégation |
| `conventions-architect` | 🟠 ARCos | Couches, état, accès données, intégrations |
| `conventions-dev` | 🔵 DEVon | Stack technique, versions, commandes, conventions de code |
| `conventions-qa` | 🟢 QALvin | Framework de test, commandes CI, couverture, cas à couvrir |
| `conventions-doc` | 🟣 DOCly | Cibles documentaires et conventions de doc |

Préchargés par l'agent Claude correspondant (frontmatter `skills:`). Templates à remplir via `/init-harness`.
<!-- /claude-only -->

### Commandes (`.claude/skills/`)

| Commande | Utilisation |
|---|---|
| `/init-harness` | Initialiser le harnais dans un projet (nouveau ou existant) |
| `/update-harness` | Auditer et mettre à jour CLAUDE.md + conventions depuis le code |
| `/maina-help` | Aide workflow MAINa |
| `/maina`, `/arcos`, `/devon`, `/qalvin`, `/docly` | Activer un agent sur une demande |

### Plans et gouvernance

| Fichier | Role |
|---|---|
| `PLANS.md` | Guide complet de creation / execution des Plans d'Action |
| `.claude/plans/README.md` | Index des plans et statut global |
| `CHANGELOG.md` | Historique de version des 5 agents |

---

## 🤝 Relations entre agents

Le workflow cible reste simple et strict :

1. 👤 **Developpeur humain** cadre le besoin et valide chaque livrable cle.
2. ⚫ **MAINa** orchestre sequence, delegations et cree le Plan d'Action.
3. 🟠 **ARCos** analyse les options, compare les solutions et fournit recommandation à MAINa.
4. ✅ **Validation humaine** du choix de solution.
5. ⚫ **MAINa** cree le Plan d'Action et le soumet.
6. ✅ **Validation humaine** du plan.
7. 🔵 **DEVon** implemente selon le plan valide.
8. ✅ **Validation humaine** du code.
9. 🟢 **QALvin** ecrit et execute les tests.
10. ✅ **Validation humaine** des tests.
11. 🟣 **DOCly** synchronise la documentation.
12. ✅ **Validation humaine** finale.

Relations de passage :

- `MAINa` sollicite `ARCos` (analyse solutions) → `MAINa` crée plan → `DEVon` → `QALvin` → `DOCly`
- `DEVon` → `QALvin`, puis `DOCly`
- `QALvin` → `DOCly`
- chaque etape importante revient vers le 👤 Developpeur humain pour validation

> Les agents n'ont plus besoin de porter chacun ce schema ; ils pointent vers ce README.

---

## 🎯 Workflow typique

```
1. Besoin cadre par le developpeur humain
   ↓
2. MAINa orchestre et consulte ARCos (analyse solutions)
   ↓
3. Validation humaine (choix solution)
   ↓
4. MAINa cree Plan d'Action
   ↓
5. Validation humaine plan
   ↓
6. DEVon implemente
   ↓
7. Validation humaine code
   ↓
8. QALvin valide par les tests
   ↓
9. Validation humaine tests
   ↓
10. DOCly met a jour la documentation
    ↓
11. Validation humaine finale
    ↓
12. Phase suivante / cloture du plan
```

Pour les details de phases, de rapports et de dependances, voir `PLANS.md`.

---

## ✅ Checklist de maintenance

- Modifier un agent → incrémenter sa ligne `> **Version**` (corps de l'agent) + entrée `CHANGELOG.md`
- Nouvelle version du plugin `prisme` → réaligner agents et skills génériques (`/update-harness`) en conservant
  les spécificités projet
- Mettre à jour `.claude/plans/README.md` à chaque nouveau Plan d'Action
- Garder ce README comme source de vérité pour la coordination transverse

---

## 📚 Ressources

- `README.md` racine : presentation generale du depot
- `docs/ARCHITECTURE.md` : architecture du backend
- `.claude/PLANS.md` : format et execution des Plans d'Action
- `.claude/CLAUDE.md` : instructions détaillées du dépôt
