# Audit final avant mise en production — Spiele-DE / Gaming 2.3.23

Date : 8 décembre 2026 · Branche : `ccr-761b2ee0-8az5vc`

**Plainte de l'exploitant** : « le site m'a redirigé en français (mon navigateur), très bien, mais les produits sont en allemand. Quand je suis dans une langue, je veux voir UNIQUEMENT cette langue sur toute la plateforme : produits, factures PDF, tout. »

**Résultat** :

- **Cause principale** : le catalogue de 80 produits (`dist/spiele-de-produits-import.csv`) ne contenait que l'allemand. Les noms des catégories du flux Merchant (Speicherkarte, Ladeständer…) et les attributs (Farbe, Gerätetyp…) n'avaient pas de traduction. C'est corrigé par la session parente : colonnes `Meta: _ps_name_fr/en/es`, `_ps_short_*` et `_ps_desc_*` dans le CSV, et nouveau fichier `inc/woocommerce/attribute-translations.php`.
- **Défauts du thème trouvés et corrigés dans cet audit (2.3.23)** : 4 défauts de langue (commandes et e-mails, méga-menu, adresse de la boutique) et 1 défaut d'affichage (mention légale du prix).
- **Après correction** : **0 texte dans une autre langue** que celle de la page, de l'e-mail ou de la facture, en FR, EN, ES et DE.
  - Seules exceptions, voulues : les noms propres (titres de jeux comme « The Legend of Zelda: Tears of the Kingdom », « Donkey Kong Country », marques, adresses postales, e-mail `kontakt@spiele-de.shop`).
  - Le reste des signalements sont des faux positifs du détecteur (mots identiques dans deux langues).
- **0 lien cassé**, factures jointes, case AGB obligatoire, prix en EUR, pas de débordement sur mobile avec les noms traduits longs.

## 1. Environnement reproduit

- **Pile** : MariaDB, PHP 8.3 (`php -S`, 8 workers), **WordPress 7.1.5** (paquet **fr_FR**), **WooCommerce 11.3.1**, **PDF Invoices & Packing Slips 6.0.1**.
- **Packs de langue** : cœur, WooCommerce et PDF Invoices en de_DE, fr_FR et es_ES.
- **E-mails** : capturés par un mu-plugin `pre_wp_mail` (copie des pièces jointes).
- **Pilotage** : scripts PHP via `wp-cli`, Playwright (Chromium).

### Scénario du site réel

1. WordPress installé en **fr_FR**, WooCommerce activé.
2. **Boutique allemande** :
   - EUR, Allemagne (+ Autriche) ;
   - **TVA 19 %** « MwSt. », prix TTC ;
   - DHL Paket 4,99 €, Express 12,90 €, livraison gratuite dès 150 € ;
   - virement bancaire et paiement à la livraison, avec les textes par défaut de WooCommerce enregistrés depuis un tableau de bord allemand ;
   - mode « bientôt disponible » de WooCommerce désactivé.
3. **Thème Spiele-DE** synchronisé depuis les sources (`PREMIUM_SHOP_BRAND = 'spiele'`), puis assistant :
   - site passé en `de_DE` ;
   - pages, menus ;
   - catalogue de démonstration.
4. **Démo supprimée** : 26 produits supprimés définitivement, catégories supprimées.
5. **Import des 80 produits** avec l'importeur WooCommerce réel et le mapping automatique :
   - **colonne Images vidée**, car api.konsolen-ch.shop n'est pas joignable d'ici ;
   - 1ᵉʳ passage sur le CSV allemand : 80 créés, 0 échec ;
   - 2ᵉ passage sur le **CSV traduit** (poussé par la session parente) en « mettre à jour les produits existants » : **80 mis à jour, 0 échec, aucune colonne non reconnue**.
6. **PDF Invoices** :
   - facture jointe aux e-mails « en attente », « en cours » et « terminée » ;
   - bouton dans Mon compte ;
   - client test « kunde ».

## 2. Méthode de détection

**Parcours Playwright**, une fois par langue (cookies `ps_lang`/`ps_lc`, `locale` et `Accept-Language` du navigateur), **139 pages par langue**. Sont parcourus :

