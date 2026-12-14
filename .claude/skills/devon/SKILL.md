---
name: devon
description: "Lance 🔵 DEVon (développeur) en sous-agent (outil `Agent`) sur la demande passée en argument. Usage : /devon <fonctionnalité ou tâche T*.* à implémenter>."
argument-hint: "<fonctionnalité ou tâche T*.* à implémenter>"
disable-model-invocation: true
---

Lancer le sous-agent **DEVon** avec l'outil `Agent` : `subagent_type` = `DEVon`, ou `vzw-agents:DEVon` quand le
harnais est chargé comme plugin (prendre le nom listé par l'outil). Ne pas traiter la demande soi-même : lui
transmettre la demande ci-dessous telle quelle avec les consignes, puis restituer sa réponse à 👤 sans la réécrire.

Demande transmise par 👤 via `/devon` :

$ARGUMENTS

- Ignorer un éventuel `:` initial dans la demande.
- Demande vide → ne pas lancer le sous-agent, répondre uniquement : « Quelle fonctionnalité ou quelle tâche du Plan d'Action implémenter ? »
- Attendu : implémenter dans le périmètre, livrer fichiers modifiés + preuves (build, lint, tests existants).
- Questions ou blocages → section finale `❓ Questions pour 👤`.
