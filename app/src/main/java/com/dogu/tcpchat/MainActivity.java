package com.dogu.tcpchat;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.Toolbar;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.Menu;
import android.view.MenuItem;
import android.widget.Button;
import android.widget.EditText;

import java.io.*;
import java.net.Socket;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

public class MainActivity extends AppCompatActivity {

    // BURAYI KENDİ PC IP'NLE DEĞİŞTİR
    private static final String SERVER_IP = "10.0.2.120";
    private static final int SERVER_PORT = 8888;

    private String username;

    private Socket socket;
    private PrintWriter out;
    private BufferedReader in;

    private volatile boolean isConnected = false;
    private volatile boolean isConnecting = false;
    private volatile boolean isForeground = false;

    private RecyclerView recyclerView;
    private EditText messageEditText;
    private ChatAdapter chatAdapter;
    private final List<ChatMessage> messages = new ArrayList<>();

    // Gönderdiğimiz mesajın server'dan aldığı id -> messages listesindeki index
    private final Map<String, Integer> sentMsgIdToIndex = new HashMap<>();

    // Az önce gönderdiğimiz ama henüz ACK (id) gelmemiş mesajın index'i
    private int lastPendingIndex = -1;

    private static class PendingRead {
        String msgId;
        String sender;
        PendingRead(String msgId, String sender) {
            this.msgId = msgId;
            this.sender = sender;
        }
    }
    private final CopyOnWriteArrayList<PendingRead> pendingReads = new CopyOnWriteArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        Toolbar toolbar = findViewById(R.id.toolbar);
        setSupportActionBar(toolbar);
        if (getSupportActionBar() != null) {
            getSupportActionBar().setTitle("Sohbet");
        }

        recyclerView = findViewById(R.id.recyclerView);
        messageEditText = findViewById(R.id.messageEditText);
        Button sendButton = findViewById(R.id.sendButton);

        chatAdapter = new ChatAdapter(messages);
        LinearLayoutManager layoutManager = new LinearLayoutManager(this);
        recyclerView.setLayoutManager(layoutManager);
        recyclerView.setAdapter(chatAdapter);

        sendButton.setOnClickListener(v -> sendMessage());

