<?php
/**
 * Translations of the product data of the imported console catalogue
 * (Google Merchant feed → dist/spiele-de-produits-import.csv): attribute
 * names and values of the "Additional information" tab and category names.
 *
 * Product names and descriptions come with the CSV (Meta: _ps_name_fr…);
 * attributes are custom ones (not global), so their German texts are
 * translated here with the gaming catalogue's attribute map, and the
 * categories get their names in every language like the sample catalogue's.
 *
 * @package Premium_Shop\WooCommerce
 */

defined( 'ABSPATH' ) || exit;

/**
 * Attribute names and values of the feed catalogue: German => language => text.
 *
 * @return array
 */
function premium_shop_feed_attr_texts() {
	$rows = array(
		// Attribute names.
		array( 'Farbe', 'Couleur', 'Colour', 'Color' ),
		array( 'Gerätetyp', 'Type d’appareil', 'Device type', 'Tipo de dispositivo' ),
		array( 'Auflösung', 'Résolution', 'Resolution', 'Resolución' ),
		array( 'Konnektivität', 'Connectivité', 'Connectivity', 'Conectividad' ),
		array( 'Garantie', 'Garantie', 'Warranty', 'Garantía' ),
		array( 'Grafikprozessor', 'Processeur graphique', 'Graphics processor', 'Procesador gráfico' ),
		array( 'Grafikspeicher', 'Mémoire graphique', 'Graphics memory', 'Memoria gráfica' ),
		// Colours.
		array( 'Blau', 'Bleu', 'Blue', 'Azul' ),
		array( 'Gold (transparent)', 'Or (transparent)', 'Gold (transparent)', 'Dorado (transparente)' ),
		array( 'Grün (Luigi-Design)', 'Vert (design Luigi)', 'Green (Luigi design)', 'Verde (diseño Luigi)' ),
		array( 'Hellblau', 'Bleu clair', 'Light blue', 'Azul claro' ),
		array( 'Hellrot', 'Rouge clair', 'Light red', 'Rojo claro' ),
		array( 'Mehrfarbig', 'Multicolore', 'Multicoloured', 'Multicolor' ),
		array( 'Motiv Mario', 'Motif Mario', 'Mario design', 'Diseño Mario' ),
		array( 'Motiv Yoshi', 'Motif Yoshi', 'Yoshi design', 'Diseño Yoshi' ),
		array( 'Neon Rot', 'Rouge néon', 'Neon red', 'Rojo neón' ),
		array( 'Neon Blau', 'Bleu néon', 'Neon blue', 'Azul neón' ),
		array( 'Roboter-Weiß', 'Blanc robot', 'Robot White', 'Blanco robot' ),
		array( 'Roboter-Weiss', 'Blanc robot', 'Robot White', 'Blanco robot' ),
		array( 'Rot', 'Rouge', 'Red', 'Rojo' ),
		array( 'Schwarz', 'Noir', 'Black', 'Negro' ),
		array( 'Transparent', 'Transparent', 'Transparent', 'Transparente' ),
		array( 'Weiß', 'Blanc', 'White', 'Blanco' ),
		array( 'Weiss', 'Blanc', 'White', 'Blanco' ),
		array( 'Grau', 'Gris', 'Grey', 'Gris' ),
		array( 'Gelb', 'Jaune', 'Yellow', 'Amarillo' ),
		array( 'Türkis', 'Turquoise', 'Turquoise', 'Turquesa' ),
		// Device types.
		array( 'Game Pad', 'Manette', 'Gamepad', 'Mando' ),
		array( 'Gaming-Bodensessel', 'Fauteuil de jeu au sol', 'Gaming floor chair', 'Sillón gaming de suelo' ),
		array( 'Ladeständer', 'Station de recharge', 'Charging stand', 'Base de carga' ),
		array( 'Lenkrad-Zubehör', 'Accessoire volant', 'Steering wheel accessory', 'Accesorio de volante' ),
		array( 'Remote-Player', 'Lecteur à distance', 'Remote player', 'Reproductor remoto' ),
		array( 'Speicherkarte', 'Carte mémoire', 'Memory card', 'Tarjeta de memoria' ),
		array( 'Spielkonsole', 'Console de jeu', 'Games console', 'Videoconsola' ),
		array( 'Tragbare Spielkonsole', 'Console de jeu portable', 'Handheld games console', 'Videoconsola portátil' ),
		array( 'Videospiel', 'Jeu vidéo', 'Video game', 'Videojuego' ),
		array( 'Virtual Reality-System', 'Système de réalité virtuelle', 'Virtual reality system', 'Sistema de realidad virtual' ),
		// Connectivity.
		array( '3,5 mm Klinke', 'Jack 3,5 mm', '3.5 mm jack', 'Jack de 3,5 mm' ),
		array( 'USB (Play-and-Charge-Kabel)', 'USB (câble Play and Charge)', 'USB (Play and Charge cable)', 'USB (cable Play and Charge)' ),
		// Resolution.
		array( '1080p (bis zu 60 fps)', '1080p (jusqu’à 60 fps)', '1080p (up to 60 fps)', '1080p (hasta 60 fps)' ),
		array( '1440p (Quad HD), bis 120 BpS', '1440p (Quad HD), jusqu’à 120 i/s', '1440p (Quad HD), up to 120 fps', '1440p (Quad HD), hasta 120 fps' ),
		array( '4K (bis zu 120 fps)', '4K (jusqu’à 120 fps)', '4K (up to 120 fps)', '4K (hasta 120 fps)' ),
		array( '4K OLED (2000 × 2040 pro Auge, bis zu 120 Hz)', '4K OLED (2000 × 2040 par œil, jusqu’à 120 Hz)', '4K OLED (2000 × 2040 per eye, up to 120 Hz)', '4K OLED (2000 × 2040 por ojo, hasta 120 Hz)' ),
		array( '6,2" LCD (1280 × 720)', 'LCD 6,2" (1280 × 720)', '6.2" LCD (1280 × 720)', 'LCD de 6,2" (1280 × 720)' ),
		array( '7,4" FHD OLED (1920 × 1080, 120 Hz)', 'FHD OLED 7,4" (1920 × 1080, 120 Hz)', '7.4" FHD OLED (1920 × 1080, 120 Hz)', 'FHD OLED de 7,4" (1920 × 1080, 120 Hz)' ),
	);
	// Graphics memory: "8 GB GDDR7" → "8 Go GDDR7" in French.
	foreach ( array( 4, 6, 8, 10, 12, 16, 20, 24, 32 ) as $size ) {
		foreach ( array( 'GDDR6', 'GDDR6X', 'GDDR7' ) as $type ) {
			$rows[] = array( $size . ' GB ' . $type, $size . ' Go ' . $type, $size . ' GB ' . $type, $size . ' GB ' . $type );
		}
	}
	// Warranty: "24 Monate Garantie" for any number of months.
	foreach ( array( 6, 12, 18, 24, 36 ) as $months ) {
		$rows[] = array( $months . ' Monate Garantie', 'Garantie ' . $months . ' mois', $months . '-month warranty', 'Garantía de ' . $months . ' meses' );
	}
	$texts = array();
	foreach ( $rows as $row ) {
		$texts[ $row[0] ] = array(
			'de' => $row[0],
			'fr' => $row[1],
			'en' => $row[2],
			'es' => $row[3],
		);
	}
	return (array) apply_filters( 'premium_shop_feed_attr_texts', $texts );
}

