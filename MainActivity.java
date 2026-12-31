package com.example.videograbber;

import android.Manifest;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.os.Bundle;
import android.widget.Toast;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.app.ActivityCompat;
import androidx.fragment.app.Fragment;
import androidx.fragment.app.FragmentManager;
import androidx.fragment.app.FragmentTransaction;
import com.google.android.material.bottomnavigation.BottomNavigationView;

public class MainActivity extends AppCompatActivity {

    private static final String[] TAGS = {"home", "downloads"};
    private static final int[] IDS = {R.id.nav_home, R.id.nav_downloads};

    private final Fragment[] frags = new Fragment[2];
    private int cur = 0;
    private BottomNavigationView nav;
    private boolean asked;

    @Override
    protected void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        FragmentManager fm = getSupportFragmentManager();
        boolean missing = false;
        for (int i = 0; i < 2; i++) {
            frags[i] = fm.findFragmentByTag(TAGS[i]);
            if (frags[i] == null) missing = true;
        }
        if (missing) {
            frags[0] = new HomeFragment();
            frags[1] = new DownloadsFragment();
            FragmentTransaction t = fm.beginTransaction();
            for (int i = 0; i < 2; i++) t.add(R.id.container, frags[i], TAGS[i]);
            t.hide(frags[1]).commitNow();
            cur = 0;
        } else {
            for (int i = 0; i < 2; i++) if (!frags[i].isHidden()) cur = i;
        }

        nav = findViewById(R.id.bottomNav);
        nav.setSelectedItemId(IDS[cur]);
        nav.setOnItemSelectedListener(item -> {
            for (int i = 0; i < 2; i++) {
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

        if (savedInstanceState == null) handleIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIntent(intent);
    }

    private void handleIntent(Intent i) {
        if (i == null) return;
        if (Intent.ACTION_SEND.equals(i.getAction())) {
            String shared = i.getStringExtra(Intent.EXTRA_TEXT);
            String url = SocialDownloader.extractAnyUrl(shared);
            if (url != null) downloadSocial(url);
        }
    }

    /**
     * Point d'entree unique pour les liens YouTube / Facebook / TikTok.
     * YouTube : astuce « ss » (ssyoutube.com -> savefrom.net) dans le navigateur du telephone.
     * Facebook / TikTok : yt-dlp, en 360p pour Facebook.
     */
    void downloadSocial(String url) {
        if (!Storage.hasAccess(this)) {
            Toast.makeText(this, "Autorisez d'abord l'accès aux fichiers", Toast.LENGTH_LONG).show();
            Storage.request(this);
            return;
        }
        if (SocialDownloader.isYoutube(url)) {
            Toast.makeText(this, "YouTube : choisissez 360p sur la page puis appuyez sur Télécharger", Toast.LENGTH_LONG).show();
            openInBrowser(SocialDownloader.toSavefromUrl(url));
            return;
        }
        SocialDownloader.start(this, url);
        Toast.makeText(this, "Téléchargement " + SocialDownloader.platformLabel(url) + " lancé", Toast.LENGTH_SHORT).show();
        selectTab(1);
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
        try {
            startActivity(new Intent(Intent.ACTION_VIEW, android.net.Uri.parse(url)));
        } catch (Exception e) {
            Toast.makeText(this, "Aucun navigateur installé sur ce téléphone", Toast.LENGTH_LONG).show();
        }
    }

    private void show(int i) {
        if (i == cur) return;
        getSupportFragmentManager().beginTransaction().hide(frags[cur]).show(frags[i]).commit();
        cur = i;
    }

    @Override
    public void onBackPressed() {
        if (cur != 0) {
            selectTab(0);
            return;
        }
        super.onBackPressed();
    }
}
