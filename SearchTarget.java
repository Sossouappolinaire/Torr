package com.example.videograbber;

/** Destination exacte demandée ; le titre n'est pas ajouté à l'URL. */
final class SearchTarget {
    private SearchTarget() {}

    static String urlFor(String title) {
        if (title == null || title.trim().isEmpty()) {
            throw new IllegalArgumentException("Saisissez un film ou une série");
        }
        return "https://www7.torrent9.to/torrents_films.html";
    }
}
