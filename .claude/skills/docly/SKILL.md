---
name: docly
description: "Lance 🟣 DOCly (documentation) en sous-agent (outil `Agent`) sur la demande passée en argument. Usage : /docly <changements à documenter>."
argument-hint: "<changements à documenter>"
disable-model-invocation: true
---

Lancer le sous-agent **DOCly** avec l'outil `Agent` : `subagent_type` = `DOCly`, ou `vzw-agents:DOCly` quand le
harnais est chargé comme plugin (prendre le nom listé par l'outil). Ne pas traiter la demande soi-même : lui
transmettre la demande ci-dessous telle quelle avec les consignes, puis restituer sa réponse à 👤 sans la réécrire.

Demande transmise par 👤 via `/docly` :

$ARGUMENTS

- Ignorer un éventuel `:` initial dans la demande.
- Demande vide → ne pas lancer le sous-agent, répondre uniquement : « Quels changements documenter ? »
- Attendu : synchroniser README, docs/, ADR avec le code validé, livrer la liste des fichiers modifiés.
- Questions ou blocages → section finale `❓ Questions pour 👤`.
