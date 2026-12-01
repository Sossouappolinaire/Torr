package com.example.videograbber;

import android.app.Activity;
import android.content.Context;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Locale;

/**
 * Interface dediee Films & Series :
 * - Importer un fichier .torrent local
 * - Rechercher un titre, ouvrir le site directement, puis telecharger et importer le torrent dans l'app.
 */
public class MoviesSeriesFragment extends Fragment {

    private EditText searchInput;
    private TextView tvSearchedTitle;
    private ProgressBar progressBar;
    private WebView webView;
    private String lastTorrentUrl;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_movies_series, container, false);

        searchInput = v.findViewById(R.id.torrentSearchInput);
        tvSearchedTitle = v.findViewById(R.id.tvSearchedTitle);
        progressBar = v.findViewById(R.id.torrentProgressBar);
        webView = v.findViewById(R.id.torrentWebView);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);

        webView.addJavascriptInterface(new TorrentSniffer(), "TorrentSniffer");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String u = request.getUrl().toString();
                if (SocialDownloader.isMagnet(u)) {
                    lastTorrentUrl = u;
                    downloadAndImportTorrent(u, null);
                    return true;
                }
                if (isTorrentUrl(u, null, null)) {
                    lastTorrentUrl = u;
                    downloadAndImportTorrent(u, view.getSettings().getUserAgentString());
                    return true;
                }
                return false;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                scanForTorrentLink();
            }

            @Override
            public void onReceivedError(WebView view, WebResourceRequest request, android.webkit.WebResourceError error) {
                if (request != null && request.isForMainFrame()) {
                    Toast.makeText(requireContext(), "Ce site ne répond pas : choisissez-en un autre", Toast.LENGTH_LONG).show();
                    chooseSite();
                }
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
                progressBar.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
            }
        });

        webView.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) -> {
            if (isTorrentUrl(url, contentDisposition, mimetype)) {
                lastTorrentUrl = url;
                downloadAndImportTorrent(url, userAgent);
            }
        });

        v.findViewById(R.id.btnSearchTorrent).setOnClickListener(x -> launchSearch());
        v.findViewById(R.id.btnSearchTorrent).setOnLongClickListener(x -> {
            chooseSite();
            return true;
        });
        v.findViewById(R.id.btnImportTorrent).setOnClickListener(x -> ((MainActivity) requireActivity()).pickTorrent());
        v.findViewById(R.id.btnDownloadAndImport).setOnClickListener(x -> triggerDownloadAndImport());

        searchInput.setOnEditorActionListener((text, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                launchSearch();
                return true;
            }
            return false;
        });

        return v;
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        if (webView != null) {
            webView.destroy();
            webView = null;
        }
    }

    public boolean goBack() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return true;
        }
        return false;
    }

    private String currentSite() {
        Context c = getContext();
        if (c == null) return SearchTarget.URLS[SearchTarget.DEFAULT_SITE];
        return c.getSharedPreferences("torrent_site", Context.MODE_PRIVATE)
                .getString("url", SearchTarget.URLS[SearchTarget.DEFAULT_SITE]);
    }

    private void saveSite(String url) {
        Context c = getContext();
        if (c != null) c.getSharedPreferences("torrent_site", Context.MODE_PRIVATE).edit().putString("url", url).apply();
    }

    /** Liste des sites + adresse personnalisee (les adresses changent souvent). */
    private void chooseSite() {
        final Context c = getContext();
        if (c == null) return;
        final String[] items = new String[SearchTarget.NAMES.length + 1];
        System.arraycopy(SearchTarget.NAMES, 0, items, 0, SearchTarget.NAMES.length);
        items[items.length - 1] = "Autre adresse...";
        new androidx.appcompat.app.AlertDialog.Builder(c)
                .setTitle("Site de torrents")
                .setItems(items, (d, which) -> {
                    if (which < SearchTarget.URLS.length) {
                        saveSite(SearchTarget.URLS[which]);
                        Toast.makeText(c, "Site : " + SearchTarget.NAMES[which], Toast.LENGTH_SHORT).show();
                        if (webView != null) webView.loadUrl(SearchTarget.URLS[which]);
                    } else {
                        final EditText in = new EditText(c);
                        in.setHint("ex : monsite.org");
                        new androidx.appcompat.app.AlertDialog.Builder(c)
                                .setTitle("Adresse du site")
                                .setView(in)
                                .setPositiveButton("Ouvrir", (d2, w2) -> {
                                    String a = in.getText() == null ? "" : in.getText().toString().trim();
                                    if (a.isEmpty()) return;
                                    String u = SearchTarget.normalize(a);
                                    saveSite(u);
                                    if (webView != null) webView.loadUrl(u);
                                })
                                .setNegativeButton("Annuler", null)
                                .show();
                    }
                })
                .show();
    }

    private void launchSearch() {
        String title = searchInput.getText() == null ? "" : searchInput.getText().toString().trim();
        final String url;
        try {
            url = SearchTarget.urlFor(title, currentSite());
        } catch (IllegalArgumentException e) {
            searchInput.setError(e.getMessage());
            searchInput.requestFocus();
            return;
        }
        searchInput.setError(null);
        lastTorrentUrl = null;
        tvSearchedTitle.setText("Recherche : " + title);
        webView.loadUrl(url);
    }

    private void triggerDownloadAndImport() {
        if (lastTorrentUrl != null) {
            downloadAndImportTorrent(lastTorrentUrl, webView != null ? webView.getSettings().getUserAgentString() : null);
            return;
        }
        if (webView == null) return;
        String js = "(function(){"
                + "var links=document.querySelectorAll('a[href]');"
                + "for(var i=0;i<links.length;i++){"
                + "var h=links[i].href||'';"
                + "var l=h.toLowerCase();"
                + "if(l.indexOf('.torrent')>=0||l.indexOf('/get_torrent/')>=0||l.indexOf('magnet:')==0){"
                + "TorrentSniffer.onTorrentFound(h,true);return;}"
                + "}"
                + "TorrentSniffer.onNoneFound();"
                + "})()";
        webView.evaluateJavascript(js, null);
    }

    private void scanForTorrentLink() {
        if (webView == null) return;
        String js = "(function(){"
                + "var links=document.querySelectorAll('a[href]');"
                + "for(var i=0;i<links.length;i++){"
                + "var h=links[i].href||'';"
                + "var l=h.toLowerCase();"
                + "if(l.indexOf('.torrent')>=0||l.indexOf('/get_torrent/')>=0||l.indexOf('magnet:')==0){"
                + "TorrentSniffer.onTorrentFound(h,false);return;}"
                + "}"
                + "})()";
        webView.evaluateJavascript(js, null);
    }

    private static boolean isTorrentUrl(String url, String contentDisposition, String mimetype) {
        if (mimetype != null && mimetype.toLowerCase(Locale.ROOT).contains("bittorrent")) return true;
        if (contentDisposition != null && contentDisposition.toLowerCase(Locale.ROOT).contains(".torrent")) return true;
        if (url != null) {
            String l = url.toLowerCase(Locale.ROOT);
            int q = l.indexOf("?");
            String path = q >= 0 ? l.substring(0, q) : l;
            if (path.endsWith(".torrent") || l.contains("/get_torrent/")) return true;
        }
        return false;
    }

    private void downloadAndImportTorrent(final String url, final String userAgent) {
        final Activity a = getActivity();
        if (a == null) return;
        if (SocialDownloader.isMagnet(url) && a instanceof MainActivity) {
            ((MainActivity) a).importFromLink(url);
            return;
        }
        if (!Storage.hasAccess(a)) {
            Toast.makeText(a, "Autorisez d'abord l'accès aux fichiers", Toast.LENGTH_LONG).show();
            Storage.request(a);
            return;
        }
        Toast.makeText(a, "Téléchargement et import du torrent...", Toast.LENGTH_SHORT).show();
        final Context app = a.getApplicationContext();
        final String cookies = CookieManager.getInstance().getCookie(url);
        new Thread(() -> {
            File dir = new File(app.getFilesDir(), "torrents");
            dir.mkdirs();
            File f = new File(dir, System.currentTimeMillis() + ".torrent");
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                if (userAgent != null && !userAgent.isEmpty()) conn.setRequestProperty("User-Agent", userAgent);
                if (cookies != null && !cookies.isEmpty()) conn.setRequestProperty("Cookie", cookies);
                conn.setRequestProperty("Referer", new URL(url).getProtocol() + "://" + new URL(url).getHost() + "/");
                try (InputStream is = conn.getInputStream();
                     OutputStream os = new FileOutputStream(f)) {
                    byte[] buf = new byte[8192];
                    int n;
                    while ((n = is.read(buf)) > 0) os.write(buf, 0, n);
                } finally {
                    conn.disconnect();
                }
                TorrentManager.Job j = TorrentManager.get(app).importTorrentFile(f);
                String where = TorrentManager.KIND_SERIE.equals(j.kind) ? "Series" : "Films";
                handler.post(() -> {
                    Activity act = getActivity();
                    if (act == null || act.isFinishing()) return;
                    Toast.makeText(act, "Torrent lancé dans " + Storage.FOLDER + "/" + where, Toast.LENGTH_LONG).show();
                    if (act instanceof MainActivity) ((MainActivity) act).selectTab(3);
                });
            } catch (Exception e) {
                if (f.exists()) f.delete();
                handler.post(() -> {
                    Activity act = getActivity();
                    if (act != null && !act.isFinishing()) {
                        Toast.makeText(act, "Erreur torrent : " + e.getMessage(), Toast.LENGTH_LONG).show();
                    }
                });
            }
        }).start();
    }

    private class TorrentSniffer {
        @JavascriptInterface
        public void onTorrentFound(final String url, final boolean startNow) {
            handler.post(() -> {
                if (url == null || url.isEmpty()) return;
                lastTorrentUrl = url;
                if (startNow) {
                    downloadAndImportTorrent(url, webView != null ? webView.getSettings().getUserAgentString() : null);
                }
            });
        }

        @JavascriptInterface
        public void onNoneFound() {
            handler.post(() -> {
                Activity act = getActivity();
                if (act != null && !act.isFinishing()) {
                    Toast.makeText(act, "Ouvrez d'abord la fiche du film ou de la série sur le site", Toast.LENGTH_LONG).show();
                }
            });
        }
    }
}
