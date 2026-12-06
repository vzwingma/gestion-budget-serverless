#!/usr/bin/env python3
"""Prépare le site GitHub Pages du dernier rapport Playwright (AP 009 / AP 014 IHM, Phase 5).

Usage : preparer-rapport-pages.py <dossier playwright-report> <dossier site> <titre>

- copie le rapport dans <site>/playwright/ SANS les traces (*.zip, viewer trace/) : elles contiennent
  les en-têtes Authorization / X-Api-Key en clair et le site est public ;
- écrit <site>/index.html qui redirige vers playwright/ ;
- contrôle le site (fichiers + données du rapport embarquées en base64 dans index.html) :
  aucun jeton JWT (id_token Google, « Bearer eyJ… ») ni valeur de secret (variable SECRETS_A_VERIFIER,
  une valeur par ligne). Code retour 2 si une fuite est détectée : la publication est alors bloquée.
Code retour 3 si aucun rapport n'existe (tests non lancés) : rien à publier.
"""
import base64
import html
import io
import os
import re
import shutil
import sys
import zipfile

JWT = re.compile(rb"eyJ[A-Za-z0-9_-]{10,}\.eyJ[A-Za-z0-9_-]{10,}\.[A-Za-z0-9_-]*")
RAPPORT_EMBARQUE = re.compile(rb"data:application/zip;base64,([A-Za-z0-9+/=]+)")


def copier_sans_traces(source: str, cible: str) -> int:
    ignorees = 0

    def ignorer(dossier, noms):
        nonlocal ignorees
        exclus = [n for n in noms if n.endswith(".zip")
                  or (n == "trace" and os.path.samefile(dossier, source))]
        ignorees += len(exclus)
        return exclus

    shutil.copytree(source, cible, ignore=ignorer)
    return ignorees


def contenus(site: str):
    """(nom, octets) de chaque fichier du site, y compris le rapport zippé embarqué dans les .html."""
    for racine, _, fichiers in os.walk(site):
        for nom in fichiers:
            chemin = os.path.join(racine, nom)
            with open(chemin, "rb") as f:
                donnees = f.read()
            yield chemin, donnees
            if nom.endswith(".html"):
                for bloc in RAPPORT_EMBARQUE.findall(donnees):
                    with zipfile.ZipFile(io.BytesIO(base64.b64decode(bloc))) as z:
                        for entree in z.namelist():
                            yield f"{chemin}!{entree}", z.read(entree)


def controler(site: str, secrets: list) -> list:
    fuites = []
    for nom, donnees in contenus(site):
        if JWT.search(donnees):
            fuites.append(f"{nom} : jeton JWT")
        for i, secret in enumerate(secrets):
            if secret.encode() in donnees:
                fuites.append(f"{nom} : valeur du secret n°{i + 1}")
    return fuites


def chemin_dans_espace_de_travail(argument: str) -> str:
    """Chemin absolu de l'argument, refusé s'il sort de l'espace de travail (pas de traversée de répertoires)."""
    base = os.path.realpath(os.environ.get("GITHUB_WORKSPACE") or os.getcwd())
    chemin = os.path.realpath(argument)
    if not chemin.startswith(base + os.sep):
        raise SystemExit(f"::error::Chemin hors de l'espace de travail refusé : {argument}")
    return chemin


def main() -> int:
    rapport = chemin_dans_espace_de_travail(sys.argv[1])
    site = chemin_dans_espace_de_travail(sys.argv[2])
    titre = sys.argv[3]
    if not os.path.isfile(os.path.join(rapport, "index.html")):
        print(f"::warning::Aucun rapport Playwright dans {rapport} : rien à publier")
        return 3
    os.makedirs(site, exist_ok=True)
    ignorees = copier_sans_traces(rapport, os.path.join(site, "playwright"))
    titre_html = html.escape(titre)
    with open(os.path.join(site, "index.html"), "w", encoding="utf-8") as f:
        f.write(
            "<!DOCTYPE html>\n<html lang=\"fr\"><head><meta charset=\"utf-8\">"
            f"<title>{titre_html}</title>"
            "<meta http-equiv=\"refresh\" content=\"0; url=playwright/\"></head>"
            f"<body><a href=\"playwright/\">{titre_html}</a></body></html>\n"
        )
    # Valeurs courtes ignorées : trop de faux positifs, et ce ne sont pas des secrets
    secrets = [s.strip() for s in os.environ.get("SECRETS_A_VERIFIER", "").splitlines() if len(s.strip()) >= 8]
    fuites = controler(site, secrets)
    print(f"Traces retirées : {ignorees} ; secrets contrôlés : {len(secrets)}")
    if fuites:
        for fuite in fuites:
            print(f"::error::Fuite dans le rapport publié — {fuite}")
        return 2
    print("Contrôle OK : aucun jeton ni secret dans le site")
    return 0


if __name__ == "__main__":
    sys.exit(main())
