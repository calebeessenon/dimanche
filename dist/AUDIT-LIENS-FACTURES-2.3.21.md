# Audit des liens et des factures PDF — Premium Shop Gaming / Spiele-DE 2.3.21 (corrigé en 2.3.22)

Date : 8 décembre 2026 · Branche : `ccr-761b2ee0-8az5vc`

**Problèmes signalés** : « le lien vers la boutique est cassé quelque part » sur le site en ligne. Demandes : vérifier tous les liens, que tout fonctionne et que chaque client reçoive sa facture PDF dans la langue de son navigateur.

**Résultat** : 4 défauts de liens trouvés et corrigés dans le thème (version **2.3.22**), 1 défaut de données corrigé dans le catalogue CSV, et la case AGB ajoutée au checkout en blocs de Spiele-DE (D5). Après correction : **0 lien cassé** sur les deux éditions, dans les 4 langues. Les factures PDF sont dans la langue du navigateur dans tous les scénarios testés, y compris derrière un cache de pages.

## 1. Environnement reproduit

- **Pile** : MariaDB 10.11, PHP 8.3 (`php -S`, 8 workers), **WordPress 7.1.5** (paquet fr_FR), **WooCommerce 11.3.1**, **PDF Invoices & Packing Slips for WooCommerce 6.0.1**.
- **Débogage** : `WP_DEBUG` + `WP_DEBUG_LOG`. Les e-mails sont capturés par un mu-plugin `pre_wp_mail` (copie des pièces jointes).
- **Pilotage** : scripts PHP qui chargent `wp-load.php`. Playwright (Chromium) pour le navigateur.
- **Packs de langue** : cœur, WooCommerce et PDF Invoices en de_DE, fr_FR et es_ES, téléchargés depuis downloads.wordpress.org.
  - Remarque : depuis ce conteneur, le client HTTP de WordPress ne passait pas par le proxy. Les packs ont donc été téléchargés avec curl. L'assistant `premium_shop_setup_languages(true)` a ensuite bien basculé le site en `de_DE`.

### Scénario du site réel (édition gaming, port 8080)

1. **Installation de WordPress en `fr_FR` dès le départ.**
2. **Activation de WooCommerce en français.** Pages créées : `/boutique/`, `/panier/`, `/commander/` (checkout en blocs), `/mon-compte/`. Bases d'URL : `produit`, `categorie-produit`.
3. **Réglages de la boutique** :
   - CHF.
   - Zone CH : PostPac Priority CHF 9, Express CHF 19, livraison gratuite dès CHF 150.
   - Paiements : BACS + COD, avec des titres enregistrés en français.
   - Permaliens `/%postname%/`.
4. **Thème** : installation de `dist/premium-shop-gaming.zip` (2.3.21, reconstruit avec `build.sh`), puis assistant :
   - langues (site passé en `de_DE`) ;
   - pages, menus et images ;
   - catalogue de démonstration (26 produits, 6 catégories).
5. **Comme le fera l'utilisateur** :
   - les 26 produits de démonstration sont mis à la corbeille, puis la corbeille est vidée ;
   - les 6 catégories de démonstration sont supprimées.
6. **Import du catalogue de 80 produits** avec l'importeur WooCommerce réel et le mapping automatique de l'écran d'import (aucune colonne non reconnue).
   - Copie de `dist/konsolen-produits-import.csv` **avec la colonne Images vidée** : api.konsolen-ch.shop n'est pas joignable d'ici. Le CSV livré n'a pas été modifié pour cela.
   - 1ᵉʳ passage : 80 créés, 0 échec. 2ᵉ passage (`update_existing`) : 80 mis à jour, 0 doublon.
7. **Client test** « kunde ». Le plugin PDF est activé et configuré :
   - facture jointe aux e-mails client « Commande en cours » et « Commande terminée » ;
   - bouton « Télécharger la facture » dans Mon compte, réglé sur « seulement quand une facture existe ».

### Contrôle de l'import (80 produits, comparaison champ par champ avec le CSV)

