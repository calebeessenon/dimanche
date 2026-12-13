<?php
/**
 * Third-party plugins in the visitor's language.
 *
 * 1. Language packs: WordPress.org translations of every active plugin and
 *    theme are installed in every shop language (setup assistant, after a
 *    plugin is activated or updated, after a theme update, and once whenever
 *    the list of active plugins changes), so a plugin added later is covered.
 * 2. Per-visitor locale: text domains a plugin loaded before the theme
 *    switched the locale are reloaded in the visitor's language, and
 *    translation files loaded by path (PHP and JavaScript) follow it.
 * 3. Saved texts: default texts a plugin saved in its settings in the
 *    language of the dashboard (MailPoet checkout opt-in, payment method
 *    titles…) are shown in the visitor's language. The plugins' own language
 *    files are used for that, plus a small dictionary for texts that have no
 *    translation (MailPoet confirmation e-mail template). A text written by
 *    the shop owner can hold its own versions: "[:de]…[:fr]…[:en]…[:es]…".
 *
 * @package Premium_Shop
 */

defined( 'ABSPATH' ) || exit;

/* -------------------------------------------------------------------------
 * 1. Language packs
 * ---------------------------------------------------------------------- */

/**
 * Locales of the shop languages that need language packs (not English).
 *
 * @return string[]
 */
function premium_shop_pack_locales() {
	$locales = array();
	foreach ( premium_shop_languages() as $lang ) {
		if ( ! empty( $lang['locale'] ) && 0 !== strpos( $lang['locale'], 'en_' ) ) {
			$locales[] = $lang['locale'];
		}
	}
	return array_values( array_unique( $locales ) );
}

/**
 * Ask WordPress.org for translations in all shop languages, not only the
 * languages WordPress itself is installed in.
 *
 * @param string[] $locales Locales.
 * @return string[]
 */
function premium_shop_update_check_locales( $locales ) {
	return array_values( array_unique( array_merge( (array) $locales, premium_shop_pack_locales() ) ) );
}
add_filter( 'plugins_update_check_locales', 'premium_shop_update_check_locales' );
add_filter( 'themes_update_check_locales', 'premium_shop_update_check_locales' );

/**
 * Fingerprint of what needs translations: shop languages, theme version,
 * active plugins and their versions.
 *
 * @return string
 */
function premium_shop_language_pack_signature() {
	$active = (array) get_option( 'active_plugins', array() );
	if ( is_multisite() ) {
		$active = array_merge( $active, array_keys( (array) get_site_option( 'active_sitewide_plugins', array() ) ) );
	}
	$versions = array();
	if ( function_exists( 'get_plugins' ) ) {
		$all = get_plugins();
		foreach ( $active as $file ) {
			$versions[ $file ] = isset( $all[ $file ]['Version'] ) ? $all[ $file ]['Version'] : '';
		}
	} else {
		$versions = array_fill_keys( $active, '' );
	}
	ksort( $versions );
	return md5( wp_json_encode( array( PREMIUM_SHOP_VERSION, premium_shop_pack_locales(), $versions ) ) );
}

/**
 * Install WordPress, plugin and theme translations in every shop language.
 *
 * Uses WordPress's own language-pack API (translations_api through the update
 * checks, wp_get_translation_updates, Language_Pack_Upgrader).
 *
 * @return array{installed:int, missing:string[]}|false False when the server cannot write language files.
 */
function premium_shop_install_language_packs() {
	require_once ABSPATH . 'wp-admin/includes/translation-install.php';
	require_once ABSPATH . 'wp-admin/includes/file.php';
	require_once ABSPATH . 'wp-admin/includes/plugin.php';
	require_once ABSPATH . 'wp-admin/includes/class-wp-upgrader.php';
	require_once ABSPATH . 'wp-admin/includes/update.php';

	if ( ! wp_can_install_language_pack() ) {
		return false;
	}

	$locales = premium_shop_pack_locales();

	// WordPress core first: plugin translations are only offered for
	// languages WordPress has.
	foreach ( $locales as $locale ) {
		wp_download_language_pack( $locale );
	}

	wp_clean_update_cache();
	wp_update_plugins();
	wp_update_themes();

	$updates = array();
	foreach ( wp_get_translation_updates() as $update ) {
		if ( in_array( $update->language, $locales, true ) || in_array( $update->language, get_available_languages(), true ) ) {
			$updates[] = $update;
		}
	}
	$installed = 0;
	if ( $updates ) {
		$upgrader = new Language_Pack_Upgrader( new Automatic_Upgrader_Skin() );
		$result   = $upgrader->bulk_upgrade( $updates );
		if ( is_array( $result ) ) {
			$installed = count( array_filter( $result ) );
		}
	}

	// Plugins that still have no file in a shop language (not translated on
	// WordPress.org yet): listed in the setup assistant.
	$missing = array();
	foreach ( (array) get_option( 'active_plugins', array() ) as $file ) {
		$slug = dirname( $file );
		if ( '.' === $slug ) {
			continue;
		}
		foreach ( $locales as $locale ) {
			if ( ! file_exists( WP_LANG_DIR . '/plugins/' . $slug . '-' . $locale . '.mo' ) && ! file_exists( WP_PLUGIN_DIR . '/' . $slug . '/languages/' . $slug . '-' . $locale . '.mo' ) ) {
				$missing[] = $slug . ' (' . $locale . ')';
			}
		}
	}

	update_option(
		'premium_shop_language_packs',
		array(
			'signature' => premium_shop_language_pack_signature(),
			'time'      => time(),
			'installed' => $installed,
			'missing'   => $missing,
		),
		false
	);
	delete_transient( 'premium_shop_saved_text_index' );

	return array(
		'installed' => $installed,
		'missing'   => $missing,
	);
}