/**
 * Add the feed catalogue's texts to the gaming attribute map (the map of the
 * sample catalogue wins for the same German text).
 *
 * @param array $map German text => language => text.
 * @return array
 */
function premium_shop_feed_attr_map( $map ) {
	return (array) $map + premium_shop_feed_attr_texts();
}
add_filter( 'premium_shop_gaming_attr_map', 'premium_shop_feed_attr_map' );

/**
 * Category names of the feed catalogue in every language (pre-filled once,
 * only where no translation has been entered).
 *
 * @param array[] $terms Known names: each language => name.
 * @return array[]
 */
function premium_shop_feed_known_terms( $terms ) {
	$rows = array(
		array( 'Spiele', 'Jeux', 'Games', 'Juegos' ),
		array( 'Grafikkarten', 'Cartes graphiques', 'Graphics cards', 'Tarjetas gráficas' ),
		array( 'Grafikkarte', 'Cartes graphiques', 'Graphics cards', 'Tarjetas gráficas' ),
		array( 'Konsolen', 'Consoles', 'Consoles', 'Consolas' ),
		array( 'Controller', 'Manettes', 'Controllers', 'Mandos' ),
		array( 'Speicherkarte', 'Cartes mémoire', 'Memory cards', 'Tarjetas de memoria' ),
		array( 'Speicherkarten', 'Cartes mémoire', 'Memory cards', 'Tarjetas de memoria' ),
		array( 'Ladeständer', 'Stations de recharge', 'Charging stands', 'Bases de carga' ),
		array( 'Lenkrad-Zubehör', 'Accessoires volant', 'Steering wheel accessories', 'Accesorios de volante' ),
		array( 'Remote-Player', 'Lecteurs à distance', 'Remote players', 'Reproductores remotos' ),
		array( 'Gaming-Bodensessel', 'Fauteuils de jeu au sol', 'Gaming floor chairs', 'Sillones gaming de suelo' ),
		array( 'Virtual Reality-System', 'Réalité virtuelle', 'Virtual reality', 'Realidad virtual' ),
		array( 'Virtual Reality', 'Réalité virtuelle', 'Virtual reality', 'Realidad virtual' ),
	);
	foreach ( $rows as $row ) {
		$terms[] = array(
			'de' => $row[0],
			'fr' => $row[1],
			'en' => $row[2],
			'es' => $row[3],
		);
	}
	return $terms;
}
add_filter( 'premium_shop_pt_known_terms', 'premium_shop_feed_known_terms' );

/**
 * Fill the category translations of categories that already exist (live
 * site imported before this version): once per change of the list.
 */
function premium_shop_feed_seed_terms() {
	if ( ! function_exists( 'premium_shop_pt_seed_terms' ) || ! taxonomy_exists( 'product_cat' ) ) {
		return;
	}
	$version = md5( wp_json_encode( premium_shop_pt_known_terms() ) );
	if ( get_option( 'premium_shop_known_terms_seeded' ) !== $version ) {
		premium_shop_pt_seed_terms();
		update_option( 'premium_shop_known_terms_seeded', $version, true );
	}
}
add_action( 'init', 'premium_shop_feed_seed_terms', 99 );
