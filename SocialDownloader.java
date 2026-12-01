package com.example.videograbber;

import android.app.DownloadManager;
import android.content.Context;
import com.yausername.ffmpeg.FFmpeg;
import com.yausername.youtubedl_android.YoutubeDL;
import com.yausername.youtubedl_android.YoutubeDLRequest;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Telecharge les videos YouTube, Facebook et TikTok via yt-dlp (youtubedl-android)
 * dans le dossier /uptelech/Videos.
 */
final class SocialDownloader {

    static class Job {
        long id;
        String title;
        int status;
        int progress;
        String path = "";
        String error;
    }

    static final List<Job> JOBS = Collections.synchronizedList(new ArrayList<Job>());
    private static final AtomicLong COUNTER = new AtomicLong(100_000L);
    private static final Pattern URL_PATTERN = Pattern.compile("(https?://[^\\s]+)");
    private static volatile boolean initialized;

    private SocialDownloader() {}

    static boolean isSupportedUrl(String url) {
        if (url == null) return false;
        String l = url.trim().toLowerCase(Locale.ROOT);
        if (!l.startsWith("http://") && !l.startsWith("https://")) return false;
        return l.contains("youtube.com/") || l.contains("youtu.be/")
                || l.contains("facebook.com/") || l.contains("fb.watch/") || l.contains("fb.com/")
                || l.contains("tiktok.com/");
    }

    static String extractUrl(String text) {
        if (text == null) return null;
        Matcher m = URL_PATTERN.matcher(text.trim());
        while (m.find()) {
            String u = m.group(1);
            if (isSupportedUrl(u)) return u;
        }
        return null;
    }

    static String platformLabel(String url) {
        if (url == null) return "Vidéo";
        String l = url.toLowerCase(Locale.ROOT);
        if (l.contains("youtube.com") || l.contains("youtu.be")) return "YouTube";
        if (l.contains("facebook.com") || l.contains("fb.watch") || l.contains("fb.com")) return "Facebook";
        if (l.contains("tiktok.com")) return "TikTok";
        return "Vidéo";
    }

    static int activeCount() {
        int n = 0;
        synchronized (JOBS) {
            for (Job j : JOBS) {
                if (j.status == DownloadManager.STATUS_PENDING || j.status == DownloadManager.STATUS_RUNNING) n++;
            }
        }
        return n;
    }

    private static synchronized void ensureInit(Context app) throws Exception {
        if (initialized) return;
        YoutubeDL.getInstance().init(app);
        FFmpeg.getInstance().init(app);
        initialized = true;
    }

    private static volatile boolean updated;

    /** Met yt-dlp a jour (version nightly) : indispensable, YouTube/Facebook changent sans arret. */
    private static synchronized void updateYtDlp(Context app) {
        if (updated) return;
        try {
            Class<?> ch = Class.forName("com.yausername.youtubedl_android.YoutubeDL$UpdateChannel");
            Object nightly = null;
            for (String n : new String[]{"_NIGHTLY", "NIGHTLY"}) {
                try {
                    nightly = ch.getField(n).get(null);
                    if (nightly != null) break;
                } catch (Throwable ignored) { }
            }
            if (nightly == null) {
                Class<?> o = Class.forName("com.yausername.youtubedl_android.YoutubeDL$UpdateChannel$NIGHTLY");
                nightly = o.getField("INSTANCE").get(null);
            }
            YoutubeDL.class.getMethod("updateYoutubeDL", Context.class, ch)
                    .invoke(YoutubeDL.getInstance(), app, nightly);
            updated = true;
        } catch (Throwable ignored) {
            // pas de reseau / deja a jour : on tente quand meme le telechargement
        }
    }

    /** Garde seulement les lignes ERROR utiles (pas tout le journal de yt-dlp). */
    static String shortError(String msg) {
        if (msg == null) return "Erreur inconnue";
        String last = null;
        for (String line : msg.split("\n")) {
            String t = line.trim();
            if (t.startsWith("ERROR:")) last = t;
        }
        if (last == null) {
            String[] lines = msg.trim().split("\n");
            last = lines[lines.length - 1].trim();
        }
        if (last.length() > 220) last = last.substring(0, 220) + "...";
        return last;
    }

    static void start(final Context ctx, final String rawUrl) {
        final Context app = ctx.getApplicationContext();
        final String url = rawUrl.trim();
        final Job job = new Job();
        job.id = -COUNTER.incrementAndGet();
        job.title = platformLabel(url) + " · préparation...";
        job.status = DownloadManager.STATUS_PENDING;
        job.progress = -1;
        JOBS.add(job);

        new Thread(() -> {
            try {
                if (!Storage.hasAccess(app)) throw new Exception("Accès aux fichiers refusé");
                File dir = Storage.dir("Videos");
                if (!dir.exists()) throw new Exception("Dossier " + Storage.FOLDER + "/Videos impossible à créer");

                ensureInit(app);
                job.title = platformLabel(url) + " · mise à jour du moteur...";
                updateYtDlp(app);

                String prefix = "vid_" + System.currentTimeMillis();
                YoutubeDLRequest req = new YoutubeDLRequest(url);
                req.addOption("-f", "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best");
                req.addOption("--merge-output-format", "mp4");
                req.addOption("--no-playlist");
                req.addOption("--retries", "3");
                req.addOption("--socket-timeout", "30");
                req.addOption("--user-agent",
                        "Mozilla/5.0 (Linux; Android 13; Pixel 7) AppleWebKit/537.36 (KHTML, like Gecko) "
                                + "Chrome/124.0.0.0 Mobile Safari/537.36");
                File cookies = Cookies.export(app.getFilesDir());
                if (cookies != null) req.addOption("--cookies", cookies.getAbsolutePath());
                req.addOption("-o", dir.getAbsolutePath() + "/" + prefix + "_%(title).60s.%(ext)s");

                job.title = platformLabel(url);
                job.status = DownloadManager.STATUS_RUNNING;
                job.progress = 0;

                YoutubeDL.getInstance().execute(req, null, (progress, etaInSeconds, line) -> {
                    if (progress >= 0) job.progress = Math.min(100, progress.intValue());
                    return kotlin.Unit.INSTANCE;
                });

                File downloaded = findDownloadedFile(dir, prefix);
                if (downloaded != null) {
                    job.path = downloaded.getAbsolutePath();
                    job.title = downloaded.getName().replaceFirst("^vid_\\d+_", "");
                }
                job.progress = 100;
                job.status = DownloadManager.STATUS_SUCCESSFUL;
            } catch (Throwable e) {
                job.error = e.getMessage() == null ? e.getClass().getSimpleName() : shortError(e.getMessage());
                job.status = DownloadManager.STATUS_FAILED;
            }
        }).start();
    }

    private static File findDownloadedFile(File dir, String prefix) {
        File[] files = dir.listFiles();
        if (files == null) return null;
        File best = null;
        for (File f : files) {
            if (f.isFile() && f.getName().startsWith(prefix)) {
                if (best == null || f.length() > best.length()) best = f;
            }
        }
        return best;
    }
}
