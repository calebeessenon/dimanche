# Audit des extensions — textes en langue étrangère — Spiele-DE 2.3.24

Date : 9 décembre 2026 · Branche : `ccr-761b2ee0-8az5vc`

**Plainte de l'exploitant** : sur le checkout en blocs de spiele-de.shop affiché en français, la case sous l'e-mail est en allemand : « Ich würde gerne exklusive E-Mails mit Sonderangeboten und Produktinformationen erhalten ». Tout le reste est en français. Il demande : « certains composants WooCommerce se comportent mal, corrige-le pour de bon ».

**Résultat** :

- **Reproduit à l'identique** : même texte allemand, au même endroit, en FR, EN et ES. Capture : `dist/audit-plugins/avant-checkout-fr-2.3.23.jpg`.
- **Corrigé dans le thème 2.3.24**, de façon générale (toutes les extensions, y compris celles ajoutées plus tard), et pas seulement pour MailPoet.
- **Après correction** : **0 texte réellement étranger** dans le panier, le checkout, « commande reçue », Mon compte, la fiche produit et les e-mails (WooCommerce + MailPoet), en FR, EN, ES et DE.
- **Paquets** : `dist/premium-shop-spiele-2.3.24.zip`, `premium-shop-gaming-2.3.24.zip`, `premium-shop-2.3.24.zip`.
  - Vérifié : « Premium Shop Spiele-DE », `PREMIUM_SHOP_BRAND 'spiele'`, version 2.3.24.

## 1. Environnement reproduit

- **Pile** : MariaDB, PHP 8.3, **WordPress 7.2** (dernière version, paquet **de_DE**) et **WooCommerce 11.3.1**.
- **Extensions du site en ligne** (dernières versions de wordpress.org), **activées avec le site en de_DE**, comme sur le site réel :

| Extension | Version |
|---|---|
| MailPoet | 5.47.0 |
| WooPayments | 11.3.0 |
| WooCommerce PayPal Payments | 4.2.3 |
| Jetpack | 16.4 |
| Jetpack Boost | 4.10.0 |
| Google for WooCommerce | 3.12.0 |
| Reddit for WooCommerce | 1.1.1 |
| Snapchat for WooCommerce | 1.0.10 |
| PDF Invoices & Packing Slips | 6.0.1 |

- **MailPoet** :
  - case d'inscription au checkout activée ;
  - texte enregistré en allemand, comme sur le site réel (le texte exact de la capture) ;
  - e-mail de confirmation activé, sujet enregistré en allemand.
- **Thème** : Spiele-DE synchronisé depuis les sources, puis l'**assistant** (langues, pages, menus, style gaming).
- **Boutique** :
  - EUR, Allemagne, TVA 19 % « MwSt. » ;
  - DHL Paket ;
  - virement et paiement à la livraison.
- **Catalogue** : **CSV traduit de 80 produits** importé avec l'importeur WooCommerce (80 créés, 0 échec ; colonne Images vidée).
- **E-mails** : tous capturés, ceux de WooCommerce (`wp_mail`) comme ceux de MailPoet (son propre envoi).
- **Pilotage** : Playwright (Chromium), avec les cookies `ps_lang`/`ps_lc`, la langue du navigateur et `Accept-Language`.

### Limites de la reproduction

- **WooPayments** : aucune méthode de paiement ni bouton WooPay ne s'affiche sans compte WooPayments connecté, même en mode test.
- **PayPal Payments** : pas de bouton PayPal ni de message « Payer plus tard » sans compte (même sandbox).
- **Couverture de ces deux extensions** :
  - leurs **traductions** (PHP et JS) sont couvertes par l'installateur de packs de langue ;
  - leurs **textes enregistrés** sont couverts par la couche « textes enregistrés » ;
  - vérifié directement en PHP : PayPal « Später Bezahlen » → « Payer plus tard » / « Paga más tarde » / « Pay Later », et « Mit PayPal zahlen. » → « Payer avec PayPal. ».
- **Site en ligne** : le réseau de ce conteneur refuse spiele-de.shop (proxy 403). Aucune requête n'a été envoyée au site, ni GET ni POST.

## 2. Ce qui a été trouvé

Le parcours couvre, dans chaque langue :

- la fiche produit et Mon compte (déconnecté) ;
- le **panier en blocs** ;
- le **checkout en blocs** : vide, avec ses erreurs de validation, puis rempli avec la case MailPoet cochée et le virement choisi ;
- une **vraie commande**, avec la page « commande reçue » ;
- **Mon compte connecté** : 6 pages ;
- tous les **e-mails**.

