# Configuration et coûts

## 1. Le professeur IA (Claude)

Deux possibilités, dans **Paramètres > Professeur IA**.

**Ma clé API**, le plus simple pour un usage personnel :

1. Crée un compte sur [platform.claude.com](https://platform.claude.com) et ajoute un peu de crédit.
2. Fixe une limite de dépense mensuelle sur le site.
3. Crée une clé API réservée à cette application et colle-la dans l'application.
4. Touche **Tester la connexion**.

Un abonnement Claude (Pro ou Max) ne remplace pas ce crédit API : ce sont deux facturations différentes.

**Mon backend**, si tu prêtes l'application à d'autres personnes : voir [backend/README.md](../backend/README.md).

Si le téléphone est perdu, supprime la clé sur le site : elle cesse aussitôt de fonctionner.

### Modèles et prix

Prix publics relevés en décembre 2026, en dollars par million de jetons. La colonne de droite est une **estimation** pour 90 jours à raison de 20 à 25 échanges par jour, pas une mesure.

| Modèle | Entrée | Sortie | 90 jours, environ |
|---|---|---|---|
| Opus 5.6 (par défaut) | 4 $ | 20 $ | 20 à 25 $ |
| Sonnet 5.6 | 2 $ | 10 $ | 10 à 13 $ |
| Haiku 5.5 | 0,10 $ | 0,50 $ | 1 $ ou moins |

Ta dépense réelle s'affiche sur platform.claude.com. Vérifie-la après la première semaine.

Deux précisions sur Opus 5.6 : Anthropic conserve les échanges 30 jours pour ce modèle. Et si un filtre de sécurité bloque une demande à tort, l'application laisse Anthropic répondre avec un autre modèle (option « fallbacks », aussi active avec Sonnet).

## 2. Voix et écoute

Gratuites, fournies par Android et Google. Aucune clé. Le genre affiché pour chaque voix est indicatif : Google ne le documente pas, choisis donc à l'oreille.

## 3. Le moteur phonétique (facultatif)

Sans lui, l'application dit seulement si tu es compris. Avec lui, elle note chaque mot à partir du son.

1. Crée un compte Azure, puis une ressource **Speech**. Le niveau gratuit s'appelle **F0**.
2. Copie la **clé** et la **région** (par exemple `westeurope`) dans **Paramètres > Moteur phonétique**.
3. Essaie dans **Pratiquer > Shadowing**.

À vérifier de ton côté : la [page des tarifs](https://azure.microsoft.com/en-us/pricing/details/speech/) annonçait 5 heures audio gratuites par mois en F0. Il n'a pas été possible de confirmer que l'évaluation de prononciation en fait partie, ni d'essayer le service avec une vraie clé.

## 4. Récapitulatif

| Élément | Coût |
|---|---|
| Application, cours, historique | Gratuit |
| Voix et reconnaissance vocale du téléphone | Gratuit, hors données mobiles |
| Claude | À l'usage, voir plus haut |
| Azure | Niveau gratuit, conditions à vérifier |
| Backend Cloudflare | Facultatif, offre gratuite, conditions à vérifier |
