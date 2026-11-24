package com.vidyoutuoke.app;

import android.content.Context;
import android.net.wifi.WifiManager;

import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.io.IOException;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.InetAddress;
import java.security.SecureRandom;
import java.util.Locale;

public class RemoteServer {

    public static final int PORT = 8765;

    public interface Listener {
        void onConnected();
        void onMessage(JSONObject message);
        void onDisconnected();
    }

    private final Listener listener;
    private final String pin;

    private volatile boolean running = false;
    private volatile boolean paired = false;

    private ServerSocket serverSocket;
    private Socket clientSocket;
    private PrintWriter writer;

    public RemoteServer(Listener listener) {
        this.listener = listener;
        this.pin = String.format(
            Locale.US, "%06d",
            new SecureRandom().nextInt(1000000)
        );
    }

    public String getPin() {
        return pin;
    }

    public boolean isRunning() {
        return running;
    }

    public boolean isPaired() {
        return paired;
    }

    public void start() {
        if (running) return;

        running = true;

        new Thread(() -> {
            try {
                serverSocket = new ServerSocket(PORT);
                serverSocket.setReuseAddress(true);

                while (running) {
                    Socket socket = serverSocket.accept();

                    if (paired) {
                        socket.close();
                        continue;
                    }

                    handleClient(socket);
                }

            } catch (Exception e) {
                if (running) {
                    e.printStackTrace();
                }
            }
        }, "VIDYOUTUOKE-RemoteServer").start();
    }

    private void handleClient(Socket socket) {
        new Thread(() -> {
            try {
                socket.setKeepAlive(true);

                BufferedReader reader = new BufferedReader(
                    new InputStreamReader(
                        socket.getInputStream(), "UTF-8"
                    )
                );

                PrintWriter output = new PrintWriter(
                    socket.getOutputStream(), true
                );

                String firstMessage = reader.readLine();

                if (firstMessage == null) {
                    socket.close();
                    return;
                }

                JSONObject request =
                    new JSONObject(firstMessage);

                String type = request.optString("type");
                String suppliedPin = request.optString("pin");

                if (!"PAIR".equals(type) ||
                    !pin.equals(suppliedPin) ||
                    paired || !running) {

                    JSONObject denied = new JSONObject();
                    denied.put("type", "PAIR");
                    denied.put("success", false);
                    output.println(denied.toString());
                    socket.close();
                    return;
                }

                clientSocket = socket;
                writer = output;
                paired = true;

                JSONObject accepted = new JSONObject();
                accepted.put("type", "PAIRED");
                accepted.put("success", true);
                accepted.put("message", "Connected to VIDYOUTUOKE");

                output.println(accepted.toString());

                if (listener != null) {
                    listener.onConnected();
                }

                String line;

                while (running &&
                       !socket.isClosed() &&
                       (line = reader.readLine()) != null) {

                    try {
                        JSONObject message =
                            new JSONObject(line);

                        if (listener != null) {
                            listener.onMessage(message);
                        }

                    } catch (Exception ignored) {
                    }
                }

            } catch (Exception ignored) {
            } finally {
                try {
                    socket.close();
                } catch (Exception ignored) {
                }

                if (clientSocket == socket) {
                    clientSocket = null;
                    writer = null;
                    paired = false;

                    if (listener != null) {
                        listener.onDisconnected();
                    }
                }
            }
        }, "VIDYOUTUOKE-RemoteClient").start();
    }

    public void send(JSONObject message) {
        final String data = message.toString();
        final PrintWriter currentWriter = writer;

        if (!paired || currentWriter == null) {
            return;
        }

        new Thread(() -> {
            synchronized (RemoteServer.this) {
                if (!paired || writer != currentWriter) {
                    return;
                }

                currentWriter.println(data);

                if (currentWriter.checkError()) {
                    android.util.Log.e(
                        "VIDYOUTUOKE",
                        "Remote state transmission failed"
                    );
                }
            }
        }, "VIDYOUTUOKE-RemoteSend").start();
    }

    public void stop() {
        running = false;
        paired = false;

        try {
            if (clientSocket != null) {
                clientSocket.close();
            }
        } catch (Exception ignored) {
        }

        try {
            if (serverSocket != null) {
                serverSocket.close();
            }
        } catch (Exception ignored) {
        }

        clientSocket = null;
        writer = null;
    }

    public static String getWifiIpAddress(Context context) {
        try {
            WifiManager wifi = (WifiManager)
                context.getApplicationContext()
                    .getSystemService(Context.WIFI_SERVICE);

            if (wifi == null) return "Unavailable";

            int ip = wifi.getConnectionInfo().getIpAddress();

            if (ip == 0) return "Not connected to Wi-Fi";

            return String.format(
                Locale.US,
                "%d.%d.%d.%d",
                ip & 0xff,
                (ip >> 8) & 0xff,
                (ip >> 16) & 0xff,
                (ip >> 24) & 0xff
            );

        } catch (Exception e) {
            return "Unavailable";
        }
    }
}
