package com.example.videograbber;

import android.app.DownloadManager;
import android.content.Context;
import android.database.Cursor;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import com.google.android.material.button.MaterialButtonToggleGroup;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class DownloadsFragment extends Fragment {

    private RecyclerView recycler;
    private TextView emptyView;
    private DownloadAdapter adapter;
    private int filter = 0; // 0 tous, 1 en cours, 2 termines
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable refresher = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 1500);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_downloads, container, false);
        recycler = v.findViewById(R.id.recyclerList);
        emptyView = v.findViewById(R.id.emptyView);
        recycler.setLayoutManager(new LinearLayoutManager(getContext()));
        adapter = new DownloadAdapter();
        recycler.setAdapter(adapter);

        ((MaterialButtonToggleGroup) v.findViewById(R.id.toggleFilter)).addOnButtonCheckedListener((g, id, checked) -> {
            if (!checked) return;
            filter = id == R.id.btnRunning ? 1 : id == R.id.btnDone ? 2 : 0;
            refresh();
        });
        v.findViewById(R.id.fabImport).setOnClickListener(x -> ((MainActivity) requireActivity()).pickTorrent());
        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        handler.post(refresher);
    }

    @Override
    public void onPause() {
        super.onPause();
        handler.removeCallbacks(refresher);
    }

    private boolean keep(int status) {
        if (filter == 1) {
            return status == DownloadManager.STATUS_PENDING || status == DownloadManager.STATUS_RUNNING
                    || status == DownloadManager.STATUS_PAUSED;
        }
        if (filter == 2) return status == DownloadManager.STATUS_SUCCESSFUL;
        return true;
    }

    private void refresh() {
        Context c = getContext();
        if (c == null) return;
        List<DownloadAdapter.Item> items = new ArrayList<>();

        DownloadManager dm = (DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
        Cursor cur = null;
        try {
            cur = dm.query(new DownloadManager.Query());
            while (cur != null && cur.moveToNext()) {
                DownloadAdapter.Item it = new DownloadAdapter.Item();
                it.id = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_ID));
                it.title = cur.getString(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_TITLE));
                int st = cur.getInt(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                it.status = st;
                long total = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                long sofar = cur.getLong(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                it.progress = (st == DownloadManager.STATUS_RUNNING && total > 0) ? (int) (sofar * 100 / total) : -1;
                String lu = cur.getString(cur.getColumnIndexOrThrow(DownloadManager.COLUMN_LOCAL_URI));
                it.localUri = lu == null ? "" : lu;
                if (keep(it.status)) items.add(it);
            }
        } catch (Exception ignored) {
        } finally {
            if (cur != null) cur.close();
        }

        synchronized (SocialDownloader.JOBS) {
            for (SocialDownloader.Job j : SocialDownloader.JOBS) {
                DownloadAdapter.Item it = new DownloadAdapter.Item();
                it.id = j.id;
                it.title = j.title;
                it.status = j.status;
                it.progress = j.progress;
                it.error = j.error;
                it.localUri = j.path.isEmpty() ? "" : "file://" + j.path;
                if (keep(it.status)) items.add(it);
            }
        }

        synchronized (HlsDownloader.JOBS) {
            for (HlsDownloader.Job j : HlsDownloader.JOBS) {
                DownloadAdapter.Item it = new DownloadAdapter.Item();
                it.id = j.id;
                it.title = j.title;
                it.status = j.status;
                it.progress = j.progress;
                it.error = j.error;
                it.localUri = j.path.isEmpty() ? "" : "file://" + j.path;
                if (keep(it.status)) items.add(it);
            }
        }

        for (TorrentManager.Job j : TorrentManager.get(c).snapshot()) {
            DownloadAdapter.Item it = new DownloadAdapter.Item();
            it.id = j.id;
            it.title = j.display;
            it.status = j.status;
            it.progress = j.progress;
            it.error = j.error;
            it.info = j.info;
            it.done = j.done;
            it.eps = j.episodes;
            it.kind = TorrentManager.KIND_SERIE.equals(j.kind) ? 2 : 1;
            it.localUri = j.done ? "file://" + j.path : "";
            if (keep(it.status)) items.add(it);
        }

        Collections.reverse(items);
        adapter.submit(items);
        emptyView.setVisibility(items.isEmpty() ? View.VISIBLE : View.GONE);
        recycler.setVisibility(items.isEmpty() ? View.GONE : View.VISIBLE);
    }
}
