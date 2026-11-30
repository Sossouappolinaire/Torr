package com.example.videograbber;

import android.app.DownloadManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.net.Uri;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;
import org.json.JSONArray;
import org.json.JSONObject;
import org.libtorrent4j.AlertListener;
import org.libtorrent4j.FileStorage;
import org.libtorrent4j.SessionManager;
import org.libtorrent4j.TorrentHandle;
import org.libtorrent4j.TorrentInfo;
import org.libtorrent4j.TorrentStatus;
import org.libtorrent4j.alerts.AddTorrentAlert;
import org.libtorrent4j.alerts.Alert;

/**
 * Importe un fichier .torrent, le classe en Film ou Serie et le telecharge
 * dans Movies/kouamdv/Films ou Movies/kouamdv/Series.
 */
final class TorrentManager {

    static final String KIND_FILM = "film";
    static final String KIND_SERIE = "serie";

    static class Ep {
        String label;
        String path;
        long size;
    }

    static class Job {
        long id;
        String title;
        String display;
        List<Ep> episodes = new ArrayList<>();
        int status;
        int progress;
        String path = "";
        String error;
        String kind;
        String file;
        File saveDir;
        TorrentInfo ti;
        volatile TorrentHandle handle;
        boolean done;
    }

    private static TorrentManager inst;

    static synchronized TorrentManager get(Context c) {
        if (inst == null) inst = new TorrentManager(c.getApplicationContext());
        return inst;
    }

    private static final Pattern EPISODE = Pattern.compile(
            "(?iu)((?<![a-z])s\\d{1,2}[ ._-]?e\\d{1,3}|(?<![a-z0-9])\\d{1,2}x\\d{2,3}(?![a-z0-9])"
                    + "|(?<![a-z])(seasons?|saisons?|[ée]pisodes?|integrale|intégrale)(?![a-z]))");
    private static final Pattern VIDEO = Pattern.compile("(?i).*\\.(mkv|mp4|avi|mov|wmv|m4v|webm|ts|mpg|mpeg)$");

    private final Context app;
    private final List<Job> jobs = new ArrayList<>();
    private final ScheduledExecutorService ex = Executors.newSingleThreadScheduledExecutor();
    private SessionManager sm;
    private boolean polling;
    private long nextId = 1_000_000L;

    private TorrentManager(Context c) {
        app = c;
        load();
    }

    List<Job> snapshot() {
        synchronized (jobs) {
            return new ArrayList<>(jobs);
        }
    }

    boolean hasActive() {
        synchronized (jobs) {
            for (Job j : jobs) if (!j.done && j.status != DownloadManager.STATUS_FAILED) return true;
        }
        return false;
    }

    int activeCount() {
        int n = 0;
        synchronized (jobs) {
            for (Job j : jobs) if (!j.done && j.status != DownloadManager.STATUS_FAILED) n++;
        }
        return n;
    }

    /** Copie le .torrent, le classe, demarre le telechargement. Appeler hors du thread UI. */
    Job importTorrent(Uri uri) throws Exception {
        File dir = new File(app.getFilesDir(), "torrents");
        dir.mkdirs();
        File f = new File(dir, System.currentTimeMillis() + ".torrent");
        try (InputStream is = app.getContentResolver().openInputStream(uri);
             OutputStream os = new FileOutputStream(f)) {
            if (is == null) throw new Exception("Fichier illisible");
            byte[] b = new byte[8192];
            int n;
            while ((n = is.read(b)) > 0) os.write(b, 0, n);
        }
        return importTorrentFile(f);
    }

    /** Classe et demarre un fichier .torrent deja enregistre dans le dossier interne torrents/. */
    Job importTorrentFile(File f) throws Exception {
        Job j;
        try {
            j = create(f);
        } catch (Exception e) {
            f.delete();
            throw e;
        }
        save();
        TorrentService.start(app);
        startJob(j);
        return j;
    }

    private Job create(File f) throws Exception {
        TorrentInfo ti;
        try {
            ti = new TorrentInfo(f);
        } catch (Exception e) {
            throw new Exception("Fichier torrent invalide");
        }
        synchronized (jobs) {
            for (Job o : jobs) if (o.title.equals(ti.name())) throw new Exception("Torrent deja ajoute");
        }
        Job j = new Job();
        j.id = nextId++;
        j.title = ti.name();
        j.ti = ti;
        j.file = f.getName();
        j.kind = classify(ti);
        j.saveDir = Storage.dir(KIND_SERIE.equals(j.kind) ? "Series" : "Films");
        j.status = DownloadManager.STATUS_PENDING;
        j.progress = 0;
        j.path = mainFile(ti, j.saveDir);
        j.display = clean(ti.name());
        j.episodes = episodes(ti, j.saveDir);
        synchronized (jobs) {
            jobs.add(j);
        }
        return j;
    }

    /** Serie si le nom ou un fichier ressemble a S01E02 / 1x02 / Saison / Episode, ou s'il y a 3 videos ou plus. */
    static String classify(TorrentInfo ti) {
        if (EPISODE.matcher(ti.name()).find()) return KIND_SERIE;
        FileStorage fs = ti.files();
        int videos = 0;
        for (int i = 0; i < fs.numFiles(); i++) {
            String p = fs.filePath(i);
            if (!VIDEO.matcher(p).matches()) continue;
            videos++;
            if (EPISODE.matcher(p).find()) return KIND_SERIE;
        }
        return videos >= 3 ? KIND_SERIE : KIND_FILM;
    }

