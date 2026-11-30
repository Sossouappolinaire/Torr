package com.example.videograbber;

import android.app.DownloadManager;
import android.content.Context;
import android.os.Environment;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URI;
import java.net.URL;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Telecharge un flux HLS non chiffre (.m3u8) en collant les segments dans un fichier .ts.
 * Les flux chiffres / proteges (EXT-X-KEY) ne sont volontairement pas pris en charge.
 */
class HlsDownloader {

    static class Job {
        long id;
        String title;
        int status;
        int progress;
        String path;
        String error;
    }

    static final List<Job> JOBS = Collections.synchronizedList(new ArrayList<Job>());
    private static final AtomicLong COUNTER = new AtomicLong(0);

    static int activeCount() {
        int n = 0;
        synchronized (JOBS) {
            for (Job j : JOBS) {
                if (j.status == DownloadManager.STATUS_PENDING || j.status == DownloadManager.STATUS_RUNNING) n++;
            }
        }
        return n;
    }

    static void start(final Context ctx, final String url) {
        final Context app = ctx.getApplicationContext();
        final Job job = new Job();
        job.id = -COUNTER.incrementAndGet();
        job.title = "video_" + System.currentTimeMillis() + ".ts";
        job.status = DownloadManager.STATUS_PENDING;
        job.progress = -1;
        job.path = "";
        JOBS.add(job);

        new Thread(new Runnable() {
            @Override
            public void run() {
                File out = null;
                try {
                    if (!Storage.hasAccess(app)) throw new Exception("Acces aux fichiers refuse");
                    File dir = Storage.dir(null);
                    if (!dir.exists()) throw new Exception("Dossier " + Storage.FOLDER + " impossible a creer");
                    out = new File(dir, job.title);

                    String playlistUrl = url;
                    String text = fetchText(playlistUrl);

                    // Playlist maitre : on choisit la meilleure qualite
                    if (text.contains("#EXT-X-STREAM-INF")) {
                        playlistUrl = pickBestVariant(text, playlistUrl);
                        text = fetchText(playlistUrl);
                    }
                    if (text.contains("#EXT-X-KEY") && !text.contains("METHOD=NONE")) {
                        throw new Exception("Flux chiffre non pris en charge");
                    }
                    if (text.contains("#EXT-X-MAP")) {
                        throw new Exception("Format fMP4 non pris en charge");
                    }

                    List<String> segments = new ArrayList<>();
                    for (String line : text.split("\\r?\\n")) {
                        line = line.trim();
                        if (line.isEmpty() || line.startsWith("#")) continue;
                        segments.add(resolve(playlistUrl, line));
                    }
                    if (segments.isEmpty()) throw new Exception("Aucun segment trouve");

                    job.status = DownloadManager.STATUS_RUNNING;
                    job.progress = 0;
                    OutputStream os = new FileOutputStream(out);
                    try {
                        byte[] buf = new byte[16384];
                        for (int i = 0; i < segments.size(); i++) {
                            HttpURLConnection c = open(segments.get(i));
                            InputStream is = c.getInputStream();
                            try {
                                int n;
                                while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
                            } finally {
                                is.close();
                                c.disconnect();
                            }
                            job.progress = (i + 1) * 100 / segments.size();
                        }
                    } finally {
                        os.close();
                    }
                    job.path = out.getAbsolutePath();
                    job.status = DownloadManager.STATUS_SUCCESSFUL;
                } catch (Exception e) {
                    job.error = e.getMessage();
                    job.status = DownloadManager.STATUS_FAILED;
                    if (out != null && out.exists()) out.delete();
                }
            }
        }).start();
    }

    private static HttpURLConnection open(String u) throws Exception {
        HttpURLConnection c = (HttpURLConnection) new URL(u).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 13) VideoGrabber");
        return c;
    }

    private static String fetchText(String u) throws Exception {
        HttpURLConnection c = open(u);
        try {
            InputStream is = c.getInputStream();
            java.io.ByteArrayOutputStream bo = new java.io.ByteArrayOutputStream();
            byte[] b = new byte[4096];
            int n;
            while ((n = is.read(b)) > 0) bo.write(b, 0, n);
            return bo.toString("UTF-8");
        } finally {
            c.disconnect();
        }
    }

    private static String pickBestVariant(String master, String base) {
        String[] lines = master.split("\\r?\\n");
        long best = -1;
        String bestUri = null;
        for (int i = 0; i < lines.length; i++) {
            String l = lines[i].trim();
            if (!l.startsWith("#EXT-X-STREAM-INF")) continue;
            long bw = 0;
            int k = l.indexOf("BANDWIDTH=");
            if (k >= 0) {
                int e = k + 10;
                while (e < l.length() && Character.isDigit(l.charAt(e))) e++;
                try {
                    bw = Long.parseLong(l.substring(k + 10, e));
                } catch (Exception ignored) {
                }
            }
            for (int j = i + 1; j < lines.length; j++) {
                String u = lines[j].trim();
                if (u.isEmpty() || u.startsWith("#")) continue;
                if (bw > best) {
                    best = bw;
                    bestUri = u;
                }
                break;
            }
        }
        return resolve(base, bestUri == null ? base : bestUri);
    }

    private static String resolve(String base, String ref) {
        try {
            return new URI(base).resolve(ref).toString();
        } catch (Exception e) {
            return ref;
        }
    }
}