| Contrôle | Résultat |
|---|---|
| Nom, SKU, statut publié | ✅ 80/80 |
| Prix normal / prix soldé | ✅ 80/80 |
| GTIN (`global_unique_id`) | ✅ 80/80 |
| Marques (`product_brand`, 12 marques) | ✅ 80/80 |
| Poids, L × l × H | ✅ 80/80 |
| Catégories hiérarchiques (Nintendo › Spiele 25, Nintendo › Zubehör 19, PlayStation › Konsolen 4, Xbox › Konsolen 3…), 3 parents et 15 sous-catégories | ✅ 80/80 |
| Attributs (Farbe, Gerätetyp, Auflösung, Konnektivität, Garantie) | 🔧 **corrigé**, voir défaut D1 |

## 2. Défauts trouvés et corrections

### D1 — CSV : une valeur d'attribut coupée en deux (données)

- **Fichier** : `premium-shop-dev/merchant-feed/convert.py`.
- **Symptôme** : 3 produits avaient une « Auflösung » éclatée en 2 valeurs dans l'onglet « Informations complémentaires » :
  - PS VR2 : « 4K OLED (2000 × 2040 pro Auge » + « bis zu 120 Hz) » ;
  - ROG Xbox Ally X : « 7,4" FHD OLED (1920 × 1080 » + « 120 Hz) » ;
  - Xbox Series S : « 1440p (Quad HD) » + « bis 120 BpS ».
- **Cause** :
  - le flux Merchant sépare par « / » aussi bien plusieurs valeurs (couleurs, connectique) que des parties d'un même texte ;
  - le convertisseur transformait tous les « / » en virgules non échappées ;
  - WooCommerce coupe les valeurs sur les virgules.
- **Correction** :
  - « / » ne sépare plusieurs valeurs que pour `Farbe` et `Konnektivität` ;
  - ailleurs il devient une virgule échappée (`\,`), donc une seule valeur.
  - `dist/konsolen-produits-import.csv` a été régénéré (3 lignes changent).
  - `dist/spiele-de-produits-import.csv`, la variante allemande ajoutée en parallèle sur la branche, avait le même défaut. Il a été régénéré avec l'option `de`.
- **Vérifié** : après réimport, chaque attribut correspond exactement au CSV (ex. `Auflösung = ["7,4" FHD OLED (1920 × 1080, 120 Hz)"]`, `Konnektivität = ["Wi-Fi","Bluetooth","USB-C","3,5 mm Klinke"]`).

### D2 — Pages de marque introuvables en FR, EN et ES (liens cassés trouvés par le parcours)

- **Où** : sur chaque fiche produit, le lien de la marque (et le sélecteur de langue des pages de marque).
- **Symptôme (2.3.21)** :
  - en DE, `/Marke/sony/` fonctionne ;
  - en FR, `/marque/sandisk/`, en EN `/brand/sandisk/`, en ES `/marca/sandisk/` renvoient une **404**.
  - Le parcours a compté 25 liens cassés par langue (5 marques × 5 liens).
  - Pour les autres marques (Sony, Nintendo…), WordPress « devinait » une redirection vers **une fiche produit quelconque** au lieu de la page de la marque. Les liens de marque étaient donc faux pour toutes les marques en FR, EN et ES.
- **Cause** :
  - WooCommerce traduit la base d'URL « brand » dans la langue de chaque requête ;
  - le thème change la langue par visiteur ;
  - les règles d'URL du site ne connaissent qu'une seule base (celle de la langue active lors de leur dernière régénération).
- **Correction** : nouveau fichier `inc/woocommerce/brand-permalinks.php` (commit parallèle de la branche, conservé lors de la fusion ; ma correction équivalente a été retirée pour éviter un doublon).
  - **Base fixe** : `/marke/` pour l'édition Spiele-DE (droit allemand), `/brand/` sinon, ou la base réglée dans Réglages › Permaliens.
  - Règles régénérées automatiquement une fois.
  - **Redirection 301** des anciennes formes traduites (`/Marke/…`, `/marque/…`, `/marca/…`).