/**
 * Run the installer now, at most once every few minutes.
 */
function premium_shop_install_language_packs_once() {
	if ( get_transient( 'premium_shop_language_packs_lock' ) ) {
		return;
	}
	set_transient( 'premium_shop_language_packs_lock', 1, 10 * MINUTE_IN_SECONDS );
	premium_shop_install_language_packs();
}
add_action( 'premium_shop_install_language_packs', 'premium_shop_install_language_packs_once' );

/**
 * Schedule the installer in the background (WP-Cron), e.g. right after a
 * plugin was activated or updated.
 */
function premium_shop_schedule_language_packs() {
	delete_transient( 'premium_shop_language_packs_lock' );
	if ( ! wp_next_scheduled( 'premium_shop_install_language_packs' ) ) {
		wp_schedule_single_event( time() + 30, 'premium_shop_install_language_packs' );
	}
}
add_action( 'activated_plugin', 'premium_shop_schedule_language_packs' );
add_action( 'premium_shop_upgrade_2_3_24', 'premium_shop_schedule_language_packs' );

/**
 * 2.3.24 update: look-ups of saved texts cached by older versions (a text not
 * found then may be translatable now) and a fresh language-pack check.
 */
function premium_shop_saved_texts_upgrade() {
	global $wpdb;
	// phpcs:ignore WordPress.DB.DirectDatabaseQuery
	$wpdb->query( "DELETE FROM {$wpdb->options} WHERE option_name LIKE '\\_transient\\_ps\\_wct\\_%' OR option_name LIKE '\\_transient\\_timeout\\_ps\\_wct\\_%'" );
	delete_option( 'premium_shop_language_packs' );
}
add_action( 'premium_shop_upgrade_2_3_24', 'premium_shop_saved_texts_upgrade', 5 );
add_action( 'premium_shop_upgrade_2_3_25', 'premium_shop_saved_texts_upgrade', 5 );

/**
 * After plugin or theme updates (translations of the new version).
 *
 * @param WP_Upgrader $upgrader Upgrader.
 * @param array       $extra    Details.
 */
function premium_shop_language_packs_after_update( $upgrader, $extra ) {
	if ( isset( $extra['type'] ) && in_array( $extra['type'], array( 'plugin', 'theme' ), true ) ) {
		premium_shop_schedule_language_packs();
	}
}
add_action( 'upgrader_process_complete', 'premium_shop_language_packs_after_update', 10, 2 );

/**
 * Safety net when WP-Cron does not run: an administrator opening the
 * dashboard installs what is missing once per change of the plugin list.
 */
function premium_shop_language_packs_admin_check() {
	if ( wp_doing_ajax() || ! current_user_can( 'install_languages' ) || ! premium_shop_pack_locales() ) {
		return;
	}
	$state = (array) get_option( 'premium_shop_language_packs', array() );
	if ( isset( $state['signature'] ) && premium_shop_language_pack_signature() === $state['signature'] ) {
		return;
	}
	premium_shop_install_language_packs_once();
}
add_action( 'admin_init', 'premium_shop_language_packs_admin_check', 30 );

/* -------------------------------------------------------------------------
 * 2. Plugin text domains follow the visitor's language
 * ---------------------------------------------------------------------- */

/**
 * Locale of a translation file name ("mailpoet-de_DE.mo",
 * "woocommerce-fr_FR-<md5>.json").
 *
 * @param string $file File path.
 * @return string
 */
function premium_shop_file_locale( $file ) {
	return preg_match( '/-([a-z]{2,3}_[A-Z]{2}(?:_[a-z0-9]+)?)(?:-[0-9a-f]{32})?\.(?:mo|json|l10n\.php)$/', (string) $file, $m ) ? $m[1] : '';
}

/**
 * Same translation file in another locale, if it exists.
 *
 * @param string $file   File path.
 * @param string $locale Wanted locale.
 * @return string Path, or '' when there is none.
 */
function premium_shop_file_in_locale( $file, $locale ) {
	$from = premium_shop_file_locale( $file );
	if ( '' === $from || $from === $locale ) {
		return '';
	}
	$pos       = strrpos( $file, '-' . $from );
	$candidate = substr_replace( $file, '-' . $locale, $pos, strlen( $from ) + 1 );
	if ( file_exists( $candidate ) ) {
		return $candidate;
	}
	if ( '.mo' === substr( $candidate, -3 ) && file_exists( substr( $candidate, 0, -3 ) . '.l10n.php' ) ) {
		return $candidate; // WordPress reads the .l10n.php next to it.
	}
	return '';
}

/**
 * Is the request a page for a visitor in built-in language mode (or an
 * e-mail / invoice switched to the customer's language)?
 *
 * @return bool
 */
