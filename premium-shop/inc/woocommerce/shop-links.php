<?php
/**
 * Links to the shop, cart, checkout and account pages that keep working.
 *
 * WooCommerce names these pages in the language WordPress was installed in
 * (/boutique/, /panier/, /commander/, /mon-compte/ on a site installed in
 * French and then switched to German). Their address was written as is in
 * the menus created by the setup assistant, so the "Shop" link broke as soon
 * as the page address changed (slug renamed to /shop/, page recreated by
 * WooCommerce, site moved to its final domain or to https), and a link typed
 * with another language's address (/shop/ on a site whose shop is
 * /boutique/) led to "page not found":
 *
 * - menu links to these pages are rebuilt from the current page address
 *   when the menu is displayed;
 * - an old address of these pages, or their usual name in German, French,
 *   English or Spanish, redirects to the page instead of a 404.
 *
 * @package Premium_Shop
 */

defined( 'ABSPATH' ) || exit;

/**
 * WooCommerce page roles handled here.
 *
 * @return string[] role => usual slugs in DE, FR, EN, ES.
 */
function premium_shop_system_page_aliases() {
	return array(
		'shop'      => array( 'shop', 'boutique', 'tienda', 'laden', 'store' ),
		'cart'      => array( 'warenkorb', 'panier', 'carrito', 'cart' ),
		'checkout'  => array( 'kasse', 'commander', 'finalizar-compra', 'checkout', 'validation-de-la-commande' ),
		'myaccount' => array( 'mein-konto', 'mon-compte', 'mi-cuenta', 'my-account' ),
	);
}

/**
 * Current address of a WooCommerce page; the product archive for the shop
 * (home page for the others) when the page is missing, trashed or a draft.
 *
 * @param string $role shop, cart, checkout or myaccount.
 * @return string
 */
function premium_shop_system_page_url( $role ) {
	$id = function_exists( 'wc_get_page_id' ) ? (int) wc_get_page_id( $role ) : 0;
	if ( $id > 0 && 'publish' === get_post_status( $id ) ) {
		return get_permalink( $id );
	}
	if ( 'shop' === $role ) {
		// Not get_post_type_archive_link(): WooCommerce builds it from the
		// shop page, even trashed (/boutique__trashed/).
		return add_query_arg( 'post_type', 'product', home_url( '/' ) );
	}
	return home_url( '/' );
}

/**
 * Path of a URL relative to the site, without slashes ('' for the home page).
 *
 * @param string $url URL.
 * @return string
 */
function premium_shop_relative_path( $url ) {
	$path = (string) wp_parse_url( $url, PHP_URL_PATH );
	$base = (string) wp_parse_url( home_url( '/' ), PHP_URL_PATH );
	if ( '' !== trim( $base, '/' ) && 0 === strpos( $path, $base ) ) {
		$path = substr( $path, strlen( $base ) );
	}
	return trim( rawurldecode( $path ), '/' );
}

/**
 * Role of a link to a WooCommerce page (or the home page), '' otherwise.
 *
 * @param string $url       Link.
 * @param bool   $any_host  Also links to another domain (former address of the site).
 * @return string shop, cart, checkout, myaccount, home or ''.
 */
function premium_shop_system_link_role( $url, $any_host = false ) {
	$parts = wp_parse_url( $url );
	if ( ! is_array( $parts ) || '' === trim( $url ) || '#' === substr( ltrim( $url ), 0, 1 ) ) {
		return '';
	}
	$home = wp_parse_url( home_url( '/' ) );
	if ( ! empty( $parts['host'] ) && ! $any_host && strtolower( $parts['host'] ) !== strtolower( (string) $home['host'] ) ) {
		return '';
	}
	parse_str( isset( $parts['query'] ) ? $parts['query'] : '', $query );
	$path = premium_shop_relative_path( $url );
	$old  = (array) get_option( 'premium_shop_old_page_paths', array() );

	foreach ( array_keys( premium_shop_system_page_aliases() ) as $role ) {
		$id = function_exists( 'wc_get_page_id' ) ? (int) wc_get_page_id( $role ) : 0;
		if ( $id > 0 && ( ( isset( $query['page_id'] ) && (int) $query['page_id'] === $id ) || ( '' !== $path && premium_shop_relative_path( get_permalink( $id ) ) === $path ) ) ) {
			return $role;
		}
		if ( 'shop' === $role && '' === $path && isset( $query['post_type'] ) && 'product' === $query['post_type'] && ! isset( $query['s'] ) ) {
			return $role;
		}
		if ( '' !== $path && isset( $old[ $path ] ) && $old[ $path ] === $role ) {
			return $role;
		}
	}
	// The page's usual name in another language (/shop/ on a site whose shop
	// is /boutique/), when no page of the site has that address.
	foreach ( premium_shop_system_page_aliases() as $role => $slugs ) {
		if ( in_array( strtolower( $path ), $slugs, true ) && ! get_page_by_path( $path ) ) {
			return $role;
		}
	}
	if ( '' === $path && empty( $query ) ) {
		return 'home';
	}
	return '';
}

