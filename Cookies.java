package com.example.videograbber;

import android.webkit.CookieManager;
import java.io.File;
import java.io.FileWriter;

/**
 * Exporte les cookies du navigateur integre (onglet Navigateur) au format Netscape
 * pour yt-dlp. Se connecter a Facebook / YouTube dans l'onglet Navigateur suffit.
 */
final class Cookies {

    private static final String[][] SITES = {
            {"https://www.youtube.com", ".youtube.com"},
            {"https://www.google.com", ".google.com"},
            {"https://www.facebook.com", ".facebook.com"},
            {"https://m.facebook.com", ".facebook.com"},
            {"https://www.tiktok.com", ".tiktok.com"},
    };

    private Cookies() {}

    /** Retourne le fichier cookies.txt, ou null s'il n'y a aucun cookie. */
    static File export(File dir) {
        try {
            CookieManager cm = CookieManager.getInstance();
            StringBuilder sb = new StringBuilder("# Netscape HTTP Cookie File\n");
            long exp = System.currentTimeMillis() / 1000L + 365L * 24 * 3600;
            int n = 0;
            for (String[] site : SITES) {
                String raw = cm.getCookie(site[0]);
                if (raw == null || raw.trim().isEmpty()) continue;
                for (String part : raw.split(";")) {
                    int eq = part.indexOf('=');
                    if (eq <= 0) continue;
                    String name = part.substring(0, eq).trim();
                    String value = part.substring(eq + 1).trim();
                    if (name.isEmpty()) continue;
                    sb.append(site[1]).append("\tTRUE\t/\tTRUE\t").append(exp)
                            .append('\t').append(name).append('\t').append(value).append('\n');
                    n++;
                }
            }
            if (n == 0) return null;
            File f = new File(dir, "cookies.txt");
            try (FileWriter w = new FileWriter(f, false)) {
                w.write(sb.toString());
            }
            return f;
        } catch (Throwable t) {
            return null;
        }
    }
}