Les textes relevés sont les nœuds de texte, y compris cachés et `<template>`, les attributs `aria-label`, `placeholder`, `title` et `alt`, et le `<title>`.

| # | Texte | Où | Cause | Catégorie |
|---|---|---|---|---|
| E1 | « Ich würde gerne exklusive E-Mails mit Sonderangeboten und Produktinformationen erhalten » en FR, EN, ES | Checkout en blocs (bloc MailPoet), checkout classique | MailPoet **enregistre** ce texte dans ses réglages, dans la langue du tableau de bord au moment de l'activation. Le bloc le lit dans `wcSettings.mailpoet_data.defaultText`, sans traduction. | (b) texte enregistré |
| E2 | E-mail MailPoet « Confirmez votre inscription » **en anglais** pour un client français | E-mail de confirmation (envoyé au checkout si la case est cochée) | La traduction française de MailPoet sur wordpress.org ne contient pas le sujet ni le corps de cet e-mail. | (a) traduction manquante |
| E3 | Modèle « personnalisé » de l'e-mail de confirmation : sujet allemand enregistré, corps **anglais codé en dur** (« Click here to confirm your subscription », « Thank you, », « Unsubscribe », « Manage subscription », « Add your postal address here! ») | E-mail de confirmation quand l'éditeur MailPoet est utilisé | Le modèle `template-confirmation.json` de MailPoet n'est pas traduisible ; le sujet est enregistré à la création. | (b) + (c) codé en dur |
| E4 | Packs de langue **fr_FR/es_ES absents** pour MailPoet, PayPal Payments, Jetpack, PDF Invoices… | Toutes les chaînes de ces extensions (PHP et JS) | L'étape « Langues » de l'assistant (2.3.23) n'installait que les packs de WordPress et des extensions présentes à ce moment-là. Une extension ajoutée ensuite restait sans français ni espagnol. | (a) |
| E5 | Risque : textes d'une extension chargés **avant** le changement de langue du thème | Extensions qui traduisent tôt (MailPoet charge son `.mo` par chemin, avec la langue du site) | Le thème rechargeait seulement les textes de WordPress. | (a) |

**Packs de langue manquants sur wordpress.org (le thème ne peut pas les créer)** :

- WooPayments, Google for WooCommerce, Reddit et Snapchat for WooCommerce n'ont **pas de pack fr_FR ni de_DE** sur wordpress.org ; ils en ont un en es_ES.
- wordpress.org ne publie un pack qu'au-delà de 90 % de traduction.
- WooPayments complète normalement ses traductions depuis translate.wordpress.com (bloqué ici, mais fonctionnel sur un vrai hébergement).
- Les textes de ces extensions visibles au checkout se limitent aux titres et descriptions de paiement, que la couche « textes enregistrés » traduit.

### Nombre de signalements avant correction (thème 2.3.23)

| Langue | Textes signalés | Réellement étrangers |
|---|---|---|
| FR | 37 (7 distincts) | **E1** sur 3 états du checkout ; **E2** dans l'e-mail de confirmation |
| EN | 15 (5 distincts) | **E1** |
| ES | 13 (5 distincts) | **E1** |
| DE | 7 (2 distincts) | 0 |

Les autres signalements sont des faux positifs : adresse de la société « Käsereistrasse 2 », « Hauptstraße 5 », « Español » dans le sélecteur de langue, Land « Baden-Württemberg », « Subtotal » (identique en espagnol), « Apple Pay » et « Google Pay ».

## 3. Corrections (thème 2.3.24)

Nouveau fichier **`inc/plugin-i18n.php`**, plus des retouches dans `inc/i18n.php`, `inc/woocommerce/order-language.php`, `inc/admin/onboarding.php` et `inc/upgrade.php`.

### (a) Packs de langue de toutes les extensions, automatiquement

- **Installateur** `premium_shop_install_language_packs()` : il passe par l'API de WordPress lui-même.
  1. `wp_download_language_pack` installe WordPress en de_DE, fr_FR et es_ES.
  2. Les filtres `plugins_update_check_locales` et `themes_update_check_locales` demandent toujours les 3 langues de la boutique, même si WordPress n'en a qu'une.
  3. `wp_update_plugins`, `wp_update_themes` et `wp_get_translation_updates` listent les traductions disponibles.
  4. `Language_Pack_Upgrader::bulk_upgrade` les installe.
