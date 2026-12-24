<?php
/**
 * One-time maintenance after a theme update.
 *
 * @package Premium_Shop
 */

defined( 'ABSPATH' ) || exit;

/**
 * Run the upgrade routines once per theme version.
 */
function premium_shop_maybe_upgrade() {
	$done = (string) get_option( 'premium_shop_version', '' );
	if ( PREMIUM_SHOP_VERSION === $done ) {
		return;
	}
	// Runs on the first request after an update (visitor or administrator):
	// uploading a theme runs the previous version's code, so waiting for an
	// administrator to open the dashboard could leave pages untranslated.
	if ( get_transient( 'premium_shop_upgrading' ) ) {
		return;
	}
	set_transient( 'premium_shop_upgrading', 1, 2 * MINUTE_IN_SECONDS );

	if ( '' === $done || version_compare( $done, '1.3.0', '<' ) ) {
		premium_shop_move_default_widgets();
		do_action( 'premium_shop_upgrade_1_3' );
	}

	if ( '' === $done || version_compare( $done, '1.4.0', '<' ) ) {
		// Adding to the cart now keeps the visitor on the page (side cart opt-in).
		remove_theme_mod( 'ps_cart_drawer' );
		delete_transient( 'premium_shop_hero_pool' );
		delete_transient( 'premium_shop_cat_thumbs' );
		do_action( 'premium_shop_upgrade_1_4' );
	}

	if ( '' === $done || version_compare( $done, '1.4.1', '<' ) ) {
		premium_shop_fill_contact_details();
	}

	delete_transient( 'premium_shop_showcase_ids' );

	if ( '' === $done || version_compare( $done, '1.5.0', '<' ) ) {
		do_action( 'premium_shop_upgrade_1_5' );
	}

	if ( '' === $done || version_compare( $done, '1.6.1', '<' ) ) {
		premium_shop_replace_foreign_email();
		do_action( 'premium_shop_upgrade_1_6_1' );
	}

	if ( '' === $done || version_compare( $done, '1.7.0', '<' ) ) {
		do_action( 'premium_shop_upgrade_1_7' );
	}

	if ( '' !== $done && version_compare( $done, '1.9.9', '<' ) ) {
		// The shop chose Cambria for the whole site.
		set_theme_mod( 'ps_font_heading', 'cambria' );
		set_theme_mod( 'ps_font_body', 'cambria' );
	}

	if ( '' !== $done && version_compare( $done, '2.3.3', '<' ) ) {
		do_action( 'premium_shop_upgrade_2_3_3' );
	}

	if ( '' !== $done && version_compare( $done, '2.3.6', '<' ) ) {
		do_action( 'premium_shop_upgrade_2_3_6' );
	}

	if ( '' !== $done && version_compare( $done, '2.3.7', '<' ) ) {
		do_action( 'premium_shop_upgrade_2_3_7' );
	}

	if ( '' !== $done && version_compare( $done, '2.3.10', '<' ) ) {
		do_action( 'premium_shop_upgrade_2_3_10' );
	}

	if ( '' === $done || version_compare( $done, '2.3.13', '<' ) ) {
		do_action( 'premium_shop_upgrade_2_3_13' );
	}

	if ( '' !== $done && version_compare( $done, '2.3.16', '<' ) ) {
		do_action( 'premium_shop_upgrade_2_3_16' );
	}

	if ( '' !== $done && version_compare( $done, '2.3.17', '<' ) ) {
		do_action( 'premium_shop_upgrade_2_3_17' );
	}

	if ( '' !== $done && version_compare( $done, '2.3.21', '<' ) ) {
		do_action( 'premium_shop_upgrade_2_3_21' );
	}

	if ( '' !== $done && version_compare( $done, '2.3.22', '<' ) ) {
		do_action( 'premium_shop_upgrade_2_3_22' );
	}

	if ( '' !== $done && version_compare( $done, '2.3.23', '<' ) ) {
		do_action( 'premium_shop_upgrade_2_3_23' );
	}

	if ( '' !== $done && version_compare( $done, '2.3.24', '<' ) ) {
		// Language packs of all plugins in all shop languages (in the
		// background) and saved-text lookups cached by older versions.
		do_action( 'premium_shop_upgrade_2_3_24' );
	}

	if ( '' !== $done && version_compare( $done, '2.3.25', '<' ) ) {
		// Cached look-ups that turned payment keywords into words
		// ("products" → "Produkte") are thrown away.
		do_action( 'premium_shop_upgrade_2_3_25' );
	}

	if ( '' !== $done && version_compare( $done, '2.3.26', '<' ) ) {
		// Returns & refund page created when it is missing.
		do_action( 'premium_shop_upgrade_2_3_26' );
	}

	// Self-healing steps, safe to repeat after every update.
	do_action( 'premium_shop_upgrade_2_3_12' );
	premium_shop_replace_foreign_email();
	if ( function_exists( 'premium_shop_legal_menu_sync' ) ) {
		premium_shop_legal_menu_sync();
	}
	if ( function_exists( 'premium_shop_seed_page_translations' ) ) {
		premium_shop_seed_page_translations();
	}

	update_option( 'premium_shop_version', PREMIUM_SHOP_VERSION, false );
	delete_transient( 'premium_shop_upgrading' );
}
add_action( 'wp_loaded', 'premium_shop_maybe_upgrade' );

