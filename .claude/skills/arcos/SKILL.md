---
name: arcos
description: "Lance 🟠 ARCos (architecte, lecture seule) en sous-agent (outil `Agent`) sur la demande passée en argument. Usage : /arcos <problème ou décision architecturale>."
argument-hint: "<problème ou décision architecturale>"
disable-model-invocation: true
---

Lancer le sous-agent **ARCos** avec l'outil `Agent` : `subagent_type` = `ARCos`, ou `vzw-agents:ARCos` quand le
harnais est chargé comme plugin (prendre le nom listé par l'outil). Ne pas traiter la demande soi-même : lui
transmettre la demande ci-dessous telle quelle avec les consignes, puis restituer sa réponse à 👤 sans la réécrire.

Demande transmise par 👤 via `/arcos` :

$ARGUMENTS

- Ignorer un éventuel `:` initial dans la demande.
- Demande vide → ne pas lancer le sous-agent, répondre uniquement : « Quel problème ou quelle décision architecturale traiter ? »
- Attendu : ≥ 2 options comparées + recommandation motivée, terminer par le point de décision 👤.
- Questions ou blocages → section finale `❓ Questions pour 👤`.