function premium_shop_plugin_i18n_applies() {
	if ( function_exists( 'is_locale_switched' ) && is_locale_switched() ) {
		return true;
	}
	return function_exists( 'premium_shop_builtin_applies' ) && premium_shop_builtin_applies();
}

/**
 * A plugin loading its .mo file by path in the shop language (before the
 * theme switched the locale, or with a locale it read early) gets the file
 * of the visitor's language.
 *
 * @param string $mofile Path.
 * @param string $domain Text domain.
 * @return string
 */
function premium_shop_follow_locale_mofile( $mofile, $domain ) {
	if ( 'default' === $domain || ! premium_shop_plugin_i18n_applies() ) {
		return $mofile;
	}
	$want = determine_locale();
	$file = premium_shop_file_in_locale( $mofile, $want );
	return '' !== $file ? $file : $mofile;
}
add_filter( 'load_textdomain_mofile', 'premium_shop_follow_locale_mofile', 20, 2 );

/**
 * Same for JavaScript translations (block checkout, cart, payment buttons).
 *
 * @param string|false $file   JSON file.
 * @param string       $handle Script handle.
 * @param string       $domain Text domain.
 * @return string|false
 */
function premium_shop_follow_locale_script_file( $file, $handle, $domain ) {
	if ( ! is_string( $file ) || ! premium_shop_plugin_i18n_applies() ) {
		return $file;
	}
	$want  = determine_locale();
	$other = premium_shop_file_in_locale( $file, $want );
	return '' !== $other ? $other : $file;
}
add_filter( 'load_script_translation_file', 'premium_shop_follow_locale_script_file', 20, 3 );

/**
 * Text domains loaded before the theme switched the locale (plugins that
 * translate on "plugins_loaded", MailPoet…): unloaded so that WordPress loads
 * them again, on first use, in the visitor's language.
 *
 * Called by premium_shop_builtin_bootstrap() once the locale is switched.
 */
function premium_shop_reload_plugin_textdomains() {
	global $l10n;
	foreach ( array_keys( (array) $l10n ) as $domain ) {
		if ( 'default' !== $domain ) {
			unload_textdomain( $domain, true );
			// Loaded again right away (plugins checking is_textdomain_loaded()).
			get_translations_for_domain( $domain );
		}
	}
}

/**
 * Plugin texts with no translation in the visitor's language (MailPoet's
 * confirmation e-mail is not translated in French on WordPress.org): the
 * theme dictionary gives one.
 *
 * @param string $translation Translation.
 * @param string $text        Source text.
 * @param string $domain      Text domain.
 * @return string
 */
function premium_shop_gettext_dictionary_fallback( $translation, $text, $domain ) {
	static $by_source = null;
	if ( $translation !== $text || 'default' === $domain || 'premium-shop' === $domain ) {
		return $translation;
	}
	if ( null === $by_source ) {
		$by_source = array();
		foreach ( premium_shop_saved_text_dictionary() as $entry ) {
			if ( ! empty( $entry['en'] ) ) {
				$by_source[ $entry['en'] ] = $entry;
			}
		}
	}
	if ( ! isset( $by_source[ $text ] ) ) {
		return $translation;
	}
	$lang = substr( determine_locale(), 0, 2 );
	return 'en' !== $lang && ! empty( $by_source[ $text ][ $lang ] ) ? $by_source[ $text ][ $lang ] : $translation;
}
add_filter( 'gettext', 'premium_shop_gettext_dictionary_fallback', 20, 3 );

/* -------------------------------------------------------------------------
 * 3. Texts saved by plugins in another language
 * ---------------------------------------------------------------------- */

/**
 * Texts plugins save or hard-code with no translation, in the 4 languages.
 * Any version found is replaced by the version of the current language.
 *
 * @return array[] Each: en, de, fr, es (+ optional "alt": other spellings).
 */
