package com.example.videograbber;

/**
 * Sites de torrents proposes dans l'onglet Films & Series.
 * Les adresses de ces sites changent souvent : l'utilisateur peut en choisir un autre
 * (appui long sur « Rechercher ») ou saisir sa propre adresse.
 * Le titre saisi n'est pas ajoute a l'URL : on ouvre la page d'accueil du site choisi.
 */
final class SearchTarget {
    private SearchTarget() {}

    static final String[] NAMES = {
            "OxTorrent · films et séries en français",
            "YTS · films, petits fichiers (idéal en 4G)",
            "1337x · films et séries",
            "EZTV · séries",
            "Torrent9 · miroir .app",
    };

    static final String[] URLS = {
            "https://oxtorrent.co/",
            "https://yts.gg/",
            "https://1337x.to/",
            "https://eztvx.to/",
            "https://torrent9.app/",
    };

    static final int DEFAULT_SITE = 0;

    /** Adresse a ouvrir pour le site choisi ; le titre doit etre renseigne. */
    static String urlFor(String title, String siteUrl) {
        if (title == null || title.trim().isEmpty()) {
            throw new IllegalArgumentException("Saisissez un film ou une série");
        }
        return normalize(siteUrl == null || siteUrl.trim().isEmpty() ? URLS[DEFAULT_SITE] : siteUrl);
    }

    /** Ajoute https:// si l'utilisateur a saisi seulement un nom de domaine. */
    static String normalize(String url) {
        String u = url.trim();
        String l = u.toLowerCase(java.util.Locale.ROOT);
        if (!l.startsWith("http://") && !l.startsWith("https://")) u = "https://" + u;
        return u;
    }
}
