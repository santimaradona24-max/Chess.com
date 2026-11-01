package ar.injectorlab;

import android.app.Activity;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.os.Bundle;
import android.webkit.JavascriptInterface;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.URI;
import java.net.URL;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public final class MainActivity extends Activity {
    private WebView page;
    private final LiveRoomServer liveRoom = new LiveRoomServer();
    private volatile String pendingReport;
    private static final int SAVE_REPORT = 10;

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        page = new WebView(this);
        page.setBackgroundColor(0xff091019);
        WebSettings settings = page.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(false);
        settings.setAllowFileAccessFromFileURLs(false);
        settings.setAllowUniversalAccessFromFileURLs(false);
        page.setWebViewClient(new WebViewClient() {
            @Override public boolean shouldOverrideUrlLoading(WebView webView, String url) {
                return !url.startsWith("file:///android_asset/");
            }
            @Override public boolean shouldOverrideUrlLoading(WebView webView, android.webkit.WebResourceRequest request) {
                return !request.getUrl().toString().startsWith("file:///android_asset/");
            }
        });
        page.addJavascriptInterface(new Bridge(), "Lab");
        setContentView(page);
        page.loadUrl("file:///android_asset/index.html");
    }

    @Override protected void onDestroy() {
        liveRoom.stop();
        if (page != null) { page.removeJavascriptInterface("Lab"); page.destroy(); }
        super.onDestroy();
    }

    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode == SAVE_REPORT && resultCode == RESULT_OK && data != null && data.getData() != null && pendingReport != null) {
            try (OutputStream out = getContentResolver().openOutputStream(data.getData())) {
                if (out != null) out.write(pendingReport.getBytes(StandardCharsets.UTF_8));
            } catch (Exception ignored) { }
        }
        pendingReport = null;
    }

    private static JSONObject error(String text) {
        JSONObject o = new JSONObject();
        try { o.put("error", text); } catch (Exception ignored) {}
        return o;
    }

    public final class Bridge {
        @JavascriptInterface public String liveStart() {
            try {
                String url = liveRoom.start();
                JSONObject o = new JSONObject();
                o.put("url", url);
                o.put("running", liveRoom.isActive());
                o.put("explanation", url.isEmpty() ? "Conectá el teléfono a una red Wi-Fi o compartí su zona Wi-Fi para mostrar el enlace a otros dispositivos." : "Otros teléfonos en la misma red pueden abrir este enlace.");
                return o.toString();
            } catch (Exception e) { return error("No se pudo iniciar la sala de demostración").toString(); }
        }

        @JavascriptInterface public String livePublish(String message, boolean showAd) {
            if (message == null || message.length() > 140 || !liveRoom.isActive()) return error("Iniciá la sala y escribí un mensaje de hasta 140 caracteres").toString();
            liveRoom.publish(message, showAd);
            return liveRoom.state().toString();
        }

        @JavascriptInterface public String liveStop() {
            liveRoom.stop();
            JSONObject o = new JSONObject();
            try { o.put("running", false); } catch (Exception ignored) { }
            return o.toString();
        }

        @JavascriptInterface public void copyText(String text) {
            if (text == null || !text.startsWith("http://") || text.length() > 128) return;
            runOnUiThread(() -> {
                ClipboardManager cm = (ClipboardManager)getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null) cm.setPrimaryClip(ClipData.newPlainText("INJECTOR LIVE", text));
            });
        }

        @JavascriptInterface public String sql(String mode, String search) {
            if (!validMode(mode) || search == null || search.length() > 150) return error("Entrada inválida").toString();
            SQLiteDatabase db = null;
            try {
                db = SQLiteDatabase.create(null);
                db.execSQL("CREATE TABLE catalogo (nombre TEXT, publico INTEGER)");
                db.execSQL("INSERT INTO catalogo VALUES ('Manzana',1),('Pera',1),('Banana',1),('REGISTRO_INTERNO_SOLO_LAB',0)");
                JSONArray values = new JSONArray();
                String query = "SELECT nombre FROM catalogo WHERE publico=1 AND nombre LIKE ";
                Cursor cursor;
                if ("seguro".equals(mode)) {
                    cursor = db.rawQuery(query + "?", new String[]{"%" + search + "%"});
                } else {
                    // Consulta vulnerable DELIBERADA y confinada a SQLite temporal local.
                    cursor = db.rawQuery(query + "'%" + search + "%'", null);
                }
                try (Cursor c = cursor) {
                    while (c.moveToNext()) values.put(c.getString(0));
                }
                JSONObject result = new JSONObject();
                result.put("records", values);
                result.put("queries_executed", 1);
                return result.toString();
            } catch (Exception e) { return error("Falló la consulta de prueba: " + e.getClass().getSimpleName()).toString(); }
            finally { if (db != null) db.close(); }
        }

        @JavascriptInterface public String document(String mode, int id) {
            if (!validMode(mode) || (id != 1 && id != 2)) return error("Documento inválido").toString();
            try {
                int viewer = 1, owner = id;
                boolean allowed = "vulnerable".equals(mode) || owner == viewer;
                JSONObject result = new JSONObject();
                result.put("allow", allowed);
                result.put("viewer", viewer);
                result.put("owner", owner);
                result.put("document", allowed ? "Documento privado de prueba del usuario " + owner : JSONObject.NULL);
                return result.toString();
            } catch (Exception e) { return error("Error en el laboratorio").toString(); }
        }

        @JavascriptInterface public String headers(String address) {
            HttpURLConnection connection = null;
            try {
                if (address == null || address.length() > 2048) return error("URL inválida").toString();
                URI uri = new URI(address.trim());
                if (uri.getUserInfo() != null || uri.getPort() != -1 || uri.getHost() == null || uri.getRawFragment() != null) return error("Usá una URL pública sin credenciales, puerto ni fragmento").toString();
                String scheme = uri.getScheme();
                if (scheme == null || !(scheme.equalsIgnoreCase("https") || scheme.equalsIgnoreCase("http"))) return error("Solo se admiten URLs HTTPS o HTTP").toString();
                if (scheme.equalsIgnoreCase("http")) {
                    JSONObject o = new JSONObject(); o.put("url", address); o.put("tls", false); o.put("status", 0);
                    JSONArray checks = new JSONArray(); JSONObject c = new JSONObject(); c.put("label", "Transporte HTTPS"); c.put("ok", false); c.put("detail", "El enlace utiliza HTTP sin cifrado; no se envió ninguna solicitud."); checks.put(c); o.put("checks",checks);
                    return o.toString();
                }
                // No examinar redes internas ni loopback. No seguir redirecciones.
                for (InetAddress ip : InetAddress.getAllByName(uri.getHost())) {
                    byte[] bytes = ip.getAddress();
                    if (ip.isAnyLocalAddress() || ip.isLoopbackAddress() || ip.isLinkLocalAddress() || ip.isSiteLocalAddress() || ip.isMulticastAddress() ||
                        (bytes.length == 16 && ((bytes[0] & 0xfe) == 0xfc)) ||
                        (bytes.length == 4 && ((bytes[0] & 0xff) == 0 || (bytes[0] & 0xff) == 100 && ((bytes[1] & 0xc0) == 64)))) {
                        return error("No se analizan direcciones internas, locales o reservadas").toString();
                    }
                }
                connection = (HttpURLConnection) new URL(address).openConnection();
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(6000);
                connection.setReadTimeout(6000);
                connection.setInstanceFollowRedirects(false);
                connection.setRequestProperty("User-Agent", "InjectorAudit/2.0 (passive configuration check)");
                int status = connection.getResponseCode();
                JSONObject result = new JSONObject();
                result.put("url", address); result.put("tls", true); result.put("status", status);
                JSONArray checks = new JSONArray();
                addHeaderCheck(checks, "Content-Security-Policy", connection.getHeaderField("Content-Security-Policy") != null, "Mitiga determinadas formas de XSS y carga de recursos no deseados.");
                addHeaderCheck(checks, "Strict-Transport-Security", connection.getHeaderField("Strict-Transport-Security") != null, "Ayuda a exigir conexiones HTTPS posteriores.");
                addHeaderCheck(checks, "X-Content-Type-Options", "nosniff".equalsIgnoreCase(connection.getHeaderField("X-Content-Type-Options")), "Evita la interpretación ambigua de tipos MIME.");
                addHeaderCheck(checks, "Referrer-Policy", connection.getHeaderField("Referrer-Policy") != null, "Controla información incluida en cabeceras Referer.");
                String csp = connection.getHeaderField("Content-Security-Policy");
                boolean framed = connection.getHeaderField("X-Frame-Options") != null || (csp != null && csp.toLowerCase(Locale.ROOT).contains("frame-ancestors"));
                addHeaderCheck(checks, "Protección contra framing", framed, "Puede mitigar ciertas situaciones de clickjacking.");
                result.put("checks", checks);
                JSONObject evidence = new JSONObject();
                evidence.put("server", String.valueOf(connection.getHeaderField("Server")));
                evidence.put("content_type", String.valueOf(connection.getHeaderField("Content-Type")));
                evidence.put("location", String.valueOf(connection.getHeaderField("Location")));
                evidence.put("csp", String.valueOf(connection.getHeaderField("Content-Security-Policy")));
                evidence.put("hsts", String.valueOf(connection.getHeaderField("Strict-Transport-Security")));
                evidence.put("x_frame_options", String.valueOf(connection.getHeaderField("X-Frame-Options")));
                result.put("evidence", evidence);
                result.put("checked_at", new java.text.SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ssXXX", Locale.ROOT).format(new java.util.Date()));
                result.put("scope", "Comprobación pública de configuración HTTP, sin explotación. Ausencias no equivalen a vulnerabilidades confirmadas.");
                return result.toString();
            } catch (Exception e) { return error("No se pudo analizar la URL: " + e.getClass().getSimpleName()).toString(); }
            finally { if (connection != null) connection.disconnect(); }
        }

        @JavascriptInterface public void exportReport(String data) {
            if (data == null || data.length() > 250000) return;
            pendingReport = data;
            runOnUiThread(() -> {
                Intent intent = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                intent.setType("application/json"); intent.addCategory(Intent.CATEGORY_OPENABLE);
                intent.putExtra(Intent.EXTRA_TITLE, "INJECTOR-informe.json");
                startActivityForResult(intent, SAVE_REPORT);
            });
        }
    }

    private static boolean validMode(String mode) {
        return "seguro".equals(mode) || "vulnerable".equals(mode);
    }
    private static void addHeaderCheck(JSONArray arr, String label, boolean okay, String detail) throws Exception {
        JSONObject o = new JSONObject(); o.put("label", label); o.put("ok", okay); o.put("detail", detail); arr.put(o);
    }
}