function premium_shop_saved_text_dictionary() {
	$dictionary = array(
		// MailPoet: WooCommerce checkout opt-in (saved at activation).
		array(
			'en'  => 'I would like to receive exclusive emails with discounts and product information',
			'de'  => 'Ich würde gerne exklusive E-Mails mit Sonderangeboten und Produktinformationen erhalten',
			'fr'  => 'Je souhaite recevoir des e-mails exclusifs avec des offres spéciales et des informations sur les produits',
			'es'  => 'Me gustaría recibir correos electrónicos exclusivos con descuentos e información de productos',
			'alt' => array( 'Je voudrais recevoir des e-mails exclusifs avec des réductions et des informations sur le produit' ),
		),
		// MailPoet: subscription confirmation e-mail (subject saved at activation,
		// template hard-coded in English).
		array(
			'en' => 'Confirm your subscription to [site:title]',
			'de' => 'Bestätige dein Abonnement für [site:title]',
			'fr' => 'Confirmez votre inscription à [site:title]',
			'es' => 'Confirma tu suscripción a [site:title]',
		),
		array(
			'en' => "Hello [subscriber:firstname | default:there],\n\nYou've received this message because you subscribed to [site:title]. Please confirm your subscription to receive emails from us:\n\n[activation_link]Click here to confirm your subscription.[/activation_link] \n\nIf you received this email by mistake, simply delete it. You won't receive any more emails from us unless you confirm your subscription using the link above.\n\nThank you,\n\n<a target=\"_blank\" href=\"[site:homepage_url]\">[site:title]</a>",
			'de' => "Hallo [subscriber:firstname | default:zusammen],\n\nDu hast diese Nachricht erhalten, weil du dich bei [site:title] angemeldet hast. Bitte bestätige dein Abonnement, um E-Mails von uns zu erhalten:\n\n[activation_link]Klicke hier, um dein Abonnement zu bestätigen.[/activation_link] \n\nWenn du diese E-Mail versehentlich erhalten hast, lösche sie einfach. Du wirst keine weiteren E-Mails von uns erhalten, wenn du dein Abonnement nicht über den obigen Link bestätigst.\n\nVielen Dank!\n\n<a target=\"_blank\" href=\"[site:homepage_url]\">[site:title]</a>",
			'fr' => "Bonjour [subscriber:firstname | default:cher client],\n\nVous recevez ce message car vous vous êtes inscrit à [site:title]. Veuillez confirmer votre inscription pour recevoir nos e-mails :\n\n[activation_link]Cliquez ici pour confirmer votre inscription.[/activation_link] \n\nSi vous avez reçu cet e-mail par erreur, supprimez-le simplement. Vous ne recevrez plus d'e-mails de notre part si vous ne confirmez pas votre inscription avec le lien ci-dessus.\n\nMerci,\n\n<a target=\"_blank\" href=\"[site:homepage_url]\">[site:title]</a>",
			'es' => "Hola [subscriber:firstname | default:cliente],\n\nHas recibido este mensaje porque te has suscrito a [site:title]. Confirma tu suscripción para recibir nuestros correos electrónicos:\n\n[activation_link]Haz clic aquí para confirmar tu suscripción.[/activation_link] \n\nSi has recibido este correo por error, simplemente elimínalo. No recibirás más correos nuestros a menos que confirmes tu suscripción con el enlace anterior.\n\nGracias,\n\n<a target=\"_blank\" href=\"[site:homepage_url]\">[site:title]</a>",
		),
		array(
			'en' => 'Confirm your subscription',
			'de' => 'Bestätige dein Abonnement',
			'fr' => 'Confirmez votre inscription',
			'es' => 'Confirma tu suscripción',
		),
		array(
			'en' => 'Hello [subscriber:firstname | default:there],',
			'de' => 'Hallo [subscriber:firstname | default:zusammen],',
			'fr' => 'Bonjour [subscriber:firstname | default:cher client],',
			'es' => 'Hola [subscriber:firstname | default:cliente],',
		),
		array(
			'en'  => "You've received this message because you subscribed to [site:title]. Please confirm your subscription to receive emails from us:",
			'de'  => 'Du hast diese Nachricht erhalten, weil du dich bei [site:title] angemeldet hast. Bitte bestätige dein Abonnement, um E-Mails von uns zu erhalten:',
			'fr'  => 'Vous recevez ce message car vous vous êtes inscrit à [site:title]. Veuillez confirmer votre inscription pour recevoir nos e-mails :',
			'es'  => 'Has recibido este mensaje porque te has suscrito a [site:title]. Confirma tu suscripción para recibir nuestros correos electrónicos:',
		),
		array(
			'en'  => 'Click here to confirm your subscription',
			'de'  => 'Klicke hier, um dein Abonnement zu bestätigen',
			'fr'  => 'Cliquez ici pour confirmer votre inscription',
			'es'  => 'Haz clic aquí para confirmar tu suscripción',
		),
		array(
			'en' => 'Click here to confirm your subscription.',
			'de' => 'Klicke hier, um dein Abonnement zu bestätigen.',
			'fr' => 'Cliquez ici pour confirmer votre inscription.',
			'es' => 'Haz clic aquí para confirmar tu suscripción.',
		),
		array(
			'en'  => 'Thank you,',
			'de'  => 'Vielen Dank,',
			'fr'  => 'Merci,',
			'es'  => 'Gracias,',
			'alt' => array( 'Vielen Dank!' ),
		),
		array(
			'en' => "If you received this email by mistake, simply delete it. You won't receive any more emails from us unless you confirm your subscription using the link above.",
			'de' => 'Wenn du diese E-Mail versehentlich erhalten hast, lösche sie einfach. Du wirst keine weiteren E-Mails von uns erhalten, wenn du dein Abonnement nicht über den obigen Link bestätigst.',
			'fr' => "Si vous avez reçu cet e-mail par erreur, supprimez-le simplement. Vous ne recevrez plus d'e-mails de notre part si vous ne confirmez pas votre inscription avec le lien ci-dessus.",
			'es' => 'Si has recibido este correo por error, simplemente elimínalo. No recibirás más correos nuestros a menos que confirmes tu suscripción con el enlace anterior.',
		),
		array(
			'en' => 'Unsubscribe',
			'de' => 'Abmelden',
			'fr' => 'Se désabonner',
			'es' => 'Darse de baja',
		),
		array(
			'en' => 'Manage subscription',
			'de' => 'Abonnement verwalten',
			'fr' => "Gérer l'abonnement",
			'es' => 'Gestionar la suscripción',
		),
		array(
			'en' => 'Add your postal address here!',
			'de' => 'Füge hier deine Postanschrift hinzu!',
			'fr' => 'Ajoutez votre adresse postale ici !',
			'es' => '¡Añade aquí tu dirección postal!',
		),
	);

	/**
	 * Add texts to translate (same shape: en, de, fr, es, alt).
	 *
	 * @param array[] $dictionary Entries.
	 */
	return (array) apply_filters( 'premium_shop_saved_text_dictionary', $dictionary );
}

