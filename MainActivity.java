package com.example.videograbber;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import com.google.android.material.bottomnavigation.BottomNavigationView;

public class MainActivity extends AppCompatActivity {

    private static final String[] TAGS = {"home", "movies_series", "browser", "downloads"};
    private static final int[] IDS = {R.id.nav_home, R.id.nav_movies_series, R.id.nav_browser, R.id.nav_downloads};

    private final Fragment[] frags = new Fragment[4];
    private int cur = 0;
    private BottomNavigationView nav;
    private boolean asked;

    private final ActivityResultLauncher<String[]> picker = registerForActivityResult(
            new ActivityResultContracts.OpenDocument(), uri -> {
                if (uri != null) importTorrent(uri);
            });

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        FragmentManager fm = getSupportFragmentManager();
        boolean missing = false;
        for (int i = 0; i < 4; i++) {
            frags[i] = fm.findFragmentByTag(TAGS[i]);
            if (frags[i] == null) missing = true;
        }
        if (missing) {
            frags[0] = new HomeFragment();
            frags[1] = new MoviesSeriesFragment();
            frags[2] = new BrowserFragment();
            frags[3] = new DownloadsFragment();
            FragmentTransaction t = fm.beginTransaction();
            for (int i = 0; i < 4; i++) t.add(R.id.container, frags[i], TAGS[i]);
            t.hide(frags[1]).hide(frags[2]).hide(frags[3]).commitNow();
            cur = 0;
        } else {
            for (int i = 0; i < 4; i++) if (!frags[i].isHidden()) cur = i;
        }

        nav = findViewById(R.id.bottomNav);
        nav.setSelectedItemId(IDS[cur]);
        nav.setOnItemSelectedListener(item -> {
            for (int i = 0; i < 4; i++) {
                if (IDS[i] == item.getItemId()) {
                    show(i);
                    return true;
                }
            }
            return false;
        });

        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            ActivityCompat.requestPermissions(this, new String[]{Manifest.permission.POST_NOTIFICATIONS}, 2);
        }
        if (TorrentManager.get(this).hasActive()) TorrentService.start(this);

        if (savedInstanceState == null) handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent i) {
        if (i == null) return;
        if (Intent.ACTION_VIEW.equals(i.getAction()) && i.getData() != null) {
            if ("magnet".equalsIgnoreCase(i.getData().getScheme())) {
                importFromLink(i.getData().toString());
            } else {
                importTorrent(i.getData());
            }
        } else if (Intent.ACTION_SEND.equals(i.getAction())) {
            String shared = i.getStringExtra(Intent.EXTRA_TEXT);
            String url = SocialDownloader.extractAnyUrl(shared);
            if (url != null) downloadSocial(url);
        }
    }

    /**
     * Point d'entree unique pour les liens YouTube / Facebook / TikTok.
     * YouTube : astuce « ss » (ssyoutube.com -> savefrom.net) dans le navigateur integre.
     * Facebook / TikTok : yt-dlp, en 360p pour Facebook.
     */
    void downloadSocial(String url) {
        if (!Storage.hasAccess(this)) {
            Toast.makeText(this, "Autorisez d'abord l'accès aux fichiers", Toast.LENGTH_LONG).show();
            Storage.request(this);
            return;
        }
        if (SocialDownloader.isMagnet(url) || SocialDownloader.isTorrentFileUrl(url)) {
            importFromLink(url);
            return;
        }
        if (SocialDownloader.isYoutube(url)) {
            Toast.makeText(this, "YouTube : choisissez 360p sur la page puis appuyez sur Télécharger", Toast.LENGTH_LONG).show();
            openInBrowser(SocialDownloader.toSavefromUrl(url));
            return;
        }
        SocialDownloader.start(this, url);
        Toast.makeText(this, "Téléchargement " + SocialDownloader.platformLabel(url) + " lancé", Toast.LENGTH_SHORT).show();
        selectTab(3);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (!asked && !Storage.hasAccess(this)) {
            asked = true;
            new AlertDialog.Builder(this)
                    .setTitle("Autorisation requise")
                    .setMessage("Pour enregistrer les vidéos dans le dossier « " + Storage.FOLDER
                            + " », autorisez l'accès aux fichiers.")
                    .setPositiveButton("Autoriser", (d, w) -> Storage.request(this))
                    .setNegativeButton("Plus tard", null)
                    .show();
        }
    }

    void selectTab(int i) {
        nav.setSelectedItemId(IDS[i]);
    }

    void openInBrowser(String url) {
        selectTab(2);
        if (frags[2] instanceof BrowserFragment) {
            ((BrowserFragment) frags[2]).openUrl(url);
        }
    }

    void pickTorrent() {
        if (!Storage.hasAccess(this)) {
            Toast.makeText(this, "Autorisez d'abord l'accès aux fichiers", Toast.LENGTH_LONG).show();
            Storage.request(this);
            return;
        }
        picker.launch(new String[]{"application/x-bittorrent", "application/octet-stream", "*/*"});
    }

    /** Lien magnet ou lien direct .torrent : resolu puis telecharge par le moteur torrent. */
    void importFromLink(final String link) {
        if (!Storage.hasAccess(this)) {
            Toast.makeText(this, "Autorisez d'abord l'accès aux fichiers", Toast.LENGTH_LONG).show();
            Storage.request(this);
            return;
        }
        final boolean magnet = SocialDownloader.isMagnet(link);
        Toast.makeText(this, magnet ? "Lien magnet : recherche des pairs (jusqu'à 90 s)..." : "Téléchargement du torrent...",
                Toast.LENGTH_LONG).show();
        selectTab(3);
        new Thread(() -> {
            try {
                String cookies = null;
                try {
                    if (!magnet) cookies = android.webkit.CookieManager.getInstance().getCookie(link);
                } catch (Throwable ignored) {
                }
                TorrentManager.Job j = TorrentManager.get(this).importFromUrl(link, null, cookies);
                String where = TorrentManager.KIND_SERIE.equals(j.kind) ? "Series" : "Films";
                runOnUiThread(() -> Toast.makeText(this, "Torrent lancé dans " + Storage.FOLDER + "/" + where,
                        Toast.LENGTH_LONG).show());
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Erreur torrent : " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void importTorrent(Uri uri) {
        if (!Storage.hasAccess(this)) {
            Toast.makeText(this, "Autorisez d'abord l'accès aux fichiers", Toast.LENGTH_LONG).show();
            Storage.request(this);
            return;
        }
        new Thread(() -> {
            try {
                TorrentManager.Job j = TorrentManager.get(this).importTorrent(uri);
                String where = TorrentManager.KIND_SERIE.equals(j.kind) ? "Series" : "Films";
                runOnUiThread(() -> {
                    Toast.makeText(this, "Ajouté dans " + Storage.FOLDER + "/" + where, Toast.LENGTH_LONG).show();
                    selectTab(3);
                });
            } catch (Exception e) {
                runOnUiThread(() -> Toast.makeText(this, "Erreur : " + e.getMessage(), Toast.LENGTH_LONG).show());
            }
        }).start();
    }

    private void show(int i) {
        if (i == cur) return;
        getSupportFragmentManager().beginTransaction().hide(frags[cur]).show(frags[i]).commit();
        cur = i;
    }

    @Override
    public void onBackPressed() {
        if (cur == 1 && ((MoviesSeriesFragment) frags[1]).goBack()) return;
        if (cur == 2 && ((BrowserFragment) frags[2]).goBack()) return;
        if (cur != 0) {
            selectTab(0);
            return;
        }
        super.onBackPressed();
    }
}
