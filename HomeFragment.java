package com.example.videograbber;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

public class HomeFragment extends Fragment {

    private TextView tvActive, tvProgressSub, tvFilms, tvSeries;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            update();
            handler.postDelayed(this, 2000);
        }
    };

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_home, container, false);
        tvActive = v.findViewById(R.id.tvActive);
        tvProgressSub = v.findViewById(R.id.tvProgressSub);
        tvFilms = v.findViewById(R.id.tvFilms);
        tvSeries = v.findViewById(R.id.tvSeries);

        v.findViewById(R.id.btnOpenMoviesSeries).setOnClickListener(x -> ((MainActivity) requireActivity()).selectTab(1));
        v.findViewById(R.id.cardProgress).setOnClickListener(x -> ((MainActivity) requireActivity()).selectTab(3));

        EditText socialInput = v.findViewById(R.id.socialUrlInput);
        v.findViewById(R.id.btnDownloadLink).setOnClickListener(x -> downloadSocialLink(socialInput));
        return v;
    }

    @Override
    public void onResume() {
        super.onResume();
        handler.post(ticker);
    }

    @Override
    public void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    @Override
    public void onHiddenChanged(boolean hidden) {
        super.onHiddenChanged(hidden);
        if (!hidden) update();
    }

    private void downloadSocialLink(EditText input) {
        String raw = input.getText() == null ? "" : input.getText().toString().trim();
        String url = SocialDownloader.extractUrl(raw);
        if (url == null) {
            input.setError("Collez un lien YouTube, Facebook ou TikTok valide");
            input.requestFocus();
            return;
        }
        input.setError(null);
        if (!Storage.hasAccess(requireContext())) {
            Toast.makeText(requireContext(), "Autorisez d'abord l'accès aux fichiers", Toast.LENGTH_LONG).show();
            Storage.request(requireActivity());
            return;
        }
        SocialDownloader.start(requireContext(), url);
        input.setText("");
        Toast.makeText(requireContext(), "Téléchargement " + SocialDownloader.platformLabel(url) + " lancé", Toast.LENGTH_SHORT).show();
        ((MainActivity) requireActivity()).selectTab(3);
    }

    private void update() {
        if (getContext() == null) return;
        int active = TorrentManager.get(getContext()).activeCount()
                + HlsDownloader.activeCount()
                + SocialDownloader.activeCount();
        tvActive.setText(String.valueOf(active));
        tvProgressSub.setText(active == 0 ? "Aucun en cours" : active + " en cours");
        tvFilms.setText(plural(Storage.count("Films")));
        tvSeries.setText(plural(Storage.count("Series")));
    }

    private static String plural(int n) {
        return n + (n > 1 ? " éléments" : " élément");
    }
}