/**
 * Text domains whose language files are searched for saved default texts:
 * WooCommerce, MailPoet, payment plugins and every other active plugin.
 *
 * @return string[]
 */
function premium_shop_saved_text_domains() {
	$domains = array( 'woocommerce', 'mailpoet', 'woocommerce-payments', 'woocommerce-paypal-payments', 'woocommerce-pdf-invoices-packing-slips' );
	foreach ( (array) get_option( 'active_plugins', array() ) as $file ) {
		$slug = dirname( (string) $file );
		// Large back-office plugins without storefront texts are skipped.
		if ( '.' !== $slug && ! preg_match( '/^(jetpack|akismet|wordpress-seo|elementor)/', $slug ) ) {
			$domains[] = $slug;
		}
	}
	/**
	 * Text domains searched for texts saved in another language.
	 *
	 * @param string[] $domains Text domains.
	 */
	return array_values( array_unique( (array) apply_filters( 'premium_shop_saved_text_domains', $domains ) ) );
}

/**
 * Messages of a language file (msgid => translation), singular entries only.
 *
 * @param string $domain Text domain.
 * @param string $locale Locale.
 * @return array
 */
function premium_shop_language_file_messages( $domain, $locale ) {
	static $cache = array();
	$key = $domain . '|' . $locale;
	if ( isset( $cache[ $key ] ) ) {
		return $cache[ $key ];
	}
	$messages = array();
	$base     = WP_LANG_DIR . '/plugins/' . $domain . '-' . $locale;
	if ( is_readable( $base . '.l10n.php' ) ) {
		$data = include $base . '.l10n.php';
		if ( is_array( $data ) && isset( $data['messages'] ) && is_array( $data['messages'] ) ) {
			foreach ( $data['messages'] as $msgid => $translation ) {
				// Context ("ctx\4msgid") and plural ("a\0b") entries are skipped.
				if ( is_string( $translation ) && false === strpos( (string) $msgid, "\4" ) && false === strpos( (string) $msgid, "\0" ) && false === strpos( $translation, "\0" ) ) {
					$messages[ (string) $msgid ] = $translation;
				}
			}
		}
	} elseif ( is_readable( $base . '.mo' ) ) {
		$mo = new MO();
		if ( $mo->import_from_file( $base . '.mo' ) ) {
			foreach ( $mo->entries as $entry ) {
				if ( ! $entry->is_plural && empty( $entry->context ) && ! empty( $entry->translations[0] ) ) {
					$messages[ $entry->singular ] = $entry->translations[0];
				}
			}
		}
	}
	$cache[ $key ] = $messages;
	return $messages;
}

/**
 * Normalized form used to compare texts.
 *
 * @param string $text Text.
 * @return string
 */
function premium_shop_saved_text_key( $text ) {
	return trim( html_entity_decode( (string) $text, ENT_QUOTES, 'UTF-8' ) );
}

/**
 * Index of the saved-text sources, built once per request:
 * text (any shop language or English) → [ domain, msgid ], plus, per
 * language, the texts that already are in that language.
 *
 * @return array{map: array, own: array}
 */
function premium_shop_saved_text_index() {
	static $index = null;
	if ( null !== $index ) {
		return $index;
	}
	$index = array(
		'map' => array(),
		'own' => array( 'en' => array() ),
	);
	foreach ( premium_shop_saved_text_domains() as $domain ) {
		foreach ( premium_shop_pack_locales() as $locale ) {
			$code = substr( $locale, 0, 2 );
			if ( ! isset( $index['own'][ $code ] ) ) {
				$index['own'][ $code ] = array();
			}
			foreach ( premium_shop_language_file_messages( $domain, $locale ) as $msgid => $translation ) {
				$msgid = (string) $msgid;
				// Very short texts ("Name", "Tel") are the same in several
				// languages and translated well enough by the plugins themselves.
				if ( strlen( $msgid ) < 4 ) {
					continue;
				}
				$t = trim( $translation );
				$m = trim( $msgid );
				$index['own'][ $code ][ $t ] = true;
				$index['own']['en'][ $m ]    = true;
				if ( ! isset( $index['map'][ $t ] ) ) {
					$index['map'][ $t ] = array( $domain, $msgid );
				}
				if ( ! isset( $index['map'][ $m ] ) ) {
					$index['map'][ $m ] = array( $domain, $msgid );
				}
			}
		}
	}
	return $index;
}

/**
 * Current language code for saved texts (e-mails switched to the customer's
 * language included).
 *
 * @return string
 */
function premium_shop_saved_text_language() {
	if ( ! empty( $GLOBALS['premium_shop_switched_language'] ) ) {
		return $GLOBALS['premium_shop_switched_language'];
	}
	if ( function_exists( 'is_locale_switched' ) && is_locale_switched() ) {
		return substr( determine_locale(), 0, 2 );
	}
	return function_exists( 'premium_shop_current_language' ) ? premium_shop_current_language() : substr( determine_locale(), 0, 2 );
}