/**
 * Same link with the current address of its page (query string kept).
 *
 * @param string $url  Link.
 * @param string $role Role (premium_shop_system_link_role()).
 * @return string
 */
function premium_shop_system_link_refresh( $url, $role ) {
	$target = 'home' === $role ? home_url( '/' ) : premium_shop_system_page_url( $role );
	parse_str( (string) wp_parse_url( $url, PHP_URL_QUERY ), $query );
	unset( $query['page_id'], $query['post_type'] );
	$fragment = (string) wp_parse_url( $url, PHP_URL_FRAGMENT );
	$target   = $query ? add_query_arg( array_map( 'rawurlencode', $query ), $target ) : $target;
	return $target . ( '' !== $fragment ? '#' . $fragment : '' );
}

/**
 * Menus: custom links to the shop, cart, checkout, account and home page
 * follow the current address of these pages.
 *
 * @param WP_Post $item Menu item.
 * @return WP_Post
 */
function premium_shop_menu_system_links( $item ) {
	if ( is_admin() || ! isset( $item->type ) || 'custom' !== $item->type || empty( $item->url ) ) {
		return $item;
	}
	$role = (string) get_post_meta( $item->ID, '_ps_link', true );
	if ( '' === $role ) {
		$role = premium_shop_system_link_role( $item->url );
	}
	if ( '' !== $role ) {
		$item->url = premium_shop_system_link_refresh( $item->url, $role );
	}
	return $item;
}
add_filter( 'wp_setup_nav_menu_item', 'premium_shop_menu_system_links', 20 );

/**
 * Remember the former address of a WooCommerce page when it changes
 * (WordPress keeps old addresses of posts and products, not of pages).
 *
 * @param int     $post_id     Page ID.
 * @param WP_Post $post_after  Page after the update.
 * @param WP_Post $post_before Page before the update.
 */
function premium_shop_remember_old_page_path( $post_id, $post_after, $post_before ) {
	if ( 'page' !== $post_after->post_type || 'publish' !== $post_before->post_status || ! function_exists( 'wc_get_page_id' ) ) {
		return;
	}
	foreach ( array_keys( premium_shop_system_page_aliases() ) as $role ) {
		if ( (int) wc_get_page_id( $role ) !== (int) $post_id ) {
			continue;
		}
		$before = premium_shop_relative_path( get_permalink( $post_before ) );
		if ( '' === $before || false !== strpos( $before, '__trashed' ) ) {
			return;
		}
		$old            = (array) get_option( 'premium_shop_old_page_paths', array() );
		$old[ $before ] = $role;
		update_option( 'premium_shop_old_page_paths', array_slice( $old, -20, null, true ), false );
		return;
	}
}
add_action( 'post_updated', 'premium_shop_remember_old_page_path', 10, 3 );

/**
 * "Page not found" on a former address of a WooCommerce page, or on its
 * usual name in another language (/shop/ while the shop is /boutique/):
 * permanent redirect to the page.
 */
