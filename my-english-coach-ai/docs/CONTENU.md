# Modifier les cours

Les cours sont des fichiers texte dans `app/src/main/assets/`. Une ligne commençant par `# ` ouvre un bloc, `|` sépare les champs, `//` introduit un commentaire. Dans un champ, n'utilise pas `|`.

## Journées : `days_1.txt`, `days_2.txt`, `days_3.txt`

```
# jour|titre|objectif
S: tâche orale
W: tâche écrite
L: titre de l'écoute
A: réplique du premier personnage
B: réplique du second
Q: question|bonne réponse|mauvaise|mauvaise
V: mot|phonétique|traduction|exemple
```

Dix lignes `V` par jour. Un même mot n'apparaît qu'une fois dans tout le programme.

Pour ajouter la phonétique automatiquement, écris `V: mot|traduction|exemple` puis lance `python3 tools/add_ipa.py` (nécessite espeak-ng). Relis le résultat et corrige les exceptions dans `tools/ipa_overrides.txt`.

## Grammaire : `grammar.txt`

```
# numéro|titre|niveau
E: paragraphe d'explication
X: exemple anglais|traduction
Q: phrase avec ___|bonne|mauvaise|mauvaise|explication
T: phrase française|traduction acceptée|autre traduction acceptée
```

La leçon N couvre les jours 2N-1 et 2N.

## Sons : `sounds.txt`

```
# identifiant|groupe|symbole|titre
E: explication
P: position de la bouche
M: mot|phonétique;mot|phonétique
F: phrase
C: exercice correctif
```

## Accents et test de niveau

- `accents.txt` : `mot|britannique|américain|remarque`
- `placement.txt` : `niveau|G ou phrase à écouter|question|bonne|mauvaise|mauvaise`

Après toute modification, lance `./gradlew :app:testDebugUnitTest` : les tests signalent les journées incomplètes, les doublons et les champs manquants.