/**
 * A text saved by a plugin, in the current language.
 *
 * Order: "[:de]…[:fr]…" versions written by the owner → dictionary →
 * plugin language files (default texts saved in another language).
 *
 * @param string $text Text (may contain HTML).
 * @param string $lang Language code (default: current).
 * @return string
 */
function premium_shop_saved_text( $text, $lang = '' ) {
	// Technical keywords of payment gateways ("products" would otherwise
	// become "Produkte" and the block checkout hid every payment method).
	if ( premium_shop_saved_text_is_keyword( $text ) ) {
		return $text;
	}
	if ( ! is_string( $text ) || '' === trim( $text ) || ! preg_match( '/\p{L}/u', $text ) ) {
		return $text;
	}
	$lang = '' !== $lang ? $lang : premium_shop_saved_text_language();
	if ( false !== strpos( $text, '[:' ) && function_exists( 'premium_shop_pick_language_block' ) ) {
		return premium_shop_pick_language_block( $text );
	}
	if ( strlen( $text ) > 2000 || preg_match( '#^(https?:)?//|^[\w.+-]+@[\w-]+\.#', trim( $text ) ) ) {
		return $text;
	}
	$key = premium_shop_saved_text_key( $text );

	static $dictionary = null;
	if ( null === $dictionary ) {
		$dictionary = array();
		foreach ( premium_shop_saved_text_dictionary() as $entry ) {
			$variants = array_merge( array_intersect_key( $entry, array_flip( array( 'en', 'de', 'fr', 'es' ) ) ), isset( $entry['alt'] ) ? (array) $entry['alt'] : array() );
			foreach ( $variants as $variant ) {
				$dictionary[ premium_shop_saved_text_key( $variant ) ] = $entry;
			}
		}
	}
	if ( isset( $dictionary[ $key ] ) ) {
		$entry = $dictionary[ $key ];
		return isset( $entry[ $lang ] ) ? $entry[ $lang ] : $entry['en'];
	}

	$index = premium_shop_saved_text_index();
	if ( ! isset( $index['map'][ $key ] ) || isset( $index['own'][ $lang ][ $key ] ) ) {
		// Unknown, or already a text of this language.
		return $text;
	}
	list( $domain, $msgid ) = $index['map'][ $key ];
	if ( 'en' === $lang ) {
		return $msgid;
	}
	$messages = premium_shop_language_file_messages( $domain, premium_shop_locale_for( $lang ) );
	if ( isset( $messages[ $msgid ] ) && '' !== $messages[ $msgid ] ) {
		return $messages[ $msgid ];
	}
	// No translation in this language: keep the saved text.
	return $text;
}

/**
 * Payment-gateway feature keywords and other machine values that must never
 * be translated.
 *
 * @param mixed $text Value.
 * @return bool
 */
function premium_shop_saved_text_is_keyword( $text ) {
	return is_string( $text ) && in_array( $text, array( 'products', 'refunds', 'tokenization', 'add_payment_method', 'subscriptions', 'default_credit_card_form' ), true );
}

/**
 * Keys whose values are technical (identifiers, feature lists): never
 * translated, whatever they hold.
 *
 * @return string[]
 */
function premium_shop_saved_text_technical_keys() {
	return array( 'supports', 'supported_features', 'supportedFeatures', 'features', 'id', 'name', 'gateway', 'gateway_id', 'gatewayId', 'slug', 'key', 'type', 'code', 'method', 'methodId', 'paymentMethodId', 'currency', 'locale', 'url', 'icon', 'icons', 'src', 'status' );
}

/**
 * Keys of payment-method data shown to the customer: the only ones translated
 * inside a gateway's data.
 *
 * @return string[]
 */
function premium_shop_saved_text_payment_text_keys() {
	return array( 'title', 'description', 'label', 'placeOrderButtonLabel', 'place_order_button_label', 'instructions', 'buttonLabel', 'button_text', 'buttonText', 'ariaLabel', 'text', 'message', 'notice', 'help', 'tooltip', 'heading' );
}

/**
 * Is this array the data of a payment gateway?
 *
 * @param mixed      $data Value.
 * @param string|int $key  Its key.
 * @return bool
 */
function premium_shop_saved_text_is_payment_data( $data, $key ) {
	if ( ! is_array( $data ) ) {
		return false;
	}
	if ( 'paymentMethodData' === $key || isset( $data['supports'] ) || isset( $data['supported_features'] ) || isset( $data['placeOrderButtonLabel'] ) ) {
		return true;
	}
	return is_string( $key ) && preg_match( '/^(ppcp|paypal|woocommerce[_-]payments|wcpay|stripe|bacs|cheque|cod)([_-].*)?_data$/i', $key );
}

/**
 * Apply premium_shop_saved_text() to the customer-visible strings of an array
 * (wcSettings, gateway data). Technical keys and identifier-like values are
 * kept as they are; inside a gateway's data only its visible texts (title,
 * description, label…) are translated.
 *
 * @param mixed      $data    Data.
 * @param int        $depth   Depth guard.
 * @param string|int $key     Key of $data in its parent.
 * @param bool       $payment Inside payment-gateway data.
 * @return mixed
 */
