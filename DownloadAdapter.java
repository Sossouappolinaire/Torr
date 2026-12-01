package com.example.videograbber;

import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.net.Uri;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.appcompat.app.AlertDialog;
import androidx.core.content.ContextCompat;
import androidx.core.content.FileProvider;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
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
        int kind;      // 0 = video directe, 1 = film, 2 = serie
        String error;
        String info;   // torrents : pairs / vitesse
        boolean done;
        List<TorrentManager.Ep> eps;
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

        int color = it.kind == 1 ? R.color.olive : it.kind == 2 ? R.color.green : R.color.yellow_strong;
        h.iconBox.setCardBackgroundColor(ContextCompat.getColor(c, color));
        h.icon.setImageResource(it.kind == 1 ? R.drawable.ic_movie : it.kind == 2 ? R.drawable.ic_tv : R.drawable.ic_download);
        h.icon.setImageTintList(ColorStateList.valueOf(ContextCompat.getColor(c, it.kind == 0 ? R.color.ink : R.color.white)));

        int n = it.eps == null ? 0 : it.eps.size();
        String label = it.kind == 1 ? "Film · " : it.kind == 2 ? "Série · " + n + (n > 1 ? " épisodes · " : " épisode · ") : "";
        String st;
        boolean bar = false, indeterminate = false;
        switch (it.status) {
            case DownloadManager.STATUS_PENDING:
                st = it.info != null ? it.info : "En attente";
                bar = true;
                indeterminate = true;
                break;
            case DownloadManager.STATUS_RUNNING:
                st = it.progress >= 0 ? "Téléchargement " + it.progress + " %" : "Téléchargement...";
                if (it.info != null) st += " · " + it.info;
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
        h.status.setText(label + st);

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
        h.itemView.setOnClickListener(n > 1 ? v -> showEpisodes(c, it) : null);
        h.itemView.setClickable(n > 1);
    }

    private void showEpisodes(Context c, Item it) {
        String[] labels = new String[it.eps.size()];
        for (int i = 0; i < labels.length; i++) {
            TorrentManager.Ep e = it.eps.get(i);
            labels[i] = e.label + "  (" + size(e.size) + ")";
        }
        new AlertDialog.Builder(c)
                .setTitle(it.title)
                .setItems(labels, (d, which) -> {
                    if (!it.done) {
                        Toast.makeText(c, "Disponible une fois le téléchargement terminé", Toast.LENGTH_SHORT).show();
                    } else {
                        open(c, "file://" + it.eps.get(which).path);
                    }
                })
                .setNegativeButton("Fermer", null)
                .show();
    }

    private static String size(long b) {
        return b >= 1L << 30 ? String.format(java.util.Locale.FRANCE, "%.1f Go", b / (double) (1L << 30))
                : (b >> 20) + " Mo";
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
        MaterialCardView iconBox;
        ImageView icon;
        LinearProgressIndicator bar;

        VH(View v) {
            super(v);
            title = v.findViewById(R.id.itemTitle);
            status = v.findViewById(R.id.itemStatus);
            open = v.findViewById(R.id.btnOpen);
            iconBox = v.findViewById(R.id.iconBox);
            icon = v.findViewById(R.id.itemIcon);
            bar = v.findViewById(R.id.itemBar);
        }
    }
}
