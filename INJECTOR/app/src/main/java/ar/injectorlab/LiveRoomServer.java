package ar.injectorlab;

import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Enumeration;
import java.util.concurrent.atomic.AtomicInteger;

/** A small LAN-only demonstration webpage with a read-only public endpoint.
 *  Only the Android application's private JavaScript bridge can publish changes.
 */
public final class LiveRoomServer {
    private volatile ServerSocket server;
    private volatile boolean active;
    private volatile String message = "";
    private volatile boolean showAd;
    private final AtomicInteger revision = new AtomicInteger(0);
    private final AtomicInteger concurrent = new AtomicInteger(0);
    private volatile int port;

    public synchronized String start() {
        if (active) return getUrl();
        try {
            // Binding to a random port avoids conflicts with other services.
            server = new ServerSocket(0, 16, InetAddress.getByName("0.0.0.0"));
            port = server.getLocalPort();
            active = true;
            Thread accept = new Thread(this::serve, "injector-live-room");
            accept.setDaemon(true);
            accept.start();
            return getUrl();
        } catch (Exception e) {
            active = false;
            return "";
        }
    }

    public synchronized void stop() {
        active = false;
        try { if (server != null) server.close(); } catch (Exception ignored) { }
        server = null;
    }

    public boolean isActive() { return active; }

    public synchronized void publish(String newMessage, boolean withAd) {
        if (newMessage == null) newMessage = "";
        message = newMessage.length() > 140 ? newMessage.substring(0, 140) : newMessage;
        showAd = withAd;
        revision.incrementAndGet();
    }

    public JSONObject state() {
        JSONObject o = new JSONObject();
        try {
            o.put("revision", revision.get());
            o.put("message", message);
            o.put("ad", showAd);
            o.put("demo", true);
        } catch (Exception ignored) { }
        return o;
    }

    public String getUrl() {
        String ip = findLocalIp();
        if (!active || ip == null || ip.isEmpty()) return "";
        return "http://" + ip + ":" + port + "/";
    }

    public static String findLocalIp() {
        String fallback = null;
        try {
            Enumeration<NetworkInterface> list = NetworkInterface.getNetworkInterfaces();
            while (list.hasMoreElements()) {
                NetworkInterface ni = list.nextElement();
                if (!ni.isUp() || ni.isLoopback()) continue;
                String name = ni.getName().toLowerCase(java.util.Locale.ROOT);
                Enumeration<InetAddress> addresses = ni.getInetAddresses();
                while (addresses.hasMoreElements()) {
                    InetAddress ip = addresses.nextElement();
                    if (!(ip instanceof Inet4Address) || ip.isLoopbackAddress() || !ip.isSiteLocalAddress()) continue;
                    String value = ip.getHostAddress();
                    if (name.startsWith("wlan") || name.startsWith("ap") || name.startsWith("swlan")) return value;
                    if (fallback == null) fallback = value;
                }
            }
        } catch (Exception ignored) { }
        return fallback;
    }

    private void serve() {
        while (active) {
            try {
                final Socket socket = server.accept();
                if (concurrent.incrementAndGet() > 24) {
                    concurrent.decrementAndGet();
                    socket.close();
                    continue;
                }
                Thread worker = new Thread(() -> {
                    try { handle(socket); } finally { concurrent.decrementAndGet(); }
                }, "injector-viewer");
                worker.setDaemon(true);
                worker.start();
            } catch (Exception e) {
                if (active) continue;
                break;
            }
        }
    }

    private void handle(Socket socket) {
        try (Socket s = socket) {
            s.setSoTimeout(3000);
            BufferedReader input = new BufferedReader(new InputStreamReader(s.getInputStream(), StandardCharsets.UTF_8));
            String request = input.readLine();
            if (request == null || request.length() > 2048) return;
            String[] parts = request.split(" ", 3);
            if (parts.length < 2 || !parts[0].equals("GET")) {
                write(s, 405, "text/plain; charset=utf-8", "Metodo no permitido");
                return;
            }
            // Consume up to a capped number of headers. Never accept writes from LAN clients.
            for (int i = 0; i < 64; i++) {
                String line = input.readLine();
                if (line == null || line.isEmpty()) break;
                if (line.length() > 4096) return;
            }
            String path = parts[1].split("\\?", 2)[0];
            if ("/".equals(path)) write(s, 200, "text/html; charset=utf-8", viewer());
            else if ("/state.json".equals(path)) write(s, 200, "application/json; charset=utf-8", state().toString());
            else write(s, 404, "text/plain; charset=utf-8", "No encontrado");
        } catch (Exception ignored) { }
    }