function premium_shop_saved_text_deep( $data, $depth = 0, $key = '', $payment = false ) {
	if ( is_string( $key ) && '' !== $key && in_array( $key, premium_shop_saved_text_technical_keys(), true ) ) {
		return $data;
	}
	if ( is_string( $data ) ) {
		if ( premium_shop_saved_text_is_keyword( $data ) || preg_match( '/^[a-z0-9]+([_\-.:\/][a-z0-9]+)*$/', $data ) ) {
			// Identifier-like value ("products", "wc-bacs", "ppcp-gateway").
			return $data;
		}
		if ( $payment && ! ( is_string( $key ) && in_array( $key, premium_shop_saved_text_payment_text_keys(), true ) ) ) {
			return $data;
		}
		return premium_shop_saved_text( $data );
	}
	if ( is_array( $data ) && $depth < 12 ) {
		$payment = $payment || premium_shop_saved_text_is_payment_data( $data, $key );
		foreach ( $data as $k => $v ) {
			// List items (numeric keys) inherit the meaning of their parent key.
			$child_key  = is_int( $k ) ? $key : $k;
			$data[ $k ] = premium_shop_saved_text_deep( $v, $depth + 1, $child_key, $payment );
		}
	}
	return $data;
}

/**
 * Translate the text between the tags of an HTML fragment (e-mails).
 *
 * @param string $html HTML.
 * @return string
 */
function premium_shop_saved_text_html( $html ) {
	if ( ! is_string( $html ) || '' === $html ) {
		return $html;
	}
	$html = preg_replace_callback(
		'/>([^<>]*\p{L}[^<>]*)</u',
		static function ( $m ) {
			$inner = $m[1];
			$trim  = trim( $inner );
			$out   = premium_shop_saved_text( $trim );
			if ( $out === $trim ) {
				return $m[0];
			}
			$lead  = substr( $inner, 0, strlen( $inner ) - strlen( ltrim( $inner ) ) );
			$trail = substr( $inner, strlen( rtrim( $inner ) ) );
			return '>' . $lead . esc_html( $out ) . $trail . '<';
		},
		$html
	);
	// <title> and button-like values are covered by the above.
	return $html;
}

/**
 * Should saved texts be translated on this request?
 *
 * @return bool
 */
function premium_shop_saved_texts_apply() {
	if ( is_admin() && ! wp_doing_ajax() ) {
		return false;
	}
	return ! ( defined( 'WP_CLI' ) && WP_CLI && ! ( function_exists( 'is_locale_switched' ) && is_locale_switched() ) );
}

/**
 * wcSettings (data of the cart, checkout and mini-cart blocks, payment
 * methods, MailPoet opt-in…): saved texts in the visitor's language.
 */
function premium_shop_localize_wc_settings() {
	if ( ! premium_shop_saved_texts_apply() ) {
		return;
	}
	$scripts = wp_scripts();
	if ( ! isset( $scripts->registered['wc-settings'] ) ) {
		return;
	}
	$before = $scripts->get_data( 'wc-settings', 'before' );
	if ( ! is_array( $before ) ) {
		return;
	}
	foreach ( $before as $i => $code ) {
		if ( ! is_string( $code ) || false === strpos( $code, 'var wcSettings' ) ) {
			continue;
		}
		$before[ $i ] = preg_replace_callback(
			"/var wcSettings = JSON\.parse\( decodeURIComponent\( '([^']*)' \) \);/",
			static function ( $m ) {
				$data = json_decode( rawurldecode( $m[1] ), true );
				if ( ! is_array( $data ) ) {
					return $m[0];
				}
				// Large catalogues WooCommerce already gives in the right language.
				$keep = array();
				foreach ( array( 'countries', 'allowedCountries', 'shippingCountries', 'countryLocale', 'countryStates', 'allowedStates', 'shippingStates', 'currency', 'locale', 'wcBlocksConfig', 'storePages', 'orderStatuses', 'placeholderImgSrc' ) as $k ) {
					if ( isset( $data[ $k ] ) ) {
						$keep[ $k ] = $data[ $k ];
						unset( $data[ $k ] );
					}
				}
				$data = array_merge( premium_shop_saved_text_deep( $data ), $keep );
				return "var wcSettings = JSON.parse( decodeURIComponent( '" . esc_js( rawurlencode( wp_json_encode( $data ) ) ) . "' ) );";
			},
			$code
		);
	}
	$scripts->add_data( 'wc-settings', 'before', $before );
}
add_action( 'wp_print_footer_scripts', 'premium_shop_localize_wc_settings', 5 );

/**
 * Text attributes of WooCommerce / MailPoet / payment blocks saved in the page
 * (button labels, headings, opt-in texts).
 *
 * @param array $block Parsed block.
 * @return array
 */
function premium_shop_localize_block_attributes( $block ) {
	if ( empty( $block['blockName'] ) || empty( $block['attrs'] ) || ! premium_shop_saved_texts_apply() ) {
		return $block;
	}
	if ( ! preg_match( '#^(woocommerce|mailpoet|woocommerce-payments|woocommerce-paypal-payments|ppcp)[/-]#', $block['blockName'] ) ) {
		return $block;
	}
	foreach ( $block['attrs'] as $name => $value ) {
		if ( in_array( $name, array( 'className', 'align', 'lock', 'metadata', 'checkbox', 'style' ), true ) || in_array( $name, premium_shop_saved_text_technical_keys(), true ) ) {
			continue;
		}
		if ( is_string( $value ) ) {
			$block['attrs'][ $name ] = premium_shop_saved_text( $value );
		}
	}
	return $block;
}
add_filter( 'render_block_data', 'premium_shop_localize_block_attributes', 20 );

