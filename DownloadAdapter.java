package com.example.videograbber;

import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.progressindicator.LinearProgressIndicator;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

public class DownloadAdapter extends RecyclerView.Adapter<DownloadAdapter.VH> {

    static class Item {
        long id;
        String title;
        int status;
        int progress;
        String localUri = "";
        String error;
    }

    private final List<Item> items = new ArrayList<>();

    void submit(List<Item> list) {
        items.clear();
        items.addAll(list);
        notifyDataSetChanged();
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        return new VH(LayoutInflater.from(parent.getContext()).inflate(R.layout.item_download, parent, false));
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int position) {
        Item it = items.get(position);
        Context c = h.itemView.getContext();
        h.title.setText(it.title == null ? "Téléchargement" : it.title);

        String st;
        boolean bar = false, indeterminate = false;
        switch (it.status) {
            case DownloadManager.STATUS_PENDING:
                st = "En attente";
                bar = true;
                indeterminate = true;
                break;
            case DownloadManager.STATUS_RUNNING:
                st = it.progress >= 0 ? "Téléchargement " + it.progress + " %" : "Téléchargement...";
                bar = true;
                indeterminate = it.progress < 0;
                break;
            case DownloadManager.STATUS_PAUSED:
                st = "En pause";
                break;
            case DownloadManager.STATUS_SUCCESSFUL:
                st = "Terminé";
                break;
            case DownloadManager.STATUS_FAILED:
                st = it.error == null ? "Échec" : "Échec : " + it.error;
                break;
            default:
                st = "Inconnu";
        }
        h.status.setText(st);

        if (!bar) {
            h.bar.setVisibility(View.GONE);
        } else {
            if (h.bar.isIndeterminate() != indeterminate) {
                h.bar.setVisibility(View.GONE);
                h.bar.setIndeterminate(indeterminate);
            }
            h.bar.setVisibility(View.VISIBLE);
            if (!indeterminate) h.bar.setProgressCompat(it.progress, false);
        }

        boolean ok = it.status == DownloadManager.STATUS_SUCCESSFUL;
        h.open.setEnabled(ok);
        h.open.setAlpha(ok ? 1f : 0.35f);
        h.open.setOnClickListener(v -> open(c, it.localUri));
    }

    private void open(Context c, String localUri) {
        try {
            Uri uri;
            if (localUri.startsWith("file://")) {
                File f = new File(Uri.parse(localUri).getPath());
                uri = FileProvider.getUriForFile(c, "com.example.videograbber.fileprovider", f);
            } else {
                uri = Uri.parse(localUri);
            }
            Intent i = new Intent(Intent.ACTION_VIEW);
            i.setDataAndType(uri, "video/*");
            i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            c.startActivity(i);
        } catch (Exception e) {
            Toast.makeText(c, "Impossible d'ouvrir : " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    @Override
    public int getItemCount() {
        return items.size();
    }

    static class VH extends RecyclerView.ViewHolder {
        TextView title, status;
        MaterialButton open;
        LinearProgressIndicator bar;

        VH(View v) {
            super(v);
            title = v.findViewById(R.id.itemTitle);
            status = v.findViewById(R.id.itemStatus);
            open = v.findViewById(R.id.btnOpen);
            bar = v.findViewById(R.id.itemBar);
        }
    }
}