    private static void write(Socket s, int code, String type, String body) throws Exception {
        byte[] content = body.getBytes(StandardCharsets.UTF_8);
        BufferedWriter output = new BufferedWriter(new OutputStreamWriter(s.getOutputStream(), StandardCharsets.US_ASCII));
        output.write("HTTP/1.1 " + code + (code==200?" OK":code==404?" Not Found":" Method Not Allowed") + "\r\n");
        output.write("Content-Type: " + type + "\r\n");
        output.write("Content-Length: " + content.length + "\r\n");
        output.write("Cache-Control: no-store\r\n");
        output.write("X-Content-Type-Options: nosniff\r\n");
        output.write("Content-Security-Policy: default-src 'self'; script-src 'unsafe-inline'; style-src 'unsafe-inline'; connect-src 'self'; img-src 'none'; object-src 'none'; frame-ancestors 'none'\r\n");
        output.write("Connection: close\r\n\r\n");
        output.flush();
        s.getOutputStream().write(content);
        s.getOutputStream().flush();
    }

    private static String viewer() {
        return "<!doctype html><html lang=es><head><meta charset=utf-8>"
            + "<meta name=viewport content='width=device-width,initial-scale=1'>"
            + "<title>INJECTOR — Sala en vivo</title><style>"
            + "*{box-sizing:border-box}body{margin:0;background:#09141d;color:#edf4f8;font-family:system-ui,Arial,sans-serif}"
            + "main{max-width:620px;margin:auto;padding:24px}.top{display:flex;justify-content:space-between;color:#89a4b4;font-size:12px}"
            + "h1{font-size:34px;line-height:1.1;margin:70px 0 14px}h1 span{color:#65e4d1}p{line-height:1.6;color:#acc1cb}"
            + ".banner{background:#143f41;border:1px solid #3c9992;color:#d8fffa;border-radius:16px;padding:18px;margin:30px 0;font-size:23px;font-weight:bold;overflow-wrap:anywhere}"
            + ".hidden{display:none}.ad{background:#1e2636;border:1px solid #424f68;border-radius:12px;padding:14px;margin:18px 0;font-size:13px}"
            + ".ad small{display:block;color:#a9b4ce;margin-bottom:8px}.cards{display:grid;grid-template-columns:1fr 1fr;gap:10px;margin-top:25px}"
            + ".card{border:1px solid #355263;border-radius:12px;padding:15px;background:#101f2b;min-height:110px}"
            + "footer{margin-top:45px;border-top:1px solid #355263;padding-top:18px;color:#809ca9;font-size:12px}"
            + ".pulse{display:inline-block;width:9px;height:9px;background:#40daa9;border-radius:99px;margin-right:5px}"
            + "</style></head><body><main><div class=top><b>INJECTOR LIVE ROOM</b><span><i class=pulse></i>Conectado</span></div>"
            + "<h1>Una página. <span>Varias pantallas.</span></h1>"
            + "<p>Esta sala recibe actualizaciones reales desde la aplicación Android. Abrila al mismo tiempo en varios celulares y mirá qué ocurre.</p>"
            + "<div id=msg class='banner hidden'></div>"
            + "<div id=ad class='ad hidden'><small>PUBLICIDAD · EJEMPLO</small>Este es un anuncio pequeño y visible, publicado por el responsable de esta demostración.</div>"
            + "<div class=cards><div class=card><b>Contenido A</b><p>La página sigue funcionando.</p></div>"
            + "<div class=card><b>Contenido B</b><p>Las actualizaciones no obligan a recargar.</p></div></div>"
            + "<footer>ENTORNO DE DEMOSTRACIÓN INDEPENDIENTE. No es una modificación de otro sitio web.</footer>"
            + "</main><script>let previous=-1;async function tick(){try{let res=await fetch('/state.json',{cache:'no-store'});if(!res.ok)throw Error();let x=await res.json();"
            + "if(previous!==x.revision){previous=x.revision;let m=document.getElementById('msg');m.textContent=x.message;m.classList.toggle('hidden',!x.message);"
            + "document.getElementById('ad').classList.toggle('hidden',!x.ad)}}catch(e){}setTimeout(tick,900)}tick()</script></body></html>";
    }
}
