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

                String prefix = "vid_" + System.currentTimeMillis();
                YoutubeDLRequest req = new YoutubeDLRequest(url);
                req.addOption("-f", "bestvideo[ext=mp4]+bestaudio[ext=m4a]/best[ext=mp4]/best");
                req.addOption("--merge-output-format", "mp4");
                req.addOption("--no-playlist");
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
                job.error = e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage();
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
