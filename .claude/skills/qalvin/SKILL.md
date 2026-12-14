---
name: qalvin
description: "Lance 🟢 QALvin (QA / tests) en sous-agent (outil `Agent`) sur la demande passée en argument. Usage : /qalvin <composant, service ou phase à tester>."
argument-hint: "<composant, service ou phase à tester>"
disable-model-invocation: true
---

Lancer le sous-agent **QALvin** avec l'outil `Agent` : `subagent_type` = `QALvin`, ou `vzw-agents:QALvin` quand le
harnais est chargé comme plugin (prendre le nom listé par l'outil). Ne pas traiter la demande soi-même : lui
transmettre la demande ci-dessous telle quelle avec les consignes, puis restituer sa réponse à 👤 sans la réécrire.

Demande transmise par 👤 via `/qalvin` :

$ARGUMENTS

- Ignorer un éventuel `:` initial dans la demande.
- Demande vide → ne pas lancer le sous-agent, répondre uniquement : « Quel composant, service ou phase tester ? »
- Attendu : couvrir nominal + erreurs + limites, exécuter les tests, livrer résultats + couverture.
- Questions ou blocages → section finale `❓ Questions pour 👤`.
