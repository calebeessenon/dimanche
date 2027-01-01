# My English Coach AI

Application Android d'apprentissage de l'anglais britannique pour francophones : un professeur IA à qui l'on parle, un parcours de 90 jours, et une progression mesurée sur le téléphone.

Elle ne promet pas le niveau C1 en 90 jours. Elle mesure ce que tu fais réellement et te dit quand un chiffre est une estimation.

## Ce qu'elle contient

- **Conversation vocale** : le professeur parle avec une voix britannique, t'écoute, corrige en anglais, explique brièvement en français, puis relance. Mode mains libres, interruption en touchant le micro, répétition, vitesse, voix féminine ou masculine, haut-parleur ou Bluetooth, reprise d'une conversation interrompue.
- **Phonétique britannique** : alphabet, lettres muettes, accent tonique, 12 monophtongues, 8 diphtongues, consonnes difficiles, R non prononcé, liaisons, rythme, intonation. Comparaison avec l'américain et shadowing.
- **Programme de 90 jours** : 900 mots avec phonétique et exemple, 45 leçons de grammaire, 90 dialogues, 90 sujets d'oral et d'écrit, évaluations du jour et de la semaine.
- **Écriture corrigée** : pourquoi c'est faux, version corrigée, version naturelle.
- **Bilan** : jours, temps, mots, erreurs fréquentes, résultats par compétence.

## Ce qui demande Internet

| Fonction | Sans Internet |
|---|---|
| Leçons, vocabulaire, grammaire, évaluations, bilan, historique | Oui |
| Voix britannique | Oui, si la voix « Anglais (Royaume-Uni) » est téléchargée |
| Reconnaissance vocale | Selon le téléphone, si le pack vocal anglais est téléchargé |
| Conversation, correction des textes, bilan oral (IA) | Non |
| Note de prononciation par son (Azure) | Non |

## Documentation

- [Installer l'application sur un Galaxy A05](docs/INSTALLATION.md)
- [Configurer l'IA, les voix et la phonétique, et coûts](docs/CONFIGURATION.md)
- [Déployer le backend facultatif](backend/README.md)
- [Compiler et signer l'APK](docs/COMPILATION.md)
- [Modifier ou enrichir les cours](docs/CONTENU.md)

## Architecture

Kotlin, Jetpack Compose, MVVM, Room, coroutines. Android 8.0 ou plus récent.

```
app/src/main/assets/      cours, en fichiers texte lisibles
app/src/main/java/.../
  ai/        appel de Claude, consignes du professeur, format des réponses
  voice/     voix, écoute, enregistrement, sortie audio, moteur phonétique
  domain/    boucle de conversation, répétition espacée, test de niveau, progression
  data/      base locale, réglages, clés chiffrées
  content/   lecture des cours, évaluations
  ui/        écrans Compose
backend/     relais Cloudflare Worker, facultatif
```

## Sécurité

- Aucune clé n'est dans le code ni dans l'APK.
- En mode « Ma clé API », la clé est saisie sur le téléphone et chiffrée avec Android Keystore. Elle est exclue des sauvegardes.
- En mode « Mon backend », la clé reste sur ton serveur et le téléphone n'a qu'un jeton révocable.
- Les échanges se font uniquement en HTTPS.
- Ta voix est traitée par la reconnaissance vocale du téléphone (en général celle de Google). L'IA ne reçoit que la transcription, ton prénom, ton niveau, tes mots et tes difficultés récentes. Si Azure est activé, l'enregistrement de l'exercice lui est envoyé.

## Limites connues

- On interrompt le professeur en touchant le micro, pas en parlant par-dessus lui : le téléphone entendrait sa propre voix.
- La reconnaissance vocale ne mesure pas l'accent. « Suis-je compris ? » est une estimation d'intelligibilité. Seul le moteur Azure note les sons.
- Le test de niveau porte sur la grammaire, les mots et l'écoute. L'oral s'évalue avec le bilan d'une conversation.
- Le niveau et les notes donnés par l'IA sont des estimations, pas une certification.