/**
 * WordPress puts its default widgets (search, recent posts, recent comments,
 * archives, categories) in the first widget area of a theme, which was the
 * shop sidebar before 1.3: move them to the blog sidebar. Only untouched
 * default widgets are moved, and only when nothing else is in the area.
 */
function premium_shop_move_default_widgets() {
	$sidebars = get_option( 'sidebars_widgets', array() );
	if ( empty( $sidebars['shop-sidebar'] ) || ! is_array( $sidebars['shop-sidebar'] ) ) {
		return;
	}

	$blocks = get_option( 'widget_block', array() );
	foreach ( $sidebars['shop-sidebar'] as $widget_id ) {
		if ( ! preg_match( '/^block-(\d+)$/', $widget_id, $m ) || empty( $blocks[ $m[1] ]['content'] ) ) {
			return;
		}
		$content = $blocks[ $m[1] ]['content'];
		if ( ! preg_match( '/^<!-- wp:search \/-->$|wp:latest-posts|wp:latest-comments|wp:archives|wp:categories/', $content ) ) {
			return;
		}
	}

	$blog                     = isset( $sidebars['blog-sidebar'] ) && is_array( $sidebars['blog-sidebar'] ) ? $sidebars['blog-sidebar'] : array();
	$sidebars['blog-sidebar'] = array_merge( $sidebars['shop-sidebar'], $blog );
	$sidebars['shop-sidebar'] = array();
	update_option( 'sidebars_widgets', $sidebars );
}

/**
 * Shop contact details (contact page, footer, contact form recipient):
 * only empty fields are filled, values entered in the Customizer are kept.
 */
function premium_shop_fill_contact_details() {
	// Contact details of the Warmeholz shop: only on that site.
	if ( false === strpos( (string) wp_parse_url( home_url(), PHP_URL_HOST ), 'warmeholz' ) && ! has_filter( 'premium_shop_shop_contact_details' ) ) {
		return;
	}
	$details = apply_filters(
		'premium_shop_shop_contact_details',
		array(
			'contact_address' => "9 route du Beauregard\n1180 Rolle, Suisse",
			'contact_phone'   => '+4175731714',
			'contact_email'   => premium_shop_site_email(),
		)
	);
	foreach ( $details as $key => $value ) {
		if ( '' === trim( (string) get_theme_mod( 'ps_' . $key, '' ) ) && '' !== $value ) {
			set_theme_mod( 'ps_' . $key, $value );
		}
	}
}

/**
 * The shop's own e-mail address: info@ + the site's domain (e.g. info@warmeholz.ch).
 *
 * @return string
 */
function premium_shop_site_email() {
	$host = (string) wp_parse_url( home_url( '/' ), PHP_URL_HOST );
	$host = preg_replace( '/^www\./', '', $host );
	$mail = 'info@' . $host;
	return is_email( $mail ) ? $mail : (string) get_option( 'admin_email' );
}

/**
 * Version 1.4.1 filled in an e-mail address on another domain: use the
 * shop's own domain instead, in the settings and in the pages that show it.
 */
function premium_shop_replace_foreign_email() {
	$old = 'info@mirop-bois.ch';
	$new = premium_shop_site_email();
	if ( strtolower( trim( (string) get_theme_mod( 'ps_contact_email', '' ) ) ) === $old ) {
		set_theme_mod( 'ps_contact_email', $new );
	}

	global $wpdb;
	// phpcs:ignore WordPress.DB.DirectDatabaseQuery
	$ids = $wpdb->get_col( $wpdb->prepare( "SELECT ID FROM {$wpdb->posts} WHERE post_type = 'page' AND post_content LIKE %s", '%' . $wpdb->esc_like( $old ) . '%' ) );
	// phpcs:ignore WordPress.DB.DirectDatabaseQuery
	$ids = array_merge( $ids, $wpdb->get_col( $wpdb->prepare( "SELECT post_id FROM {$wpdb->postmeta} WHERE meta_key LIKE %s AND meta_value LIKE %s", $wpdb->esc_like( '_ps_desc_' ) . '%', '%' . $wpdb->esc_like( $old ) . '%' ) ) );

	foreach ( array_unique( array_map( 'absint', $ids ) ) as $id ) {
		$post = get_post( $id );
		if ( ! $post || 'page' !== $post->post_type ) {
			continue;
		}
		if ( false !== strpos( $post->post_content, $old ) ) {
			wp_update_post(
				wp_slash(
					array(
						'ID'           => $id,
						'post_content' => str_replace( $old, $new, $post->post_content ),
					)
				)
			);
		}
		foreach ( array( 'de', 'fr', 'en', 'es' ) as $lang ) {
			$text = (string) get_post_meta( $id, '_ps_desc_' . $lang, true );
			if ( false !== strpos( $text, $old ) ) {
				update_post_meta( $id, '_ps_desc_' . $lang, wp_slash( str_replace( $old, $new, $text ) ) );
			}
		}
	}
}