- **Couverture** : **toutes** les extensions et tous les thèmes actifs, y compris MailPoet, qui ajoute ses propres traductions à cette liste.
- **Quand il s'exécute** :
  - étape « Langues » de l'assistant ;
  - en arrière-plan (WP-Cron) **après l'activation** d'une extension ;
  - **après la mise à jour** d'une extension ou d'un thème ;
  - à la **mise à jour du thème en 2.3.24** ;
  - en filet de sécurité, au premier chargement du tableau de bord par un administrateur **dès que la liste des extensions actives ou leurs versions change** (empreinte enregistrée), si WP-Cron ne tourne pas.
  - Résultat enregistré, avec la liste des packs introuvables sur wordpress.org.
- **Prouvé** : au premier chargement de `/wp-admin/` après la mise à jour, **27 packs installés en 7 s** (MailPoet, PayPal Payments, Jetpack, Jetpack Boost, PDF Invoices en fr_FR et es_ES, etc.).
- **La langue du visiteur s'applique aussi aux extensions** :
  - les domaines de texte chargés avant le changement de langue sont **déchargés puis rechargés** dans la langue du visiteur ;
  - un `.mo` chargé par chemin dans une autre langue est remplacé par celui de la langue du visiteur (`load_textdomain_mofile`), pour les pages, les e-mails et les factures ;
  - même chose pour les **traductions JavaScript** (`load_script_translation_file`).
- **Vérifié** sur la page du checkout : les traductions JS de `woocommerce` et `woocommerce-paypal-payments` sont imprimées avec `"lang":"fr"` en FR et `"es"` en ES. Le bouton du checkout en blocs indique « Commander », « Realizar el pedido », « Zahlungspflichtig bestellen » ou « Place Order » selon le visiteur.

### (b) Couche « textes enregistrés »

- **Fonction** `premium_shop_saved_text( $texte )`. Elle renvoie le texte dans la langue courante (page, e-mail ou facture), dans cet ordre :
  1. les versions **`[:de]…[:fr]…[:en]…[:es]…`** écrites par l'exploitant (syntaxe désormais acceptée aussi dans les réglages des extensions) ;
  2. un **dictionnaire** du thème (DE, FR, EN, ES) pour les textes sans traduction. Il contient l'opt-in MailPoet, le sujet, le corps et le modèle de l'e-mail de confirmation, ainsi que « Unsubscribe » et « Manage subscription ». Il est extensible par le filtre `premium_shop_saved_text_dictionary` ;
  3. les **fichiers de langue des extensions** : un texte par défaut enregistré dans une langue est reconnu, puis rendu dans la langue du visiteur. Cela concerne WooCommerce, MailPoet, WooPayments, PayPal, PDF Invoices et toute autre extension active (filtre `premium_shop_saved_text_domains`).
- **Textes jamais modifiés** : les textes inconnus (noms de produits, adresses, textes personnels sans `[:xx]`) restent tels quels.

**Endroits où la couche s'applique** :

| Endroit | Mécanisme |
|---|---|
| Blocs panier, checkout et mini-panier (React) | Données `wcSettings` filtrées juste avant leur impression (`mailpoet_data.defaultText`, données des moyens de paiement en blocs, etc.) |
| Attributs de blocs enregistrés dans la page (`woocommerce/*`, `mailpoet/*`, PayPal, WooPayments) | `render_block_data` |
| Checkout classique MailPoet | Filtre `mailpoet_woocommerce_checkout_optin_template` |
| Titres et descriptions de paiement, instructions, textes de confidentialité WooCommerce | Filtres existants `woocommerce_gateway_*` et `option_*`, qui passent maintenant par la couche (toutes les extensions, plus seulement WooCommerce) |
| E-mail de confirmation MailPoet (modèle personnalisé) | Filtre `mailpoet_rendering_post_process`. Sujet remplacé **en mémoire seulement**, jamais enregistré : vérifié, la base garde le sujet d'origine. |
| Chaînes d'extension sans traduction dans la langue | Filtre `gettext`, avec repli sur le dictionnaire (corps et sujet de confirmation MailPoet en français) |
| Dernier recours | Petit traducteur DOM, uniquement sur panier, checkout et Mon compte, et uniquement pour les textes du dictionnaire |

- **Migration à la mise à jour (`premium_shop_upgrade_2_3_24`)** :
  - purge des recherches de traduction mises en cache par les versions précédentes (`ps_wct_*`), pour qu'un texte inconnu hier soit traduit aujourd'hui ;
  - remise à zéro de l'empreinte des packs, puis installation en arrière-plan.
  - **Aucun réglage d'extension n'est réécrit en base** : le texte enregistré par MailPoet reste celui du tableau de bord, et la traduction se fait à l'affichage. Le site reste donc correct si le thème change.

### (c) Codé en dur

- Le modèle de l'e-mail de confirmation MailPoet (anglais en dur) est couvert par le dictionnaire (voir (b)).
- Aucun autre texte codé en dur trouvé dans les pages parcourues.

