package com.example.videograbber;

import android.Manifest;
import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Environment;
import android.provider.Settings;
import androidx.core.app.ActivityCompat;
import androidx.core.content.ContextCompat;
import java.io.File;

/** Dossier unique de l'application : /uptelech a la racine du telephone (Films/, Series/ et videos directes). */
final class Storage {

    static final String FOLDER = "uptelech";

    private Storage() {}

    static File root() {
        return new File(Environment.getExternalStorageDirectory(), FOLDER);
    }

    /** sub = null pour la racine, sinon "Films" ou "Series". Cree le dossier si besoin. */
    static File dir(String sub) {
        File d = sub == null ? root() : new File(root(), sub);
        if (!d.exists()) d.mkdirs();
        return d;
    }

    static int count(String sub) {
        String[] l = (sub == null ? root() : new File(root(), sub)).list();
        return l == null ? 0 : l.length;
    }

    static boolean hasAccess(Context c) {
        if (Build.VERSION.SDK_INT >= 30) return Environment.isExternalStorageManager();
        return ContextCompat.checkSelfPermission(c, Manifest.permission.WRITE_EXTERNAL_STORAGE)
                == PackageManager.PERMISSION_GRANTED;
    }

    static void request(Activity a) {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + a.getPackageName())));
            } catch (Exception e) {
                a.startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            }
        } else {
            ActivityCompat.requestPermissions(a,
                    new String[]{Manifest.permission.WRITE_EXTERNAL_STORAGE}, 1);
        }
    }
}
