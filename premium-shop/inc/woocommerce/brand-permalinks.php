<?php
/**
 * Stable brand permalinks.
 *
 * WooCommerce builds the brand base ("brand") with a translated slug, so with
 * the theme's per-visitor language the links read /Marke/…, /marque/…,
 * /brand/…, /marca/… while the stored rewrite rules only know the slug of
 * the language active when they were last flushed: every other language got
 * a 404. The base is pinned to one slug here, rules are flushed once when it
 * changes, and old translated links are redirected (301).
 *
 * @package Premium_Shop
 */

defined( 'ABSPATH' ) || exit;

/**
 * Brand base slug: the one set in Settings → Permalinks, else a fixed one.
 *
 * @return string
 */
function premium_shop_brand_base() {
	$permalinks = (array) get_option( 'woocommerce_permalinks', array() );
	if ( ! empty( $permalinks['brand_base'] ) ) {
		return trim( (string) $permalinks['brand_base'], '/' );
	}
	$law = function_exists( 'premium_shop_policy_law' ) ? premium_shop_policy_law() : 'ch';
	return (string) apply_filters( 'premium_shop_brand_base', 'de' === $law ? 'marke' : 'brand' );
}

/**
 * Pin the brand taxonomy slug, whatever the visitor's language.
 *
 * @param array  $args     Taxonomy args.
 * @param string $taxonomy Taxonomy name.
 * @return array
 */
function premium_shop_brand_taxonomy_args( $args, $taxonomy ) {
	if ( 'product_brand' !== $taxonomy ) {
		return $args;
	}
	if ( ! isset( $args['rewrite'] ) || false !== $args['rewrite'] ) {
		$args['rewrite']         = is_array( $args['rewrite'] ?? null ) ? $args['rewrite'] : array();
		$args['rewrite']['slug'] = premium_shop_brand_base();
	}
	return $args;
}
add_filter( 'register_taxonomy_args', 'premium_shop_brand_taxonomy_args', 20, 2 );

/**
 * Flush the rewrite rules once whenever the pinned slug changes.
 */
function premium_shop_brand_rewrite_check() {
	if ( ! taxonomy_exists( 'product_brand' ) ) {
		return;
	}
	$base = premium_shop_brand_base();
	if ( get_option( 'premium_shop_brand_base' ) !== $base ) {
		flush_rewrite_rules( false );
		update_option( 'premium_shop_brand_base', $base, true );
	}
}
add_action( 'init', 'premium_shop_brand_rewrite_check', 99 );

/**
 * Redirect old translated brand links (/Marke/sony/, /marque/sony/…) to the
 * current one instead of a 404.
 */
function premium_shop_brand_legacy_redirect() {
	if ( ! is_404() || ! taxonomy_exists( 'product_brand' ) ) {
		return;
	}
	$path = trim( (string) wp_parse_url( $_SERVER['REQUEST_URI'] ?? '', PHP_URL_PATH ), '/' ); // phpcs:ignore WordPress.Security.ValidatedSanitizedInput
	if ( ! preg_match( '#^(?:[a-z]{2}/)?(?:brand|brands|marke|marken|marque|marques|marca|marcas)/([^/]+)#i', $path, $m ) ) {
		return;
	}
	$term = get_term_by( 'slug', sanitize_title( rawurldecode( $m[1] ) ), 'product_brand' );
	if ( $term && ! is_wp_error( $term ) ) {
		$url = get_term_link( $term );
		if ( ! is_wp_error( $url ) ) {
			wp_safe_redirect( $url, 301 );
			exit;
		}
	}
}
add_action( 'template_redirect', 'premium_shop_brand_legacy_redirect', 1 );
