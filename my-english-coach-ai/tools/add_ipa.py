#!/usr/bin/env python3
"""Ajoute la prononciation britannique (IPA) aux mots qui n'en ont pas.

Une ligne « V: mot|traduction|exemple » devient « V: mot|IPA|traduction|exemple ».
Nécessite espeak-ng (voix en-gb-x-rp). Les corrections manuelles sont dans ipa_overrides.txt.
"""
import pathlib
import re
import subprocess

HERE = pathlib.Path(__file__).parent
ASSETS = HERE.parent / "app/src/main/assets"
overrides = dict(
    line.split("|") for line in (HERE / "ipa_overrides.txt").read_text("utf-8").split("\n") if "|" in line
)
# espeak note la voyelle finale de « happy » ɪ et le schwa final ɐ ; on suit la notation des dictionnaires.


def normalise(raw: str) -> str:
    out = []
    for word in raw.strip().replace("_", "").split():
        word = word.replace("ɐ", "ə").replace("ɛ", "e").replace("ɹ", "r").replace("a", "æ")
        word = word.replace("æɪ", "aɪ").replace("æʊ", "aʊ").replace("ʊɹ", "ʊər").replace("ɔːɹ", "ɔːr")
        word = re.sub(r"(?<=[^aeɔiə])ɪ$", "i", word)
        # L'accent se note avant la syllabe, pas avant la voyelle.
        word = re.sub(r"((?:tʃ|dʒ|s?[ptk][rljw]?|s[mnlw]|[bdɡfθʃ][rljw]?|[^ˈˌaeɔiəæɒɑɜʌʊuɪːˈ]))([ˈˌ])", r"\2\1", word)
        # Pas d'accent secondaire après l'accent principal, comme dans les dictionnaires d'apprentissage.
        if "ˈ" in word:
            head, tail = word.split("ˈ", 1)
            word = head + "ˈ" + tail.replace("ˌ", "")
        out.append(word)
    text = " ".join(out)
    return text.replace("ˈ", "", 1) if text.count("ˈ") == 1 and syllables(text) == 1 else text


def syllables(text: str) -> int:
    return len(re.findall(r"(?:aɪə|aʊə|[eaɔə][ɪʊ]|ɪə|eə|ʊə|[ɑɔɜiu]ː|[aeɔiəæɒʌʊuɪ])", text))


def ipa(word: str) -> str:
    spoken = re.sub(r"\s*\(.*?\)", "", word)
    if word in overrides:
        return overrides[word]
    raw = subprocess.run(["espeak-ng", "-q", "--ipa", "-v", "en-gb-x-rp", spoken], capture_output=True, text=True, check=True)
    return normalise(raw.stdout)


for path in sorted(ASSETS.glob("days_*.txt")):
    lines = path.read_text("utf-8").split("\n")
    for i, line in enumerate(lines):
        if line.startswith("V: ") and line.count("|") == 2:
            word, rest = line[3:].split("|", 1)
            lines[i] = f"V: {word}|{ipa(word)}|{rest}"
    path.write_text("\n".join(lines), "utf-8")
