package com.example.videograbber;

import android.app.Activity;
import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.webkit.CookieManager;
import android.webkit.JavascriptInterface;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Toast;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

public class BrowserFragment extends Fragment {

    private WebView webView;
    private ProgressBar progressBar;
    private EditText urlInput;
    private Button downloadBtn;
    private final Set<String> detected = new HashSet<>();
    private String lastDetected;
    private String pendingUrl;
    private final Handler handler = new Handler(Looper.getMainLooper());

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container,
                             @Nullable Bundle savedInstanceState) {
        View v = inflater.inflate(R.layout.fragment_browser, container, false);

        urlInput = v.findViewById(R.id.urlInput);
        Button goBtn = v.findViewById(R.id.btnGo);
        downloadBtn = v.findViewById(R.id.btnDownload);
        progressBar = v.findViewById(R.id.progressBar);
        webView = v.findViewById(R.id.webView);

        WebSettings s = webView.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setLoadWithOverviewMode(true);
        s.setUseWideViewPort(true);
        s.setBuiltInZoomControls(true);
        s.setDisplayZoomControls(false);

        webView.addJavascriptInterface(new VideoSniffer(), "VideoSniffer");

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                String u = request.getUrl().toString();
                if (SocialDownloader.isMagnet(u)) {
                    if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).importFromLink(u);
                    return true;
                }
                if (isTorrentDownload(u, null, null)) {
                    downloadAndStartTorrent(u, view.getSettings().getUserAgentString());
                    return true;
                }
                if (isVideoUrl(u)) offerDownload(u);
                return false;
            }

            @Nullable
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                String u = request.getUrl().toString();
                if (isVideoUrl(u)) {
                    handler.post(() -> offerDownload(u));
                }
                return super.shouldInterceptRequest(view, request);
            }

            @Override
            public void onPageStarted(WebView view, String url, android.graphics.Bitmap favicon) {
                if (url != null) urlInput.setText(url);
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                injectSniffer();
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progressBar.setProgress(newProgress);
                progressBar.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
                if (newProgress >= 100) injectSniffer();
            }
        });

        goBtn.setOnClickListener(v1 -> loadUrl());
        downloadBtn.setOnClickListener(v1 -> {
            String currentUrl = webView != null ? webView.getUrl() : null;
            if (SocialDownloader.isSupportedUrl(currentUrl)) {
                if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).downloadSocial(currentUrl);
            } else if (lastDetected != null) {
                startDownload(lastDetected);
            } else if (currentUrl != null && (currentUrl.startsWith("http://") || currentUrl.startsWith("https://"))
                    && !currentUrl.contains("google.com/")) {
                // n'importe quelle autre page : yt-dlp (plus de 1000 sites), en 360p
                if (getActivity() instanceof MainActivity) ((MainActivity) getActivity()).downloadSocial(currentUrl);
            } else {
                Toast.makeText(getContext(), "Aucune video detectee pour le moment", Toast.LENGTH_SHORT).show();
            }
        });
        urlInput.setOnEditorActionListener((textView, actionId, keyEvent) -> {
            loadUrl();
            return true;
        });

        webView.setDownloadListener((url, userAgent, contentDisposition, mimetype, contentLength) -> {
            if (isTorrentDownload(url, contentDisposition, mimetype)) {
                downloadAndStartTorrent(url, userAgent);
            } else if (isVideoUrl(url) || isVideoFile(mimetype, contentDisposition)) {
                startDownload(url, userAgent, contentDisposition);
            }
        });

        webView.loadUrl(pendingUrl != null ? pendingUrl : "https://www.google.com");
        pendingUrl = null;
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

    public void openUrl(String url) {
        if (url == null || url.trim().isEmpty()) return;
        if (webView != null) {
            urlInput.setText(url);
            webView.loadUrl(url);
        } else {
            pendingUrl = url;
        }
    }

    private static boolean isTorrentDownload(String url, String contentDisposition, String mimetype) {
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

    private void downloadAndStartTorrent(final String url, final String userAgent) {
        final Activity a = getActivity();
        if (a == null) return;
        if (!Storage.hasAccess(a)) {
            Toast.makeText(a, "Autorisez d'abord l'accès aux fichiers", Toast.LENGTH_LONG).show();
            Storage.request(a);
            return;
        }
        Toast.makeText(a, "Téléchargement du torrent...", Toast.LENGTH_SHORT).show();
        final Context app = a.getApplicationContext();
        final String cookies = CookieManager.getInstance().getCookie(url);
        new Thread(() -> {
            java.io.File dir = new java.io.File(app.getFilesDir(), "torrents");
            dir.mkdirs();
            java.io.File f = new java.io.File(dir, System.currentTimeMillis() + ".torrent");
            try {
                java.net.HttpURLConnection conn = (java.net.HttpURLConnection) new java.net.URL(url).openConnection();
                conn.setInstanceFollowRedirects(true);
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(30000);
                if (userAgent != null && !userAgent.isEmpty()) conn.setRequestProperty("User-Agent", userAgent);
                if (cookies != null && !cookies.isEmpty()) conn.setRequestProperty("Cookie", cookies);
                try (java.io.InputStream is = conn.getInputStream();
                     java.io.OutputStream os = new java.io.FileOutputStream(f)) {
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

    private void loadUrl() {
        String u = urlInput.getText().toString().trim();
        if (u.isEmpty()) return;
        if (!u.startsWith("http://") && !u.startsWith("https://")) u = "https://" + u;
        webView.loadUrl(u);
    }

    /** Retourne true si le WebView a consomme le retour arriere. */
    public boolean goBack() {
        if (webView != null && webView.canGoBack()) {
            webView.goBack();
            return true;
        }
        return false;
    }

    static boolean isVideoUrl(String u) {
        if (u == null) return false;
        String l = u.toLowerCase(Locale.ROOT);
        if (!l.startsWith("http")) return false;
        if (l.contains("mime=video")) return true;
        String[] exts = {".mp4", ".webm", ".mkv", ".mov", ".avi", ".3gp", ".m3u8"};
        for (String e : exts) {
            int idx = l.indexOf(e);
            if (idx >= 0) {
                String after = l.substring(idx + e.length());
                if (after.isEmpty() || after.startsWith("?") || after.startsWith("&")) return true;
            }
        }
        return false;
    }

    private void offerDownload(final String url) {
        Activity a = getActivity();
        if (a == null || a.isFinishing()) return;
        if (!detected.add(url)) return; // deja proposee
        lastDetected = url;
        new AlertDialog.Builder(a)
                .setTitle("Video detectee")
                .setMessage("Telecharger cette video ?\n\n" + truncate(url, 120))
                .setPositiveButton("Telecharger", (d, w) -> startDownload(url))
                .setNegativeButton("Ignorer", null)
                .show();
    }

    private static String truncate(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max) + "...";
    }

    /** Fichier video renvoye par une page de telechargement (savefrom...) sans extension dans l'URL. */
    private static boolean isVideoFile(String mimetype, String contentDisposition) {
        if (mimetype != null && mimetype.toLowerCase(Locale.ROOT).startsWith("video/")) return true;
        if (contentDisposition != null) {
            String d = contentDisposition.toLowerCase(Locale.ROOT);
            for (String e : new String[]{".mp4", ".webm", ".mkv", ".mov", ".3gp"}) {
                if (d.contains(e)) return true;
            }
        }
        return false;
    }

    private void startDownload(String url) {
        startDownload(url, null, null);
    }

    private void startDownload(String url, String userAgent, String contentDisposition) {
        Context c = getContext();
        if (c == null) return;
        if (isHls(url)) {
            HlsDownloader.start(c, url);
            Toast.makeText(c, "Telechargement du flux HLS lance (onglet Telechargements)", Toast.LENGTH_SHORT).show();
            return;
        }
        DownloadManager dm = (DownloadManager) c.getSystemService(Context.DOWNLOAD_SERVICE);
        String name = "video_" + System.currentTimeMillis() + ext(url);
        if (contentDisposition != null && contentDisposition.toLowerCase(Locale.ROOT).contains("filename")) {
            String g = android.webkit.URLUtil.guessFileName(url, contentDisposition, "video/mp4");
            if (g != null && !g.isEmpty()) name = System.currentTimeMillis() + "_" + g.replaceAll("[\\\\/:*?\"<>|]", "_");
        }
        DownloadManager.Request req = new DownloadManager.Request(Uri.parse(url));
        if (userAgent != null && !userAgent.isEmpty()) req.addRequestHeader("User-Agent", userAgent);
        String ck = CookieManager.getInstance().getCookie(url);
        if (ck != null && !ck.isEmpty()) req.addRequestHeader("Cookie", ck);
        req.setTitle(name);
        req.setDescription("Telechargement VideoGrabber");
        req.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
        req.setAllowedOverMetered(true);
        req.setAllowedOverRoaming(true);
        if (!Storage.hasAccess(c)) {
            Toast.makeText(c, "Autorisez d'abord l'accès aux fichiers", Toast.LENGTH_LONG).show();
            if (getActivity() != null) Storage.request(getActivity());
            return;
        }
        req.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS, Storage.FOLDER + "/" + name);
        try {
            dm.enqueue(req);
            Toast.makeText(c, "Telechargement lance", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            Toast.makeText(c, "Erreur : " + e.getMessage(), Toast.LENGTH_LONG).show();
        }
    }

    static boolean isHls(String url) {
        String l = url.toLowerCase(Locale.ROOT);
        int i = l.indexOf(".m3u8");
        if (i < 0) return false;
        String after = l.substring(i + 5);
        return after.isEmpty() || after.startsWith("?") || after.startsWith("&");
    }

    private static String ext(String url) {
        String l = url.toLowerCase(Locale.ROOT);
        String[] e = {".mp4", ".webm", ".mkv", ".mov", ".avi", ".3gp", ".m3u8"};
        for (String x : e) {
            int i = l.indexOf(x);
            if (i >= 0) {
                String after = l.substring(i + x.length());
                if (after.isEmpty() || after.startsWith("?") || after.startsWith("&")) return x;
            }
        }
        return ".mp4";
    }

    /** Injecte un script JS qui signale les balises <video> a l'application. */
    private void injectSniffer() {
        if (webView == null) return;
        String js = "javascript:(function(){"
                + "function sniff(){var vs=document.querySelectorAll('video');"
                + "for(var i=0;i<vs.length;i++){var v=vs[i];if(v._sg)continue;v._sg=1;"
                + "var emit=function(){try{VideoSniffer.onVideo(v.currentSrc||v.src||'');}catch(e){}};"
                + "['loadedmetadata','play','progress'].forEach(function(e){v.addEventListener(e,emit);});"
                + "var ss=v.querySelectorAll('source');"
                + "for(var j=0;j<ss.length;j++){try{VideoSniffer.onVideo(ss[j].src||'');}catch(e){}}}"
                + "}sniff();"
                + "if(!window._sgObs){try{window._sgObs=new MutationObserver(sniff);"
                + "window._sgObs.observe(document.body,{childList:true,subtree:true});}catch(e){}}"
                + "})()";
        webView.evaluateJavascript(js, null);
    }

    private class VideoSniffer {
        @JavascriptInterface
        public void onVideo(final String url) {
            handler.post(() -> {
                if (url == null || url.isEmpty()) return;
                if (url.startsWith("blob:") || url.startsWith("data:")) return;
                if (isVideoUrl(url)) offerDownload(url);
            });
        }
    }
}