- **Vérifié** :
  - `/Marke/sandisk/` et `/marque/sandisk/` → 301 vers `/brand/sandisk/` (200) ;
  - sur Spiele-DE, `/marca/sandisk/` → 301 vers `/marke/sandisk/` (200).

### D3 — Le lien « Shop » reproduit et expliqué (cause probable du problème signalé)

L'assistant crée les menus avec des **liens personnalisés**. Leur adresse est figée au moment de la création : `http://domaine/boutique/`, car WordPress a été installé en français. Le titre de la page, lui, est traduit en « Shop ». Trois manières réalistes de casser le lien ont été reproduites sur 2.3.21 :

| Scénario reproduit (2.3.21) | Effet constaté |
|---|---|
| L'administrateur renomme l'adresse de la page « Shop » de `boutique` en `shop` (naturel sur un site allemand dont la page s'appelle « Shop ») | Les liens du menu principal « Shop », « Kategorien » et « Angebote » et du pied de page « Alle Produkte », « Neuheiten », « Bestseller » et « Angebote » pointent toujours vers `/boutique/` → **404**. WordPress ne garde pas les anciennes adresses des **pages** (seulement des articles), donc aucune redirection. |
| Site d'abord monté sur une adresse provisoire, en http, ou sur un autre domaine, puis déplacé | Les liens du menu gardent l'ancien domaine → **lien vers un autre domaine**. |
| Bouton du Personnaliser (« Jetzt shoppen », « Aktuelle Angebote », campagne) rempli avec `shop` | WordPress l'enregistre en `http://shop` → lien vers un site inexistant. |
| Bouton rempli avec `/shop/` (alors que la boutique est `/boutique/`) | **404**. |
| Page boutique mise à la corbeille par erreur | Liens vers `/boutique__trashed/` → 404 (y compris « Discover the shop » sur la page 404 et le panier vide). |

Le parcours du site **tel qu'installé** (sans ces manipulations) ne montrait aucun lien « Shop » cassé. Le défaut vient donc d'une modification faite après l'assistant sur le site en ligne : adresse de page, domaine, https ou Personnaliser. Le thème rend désormais tous ces cas sans effet.

**Corrections dans le thème (2.3.22)** :

- **Nouveau fichier `inc/woocommerce/shop-links.php`** :
  - Les liens personnalisés des menus vers la boutique, le panier, le checkout, Mon compte et l'accueil sont **recalculés à l'affichage** à partir de l'adresse actuelle de la page. Les paramètres (`?on_sale=1`, `?orderby=…`) sont conservés.
  - L'assistant marque ses liens (`_ps_link`). La mise à jour 2.3.22 marque aussi les liens des menus existants, y compris ceux qui portent un ancien domaine.
  - Une ancienne adresse de ces pages (mémorisée lors d'un changement) ou leur nom usuel dans une autre langue est **redirigé en 301** au lieu d'une 404 :
    - boutique : `/shop/`, `/boutique/`, `/tienda/` ;
    - panier : `/warenkorb/`, `/cart/`, `/carrito/` ;
    - checkout : `/kasse/`, `/checkout/` ;
    - compte : `/mein-konto/`, `/my-account/`, `/mi-cuenta/`.
  - Si la page boutique manque, est à la corbeille ou en brouillon, les liens « boutique » pointent vers l'archive produits (`/?post_type=product`, qui fonctionne).
- **Personnaliser** (`inc/helpers.php`, `inc/customizer/customizer.php`) :
  - une adresse saisie sans `https://` ni `/` (`shop`) devient une page du site ;
  - les valeurs déjà enregistrées en `http://shop` sont corrigées à l'affichage ;
  - un bouton vers `/shop/` suit l'adresse actuelle de la boutique.
  - Champs concernés : boutons du hero, campagne, bandeau d'annonce, liens des marques.
- **« Discover the shop »** (page 404 et panier vide) et la section de contenu utilisent la même fonction (`premium_shop_shop_url()`) au lieu de `wc_get_page_permalink( 'shop' )`.
- **Vérifié après correction** :
  - adresse renommée en `/shop/` : tous les liens du menu suivent (`/shop/`, `/shop/?on_sale=1`) et `/boutique/?on_sale=1` → 301 `/shop/?on_sale=1` ;
  - `http://shop` et `/shop/?on_sale=1` dans le Personnaliser → `/boutique/` et `/boutique/?on_sale=1` ;
  - menus avec un ancien domaine → liens remis sur le domaine actuel après la mise à jour (8 liens marqués) ;
  - page boutique à la corbeille → liens vers `/?post_type=product` (200, catalogue affiché) ;
  - `/shop/`, `/tienda/` → 301 `/boutique/` ; `/warenkorb/`, `/cart/` → `/panier/` ; `/kasse/` → `/commander/` ; `/mein-konto/` → `/mon-compte/`.

### D4 — Autres corrections mineures

- **Sélecteur de langue** (`inc/i18n.php`) : sur un WordPress installé dans un sous-dossier, le dossier était répété dans l'URL (`/sous-dossier/sous-dossier/boutique/?lang=fr`), ce qui donnait une 404. L'URL est maintenant construite à partir de l'origine du site et de l'URL demandée.
- **Diaporama de l'accueil et vignettes de catégories** : les caches sont vidés aussi quand une catégorie ou un produit est supprimé définitivement. Aucun lien cassé n'avait été constaté (le code ignorait déjà les catégories disparues), mais les données restaient périmées jusqu'à une heure.

### D5 — Spiele-DE : pas de case à cocher AGB au checkout en blocs

- **Constat** : la page `/commander/` créée par WooCommerce utilise le checkout en blocs. Son bloc « Conditions générales » n'affichait qu'une phrase (« Wenn du den Einkauf fortsetzt, stimmst du unseren AGB … zu »), sans case à cocher. Le réglage AGB du thème (`woocommerce_terms_page_id`, 2.3.21) n'agit que sur le checkout classique.
- **Correction** (`inc/woocommerce/shop-links.php`) : en mode droit allemand, le bloc est affiché avec l'option « case à cocher obligatoire ». Une option activée à la main dans l'éditeur est respectée. L'édition NeoPlay (droit suisse) n'est pas modifiée.
- **Vérifié** sur Spiele-DE en DE, FR, EN et ES :
  - case présente avec le texte traduit (« Du musst unseren Allgemeine Geschäftsbedingungen und unserer Datenschutzerklärung zustimmen… ») ;
  - liens `/agb/` et `/datenschutzerklaerung/` en 200 ;
  - commande **bloquée** sans la case ;
  - commande passée normalement quand elle est cochée (commande FR, facture « Facture » jointe).

### Ce qui n'était pas cassé après suppression de la démo

- **Menus** : aucune catégorie de démonstration n'y figurait. WordPress supprime de toute façon les éléments de menu d'une catégorie supprimée.
- **Méga-menu** : vidé à la suppression des catégories.
- **Tuiles de catégories de l'accueil** : catégories réelles.
- **Hero, pastilles de recherche** : à jour.

## 3. Parcours des liens

**Méthode** :

- Playwright ouvre chaque page dans la langue voulue (cookies `ps_lang`/`ps_lc`, ou en suivant les liens du sélecteur de langue).
- Il relève **tous** les `href` et toutes les actions de formulaire du DOM : menus, méga-menu, menu mobile, pied de page, fil d'Ariane, pagination, filtres et tris, recherche, sélecteur de langue, boutons du hero, de la campagne et des cadeaux, « Discover the shop »…
- Il ouvre aussi l'aperçu rapide, ajoute au panier (mini-panier), ajoute à la liste d'envies, puis ouvre panier, checkout et liste d'envies remplis.
- Chaque URL interne est ensuite demandée en GET, en suivant les redirections une par une, avec détection des boucles.
- **Est signalé** :
  - tout code 4xx/5xx ;
  - toute boucle de redirection ;
  - tout lien `?page_id=` ou `?p=` ;
  - toute redirection vers un autre domaine.
- Les pages rendues sont aussi vérifiées sur `<html lang>`.
- Pages parcourues : accueil, boutique et page 2, les **18 catégories**, les **80 fiches produit**, panier, checkout, Mon compte (déconnecté et connecté : commandes, adresses, détails…), pages légales, contact, livraison, retours, liste d'envies, recherche, 404, pages de marque.

### Édition gaming (NeoPlay, CHF)

| Passage | DE | FR | EN | ES |
|---|---|---|---|---|
| **2.3.21**, cookies — pages / liens vérifiés / cassés | 319 / 2 128 / **0** | 308 / 1 948 / **25** | 308 / 1 950 / **25** | 308 / 1 953 / **25** |
| **2.3.22**, cookies | 319 / 2 128 / 0 | 319 / 2 128 / 0 | 319 / 2 125 / 0 | 319 / 2 129 / 0 |
| **2.3.22**, via les liens du sélecteur de langue | 80 / 844 / 0 | 80 / 842 / 0 | 80 / 841 / 0 | 80 / 841 / 0 |
| **2.3.22**, client connecté | 80 / 819 / 0 | 80 / 811 / 0 | 80 / 812 / 0 | 80 / 818 / 0 |
| **2.3.22 final** (après fusion), cookies, 120 pages | 120 / 1 128 / 0 | 120 / 1 130 / 0 | 120 / 1 131 / 0 | 120 / 1 129 / 0 |

- **Les 25 liens cassés de 2.3.21 en FR, EN et ES** : défaut D2 (pages de marque). Sur les pages de marque, le sélecteur de langue pointait aussi vers ces pages, d'où les 25 liens.
- **Sur toutes les pages** :
  - aucune erreur JavaScript ;
  - `<html lang>` toujours dans la bonne langue ;
  - aucun lien `?page_id=` ;
  - aucun lien vers un autre domaine par erreur. Les 2 seuls liens externes sont voulus (politique de confidentialité Automattic et PFPDT, dans la déclaration de confidentialité).

### Édition Spiele-DE (EUR, droit allemand, 2.3.22)

Même scénario (installation fr_FR, assistant, suppression de la démo, import des 80 produits), avec la boutique en Allemagne : EUR, DHL Paket 4,99 €, Express 12,90 €. Les pages Impressum, AGB et Widerrufsbelehrung sont publiées. Le lien « inkl. MwSt., zzgl. Versandkosten » est présent sous les prix et pointe vers `/versand-und-zahlung/`.

| Passage | DE | FR | EN | ES |
|---|---|---|---|---|
| cookies — pages / liens vérifiés / cassés | 321 / 2 135 / 0 | 321 / 2 137 / 0 | 321 / 2 136 / 0 | 321 / 2 135 / 0 |
| via les liens du sélecteur de langue | 60 / 659 / 0 | 60 / 662 / 0 | 60 / 663 / 0 | 60 / 658 / 0 |
| client connecté | 60 / 667 / 0 | 60 / 667 / 0 | 60 / 670 / 0 | 60 / 662 / 0 |

**Catalogue Spiele-DE** : `dist/spiele-de-produits-import.csv` (variante en orthographe allemande, ß, poussée en parallèle sur la branche) a été importé en mise à jour sur le site Spiele-DE : 80 mis à jour, 0 échec, aucune colonne non reconnue. Attributs corrects après la correction D1 (ex. Xbox Series S : « Roboter-Weiß », « 1440p (Quad HD), bis 120 BpS » en une seule valeur).

**Pages légales de Spiele-DE** : Impressum, AGB, Widerrufsbelehrung, Datenschutzerklärung, Versand & Zahlung, Rückgabe & Erstattung, Nutzungsbedingungen. Toutes sont publiées par l'assistant, présentes dans le menu « Footer – Rechtliches » et en 200 dans les 4 langues.

## 4. Factures PDF dans la langue du navigateur

**Méthode** :

- Un **nouveau visiteur** est simulé : contexte Playwright vierge, `locale` et `Accept-Language` du navigateur, aucun cookie.
- Il arrive sur l'accueil (redirection automatique du thème vers la langue du navigateur), ouvre la PS5 Pro, l'ajoute au panier et commande en invité via le **checkout en blocs** (virement bancaire).
- La commande est ensuite passée « En cours » puis « Terminée » **depuis le tableau de bord allemand**, comme le fera la boutique, car un virement reste « En attente » jusqu'au paiement.
- Sont contrôlés :
  - la méta `_ps_language` ;
  - la langue de chaque e-mail (capturé) ;
  - le texte de la facture jointe (`pdftotext`) : titre, libellés, en-têtes de colonnes, totaux, date, pays, moyen de paiement, livraison.

### Édition gaming (CHF)

| Navigateur | Site affiché | `_ps_language` | E-mails client (attente / en cours / terminée) | Facture PDF jointe (en cours + terminée) |
|---|---|---|---|---|
| fr-FR | français | fr | FR : « Votre commande sur NeoPlay a été reçue », « …est en chemin ! » | **Facture** : Numéro de facture, Date de facturation, Produits / Quantité / Prix, Sous-total, Expédition « via PostPac Priority », Total, Virement bancaire, « 8 décembre 2026 », Suisse |
| en-US | anglais | en | EN : « Your NeoPlay order has been received! », « …is on its way! » | **Invoice** : Invoice Number, Product / Quantity / Price, Subtotal, Shipping, Total, Bank transfer, « December 8, 2026 », Switzerland |
| es-ES | espagnol | es | ES : « ¡Hemos recibido tu pedido en NeoPlay! », « ¡Tu pedido…está en camino! » | **Factura** : Número de factura, Producto / Cantidad / Precio, Subtotal, Envío « vía PostPac Priority », Total, Transferencia bancaria, « 8 de diciembre de 2026 », Suiza |
| de-DE | allemand | de | DE : « Deine Bestellung bei NeoPlay ist eingegangen! », « …ist unterwegs! » | **Rechnung** : Rechnungsnummer, Produkt / Anzahl / Preis, Zwischensumme, Versand, Gesamt, Banküberweisung, « 8. Dezember 2026 », Schweiz |
| **it-IT** (langue non proposée) | **anglais** (repli prévu) | en | EN | **Invoice** (anglais) |
| fr-FR, puis **choix « Español »** dans le sélecteur avant de commander | espagnol | es | ES | **Factura** (le choix du visiteur l'emporte sur le navigateur) |
| fr-FR, **client connecté** « kunde » | français | fr (et sur le compte client) | FR | **Facture**. Le PDF téléchargé depuis **Mon compte › Commandes** (bouton « Factura » alors que le client navigue en espagnol) est en **français** : la facture suit la langue de la commande. |
| fr-FR, commande terminée depuis un tableau de bord en **anglais** | français | fr | FR | **Facture** (correction 2.3.18 vérifiée) |

- **E-mail admin** « Du hast eine neue Bestellung » : toujours en **allemand**, langue de la boutique, pour toutes les commandes : produits, « Zahlungsart: Banküberweisung », dates allemandes.
- **Noms de produits** : ils restent ceux du catalogue (allemand ou nom de marque) dans toutes les langues. Le CSV de 80 produits ne contient pas de traductions (`_ps_name_fr/en/es`).

### Derrière un cache de pages (simulation de LWS Optimize / Varnish)

**Simulation** : un mu-plugin sert le **même HTML à tous** les visiteurs, avec ces règles :

- clé = URL seule ;
- cookies ignorés ;
- `Set-Cookie` supprimé ;
- sont exclus : panier, checkout, Mon compte, AJAX, Store API et les visiteurs avec un panier.

Le cache a été amorcé par un visiteur allemand (accueil et fiche produit en allemand). Ensuite :

| Navigateur | Accueil servi par le cache | Langue suivie | `_ps_language` | E-mails / PDF |
|---|---|---|---|---|
| fr-FR | HIT (HTML allemand) → rechargement JS en `?lang=fr` | FR partout | fr | FR / **Facture** |
| en-US | HIT | EN | en | EN / **Invoice** |
| es-ES | HIT | ES | es | ES / **Factura** |
| it-IT | HIT | EN | en | EN / **Invoice** |
| de-DE | HIT | DE | de | DE / **Rechnung** |
| fr-FR → sélecteur « Español » | HIT | ES | es | ES / **Factura** |

Le cookie `ps_lc` écrit par le navigateur suffit : la commande, les e-mails et la facture suivent la langue du navigateur même quand le serveur ne voit jamais la page d'accueil.

### Édition Spiele-DE (EUR)

| Navigateur | Site | `_ps_language` | E-mails | Facture PDF |
|---|---|---|---|---|
| fr-FR | FR | fr | FR | **Facture** (DHL Paket, Virement bancaire) |
| en-US | EN | en | EN | **Invoice** |
| es-ES | ES | es | ES | **Factura** |
| de-DE | DE | de | DE | **Rechnung** : €1.255,00, Versand €4,99 via DHL Paket, Deutschland |
| it-IT | EN | en | EN | **Invoice** |
| fr-FR et es-ES **derrière le cache** (accueil HIT) | FR / ES | fr / es | FR / ES | **Facture** / **Factura** |

**Aucun défaut du thème** n'a été trouvé sur les factures. Une seule anomalie a été observée, et elle ne vient pas du thème :

- Sur chaque installation neuve, la **toute première** facture manquait dans l'e-mail « En cours ». Elle était bien présente dans l'e-mail « Terminée ».
- Le journal du plugin indique : `Table wp_wcpdf_invoice_number doesn't exist` et `Unable to create folder …/wpo_wcpdf/attachments/`.
- **Cause** : le plugin, activé par script, n'avait pas encore créé son dossier temporaire ni sa table de numéros. C'est un artefact du test : en activant le plugin depuis le tableau de bord et en ouvrant une fois ses réglages, cela n'arrive pas.
- Toutes les factures suivantes ont été jointes.

### Captures

Première page des factures, rendue avec `pdftoppm` :

- `dist/audit-factures/facture-gaming-fr.jpg` (37 Ko)
- `dist/audit-factures/facture-gaming-de.jpg` (36 Ko)
- `dist/audit-factures/facture-spiele-de.jpg` (35 Ko)

## 5. À vérifier sur le site en ligne (dépend des réglages)

1. **Mettre à jour le thème en 2.3.22, puis vider le cache LWS Optimize / Varnish.** Sans purge, les pages en cache gardent les anciens liens.
   - La mise à jour corrige d'elle-même les menus créés par l'assistant.
   - La mise à jour régénère les règles d'URL des marques : les liens de marque deviennent `/brand/…` sur NeoPlay et `/marke/…` sur Spiele-DE ; les anciens sont redirigés.
2. **Apparence › Menus** : vérifier les liens ajoutés **à la main** qui pointent vers une page précise autre que boutique, panier, checkout, compte ou accueil (par ex. une catégorie tapée en URL ou un ancien domaine). Ceux-là ne sont pas recalculés. Préférer les éléments « Pages » ou « Catégories de produits » aux « Liens personnalisés ».
3. **Apparence › Personnaliser › Accueil** : contrôler les champs « Lien du bouton principal », « Lien du second bouton » et « Lien du bouton » (campagne).
   - Vides, ils mènent à la boutique et aux promotions.
   - S'ils contiennent une adresse, elle doit être complète (`https://…`) ou commencer par `/`.
4. **WooCommerce › Réglages › Avancé › Configuration des pages** : la page « Boutique » doit être la page publiée (pas en corbeille, pas en brouillon).
   - Si son adresse a été changée, rien à faire : les anciens liens redirigent maintenant.
5. **PDF Invoices & Packing Slips** :
   - cocher « Commande en cours » et « Commande terminée » dans « Joindre à » ;
   - régler le **téléchargement dans Mon compte** ;
   - ouvrir une fois les réglages et l'onglet « État » après l'activation (création du dossier temporaire) ;
   - renseigner l'adresse et le logo de la boutique : ils n'apparaissent pas sur les captures, faute de réglage dans ce test.
   - Avec le virement bancaire, la commande reste « En attente » : la facture part quand la commande passe « En cours ». Pour l'envoyer dès la commande, cocher aussi « Commande en attente ».
6. **Packs de langue** : Tableau de bord › Mises à jour › Traductions doit être à jour pour WooCommerce et PDF Invoices en fr_FR, es_ES et de_DE. Sans le pack d'une langue, la facture de cette langue sort en anglais. L'étape « Langues » de l'assistant les installe.
7. **Pages légales absentes sur spiele-de.shop** : selon un parcours en lecture seule du site en ligne, transmis par la session parente, `/impressum/`, `/agb/`, `/widerrufsbelehrung/`, `/versand-und-zahlung/`, `/rueckgabe-und-erstattung/`, `/ueber-uns/`, `/sendungsverfolgung/` et `/wunschliste/` renvoient une 404. Ces pages n'y ont donc jamais été créées.
   - Lancer **Apparence › Premium Shop › Pages**, puis **Menus**. L'assistant crée uniquement les pages manquantes et ne réécrit pas une page modifiée.
   - Vérifier ensuite que l'Impressum (§ 5 DDG) et les AGB sont publiés : en Allemagne, ils sont obligatoires avant d'accepter des commandes.
   - Le thème ne crée pas ces pages automatiquement lors de la mise à jour, pour ne pas publier de textes juridiques sans relecture de l'exploitant.
8. **Spiele-DE** : pour une facture conforme au droit allemand, activer les taxes WooCommerce (TVA 19 %). Dans ce test, les taxes étaient désactivées : aucune ligne TVA sur la facture.

## 6. Remarques sur le catalogue (sans correction)

- Deux produits ont le même titre : « microSD Express Card 256 GB (Switch 2) », l'un **Samsung** (SKU SAMSUNG-EXPRESS-256), l'autre **SanDisk** (SKU SANDISK-EXPRESS-256). WooCommerce leur donne les adresses `…-switch-2/` et `…-switch-2-2/`. Rien n'est cassé, mais un client ne les distingue que par la marque. Ajouter la marque au titre dans le flux Merchant est conseillé.
- Le bloc « Idées cadeaux » de l'accueil (textes du thème) cite encore « cartes graphiques, enceintes JBL », qui ne sont plus dans le nouveau catalogue. Les liens (fourchettes de prix) fonctionnent.

## 7. Fichiers modifiés

- **Thème** :
  - `functions.php`, `style.css`, `readme.txt` (2.3.22) ;
  - `inc/woocommerce/shop-links.php` (nouveau) ;
  - `inc/woocommerce/brand-permalinks.php` (commit parallèle conservé) ;
  - `inc/helpers.php`, `inc/customizer/customizer.php`, `inc/admin/onboarding.php`, `inc/i18n.php`, `inc/upgrade.php`, `inc/page-hero.php`, `inc/content-sections.php`, `inc/home-slider.php` ;
  - `template-parts/homepage/hero.php`, `hero-gaming.php`, `campaign.php`, `brands.php` ;
  - `template-parts/header/promo-bar.php`.
- **Catalogue** : `premium-shop-dev/merchant-feed/convert.py`, `dist/konsolen-produits-import.csv`, `dist/spiele-de-produits-import.csv`.
- **Paquets** :
  - `dist/premium-shop-gaming-2.3.22.zip`, `dist/premium-shop-spiele-2.3.22.zip`, `dist/premium-shop-2.3.22.zip` ;
  - les mêmes sans numéro de version : `dist/premium-shop-gaming.zip`, `dist/premium-shop-spiele.zip`, `dist/premium-shop.zip`.
