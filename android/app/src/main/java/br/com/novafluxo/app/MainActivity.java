package br.com.novafluxo.app;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.AlertDialog;
import android.os.Build;
import android.provider.Settings;
import android.view.Gravity;
import android.webkit.JavascriptInterface;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.FileProvider;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Bundle;
import android.webkit.PermissionRequest;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;

import androidx.webkit.WebViewAssetLoader;

/** Nova Fluxo: abre o app (pasta assets) num WebView em tela cheia. */
public class MainActivity extends Activity {

    private static final String HOST = "appassets.androidplatform.net";
    private static final String HOME = "https://" + HOST + "/assets/index.html";
    private static final int REQ_CAMERA = 1;
    private static final int REQ_FILE = 2;
    private static final int REQ_NOTIF = 3;
    private static final String CHANNEL = "alertas";

    private WebView web;
    private ValueCallback<Uri[]> fileCallback;
    private PermissionRequest pendingPermission;

    /* ---------- atualização automática ---------- */
    private static final String RELEASES_API =
            "https://api.github.com/repos/TwoFive00/novafluxo-app/releases/latest";
    private String pendingApkUrl;
    private boolean waitingInstallPermission;
    private boolean downloading;
    /** Verifica de novo ao voltar para o app se a última verificação tiver mais de 5 minutos. */
    private static final long RECHECK_MS = 5 * 60 * 1000;
    private long lastUpdateCheck = 0;
    private AlertDialog updateDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        web = new WebView(this);
        setContentView(web);