    /** Remplace points et underscores par des espaces pour un titre lisible. */
    static String clean(String n) {
        String x = n.replaceAll("(?i)\\.(mkv|mp4|avi|mov|wmv|m4v|webm|ts|mpg|mpeg)$", "");
        return x.replace('.', ' ').replace('_', ' ').replaceAll("\\s+", " ").trim();
    }

    /** Liste des videos du torrent (episodes), triees par chemin. */
    private static List<Ep> episodes(TorrentInfo ti, File saveDir) {
        FileStorage fs = ti.files();
        List<Ep> list = new ArrayList<>();
        for (int i = 0; i < fs.numFiles(); i++) {
            String p = fs.filePath(i);
            if (!VIDEO.matcher(p).matches()) continue;
            Ep e = new Ep();
            e.path = new File(saveDir, p).getAbsolutePath();
            e.size = fs.fileSize(i);
            e.label = clean(new File(p).getName());
            list.add(e);
        }
        Collections.sort(list, (a, b) -> a.path.compareToIgnoreCase(b.path));
        return list;
    }

    private static String mainFile(TorrentInfo ti, File saveDir) {
        FileStorage fs = ti.files();
        int best = 0;
        long size = -1;
        for (int i = 0; i < fs.numFiles(); i++) {
            if (!VIDEO.matcher(fs.filePath(i)).matches()) continue;
            if (fs.fileSize(i) > size) {
                size = fs.fileSize(i);
                best = i;
            }
        }
        return new File(saveDir, fs.filePath(best)).getAbsolutePath();
    }

    private synchronized void ensureSession() {
        if (sm == null) {
            sm = new SessionManager();
            sm.addListener(new AlertListener() {
                @Override
                public int[] types() {
                    return null;
                }

                @Override
                public void alert(Alert<?> a) {
                    if (a instanceof AddTorrentAlert) {
                        AddTorrentAlert t = (AddTorrentAlert) a;
                        Job j = byName(t.torrentName());
                        if (j != null) j.handle = t.handle();
                    }
                }
            });
            sm.start();
        }
        if (!polling) {
            polling = true;
            ex.scheduleWithFixedDelay(this::poll, 1, 1, TimeUnit.SECONDS);
        }
    }

    private Job byName(String n) {
        synchronized (jobs) {
            for (Job j : jobs) if (j.title.equals(n)) return j;
        }
        return null;
    }

    private synchronized void startJob(Job j) {
        try {
            ensureSession();
            sm.download(j.ti, j.saveDir);
        } catch (Throwable e) {
            j.error = String.valueOf(e.getMessage());
            j.status = DownloadManager.STATUS_FAILED;
        }
    }

    private void poll() {
        try {
            int active = 0, sum = 0;
            for (Job j : snapshot()) {
                if (j.done || j.status == DownloadManager.STATUS_FAILED) continue;
                active++;
                TorrentHandle h = j.handle;
                if (h == null || !h.isValid()) continue;
                TorrentStatus st = h.status();
                TorrentStatus.State s = st.state();
                j.progress = (int) (st.progress() * 100);
                if (s == TorrentStatus.State.FINISHED || s == TorrentStatus.State.SEEDING) {
                    finish(j, h);
                    active--;
                } else {
                    j.status = DownloadManager.STATUS_RUNNING;
                    sum += j.progress;
                }
            }
            synchronized (this) {
                if (active == 0 && sm != null) {
                    sm.stop();
                    sm = null;
                    TorrentService.stop(app);
                } else if (active > 0) {
                    TorrentService.notify(app, active + " torrent(s) - " + (sum / active) + " %");
                }
            }
        } catch (Throwable ignored) {
        }
    }

    private synchronized void finish(Job j, TorrentHandle h) {
        j.progress = 100;
        j.status = DownloadManager.STATUS_SUCCESSFUL;
        j.done = true;
        j.handle = null;
        try {
            sm.remove(h); // arrete le partage, les fichiers restent dans kouamdv
        } catch (Throwable ignored) {
        }
        save();
    }

    private SharedPreferences prefs() {
        return app.getSharedPreferences("torrents", Context.MODE_PRIVATE);
    }

    private void save() {
        try {
            JSONArray arr = new JSONArray();
            for (Job j : snapshot()) {
                JSONObject o = new JSONObject();
                o.put("file", j.file);
                o.put("done", j.done);
                arr.put(o);
            }
            prefs().edit().putString("list", arr.toString()).apply();
        } catch (Exception ignored) {
        }
    }

    private void load() {
        try {
            JSONArray arr = new JSONArray(prefs().getString("list", "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                File f = new File(new File(app.getFilesDir(), "torrents"), o.getString("file"));
                if (!f.exists()) continue;
                try {
                    Job j = create(f);
                    if (o.optBoolean("done")) {
                        j.done = true;
                        j.status = DownloadManager.STATUS_SUCCESSFUL;
                        j.progress = 100;
                    } else {
                        startJob(j);
                    }
                } catch (Exception ignored) {
                }
            }
        } catch (Exception ignored) {
        }
    }
}
