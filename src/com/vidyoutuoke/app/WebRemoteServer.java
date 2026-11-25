package com.vidyoutuoke.app;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URLDecoder;
import java.security.SecureRandom;
import java.util.Locale;
import android.content.Context;
import android.net.wifi.WifiManager;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class WebRemoteServer {
    public static final int PORT = 8766;
    private static final int MAX_GUESTS = 10;
    private static final long SESSION_TTL = 30L * 60L * 1000L;

    public interface Listener {
        JSONObject getState();
        JSONArray search(String query);
        boolean reserve(String guestName, JSONObject song);
        void control(String action);
    }

    private static final class Guest {
        String token;
        String name;
        long lastSeen;
    }

    private final Listener listener;
    private final Map<String, Guest> guests = new ConcurrentHashMap<>();
    private volatile boolean running;
    private ServerSocket server;

    public static String getWifiIpAddress(Context context) {
        try {
            WifiManager wifi = (WifiManager)
                context.getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);
            if (wifi == null) return "Unavailable";
            int ip = wifi.getConnectionInfo().getIpAddress();
            if (ip == 0) return "Not connected to Wi-Fi";
            return String.format(Locale.US, "%d.%d.%d.%d",
                ip & 0xff, (ip >> 8) & 0xff,
                (ip >> 16) & 0xff, (ip >> 24) & 0xff);
        } catch (Exception e) {
            return "Unavailable";
        }
    }

    public WebRemoteServer(Listener listener) {
        this.listener = listener;
    }

    public void start() {
        if (running) return;
        running = true;
        new Thread(() -> {
            try {
                server = new ServerSocket(PORT);
                server.setReuseAddress(true);
                while (running) {
                    Socket client = server.accept();
                    client.setSoTimeout(8000);
                    new Thread(() -> handle(client), "VIDYOUTUOKE-WebGuest").start();
                }
            } catch (Exception e) {
                if (running) android.util.Log.e("VIDYOUTUOKE", "Web remote server failed", e);
            }
        }, "VIDYOUTUOKE-WebServer").start();
    }

    private void handle(Socket socket) {
        try (Socket s = socket) {
            InputStream in = s.getInputStream();
            OutputStream out = s.getOutputStream();
            String requestLine = readLine(in);
            if (requestLine == null) return;
            String[] first = requestLine.split(" ");
            if (first.length < 2) return;
            String method = first[0];
            String path = first[1];
            int length = 0;
            String header;
            while ((header = readLine(in)) != null && !header.isEmpty()) {
                int colon = header.indexOf(':');
                if (colon > 0 && "content-length".equalsIgnoreCase(header.substring(0, colon).trim())) {
                    try { length = Math.min(65536, Integer.parseInt(header.substring(colon + 1).trim())); }
                    catch (Exception ignored) {}
                }
            }
            byte[] body = new byte[length];
            int offset = 0;
            while (offset < length) {
                int n = in.read(body, offset, length - offset);
                if (n < 0) break;
                offset += n;
            }
            String bodyText = new String(body, 0, offset, "UTF-8");
            String route = path.split("\\?", 2)[0];

            if ("GET".equals(method) && "/".equals(route)) {
                respond(out, 200, "text/html; charset=utf-8", PAGE);
            } else if ("GET".equals(method) && "/api/state".equals(route)) {
                Guest g = guestFrom(path);
                if (g == null) { json(out, 401, error("Session expired")); return; }
                g.lastSeen = System.currentTimeMillis();
                JSONObject state = listener == null ? new JSONObject() : listener.getState();
                state.put("guestName", g.name);
                state.put("guestCount", activeGuestCount());
                json(out, 200, state);
            } else if ("POST".equals(method) && "/api/join".equals(route)) {
                JSONObject req = new JSONObject(bodyText);
                String token = req.optString("token");
                Guest existing = token.isEmpty() ? null : guests.get(token);
                cleanup();
                if (existing == null && activeGuestCount() >= MAX_GUESTS) {
                    json(out, 429, error("Maximum 10 guests are connected. Please try again later."));
                    return;
                }
                String name = req.optString("name", "").trim();
                if (name.isEmpty()) { json(out, 400, error("Enter your name first.")); return; }
                if (name.length() > 24) name = name.substring(0, 24);
                Guest guest = existing == null ? new Guest() : existing;
                if (guest.token == null) guest.token = UUID.randomUUID().toString().replace("-", "");
                guest.name = name;
                guest.lastSeen = System.currentTimeMillis();
                guests.put(guest.token, guest);
                JSONObject result = new JSONObject();
                result.put("success", true);
                result.put("token", guest.token);
                result.put("name", guest.name);
                result.put("guestCount", activeGuestCount());
                json(out, 200, result);
            } else if ("POST".equals(method) && "/api/search".equals(route)) {
                Guest g = authorized(bodyText);
                if (g == null) { json(out, 401, error("Please join again.")); return; }
                g.lastSeen = System.currentTimeMillis();
                String query = new JSONObject(bodyText).optString("query").trim();
                JSONArray songs = listener == null ? new JSONArray() : listener.search(query);
                if (songs != null && songs.length() > 0) {
                    JSONObject searchFirst = songs.optJSONObject(0);
                    if (searchFirst != null && searchFirst.has("_searchError")) {
                        json(out, 400, error(searchFirst.optString("_searchError", "Search failed")));
                        return;
                    }
                }
                JSONObject result = new JSONObject();
                result.put("items", songs == null ? new JSONArray() : songs);
                json(out, 200, result);
            } else if ("POST".equals(method) && "/api/reserve".equals(route)) {
                Guest g = authorized(bodyText);
                if (g == null) { json(out, 401, error("Please join again.")); return; }
                g.lastSeen = System.currentTimeMillis();
                JSONObject req = new JSONObject(bodyText);
                JSONObject song = req.optJSONObject("song");
                boolean ok = song != null && listener != null && listener.reserve(g.name, song);
                JSONObject result = new JSONObject();
                result.put("success", ok);
                result.put("message", ok ? "Added to queue" : "Song is already in the queue");
                json(out, 200, result);
            } else if ("POST".equals(method) && "/api/control".equals(route)) {
                Guest g = authorized(bodyText);
                if (g == null) { json(out, 401, error("Please join again.")); return; }
                g.lastSeen = System.currentTimeMillis();
                String action = new JSONObject(bodyText).optString("action");
                if (listener != null && ("NEXT".equals(action) || "PLAY_PAUSE".equals(action))) listener.control(action);
                json(out, 200, new JSONObject().put("success", true));
            } else {
                respond(out, 404, "text/plain; charset=utf-8", "Not found");
            }
        } catch (Exception e) {
            android.util.Log.w("VIDYOUTUOKE", "Web remote request failed", e);
        }
    }

    private String readLine(InputStream in) throws Exception {
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        int c;
        while ((c = in.read()) != -1) {
            if (c == '\n') break;
            if (c != '\r' && b.size() < 8192) b.write(c);
        }
        if (c == -1 && b.size() == 0) return null;
        return b.toString("UTF-8");
    }

    private Guest authorized(String body) {
        try {
            Guest g = guests.get(new JSONObject(body).optString("token"));
            return g;
        } catch (Exception e) { return null; }
    }

    private Guest guestFrom(String path) {
        try {
            String query = path.split("\\?", 2)[1];
            for (String part : query.split("&")) {
                String[] pair = part.split("=", 2);
                if (pair.length == 2 && "token".equals(pair[0])) return guests.get(URLDecoder.decode(pair[1], "UTF-8"));
            }
        } catch (Exception ignored) {}
        return null;
    }

    private int activeGuestCount() { return guests.size(); }

    private void cleanup() {
        long now = System.currentTimeMillis();
        for (Map.Entry<String, Guest> entry : guests.entrySet()) {
            if (now - entry.getValue().lastSeen > SESSION_TTL) guests.remove(entry.getKey());
        }
    }

    private JSONObject error(String message) {
        try { return new JSONObject().put("success", false).put("message", message); }
        catch (Exception e) { return new JSONObject(); }
    }

    private void json(OutputStream out, int status, JSONObject data) throws Exception {
        respond(out, status, "application/json; charset=utf-8", data.toString());
    }

    private void respond(OutputStream out, int status, String type, String body) throws Exception {
        byte[] bytes = body.getBytes("UTF-8");
        String label = status == 200 ? "OK" : status == 400 ? "Bad Request" : status == 401 ? "Unauthorized" : status == 429 ? "Too Many Requests" : "Not Found";
        String headers = "HTTP/1.1 " + status + " " + label + "\r\nContent-Type: " + type +
            "\r\nContent-Length: " + bytes.length + "\r\nConnection: close\r\nCache-Control: no-store\r\nAccess-Control-Allow-Origin: *\r\n\r\n";
        out.write(headers.getBytes("UTF-8"));
        out.write(bytes);
        out.flush();
    }

    public void stop() {
        running = false;
        guests.clear();
        try { if (server != null) server.close(); } catch (Exception ignored) {}
    }

    private static final String PAGE = "<!doctype html><html><head><meta name='viewport' content='width=device-width,initial-scale=1,maximum-scale=1,user-scalable=no'><meta name='theme-color' content='#0c0a26'><title>VIDYOUTUOKE Remote</title><style>*{box-sizing:border-box}body{margin:0;background:#0c0a26;color:#fff;font:15px system-ui,sans-serif;padding:18px}main{max-width:560px;margin:auto}.panel{background:#242044;border:1px solid #51417d;border-radius:18px;padding:16px;margin:12px 0}h1{font-size:23px;margin:8px 0}input,button{font:inherit;border:0;border-radius:12px;padding:13px;width:100%;margin:5px 0}input{background:#fff;color:#17132b}button{background:#a64cff;color:white;font-weight:700}button.alt{background:#42366a}.song{display:flex;gap:12px;align-items:center;border-top:1px solid #51417d;padding:12px 0}.song img{width:104px;aspect-ratio:16/9;object-fit:cover;border-radius:8px}.song div{min-width:0;flex:1}.song b{display:block;font-size:14px}.song small{color:#c8bfdf}.row{display:flex;gap:8px}.row button{flex:1}.muted{color:#c8bfdf;font-size:13px}</style></head><body><main><h1>🎤 VIDYOUTUOKE</h1><div class='muted'>Local Wi-Fi Guest Remote</div><section id='join' class='panel'><h3>Join the karaoke session</h3><input id='name' maxlength='24' placeholder='Your display name'><button onclick='join()'>JOIN SESSION</button><div id='joinMsg' class='muted'></div></section><section id='remote' hidden><div class='panel'><div id='welcome'></div><div id='now' class='muted'>Connecting…</div><div class='row'><button onclick='control(&quot;PLAY_PAUSE&quot;)'>PLAY / PAUSE</button><button onclick='control(&quot;NEXT&quot;)'>NEXT SONG</button></div></div><div class='panel'><h3>Find a karaoke song</h3><input id='query' placeholder='Search song or artist'><button onclick='search()'>SEARCH</button><div id='results'></div></div><div class='panel'><h3>Shared queue</h3><div id='queue'></div></div></section></main><script>let token=localStorage.getItem('vyo_guest_token')||'';const $=id=>document.getElementById(id);async function api(path,data){let r=await fetch(path,{method:data?'POST':'GET',headers:data?{'Content-Type':'application/json'}:{},body:data?JSON.stringify(data):undefined});let j=await r.json();if(!r.ok)throw Error(j.message||'Request failed');return j}async function join(){try{let j=await api('/api/join',{token,name:$('name').value});token=j.token;localStorage.setItem('vyo_guest_token',token);$('join').hidden=true;$('remote').hidden=false;refresh()}catch(e){$('joinMsg').textContent=e.message}}async function refresh(){if(!token)return;try{let s=await api('/api/state?token='+encodeURIComponent(token));$('welcome').textContent='Hi, '+s.guestName+' · '+s.guestCount+'/10 guests';let c=s.current;$('now').textContent=c?'NOW PLAYING: '+c.title:'No song playing';$('queue').innerHTML='';(s.queue||[]).slice(1).forEach((song,i)=>{let d=document.createElement('div');d.className='song';let img=document.createElement('img');img.src=song.thumbnail||('https://i.ytimg.com/vi/'+song.id+'/mqdefault.jpg');let box=document.createElement('div'),b=document.createElement('b'),small=document.createElement('small');b.textContent=song.title;small.textContent='Requested by '+(song.requestedBy||'Host');box.append(b,small);d.append(img,box);$('queue').append(d)});}catch(e){$('now').textContent=e.message}setTimeout(refresh,2000)}async function search(){let q=$('query').value.trim();if(!q)return;try{let j=await api('/api/search',{token,query:q});$('results').innerHTML='';j.items.forEach(song=>{let d=document.createElement('div');d.className='song';let img=document.createElement('img');img.src=song.thumbnail||('https://i.ytimg.com/vi/'+song.id+'/mqdefault.jpg');let box=document.createElement('div'),b=document.createElement('b'),btn=document.createElement('button');b.textContent=song.title;btn.textContent='ADD TO QUEUE';btn.onclick=async()=>{try{let r=await api('/api/reserve',{token,song});btn.textContent=r.message;btn.disabled=true}catch(e){btn.textContent=e.message}};box.append(b,btn);d.append(img,box);$('results').append(d)})}catch(e){$('results').textContent=e.message}}async function control(action){try{await api('/api/control',{token,action})}catch(e){$('now').textContent=e.message}}if(token){$('name').value=localStorage.getItem('vyo_guest_name')||'';if($('name').value){join()}else{$('joinMsg').textContent='Enter your name to reconnect'}}$('name').addEventListener('change',()=>localStorage.setItem('vyo_guest_name',$('name').value));</script></body></html>";
}