        final WebViewAssetLoader loader = new WebViewAssetLoader.Builder()
                .addPathHandler("/assets/", new WebViewAssetLoader.AssetsPathHandler(this))
                .build();

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setDatabaseEnabled(true);
        s.setMediaPlaybackRequiresUserGesture(false);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(true);
        s.setUserAgentString(s.getUserAgentString() + " NovaFluxoApp");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView view, WebResourceRequest request) {
                return loader.shouldInterceptRequest(request.getUrl());
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                if (HOST.equals(uri.getHost())) return false;
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (Exception ignored) { }
                return true;
            }
        });

        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onPermissionRequest(final PermissionRequest request) {
                runOnUiThread(() -> {
                    if (checkSelfPermission(Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                        request.grant(request.getResources());
                    } else {
                        pendingPermission = request;
                        requestPermissions(new String[]{Manifest.permission.CAMERA}, REQ_CAMERA);
                    }
                });
            }

            @Override
            public boolean onShowFileChooser(WebView view, ValueCallback<Uri[]> callback, FileChooserParams params) {
                if (fileCallback != null) fileCallback.onReceiveValue(null);
                fileCallback = callback;
                try {
                    startActivityForResult(params.createIntent(), REQ_FILE);
                } catch (Exception e) {
                    fileCallback = null;
                    return false;
                }
                return true;
            }
        });

        web.addJavascriptInterface(new Bridge(), "NovaApp");

        if (savedInstanceState != null) {
            web.restoreState(savedInstanceState);
        } else {
            web.loadUrl(HOME);
        }
    }

    /** Funções que a página do app pode chamar (Configurações → Atualizações). */
    private class Bridge {
        @JavascriptInterface
        public String version() {
            return BuildConfig.VERSION_NAME;
        }

        @JavascriptInterface
        public void checkUpdate() {
            runOnUiThread(() -> MainActivity.this.checkUpdate(true));
        }

        /** "granted", "default" (ainda não perguntou) ou "denied". */
        @JavascriptInterface
        public String notifStatus() {
            return MainActivity.this.notifStatus();
        }

        @JavascriptInterface
        public void requestNotif() {
            runOnUiThread(() -> MainActivity.this.requestNotif());
        }

        @JavascriptInterface
        public void openNotifSettings() {
            runOnUiThread(() -> MainActivity.this.openNotifSettings());
        }

        @JavascriptInterface
        public void showNotif(String title, String body) {
            runOnUiThread(() -> showNotification(title, body));
        }
    }

    /* ---------- notificações ---------- */
    private String notifStatus() {
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) {
                return NotificationManagerCompat.from(this).areNotificationsEnabled() ? "granted" : "denied";
            }
            boolean asked = getPreferences(MODE_PRIVATE).getBoolean("notifAsked", false);
            return asked && !shouldShowRequestPermissionRationale(Manifest.permission.POST_NOTIFICATIONS) ? "denied" : "default";
        }
        return NotificationManagerCompat.from(this).areNotificationsEnabled() ? "granted" : "denied";
    }

    private void requestNotif() {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            getPreferences(MODE_PRIVATE).edit().putBoolean("notifAsked", true).apply();
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIF);
        } else {
            notifCallback(notifStatus());
        }
    }

    private void notifCallback(String status) {
        if (web != null) web.evaluateJavascript("window.onNotifPerm&&window.onNotifPerm('" + status + "')", null);
    }

    private void openNotifSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
            i.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            startActivity(i);
        } catch (Exception e) {
            startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:" + getPackageName())));
        }
    }

    @SuppressLint("MissingPermission")
    private void showNotification(String title, String body) {
        if (Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return;
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (Build.VERSION.SDK_INT >= 26 && nm.getNotificationChannel(CHANNEL) == null) {
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Alertas de estoque e entregas", NotificationManager.IMPORTANCE_DEFAULT);
            ch.setDescription("Itens críticos e entregas atrasadas");
            nm.createNotificationChannel(ch);
        }
        Intent open = new Intent(this, MainActivity.class);
        open.addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        NotificationCompat.Builder b = new NotificationCompat.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.ic_stat_nf)
                .setColor(0xFF2F7BFF)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(body))
                .setContentIntent(pi)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_DEFAULT);
        try {
            NotificationManagerCompat.from(this).notify(1001, b.build());
        } catch (SecurityException ignored) { }
    }

    private void toast(String msg) {
        Toast.makeText(this, msg, Toast.LENGTH_LONG).show();
    }

    private static String readAll(InputStream in) throws Exception {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        in.close();
        return out.toString("UTF-8");
    }

    /** Consulta a última versão publicada no GitHub e avisa se for mais nova. */
    private void checkUpdate(final boolean manual) {
        lastUpdateCheck = System.currentTimeMillis();
        if (manual) toast("Verificando atualizações…");
        new Thread(() -> {
            try {
                HttpURLConnection c = (HttpURLConnection) new URL(RELEASES_API).openConnection();
                c.setRequestProperty("Accept", "application/vnd.github+json");
                c.setRequestProperty("User-Agent", "NovaFluxoApp");
                c.setConnectTimeout(10000);
                c.setReadTimeout(10000);
                if (c.getResponseCode() != 200) throw new Exception("HTTP " + c.getResponseCode());
                JSONObject release = new JSONObject(readAll(c.getInputStream()));
                String tag = release.optString("tag_name", "");
                final int latest = Integer.parseInt(tag.substring(tag.lastIndexOf('.') + 1).trim());
                final String notes = release.optString("body", "").trim();
                String url = null;
                JSONArray assets = release.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject a = assets.getJSONObject(i);
                        if (a.optString("name").endsWith(".apk")) {
                            url = a.optString("browser_download_url");
                            break;
                        }
                    }
                }
                final String apkUrl = url;
                runOnUiThread(() -> {
                    if (isFinishing()) return;
                    if (latest > BuildConfig.VERSION_CODE && apkUrl != null) {
                        if (updateDialog != null && updateDialog.isShowing()) return;
                        showUpdateDialog(latest, notes, apkUrl);
                    } else if (manual) {
                        toast("Você já está na versão mais recente (" + BuildConfig.VERSION_NAME + ").");
                    }
                });
            } catch (Exception e) {
                if (manual) runOnUiThread(() -> toast("Não foi possível verificar agora. Confira a internet."));
            }
        }).start();
    }

    private void showUpdateDialog(int latest, String notes, String apkUrl) {
        String msg = "A versão 1." + latest + " do Nova Fluxo está disponível."
                + "\nVocê está na versão " + BuildConfig.VERSION_NAME + "."
                + (notes.isEmpty() ? "" : "\n\nNovidades:\n" + notes);
        updateDialog = new AlertDialog.Builder(this)
                .setTitle("Atualização disponível")
                .setMessage(msg)
                .setPositiveButton("Atualizar agora", (d, w) -> startUpdate(apkUrl))
                .setNegativeButton("Depois", null)
                .show();
    }

    private void startUpdate(String apkUrl) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !getPackageManager().canRequestPackageInstalls()) {
            pendingApkUrl = apkUrl;
            waitingInstallPermission = true;
            toast("Ative \"Permitir desta fonte\" para o Nova Fluxo e volte ao app.");
            startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())));
            return;
        }
        download(apkUrl);
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Toda vez que o app é aberto ou volta para a tela, confere se há versão nova
        // (no máximo uma consulta a cada 5 minutos, para não repetir o aviso sem parar).
        if (!waitingInstallPermission && !downloading
                && System.currentTimeMillis() - lastUpdateCheck > RECHECK_MS) {
            lastUpdateCheck = System.currentTimeMillis();
            web.postDelayed(() -> { if (!isFinishing()) checkUpdate(false); }, 1500);
        }
        if (waitingInstallPermission) {
            waitingInstallPermission = false;
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || getPackageManager().canRequestPackageInstalls()) {
                download(pendingApkUrl);
            } else {
                toast("Sem essa permissão o app não consegue se atualizar.");
            }
        }
    }

    /** Baixa o APK novo mostrando o progresso e abre o instalador do Android. */
    private void download(final String apkUrl) {
        if (downloading || apkUrl == null) return;
        downloading = true;
        final ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(100);
        final TextView label = new TextView(this);
        label.setText("Baixando atualização…");
        label.setGravity(Gravity.CENTER_HORIZONTAL);
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = (int) (24 * getResources().getDisplayMetrics().density);
        box.setPadding(pad, pad, pad, pad / 2);
        box.addView(bar);
        box.addView(label);
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Atualizando o Nova Fluxo")
                .setView(box)
                .setCancelable(false)
                .show();
        new Thread(() -> {
            try {
                File dir = new File(getCacheDir(), "updates");
                dir.mkdirs();
                File apk = new File(dir, "NovaFluxo.apk");
                URL url = new URL(apkUrl);
                HttpURLConnection c = null;
                for (int hop = 0; hop < 5; hop++) {
                    c = (HttpURLConnection) url.openConnection();
                    c.setInstanceFollowRedirects(false);
                    c.setRequestProperty("User-Agent", "NovaFluxoApp");
                    c.setConnectTimeout(15000);
                    c.setReadTimeout(30000);
                    int code = c.getResponseCode();
                    if (code >= 300 && code < 400) {
                        url = new URL(url, c.getHeaderField("Location"));
                        c.disconnect();
                        continue;
                    }
                    if (code != 200) throw new Exception("HTTP " + code);
                    break;
                }
                final long total = c.getContentLengthLong();
                try (InputStream in = c.getInputStream(); OutputStream out = new FileOutputStream(apk)) {
                    byte[] buf = new byte[16384];
                    long done = 0;
                    int n, last = -1;
                    while ((n = in.read(buf)) > 0) {
                        out.write(buf, 0, n);
                        done += n;
                        if (total > 0) {
                            final int pct = (int) (done * 100 / total);
                            if (pct != last) {
                                last = pct;
                                runOnUiThread(() -> {
                                    bar.setProgress(pct);
                                    label.setText("Baixando atualização… " + pct + "%");
                                });
                            }
                        }
                    }
                }
                runOnUiThread(() -> {
                    dialog.dismiss();
                    downloading = false;
                    install(apk);
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    dialog.dismiss();
                    downloading = false;
                    toast("Falha ao baixar a atualização. Tente de novo com internet.");
                });
            }
        }).start();
    }

    private void install(File apk) {
        Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".files", apk);
        Intent i = new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri, "application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(i);
        } catch (Exception e) {
            toast("Não foi possível abrir o instalador.");
        }
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (requestCode == REQ_CAMERA && pendingPermission != null) {
            if (results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED) {
                pendingPermission.grant(pendingPermission.getResources());
            } else {
                pendingPermission.deny();
            }
            pendingPermission = null;
        }
        if (requestCode == REQ_NOTIF) {
            notifCallback(results.length > 0 && results[0] == PackageManager.PERMISSION_GRANTED ? "granted" : "denied");
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        if (requestCode == REQ_FILE && fileCallback != null) {
            fileCallback.onReceiveValue(WebChromeClient.FileChooserParams.parseResult(resultCode, data));
            fileCallback = null;
            return;
        }
        super.onActivityResult(requestCode, resultCode, data);
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        web.saveState(outState);
    }

    /** Voltar: fecha janelas abertas no app; se não houver nenhuma, sai. */
    @Override
    @SuppressWarnings("deprecation")
    public void onBackPressed() {
        String js = "(function(){var m=document.getElementById('modal');"
                + "if(m&&!m.hidden){document.dispatchEvent(new KeyboardEvent('keydown',{key:'Escape'}));return 1}"
                + "var a=document.getElementById('ai');"
                + "if(a&&!a.hidden){document.getElementById('aix').click();return 1}return 0})()";
        web.evaluateJavascript(js, value -> {
            if (!"1".equals(value)) finish();
        });
    }

    @Override
    protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
