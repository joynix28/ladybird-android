#!/usr/bin/env python3
# Copyright (c) 2027-present, the Ladybird developers.
#
# SPDX-License-Identifier: BSD-2-Clause

"""Writes the table of what browsers can do, and of where this one is at, from the list that is kept by hand."""

import sys

from collections import Counter
from pathlib import Path

DIRECTORY = Path(__file__).resolve().parents[1]
STATES = {
    "o": ("✅", "marche, vérifié dans un téléphone virtuel"),
    "e": ("🟢", "écrit, à vérifier sur un vrai téléphone"),
    "m": ("🔧", "le moteur sait le faire, l'application doit encore le montrer"),
    "f": ("⬜", "à faire"),
}
PRESENCE = {"x": "oui", "p": "en partie", "-": ""}
BROWSERS = ("Chrome", "Edge", "Firefox", "Safari")


def read(path):
    sections = []
    for number, line in enumerate(path.read_text().splitlines(), 1):
        if line.startswith("# "):
            sections.append((line[2:], []))
        elif line:
            state, presence, name = line.split("|", 2)
            if state not in STATES or len(presence) != len(BROWSERS) or not set(presence) <= set(PRESENCE):
                sys.exit(f"{path}:{number}: {line}")
            sections[-1][1].append((state, presence, name))
    return sections


def write(sections):
    counts = Counter(state for _, features in sections for state, _, _ in features)
    total = sum(counts.values())
    lines = [
        "# Tout ce qu'un navigateur sait faire",
        "",
        f"{total} fonctions, réglages, protocoles et détails d'affichage, relevés dans Chrome, Edge, Firefox et Safari sur mobile, et",
        "l'état de chacun ici. Fichier écrit par `Features/write-features.py` à partir de",
        "[Features/features.txt](Features/features.txt) : c'est ce dernier qu'il faut modifier.",
        "",
        "| | État | Nombre |",
        "|---|---|---|",
    ]
    lines += [f"| {icon} | {meaning} | {counts[state]} |" for state, (icon, meaning) in STATES.items()]
    lines += [
        "",
        "Ce que les autres navigateurs proposent vient de leurs pages d'aide et de la connaissance qu'en a la personne ou l'IA qui",
        "tient cette liste. Ils changent souvent : une case fausse est à corriger dès qu'elle est repérée.",
        "",
    ]
    for title, features in sections:
        done = sum(state in "oe" for state, _, _ in features)
        lines += [f"## {title} ({done} sur {len(features)})", "", "| | Fonction | " + " | ".join(BROWSERS) + " |", "|---|---|---|---|---|---|"]
        lines += [
            f"| {STATES[state][0]} | {name} | " + " | ".join(PRESENCE[mark] for mark in presence) + " |"
            for state, presence, name in features
        ]
        lines.append("")
    return "\n".join(lines)


if __name__ == "__main__":
    (DIRECTORY / "Features.md").write_text(write(read(DIRECTORY / "Features" / "features.txt")))