function premium_shop_redirect_system_page_aliases() {
	if ( ! is_404() || ! function_exists( 'wc_get_page_id' ) ) {
		return;
	}
	$request = isset( $_SERVER['REQUEST_URI'] ) ? wp_unslash( $_SERVER['REQUEST_URI'] ) : ''; // phpcs:ignore WordPress.Security.ValidatedSanitizedInput.InputNotSanitized -- Only compared and rebuilt below.
	$path    = premium_shop_relative_path( $request );
	if ( '' === $path ) {
		return;
	}
	$old  = (array) get_option( 'premium_shop_old_page_paths', array() );
	$role = isset( $old[ $path ] ) ? $old[ $path ] : '';
	if ( '' === $role ) {
		foreach ( premium_shop_system_page_aliases() as $candidate => $slugs ) {
			if ( in_array( strtolower( $path ), $slugs, true ) ) {
				$role = $candidate;
				break;
			}
		}
	}
	if ( '' === $role || (int) wc_get_page_id( $role ) <= 0 || 'publish' !== get_post_status( (int) wc_get_page_id( $role ) ) ) {
		return;
	}
	$target = premium_shop_system_link_refresh( $request, $role );
	if ( premium_shop_relative_path( $target ) === $path ) {
		return; // Never loop.
	}
	wp_safe_redirect( $target, 301 );
	exit;
}
add_action( 'template_redirect', 'premium_shop_redirect_system_page_aliases', 5 );

/**
 * Update 2.3.22: menu links created by the setup assistant are marked, so
 * they follow the shop page also after a move to another domain or to https.
 */
function premium_shop_mark_menu_system_links() {
	$locations = (array) get_theme_mod( 'nav_menu_locations', array() );
	foreach ( array_unique( array_filter( array_map( 'intval', $locations ) ) ) as $menu_id ) {
		$items = wp_get_nav_menu_items( $menu_id, array( 'post_status' => 'any' ) );
		foreach ( (array) $items as $item ) {
			if ( 'custom' !== $item->type || get_post_meta( $item->db_id, '_ps_link', true ) ) {
				continue;
			}
			$url  = (string) get_post_meta( $item->db_id, '_menu_item_url', true );
			$role = premium_shop_system_link_role( $url, true );
			// The home page only when the link is the site's own (any path "/" elsewhere is another site).
			if ( 'home' === $role && premium_shop_system_link_role( $url ) !== 'home' ) {
				$role = '';
			}
			if ( '' !== $role ) {
				update_post_meta( $item->db_id, '_ps_link', $role );
			}
		}
	}
}
add_action( 'premium_shop_upgrade_2_3_22', 'premium_shop_mark_menu_system_links' );

/**
 * Brand pages (/marke/sony/): WooCommerce translates the address base
 * "brand" in the language of each request, while the site's address rules
 * are saved once, in the language of the request that rebuilt them. With the
 * visitor's language switched by the theme, brand links read /marque/…,
 * /brand/… or /marca/… and led to "page not found" in French, English and
 * Spanish. The base is now always the one of the shop language (unless set
 * under Settings › Permalinks).
 *
 * @param array $args Taxonomy arguments.
 * @return array
 */
function premium_shop_brand_base( $args ) {
	if ( '' !== (string) get_option( 'woocommerce_brand_permalink', '' ) || empty( $args['rewrite'] ) || ! is_array( $args['rewrite'] ) ) {
		return $args;
	}
	// Site language as saved in the settings (not the visitor's or the
	// dashboard user's); looked up once per language (large file).
	$locale = (string) get_option( 'WPLANG' );
	$cache  = (array) get_option( 'premium_shop_brand_base', array() );
	if ( ! isset( $cache[ $locale ] ) ) {
		$slug = 'brand';
		$file = WP_LANG_DIR . '/plugins/woocommerce-' . $locale . '.mo';
		if ( '' !== $locale && 0 !== strpos( $locale, 'en_' ) && is_readable( $file ) ) {
			$mo = new MO();
			if ( $mo->import_from_file( $file ) && '' !== trim( (string) $mo->translate( 'brand' ) ) ) {
				$slug = (string) $mo->translate( 'brand' );
			}
		}
		$cache            = array( $locale => $slug );
		update_option( 'premium_shop_brand_base', $cache, true );
	}
	// Same value as WooCommerce in the shop language, so existing links stay valid.
	$args['rewrite']['slug'] = $cache[ $locale ];
	return $args;
}
add_filter( 'register_taxonomy_product_brand', 'premium_shop_brand_base', 20 );

/**
 * Update 2.3.22: rebuild the address rules with the fixed brand base.
 */
function premium_shop_refresh_brand_rules() {
	delete_option( 'premium_shop_brand_base' );
	delete_option( 'rewrite_rules' );
}
add_action( 'premium_shop_upgrade_2_3_22', 'premium_shop_refresh_brand_rules' );
add_action( 'update_option_WPLANG', 'premium_shop_refresh_brand_rules' );