- **Pages de base** : accueil, boutique et page 2, tri, les **18 catégories**, 3 pages de marque, les **80 fiches produit** (onglets Description, Informations complémentaires, Avis, Livraison & retours) ;
- **Pages de contenu** : toutes les pages légales (Impressum, AGB, Widerrufsbelehrung, Datenschutzerklärung, Versand & Zahlung, Rückgabe & Erstattung, Nutzungsbedingungen), contact, à propos, suivi de colis, liste d'envies ;
- **Recherche et erreurs** : résultats de recherche (avec et sans résultat), 404 ;
- **Interactions** :
  - aperçu rapide (ouvert) ;
  - recherche en direct (suggestions) ;
  - ajout au panier (notice + mini-panier) ;
  - ajout à la liste d'envies (toast + page remplie) ;
  - panier ;
  - **checkout en blocs** (rempli, erreurs de validation, case AGB) ;
  - **Mon compte** déconnecté (connexion, mot de passe perdu) et **connecté** (tableau de bord, commandes, détail d'une commande, téléchargements, adresses, moyens de paiement, compte).

**Textes relevés** :

- tous les nœuds de texte, y compris les éléments cachés (méga-menu, menu mobile, modèles JS `<template>`) ;
- les attributs `alt`, `title`, `aria-label`, `placeholder`, `value` et `data-*` de libellé, ainsi que les `<option>` ;
- `<title>`, meta description, balises `og:`/`twitter:` ;
- tout le **JSON-LD** ;
- les **chaînes injectées en JS** (objets `wp_localize_script` du thème et de WooCommerce).

**Détecteur** :

- **Listes de mots propres à chaque langue** (DE, FR, EN, ES ; mots communs à deux langues exclus) et **caractères spécifiques** (ä ö ü ß / ñ ¿ ¡ / ç è ê à œ).
- **Liste blanche** de noms propres : marques, noms de langues du sélecteur, adresse de la société.
- **Classement par origine**, en comparant au contenu de la base :
  - données produit (nom, description courte, description) ;
  - noms de catégories et de marques ;
  - attributs ;
  - « autre » : chaînes du thème, de WooCommerce, contenu de page, Personnaliser.

**E-mails et PDF** : même détecteur sur le sujet et le corps de chaque e-mail, sur le texte des factures et bons de livraison (`pdftotext`) et sur les pages « commande reçue ».

## 3. Ce qui a été trouvé

### Avant (thème 2.3.22 + CSV allemand, c'est-à-dire le site en ligne aujourd'hui)

Textes signalés : occurrences / textes distincts.

| Langue | Données produit | Attributs | Catégories / marques | Chaînes du thème, WooCommerce et pages |
|---|---|---|---|---|
| FR | 1 167 / 134 | 1 224 / 67 | 180 / 55 | 310 / 7, dont aucune réelle (voir ci-dessous) |
| EN | 1 135 / 130 | 1 270 / 73 | 202 / 50 | 19 / 6, dont aucune réelle |
| ES | 1 167 / 134 | 1 289 / 87 | 224 / 68 | 175 / 14, dont aucune réelle |

- **Données produit, attributs et catégories** : c'est exactement la plainte de l'exploitant. Noms, descriptions, onglet « Informations complémentaires » (Farbe, Gerätetyp, « 24 Monate Garantie », « Weiß »…), méga-menu (Speicherkarte, Ladeständer, Lenkrad-Zubehör), fil d'Ariane, `<title>`, JSON-LD, aperçu rapide, mini-panier, checkout (descriptions courtes en allemand dans le récapitulatif) : tout restait en allemand.
- **Chaînes du thème et de WooCommerce** : **aucun texte allemand réel** (boutons, menus, filtres, tris, badges de stock et de livraison, mentions « TVA incluse », checkout, Mon compte, pied de page, bannière, JS…). Le travail des audits précédents tient. Les seuls signalements de cette colonne étaient :
  - les descriptions de moyens de paiement **tapées par l'exploitant** en allemand (voir § 6) ;
  - le pays de l'adresse de la société (défaut D3) ;
  - des faux positifs.

### Défauts du thème trouvés en plus (dans les commandes, e-mails et PDF)

Avec des produits traduits, les commandes ont révélé ce défaut :

- **D1** : l'e-mail allemand « Neue Bestellung » (admin) d'une commande française indiquait « Gesamt: … (inkl. 201,33 € **TVA**) ».
  - **Cause** : WooCommerce enregistre sur la commande le libellé de taxe, le mode de livraison, le moyen de paiement et le nom des produits **dans la langue du checkout**.
  - Le thème traduisait déjà les noms de produits et le moyen de paiement dans les e-mails. Il ne traduisait ni le **libellé de taxe**, ni le **nom du mode de livraison** (« Livraison gratuite » dans l'e-mail allemand), ni les textes affichés **sur les pages** (une commande FR consultée en ES dans Mon compte gardait les noms français).

## 4. Corrections (thème 2.3.23)

| # | Défaut | Correction | Fichier |
|---|---|---|---|
| D1 | Libellé de taxe (MwSt./TVA/VAT/IVA), mode de livraison, moyen de paiement et noms de produits d'une commande figés dans la langue du checkout (e-mail admin allemand avec « TVA », commande FR vue en ES) | Ces textes suivent la langue de l'e-mail, de la facture, du bon de livraison ou de la page (commande reçue, Mon compte). L'écran de commande du tableau de bord garde le texte enregistré. | `inc/woocommerce/order-language.php` |
| D2 | Méga-menu « Catégories » mis en cache 6 h par langue : les traductions de catégories ajoutées par l'import ou la mise à jour n'apparaissaient pas (FR : « Speicherkarte » au lieu de « Cartes mémoire ») | Cache vidé dès qu'une traduction de catégorie (ou son image) change, et à la mise à jour 2.3.23 | `inc/class-premium-shop-walker-nav.php` |
| D3 | Adresse de la société (pied de page, contact, Impressum, formulaire de rétractation) : « 4543 Deitingen, **Schweiz** » sur les pages FR, EN et ES | Le pays est écrit dans la langue du visiteur (Suisse, Switzerland, Suiza ; Allemagne, Autriche…) | `inc/i18n-content.php` |
| D4 | Mise à jour : les catégories existantes du site en ligne ne recevaient pas les traductions connues | Hook `premium_shop_upgrade_2_3_23` : pré-remplissage des traductions de catégories (en plus de celui de `attribute-translations.php`) et purge du méga-menu | `inc/upgrade.php`, `inc/woocommerce/product-translations.php` |
| D6 | Textes par défaut de l'édition gaming : bandeau « Offres des fêtes : jusqu'à −20 % sur les consoles et **cartes graphiques** », « Idées cadeaux » (« enceintes JBL », « cartes graphiques »), hero, campagne, FAQ, page « À propos » : produits absents du catalogue | Textes réécrits en consoles, jeux et accessoires dans les 4 langues (changement fait en parallèle par la session parente, fusionné ; j'y ai ajouté le titre de campagne « Semaine des manettes », la question de FAQ sur les accessoires, le bandeau défilant sans « Enceintes / Cartes graphiques », et la conservation des anciens textes dans les catalogues pour qu'une valeur déjà enregistrée reste traduite). Exemples FR : « Offres des fêtes : jusqu’à −20 % sur les consoles et accessoires », cadeaux « Jeux, protections d’écran, étuis », « Manettes, cartes mémoire, stations de recharge », « PS5 Pro, VR, consoles portables ». | `inc/gaming/gaming.php`, `template-parts/homepage/gaming-*.php`, `hero-gaming.php`, `inc/content-sections.php`, `premium-shop-dev/translations_firewood.py`, `languages/*` |
| D7 | Badge « Nouveau » illisible (cyan clair sur fond cyan translucide) sur l'image de remplacement crème et les photos claires | Fond opaque bleu nuit, texte cyan | `assets/css/gaming.css` |
| D5 | Mise en page : la mention légale sous le prix (« TVA incluse, hors frais de livraison », « IVA incluido, más gastos de envío ») avait la taille du prix et passait sur 2 lignes | Petite ligne grise sous le prix | `assets/css/woocommerce.css` |

- **Version 2.3.23** : `functions.php`, `style.css`, `readme.txt` (journal des modifications).
- **Hors de mon périmètre (session parente)** :
  - traductions des 80 produits dans les CSV ;
  - `inc/woocommerce/attribute-translations.php` : attributs Farbe, Gerätetyp, Auflösung, Konnektivität, Garantie et leurs valeurs, plus les catégories gaming.
  - Le tout a été testé ici après fusion.

## 5. Preuves après correction

### Parcours des pages (139 pages par langue, environ 48 000 textes relevés par langue)

| Langue | Textes signalés | Réellement dans une autre langue | Détail des signalements restants |
|---|---|---|---|
| **FR** | 402 (32 distincts) | **0** | Titres de jeux en anglais (Zelda, Donkey Kong Country), « To » (téraoctet) pris pour l'anglais « to », « Description » (identique en français), « Play and Charge » (nom de câble), adresse et e-mail de la société |
| **EN** | 15 (5 distincts) | **0** | Noms des Länder dans le sélecteur d'état du checkout (« Baden-Württemberg »), « Postal code », adresse client |
| **ES** | 246 (34 distincts) | **0** | Titres de jeux, « Subtotal » (identique en espagnol), « un/le » espagnols pris pour du français, adresse et e-mail de la société |
| **DE** | 1 360 (36 distincts) | **0** | « Shop », « Controller », « Name », « Adresse » (mots allemands identiques à l'anglais ou au français), titres de jeux |

- **Avant / après en FR** : 2 881 → 402 signalements, dont **≈ 250 textes réellement allemands → 0**.
- **Sur toutes les pages** :
  - aucune erreur JavaScript ;
  - `<html lang>` toujours correct ;
  - aperçu rapide, recherche en direct, mini-panier, liste d'envies, checkout et Mon compte sont entièrement dans la langue choisie.
- **Catégories** : Manettes / Controllers / Mandos, Cartes mémoire / Memory cards / Tarjetas de memoria, Stations de recharge, Accessoires volant, Jeux, Consoles… dans le méga-menu, le fil d'Ariane, les filtres, les `<title>` et le JSON-LD.
- **Onglet « Informations complémentaires »**, par exemple en ES : Color « Negro, Dorado (transparente) », Tipo de dispositivo « Videoconsola portátil », Garantía « Garantía de 24 meses ». Voir `dist/audit-final/onglet-infos-*.jpg`.

### Commandes réelles par le checkout en blocs (nouveau visiteur, langue du navigateur)

Un nouveau visiteur arrive sur l'accueil et est **redirigé vers sa langue** (`?lang=fr`, `en`, `es` ; `de` reste sur l'accueil). Il ajoute la PlayStation 5 Pro au panier et passe commande. La commande est ensuite passée « En cours » puis « Terminée » **depuis l'administration allemande**.

| Navigateur | Case AGB | Commande sans la case | `_ps_language` | E-mails client (attente / en cours / terminée) | Facture PDF jointe | Bon de livraison | E-mail admin |
|---|---|---|---|---|---|---|---|
| fr-FR | présente | **bloquée** | fr | « Votre commande sur Spiele-DE a été reçue », « …est en chemin ! » — produit « PlayStation 5 Pro (2 To) », « Expédition : DHL Paket », « (dont … TVA) », « Virement bancaire », « Allemagne » | **Facture** (Numéro de commande, Produits/Quantité/Prix, Sous-total, Expédition, Total « dont … TVA », Virement bancaire, « 8 décembre 2026 ») | **Bon de livraison** (Mode de livraison, UGS) | allemand, « PlayStation 5 Pro (2TB) », « inkl. … **MwSt.** » ✅ (D1) |
| en-US | présente | bloquée | en | « Your Spiele-DE order has been received! », « …is on its way! » — « (includes … VAT) », « Bank transfer », « Germany » | **Invoice** | **Packing Slip** | allemand ✅ |
| es-ES | présente | bloquée | es | « ¡Hemos recibido tu pedido en Spiele-DE! », « ¡Tu pedido…está en camino! » — « PlayStation 5 Pro (2 TB) », « (incluye … IVA) », « Transferencia bancaria », « Alemania » | **Factura** | **Albarán** | allemand ✅ |
| de-DE | présente | bloquée | de | « Deine Bestellung bei Spiele-DE ist eingegangen! » — « (inkl. … MwSt.) », « Banküberweisung » | **Rechnung** (Art.-Nr.) | **Lieferschein** | allemand ✅ |
| fr-FR et es-ES, Nintendo Switch (Neon Rot/Blau) | présente | bloquée | fr / es | FR « Nintendo Switch (rouge néon/bleu néon) », ES « Nintendo Switch (rojo neón/azul neón) » | Facture / Factura | — | « Nintendo Switch (Neon Rot/Blau) » |

- **Détecteur sur les 24 e-mails (6 commandes), leurs factures jointes et 8 PDF générés à part (4 factures, 4 bons de livraison)** : 0 texte dans une autre langue. Seuls signalements : rues « Hauptstraße 5 » et « Musterstraße 1 » (adresses), « To » (téraoctet), « Subtotal » (espagnol).
- **Libellés de commande traduits à la volée** (vérifiés en PHP) : « Livraison gratuite » enregistré sur une commande devient :
  - « Kostenloser Versand » / « Free shipping » / « Envío gratuito » ;
  - « TVA » devient « MwSt. » / « VAT » / « IVA » ;
  - « Paiement à la livraison » devient « Nachnahme » / « Cash on delivery » / « Pago contra reembolso ».
- **Commande FR de « kunde » consultée dans Mon compte** :
  - en **ES** : « PlayStation 5 Pro (2 TB) », « Envío: vía DHL Paket », « IVA », « Transferencia bancaria », bouton « Factura » ;
  - en **EN** : « VAT », « Bank transfer », « Invoice » ;
  - en **DE** : « MwSt. », « Banküberweisung », « Rechnung ».
- **Descriptions de paiement** enregistrées en allemand avec les textes par défaut de WooCommerce : affichées en FR, EN et ES au checkout et dans les e-mails, via le catalogue WooCommerce.

### Autres contrôles (point 6)

- **Liens** : 119 pages par langue, **630 liens internes vérifiés par langue, 0 lien cassé**.
  - Seuls signalements, voulus : les liens de la page 404 testée vers elle-même (sélecteur de langue) et `wp-comments-post.php`, qui n'accepte que le POST.
- **Prix** : EUR, « 1.999,00 € » ; mention « TVA incluse, hors frais de livraison » (lien vers Versand & Zahlung) dans chaque langue. Voir D5.
- **Mobile** (iPhone 13) : nom traduit le plus long (« Console portable ROG Xbox Ally X20 (OLED 7,4" · 1 To) ») sans débordement horizontal en FR, EN et ES.
- **Édition gaming / NeoPlay** (passage rapide, même site, thème `premium-shop-gaming`) : 74 pages par langue. Aucun texte réel dans une autre langue ; mêmes faux positifs et noms propres.

### Captures (`dist/audit-final/`)

- **Fiches produit** : `produit-fr-desktop.jpg`, `produit-en-desktop.jpg`, `produit-es-desktop.jpg`, et les versions `-mobile.jpg`.
- **Onglet « Informations complémentaires »** : `onglet-infos-fr.jpg`, `onglet-infos-en.jpg`, `onglet-infos-es.jpg`.
- **Factures** : `facture-286-fr.jpg`, `facture-287-en.jpg`, `facture-288-es.jpg`, `facture-289-de.jpg`.
- **Bons de livraison** : `bon-livraison-286-fr.jpg`, `bon-livraison-288-es.jpg`.

## 6. Exceptions et limites (non corrigeables par le thème)

- **Noms propres** : les titres officiels de jeux et de produits restent ceux de l'éditeur (« The Legend of Zelda: Tears of the Kingdom », « Donkey Kong Country: Tropical Freeze », « Animal Crossing: New Horizons », PlayStation, Joy-Con, DualSense…). Les adresses postales et l'e-mail ne se traduisent pas.
- **Textes saisis par l'exploitant** dans WooCommerce : description de paiement personnalisée, mode de livraison au nom inventé, bannière du Personnaliser.
  - Ils sont traduits automatiquement **seulement** s'il s'agit des textes par défaut de WooCommerce ou du thème.
  - Pour un texte personnel, écrire les 4 versions avec la syntaxe `[:de]Text[:fr]Texte[:en]Text[:es]Texto`, acceptée par le thème dans ces champs.
- **Format des nombres** : réglage unique de la boutique (« 1.999,00 € ») dans toutes les langues.
- **Textes du Personnaliser déjà enregistrés** sur le site en ligne (bandeau, hero, campagne) : ils priment sur les nouveaux textes par défaut (D6). Pour récupérer ces derniers, vider le champ concerné dans Apparence › Personnaliser.
- **Site en ligne** : le réseau de ce conteneur refuse spiele-de.shop (proxy 403). Aucun contrôle GET n'a donc pu être fait ici. Aucune requête POST ni commande n'a été envoyée.

## 7. Check-list de mise en production sur spiele-de.shop

1. **Sauvegarde** (base + `wp-content`) avant toute action.
2. **Thème** : Apparence › Thèmes › Ajouter › Téléverser `premium-shop-spiele-2.3.23.zip` › « Remplacer l'actif par la version téléversée ».
   - Au premier chargement, la mise à jour 2.3.23 ajoute les traductions des catégories existantes et vide le méga-menu.
3. **Vider le cache LWS** :
   - LWS Optimize › vider tout le cache ;
   - purge Varnish / CDN dans le panneau LWS si actif.
   - Sans purge, les pages en cache restent en allemand.
4. **Assistant du thème** (Apparence › Premium Shop) : lancer **Pages**, puis **Menus**. Il crée seulement ce qui manque (Impressum, AGB, Widerrufsbelehrung, Versand & Zahlung, Rückgabe…, traductions comprises) et n'écrase rien.
   - Vérifier puis compléter l'Impressum et les AGB : ils sont obligatoires en Allemagne.
5. **Réglages WooCommerce** :
   - devise **EUR** ;
   - pays de la boutique **Allemagne** ;
   - Taxes activées, **19 % « MwSt. »** pour DE, prix saisis TTC ;
   - Livraison : zone Allemagne (DHL…) ;
   - Visibilité du site : « Live » (pas « Coming soon »).
6. **PDF Invoices & Packing Slips** :
   - Documents › Facture : activée, **joindre à** « Commande en attente » (virement), « Commande en cours » et « Commande terminée » ;
   - téléchargement dans Mon compte : « seulement si une facture existe » ;
   - renseigner le nom, l'adresse et le logo de la boutique ;
   - ouvrir une fois l'onglet **État** (création du dossier temporaire).
7. **Packs de langue** : Tableau de bord › Mises à jour › **Traductions** à jour pour WordPress, WooCommerce et PDF Invoices en de_DE, fr_FR et es_ES (sinon lancer l'étape « Langues » de l'assistant).
8. **Réimporter le catalogue traduit** : Produits › Importer › `spiele-de-produits-import.csv` (version de cette branche, avec les colonnes `Meta: _ps_name_fr`…) :
   - cocher **« Mettre à jour les produits existants »** ;
   - ne rien changer au mapping (toutes les colonnes sont reconnues) ;
   - résultat attendu : 80 mis à jour, 0 échec.
9. **Contrôle final** dans une fenêtre privée, navigateur en français puis en espagnol :
   - accueil redirigé dans la langue, fiche produit et méga-menu traduits ;
   - une commande test en virement ;
   - e-mail et facture PDF dans la langue ;
   - e-mail admin en allemand ;
   - annuler ensuite la commande test.
10. Textes personnels (descriptions de paiement, bannières) : version multilingue `[:de]…[:fr]…[:en]…[:es]…` si besoin.

## 8. Fichiers et paquets

- **Thème (2.3.23)** :
  - `functions.php`, `style.css`, `readme.txt` ;
  - `inc/upgrade.php`, `inc/woocommerce/order-language.php`, `inc/class-premium-shop-walker-nav.php`, `inc/i18n-content.php`, `inc/woocommerce/product-translations.php` ;
  - `assets/css/woocommerce.css` (+ fichiers minifiés et `assets/build/`).
- **Paquets** : `dist/premium-shop-spiele-2.3.23.zip`, `dist/premium-shop-gaming-2.3.23.zip`, `dist/premium-shop-2.3.23.zip`. Les mêmes existent sans numéro de version.
- **Captures** : `dist/audit-final/`.