## 4. Preuves après correction

### Pages (checkout en blocs, panier, commande reçue, produit, Mon compte)

| Langue | Opt-in MailPoet au checkout | Bouton | Signalements restants | Réellement étrangers |
|---|---|---|---|---|
| **FR** | « Je souhaite recevoir des e-mails exclusifs avec des offres spéciales et des informations sur les produits » | Commander | 9 (3 distincts) : adresse de la société, « Hauptstraße 5 » (adresse client), « Español » | **0** |
| **EN** | « I would like to receive exclusive emails with discounts and product information » | Place Order | 12 (4 distincts) : idem + « Baden-Württemberg » | **0** |
| **ES** | « Me gustaría recibir correos electrónicos exclusivos con descuentos e información de productos » | Realizar el pedido | 10 (4 distincts) : idem + « Subtotal » (mot espagnol) | **0** |
| **DE** | « Ich würde gerne exklusive E-Mails mit Sonderangeboten und Produktinformationen erhalten » | Zahlungspflichtig bestellen | 7 (2 distincts) : « Español », « Land/Region » (allemand) | **0** |

- **Mon compte connecté** (tableau de bord, commandes, téléchargements, adresses, compte…, 6 pages) : **0 signalement** dans les 4 langues.
- **Captures** (`dist/audit-plugins/`) :
  - `checkout-bloc-fr.jpg`, `checkout-bloc-en.jpg`, `checkout-bloc-es.jpg`, `checkout-bloc-de.jpg` ;
  - avant : `avant-checkout-fr-2.3.23.jpg`.

### E-mails (4 commandes réelles par le checkout en blocs, case MailPoet cochée)

| Langue | E-mail client WooCommerce | Confirmation MailPoet (sujet) | Corps de la confirmation | E-mail admin | Textes étrangers |
|---|---|---|---|---|---|
| FR | « Votre commande sur Spiele-DE a été reçue » | **« Confirmez votre inscription à Spiele-DE »** (avant : anglais) | « Bonjour Anna, Vous recevez ce message car vous vous êtes inscrit à Spiele-DE… Cliquez ici pour confirmer votre inscription… Merci, » | allemand | **0** |
| EN | « Your Spiele-DE order has been received! » | « Confirm your subscription to Spiele-DE » | anglais | allemand | **0** |
| ES | « ¡Hemos recibido tu pedido en Spiele-DE! » | « Confirma tu suscripción a Spiele-DE » | espagnol | allemand | **0** |
| DE | « Deine Bestellung bei Spiele-DE ist eingegangen! » | « Bestätige dein Abonnement für Spiele-DE » | allemand | allemand | **0** |

- **Faux positifs restants** : « Hauptstraße 5 » (adresse du client) et « Subtotal » (espagnol).
- **Modèle MailPoet « personnalisé »** (sujet allemand enregistré, modèle anglais), rendu pour un client français : sujet « Confirmez votre inscription à Spiele-DE », corps « Bonjour admin, Vous recevez ce message… Cliquez ici pour confirmer votre inscription… Merci, … Si vous avez reçu cet e-mail par erreur… ». Le sujet en base reste « Bestätige dein Abonnement für [site:title] ».
- **Factures PDF** : l'extension est active ; ses packs fr_FR et es_ES sont maintenant installés automatiquement. Le contenu des factures a été vérifié dans l'audit 2.3.23 (aucune modification de ce côté).

## 4 bis. Mini-panier dans la mauvaise langue (correction faite sur le site en ligne, intégrée ici)

Un audit fait directement sur spiele-de.shop a trouvé et corrigé à la main, dans `inc/i18n.php` du site, un mélange de langues dans le mini-panier : fiche produit allemande (« In den Warenkorb ») avec un mini-panier français (« Sous-total », « Plus que … pour la livraison gratuite »).

**Causes**, reproduites ici :

- **Langue non transmise en allemand** : le thème n'ajoutait `lang=` aux appels AJAX de WooCommerce (mini-panier, barre de livraison gratuite, ajout au panier) que pour FR, EN et ES. En allemand, la langue par défaut, le serveur la devinait avec un cookie qui valait souvent encore « fr ».
- **Mini-panier mémorisé sans langue** : le navigateur le gardait sous un seul nom (`wc_fragments_…`, `wc_cart_hash_…`) pour toutes les langues, et réaffichait donc l'ancienne langue après un changement.

**Correction dans le thème** (`inc/i18n.php`) :

- la langue est envoyée dans toutes les langues ;
- le mini-panier est mémorisé séparément pour chaque langue (filtres `woocommerce_cart_fragment_name` et `woocommerce_cart_hash_key`).