/**
 * MailPoet opt-in of the classic checkout.
 *
 * @param string $template HTML.
 * @param string $input    Input name.
 * @param bool   $checked  Checked.
 * @param string $label    Saved label.
 * @return string
 */
function premium_shop_mailpoet_classic_optin( $template, $input = '', $checked = false, $label = '' ) {
	if ( ! is_string( $template ) || ! is_string( $label ) || '' === $label ) {
		return $template;
	}
	$translated = premium_shop_saved_text( $label );
	if ( $translated === $label ) {
		return $template;
	}
	return str_replace( array( esc_html( $label ), $label ), esc_html( $translated ), $template );
}
add_filter( 'mailpoet_woocommerce_checkout_optin_template', 'premium_shop_mailpoet_classic_optin', 20, 4 );

/**
 * MailPoet e-mails rendered on this request (subscription confirmation sent
 * at checkout): template texts and subject in the visitor's language.
 *
 * @param string $html Rendered e-mail.
 * @return string
 */
function premium_shop_mailpoet_rendered_email( $html ) {
	// Only the subscription confirmation (its link placeholder is still in
	// the HTML here): newsletters written by the owner are left as they are.
	if ( ! premium_shop_saved_texts_apply() || ! is_string( $html ) || false === strpos( $html, '[activation_link]' ) ) {
		return $html;
	}
	$html = premium_shop_saved_text_html( $html );

	// The subject is read from the confirmation e-mail right after this filter:
	// changed in memory only (never saved).
	try {
		if ( class_exists( '\MailPoet\DI\ContainerWrapper' ) && class_exists( '\MailPoet\Subscribers\ConfirmationEmailCustomizer' ) ) {
			$container  = \MailPoet\DI\ContainerWrapper::getInstance();
			$newsletter = $container->get( \MailPoet\Subscribers\ConfirmationEmailCustomizer::class )->getNewsletter();
			$subject    = (string) $newsletter->getSubject();
			$translated = premium_shop_saved_text( $subject );
			if ( $translated !== $subject ) {
				$newsletter->setSubject( $translated );
				$em  = $container->get( \MailPoetVendor\Doctrine\ORM\EntityManager::class );
				$uow = $em->getUnitOfWork();
				if ( method_exists( $uow, 'setOriginalEntityProperty' ) ) {
					$uow->setOriginalEntityProperty( spl_object_id( $newsletter ), 'subject', $translated );
				}
			}
		}
	} catch ( \Throwable $e ) {
		unset( $e );
	}
	return $html;
}
add_filter( 'mailpoet_rendering_post_process', 'premium_shop_mailpoet_rendered_email', 20 );

/**
 * Last resort for texts rendered by scripts from data the filters above do
 * not reach: the cart and checkout pages replace dictionary texts in another
 * language by the current one.
 */
function premium_shop_saved_text_dom_script() {
	if ( ! premium_shop_saved_texts_apply() || ! function_exists( 'is_checkout' ) || ! ( is_checkout() || is_cart() || is_account_page() ) ) {
		return;
	}
	$lang = premium_shop_saved_text_language();
	$map  = array();
	foreach ( premium_shop_saved_text_dictionary() as $entry ) {
		if ( empty( $entry[ $lang ] ) ) {
			continue;
		}
		$variants = array_merge( array_intersect_key( $entry, array_flip( array( 'en', 'de', 'fr', 'es' ) ) ), isset( $entry['alt'] ) ? (array) $entry['alt'] : array() );
		foreach ( $variants as $variant ) {
			if ( $variant !== $entry[ $lang ] && false === strpos( $variant, '[' ) ) {
				$map[ premium_shop_saved_text_key( $variant ) ] = $entry[ $lang ];
			}
		}
	}
	if ( ! $map ) {
		return;
	}
	?>
<script id="premium-shop-saved-texts">
(function (map) {
	var fix = function (root) {
		var w = document.createTreeWalker(root, NodeFilter.SHOW_TEXT), n, t;
		while ((n = w.nextNode())) {
			t = n.nodeValue.replace(/\s+/g, ' ').trim();
			if (t && Object.prototype.hasOwnProperty.call(map, t)) { n.nodeValue = n.nodeValue.replace(n.nodeValue.trim(), map[t]); }
		}
	};
	var start = function () {
		fix(document.body);
		new MutationObserver(function (list) { list.forEach(function (m) { m.addedNodes.forEach(function (a) { fix(a.nodeType === 1 ? a : a.parentNode || document.body); }); if (m.type === 'characterData' && m.target.parentNode) { fix(m.target.parentNode); } }); }).observe(document.body, { childList: true, subtree: true, characterData: true });
	};
	if (document.readyState === 'loading') { document.addEventListener('DOMContentLoaded', start); } else { start(); }
})(<?php echo wp_json_encode( $map ); ?>);
</script>
	<?php
}
add_action( 'wp_footer', 'premium_shop_saved_text_dom_script', 99 );