        checkUsernameAndConnect();
    }

    @Override
    protected void onResume() {
        super.onResume();
        isForeground = true;

        if (!isConnected && !isConnecting) {
            addInfoMessage("Yeniden bağlanılıyor...");
            connectToServer();
        }

        flushPendingReads();
    }

    @Override
    protected void onPause() {
        super.onPause();
        isForeground = false;
    }

    private void flushPendingReads() {
        if (pendingReads.isEmpty()) return;

        if (out == null || !isConnected) {
            recyclerView.postDelayed(this::flushPendingReads, 500);
            return;
        }

        for (PendingRead pr : pendingReads) {
            final String msgId = pr.msgId;
            final String sender = pr.sender;
            new Thread(() -> {
                if (out != null) out.println("READ:" + msgId + ":" + sender);
            }).start();
        }
        pendingReads.clear();
    }

    private void checkUsernameAndConnect() {
        SharedPreferences prefs = getSharedPreferences("ChatPrefs", MODE_PRIVATE);
        username = prefs.getString("username", null);

        if (username == null) {
            showUsernameDialog();
        } else {
            connectToServer();
        }
    }

    private void showUsernameDialog() {
        final EditText input = new EditText(this);
        input.setHint("İsmini yaz");

        new AlertDialog.Builder(this)
                .setTitle("Hoş geldin!")
                .setMessage("Sohbette görünecek ismini gir (bir kere sorulacak):")
                .setView(input)
                .setCancelable(false)
                .setPositiveButton("Kaydet", (dialog, which) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) name = "Kullanici" + (int) (Math.random() * 1000);

                    SharedPreferences prefs = getSharedPreferences("ChatPrefs", MODE_PRIVATE);
                    prefs.edit().putString("username", name).apply();

                    username = name;
                    connectToServer();
                })
                .show();
    }

    private void connectToServer() {
        if (isConnecting || isConnected) return;
        isConnecting = true;

        new Thread(() -> {
            try {
                socket = new Socket(SERVER_IP, SERVER_PORT);
                out = new PrintWriter(socket.getOutputStream(), true);
                in = new BufferedReader(new InputStreamReader(socket.getInputStream()));

                out.println(username);
                isConnected = true;
                isConnecting = false;

                addInfoMessage("Sunucuya bağlandı. Hoş geldin, " + username + "!");

                String line;
                while ((line = in.readLine()) != null) {
                    handleIncoming(line);
                }
            } catch (IOException e) {
                addInfoMessage("Bağlantı hatası: " + e.getMessage());
            } finally {
                isConnected = false;
                isConnecting = false;
            }
        }).start();
    }

    private void handleIncoming(String line) {
        if (line.startsWith("INFO:")) {
            addInfoMessage(line.substring(5));

        } else if (line.startsWith("ACK:")) {
            String msgId = line.substring(4);
            runOnUiThread(() -> {
                if (lastPendingIndex != -1) {
                    sentMsgIdToIndex.put(msgId, lastPendingIndex);
                    lastPendingIndex = -1;
                }
            });

        } else if (line.startsWith("MSG:")) {
            String[] parts = line.split(":", 4);
            if (parts.length == 4) {
                String msgId = parts[1];
                String sender = parts[2];
                String content = parts[3];

                addOtherMessage(sender, content);

                if (isForeground) {
                    new Thread(() -> {
                        if (out != null) out.println("READ:" + msgId + ":" + sender);
                    }).start();
                } else {
                    pendingReads.add(new PendingRead(msgId, sender));
                }
            }

        } else if (line.startsWith("READ:")) {
            String msgId = line.substring(5);
            markMessageAsRead(msgId);

        } else {
            addInfoMessage("[BİLİNMEYEN]: " + line);
        }
    }

    private void sendMessage() {
        String msg = messageEditText.getText().toString().trim();
        if (msg.isEmpty()) return;

        if (!isConnected || out == null) {
            addInfoMessage("Bağlantı yok, yeniden bağlanılıyor...");
            if (!isConnecting) connectToServer();
            return;
        }

        new Thread(() -> out.println(msg)).start();

        addMyMessage(msg);
        messageEditText.setText("");
    }

    private void addMyMessage(String text) {
        runOnUiThread(() -> {
            ChatMessage m = new ChatMessage(null, username, text, ChatMessage.TYPE_ME);
            messages.add(m);
            int index = messages.size() - 1;
            lastPendingIndex = index;
            chatAdapter.notifyItemInserted(index);
            recyclerView.scrollToPosition(messages.size() - 1);
        });
    }

    private void addOtherMessage(String sender, String text) {
        runOnUiThread(() -> {
            ChatMessage m = new ChatMessage(null, sender, text, ChatMessage.TYPE_OTHER);
            messages.add(m);
            chatAdapter.notifyItemInserted(messages.size() - 1);
            recyclerView.scrollToPosition(messages.size() - 1);
        });
    }

    private void addInfoMessage(String text) {
        runOnUiThread(() -> {
            ChatMessage m = new ChatMessage(null, null, text, ChatMessage.TYPE_INFO);
            messages.add(m);
            chatAdapter.notifyItemInserted(messages.size() - 1);
            recyclerView.scrollToPosition(messages.size() - 1);
        });
    }

    private void markMessageAsRead(String msgId) {
        runOnUiThread(() -> {
            Integer index = sentMsgIdToIndex.get(msgId);
            if (index != null && index < messages.size()) {
                messages.get(index).isRead = true;
                chatAdapter.notifyItemChanged(index);
                sentMsgIdToIndex.remove(msgId);
            }
        });
    }

    @Override
    public boolean onCreateOptionsMenu(Menu menu) {
        getMenuInflater().inflate(R.menu.main_menu, menu);
        return true;
    }

    @Override
    public boolean onOptionsItemSelected(MenuItem item) {
        if (item.getItemId() == R.id.action_change_username) {
            showChangeUsernameDialog();
            return true;
        }
        return super.onOptionsItemSelected(item);
    }

    private void showChangeUsernameDialog() {
        final EditText input = new EditText(this);
        input.setHint("Yeni kullanıcı adı");
        input.setText(username);

        new AlertDialog.Builder(this)
                .setTitle("Kullanıcı adını değiştir")
                .setView(input)
                .setPositiveButton("Kaydet", (dialog, which) -> {
                    String newName = input.getText().toString().trim();
                    if (newName.isEmpty() || newName.equals(username)) return;

                    SharedPreferences prefs = getSharedPreferences("ChatPrefs", MODE_PRIVATE);
                    prefs.edit().putString("username", newName).apply();
                    username = newName;

                    addInfoMessage("Kullanıcı adın \"" + newName + "\" olarak değiştirildi.");

                    // Server'a yeni isimle tekrar tanıtmak için bağlantıyı yeniden kur
                    reconnectWithNewUsername();
                })
                .setNegativeButton("Vazgeç", null)
                .show();
    }

    private void reconnectWithNewUsername() {
        try {
            if (socket != null) socket.close();
        } catch (IOException e) {
            // yoksay, zaten yeniden bağlanacağız
        }
        isConnected = false;
        isConnecting = false;
        connectToServer();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            if (socket != null) socket.close();
        } catch (IOException e) {
        }
    }
}