**La modification faite à la main sur le site est donc incluse dans 2.3.24** : la mise à jour du thème ne la perd pas.

| Parcours | Avant (page / mini-panier) | Après (page / mini-panier) |
|---|---|---|
| FR → DE | « In den Warenkorb » / « double station de recharge… Sous-total » | « In den Warenkorb » / « Zweifach-Ladedock für PS5 – Weiß, Zwischensumme » |
| DE → FR | « Ajouter au panier » / « Zweifach-Ladedock… Zwischensumme » | « Ajouter au panier » / « double station de recharge… Sous-total » |
| ES → DE | « In den Warenkorb » / « base de carga doble… » | tout en allemand |
| EN → DE | « In den Warenkorb » / « dual charging dock… » | tout en allemand |

Le parcours du checkout en blocs a été refait après cette correction, en FR et DE, sans nouveau signalement.

## 5. Check-list pour le site en ligne (spiele-de.shop)

1. **Sauvegarde** (base + `wp-content`).
2. **Thème** : Apparence › Thèmes › Ajouter › Téléverser `premium-shop-spiele-2.3.24.zip` › « Remplacer l'actif par la version téléversée ». Le fichier `inc/i18n.php` modifié à la main sur le site est remplacé par celui de 2.3.24, qui contient la même correction (voir § 4 bis) : rien à recopier.
3. **Tableau de bord › Mises à jour** :
   - ouvrir la page une fois (le thème y installe les packs manquants de toutes les extensions en de, fr et es) ;
   - puis cliquer sur **« Mettre à jour les traductions »** si le bouton apparaît ;
   - optionnel : Apparence › Premium Shop › étape **Langues** fait la même chose.
4. **Vider le cache LWS** :
   - LWS Optimize › vider tout le cache ;
   - purge Varnish / CDN dans le panneau LWS si actif.
   - Sans purge, les pages en cache gardent l'ancien texte.
5. **Contrôle** dans une fenêtre privée, navigateur en français :
   - Panier › Commander : la case MailPoet doit être en français ;
   - recommencer en espagnol et en anglais.
6. **Réglages WooCommerce à corriger** : le checkout en ligne affiche encore des **prix en CHF** et un tarif **« Livraison express CHF 29.00 »** (visibles sur la capture de l'exploitant). Le thème ne change pas ces réglages, c'est à l'exploitant de le faire :
   - WooCommerce › Réglages › Général : **Devise = Euro (€)** et **Pays/région de la boutique = Allemagne** (adresse de la boutique en Allemagne) ;
   - recommandé : Position de la devise « À droite avec espace », séparateur des milliers « . » et décimal « , », pour afficher « 1.999,00 € » ;
   - WooCommerce › Réglages › Expédition :
     - créer ou modifier une **zone « Allemagne »** (région : Allemagne) avec les modes voulus (ex. DHL Paket 4,99 €, livraison gratuite dès 150 €) ;
     - **supprimer ou corriger la zone ou le mode en CHF « Livraison express 29.00 »** (zone Suisse ou « Partout ailleurs ») ;
   - WooCommerce › Réglages › TVA : 19 % « MwSt. » pour DE, prix saisis TTC ;
   - vérifier aussi les montants dans **WooPayments** et **PayPal Payments** : la devise du compte doit être EUR.
7. **Textes personnels** (titre ou description d'un moyen de paiement, case MailPoet modifiée) : écrire les 4 versions `[:de]…[:fr]…[:en]…[:es]…`, désormais acceptées dans ces champs. Un texte laissé à sa valeur par défaut se traduit tout seul.
8. **Extension ajoutée plus tard** : rien à faire. Ses packs de langue s'installent automatiquement après l'activation, puis s'affichent dans la langue du visiteur.

## 6. Fichiers

- **Thème 2.3.24** :
  - `inc/plugin-i18n.php` (nouveau) ;
  - `inc/i18n.php` : rechargement des domaines d'extension ;
  - `inc/woocommerce/order-language.php` : textes de paiement et options passent par la couche ; ancien installateur remplacé ;
  - `inc/admin/onboarding.php` : étape « Langues » = installateur complet ;
  - `inc/upgrade.php` : hook `premium_shop_upgrade_2_3_24` ;
  - `functions.php`, `style.css`, `readme.txt`.
- **Paquets** : `dist/premium-shop-spiele-2.3.24.zip`, `dist/premium-shop-gaming-2.3.24.zip`, `dist/premium-shop-2.3.24.zip`. Les mêmes existent sans numéro de version.
- **Captures** : `dist/audit-plugins/`.
