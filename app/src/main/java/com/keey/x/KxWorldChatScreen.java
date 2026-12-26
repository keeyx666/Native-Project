package com.keey.x;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Handler;
import android.os.Looper;
import android.text.InputFilter;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** KeeyX World Chat: authenticated rooms, persistent history, polling, report and block. */
public final class KxWorldChatScreen {
    private KxWorldChatScreen() { }

    public static View build(Activity activity, KxUi ui) {
        return new Controller(activity, ui).root;
    }

    private static final class ChatRoot extends LinearLayout {
        Runnable onDetach;
        ChatRoot(Activity a) { super(a); }
        @Override protected void onDetachedFromWindow() {
            if (onDetach != null) onDetach.run();
            super.onDetachedFromWindow();
        }
    }

    private static final class Controller {
        private static final long POLL_MS = 4500L;
        final Activity a;
        final KxUi ui;
        final Handler main = new Handler(Looper.getMainLooper());
        final ExecutorService io = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "keeyx-world-chat");
            t.setDaemon(true);
            return t;
        });
        final ChatRoot root;
        final LinearLayout messageList;
        final ScrollView scroll;
        final TextView status;
        final TextView globalTab, indonesiaTab;
        final EditText composer;
        final Button sendButton;
        final NativeWorldChatApiClient api;
        String room = "global";
        long lastId = 0L;
        boolean detached, loading, sending;
        final Runnable poll = this::loadMessages;

        Controller(Activity activity, KxUi theme) {
            a = activity; ui = theme;
            NativeWorldChatApiClient client = null;
            try { client = new NativeWorldChatApiClient(NativeBackendConfig.fromBuildConfig()); }
            catch (RuntimeException ignored) { }
            api = client;

            root = new ChatRoot(a);
            root.setOrientation(LinearLayout.VERTICAL);
            root.setPadding(ui.dp(14), ui.dp(12), ui.dp(14), ui.dp(12));
            root.setBackgroundColor(ui.BG);
            root.onDetach = this::close;

            LinearLayout heading = new LinearLayout(a);
            heading.setOrientation(LinearLayout.VERTICAL);
            TextView title = label("KEEYX WORLD CHAT", 21, ui.TEXT, true);
            heading.addView(title);
            TextView subtitle = label("Ngobrol dengan pemain KeeyX dari seluruh dunia.", 12, ui.MUTED, false);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
            subLp.topMargin = ui.dp(4);
            heading.addView(subtitle, subLp);
            root.addView(heading, new LinearLayout.LayoutParams(-1, -2));

            LinearLayout tabs = new LinearLayout(a);
            tabs.setOrientation(LinearLayout.HORIZONTAL);
            tabs.setPadding(0, ui.dp(12), 0, ui.dp(10));
            globalTab = tab("🌐  Global");
            indonesiaTab = tab("🇮🇩  Indonesia");
            tabs.addView(globalTab, new LinearLayout.LayoutParams(0, ui.dp(40), 1f));
            LinearLayout.LayoutParams idLp = new LinearLayout.LayoutParams(0, ui.dp(40), 1f);
            idLp.leftMargin = ui.dp(8);
            tabs.addView(indonesiaTab, idLp);
            root.addView(tabs, new LinearLayout.LayoutParams(-1, -2));
            globalTab.setOnClickListener(v -> switchRoom("global"));
            indonesiaTab.setOnClickListener(v -> switchRoom("indonesia"));
            updateTabs();

            status = label("Menghubungkan ke server KeeyX…", 12, ui.MUTED, false);
            status.setPadding(ui.dp(2), 0, ui.dp(2), ui.dp(6));
            root.addView(status, new LinearLayout.LayoutParams(-1, -2));

            scroll = new ScrollView(a);
            scroll.setFillViewport(true);
            scroll.setClipToPadding(false);
            scroll.setVerticalScrollBarEnabled(false);
            messageList = new LinearLayout(a);
            messageList.setOrientation(LinearLayout.VERTICAL);
            messageList.setPadding(0, ui.dp(4), 0, ui.dp(8));
            scroll.addView(messageList, new ScrollView.LayoutParams(-1, -2));
            LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(-1, 0, 1f);
            root.addView(scroll, scrollLp);

            LinearLayout compose = new LinearLayout(a);
            compose.setGravity(Gravity.CENTER_VERTICAL);
            compose.setOrientation(LinearLayout.HORIZONTAL);
            compose.setPadding(0, ui.dp(10), 0, 0);
            composer = new EditText(a);
            composer.setSingleLine(false);
            composer.setMinLines(1);
            composer.setMaxLines(3);
            composer.setTextSize(14);
            composer.setTextColor(ui.TEXT);
            composer.setHintTextColor(ui.MUTED);
            composer.setHint("Tulis pesan…");
            composer.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});
            composer.setPadding(ui.dp(13), ui.dp(9), ui.dp(13), ui.dp(9));
            composer.setBackground(round(ui.PANEL, ui.LINE, 12));
            compose.addView(composer, new LinearLayout.LayoutParams(0, ui.dp(48), 1f));
            sendButton = new Button(a);
            sendButton.setText("Kirim");
            sendButton.setAllCaps(false);
            sendButton.setTextColor(ThemeManager.onColor(ui.ACCENT));
            sendButton.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            sendButton.setBackground(round(ui.ACCENT, ui.ACCENT, 12));
            LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(ui.dp(76), ui.dp(48));
            sendLp.leftMargin = ui.dp(8);
            compose.addView(sendButton, sendLp);
            root.addView(compose, new LinearLayout.LayoutParams(-1, -2));
            sendButton.setOnClickListener(v -> sendMessage());

            if (api == null) {
                showNotice("Server chat belum dikonfigurasi pada build aplikasi ini.");
                sendButton.setEnabled(false);
                composer.setEnabled(false);
            } else if (!KxAccount.hasLogin(a)) {
                showLoginPrompt();
            } else {
                loadMessages();
            }
        }

        private TextView label(String value, float size, int color, boolean bold) {
            TextView view = new TextView(a);
            view.setText(value);
            view.setTextSize(size);
            view.setTextColor(color);
            view.setIncludeFontPadding(false);
            if (bold) view.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            return view;
        }

        private TextView tab(String title) {
            TextView view = label(title, 13, ui.TEXT, true);
            view.setGravity(Gravity.CENTER);
            return view;
        }

        private GradientDrawable round(int fill, int stroke, int radius) {
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(fill);
            shape.setCornerRadius(ui.dp(radius));
            shape.setStroke(ui.dp(1), stroke);
            return shape;
        }

        private void updateTabs() {
            boolean global = "global".equals(room);
            globalTab.setBackground(round(global ? ui.ACCENT : ui.PANEL, ui.LINE, 10));
            indonesiaTab.setBackground(round(!global ? ui.ACCENT : ui.PANEL, ui.LINE, 10));
            globalTab.setTextColor(global ? ThemeManager.onColor(ui.ACCENT) : ui.TEXT);
            indonesiaTab.setTextColor(!global ? ThemeManager.onColor(ui.ACCENT) : ui.TEXT);
        }

        private void switchRoom(String next) {
            if (room.equals(next) || detached) return;
            room = next;
            lastId = 0L;
            messageList.removeAllViews();
            updateTabs();
            status.setText("Memuat ruang chat…");
            loadMessages();
        }

        private void showNotice(String message) {
            status.setText(message);
            messageList.removeAllViews();
            TextView notice = label(message, 14, ui.MUTED, false);
            notice.setGravity(Gravity.CENTER);
            notice.setPadding(ui.dp(18), ui.dp(28), ui.dp(18), ui.dp(28));
            messageList.addView(notice, new LinearLayout.LayoutParams(-1, -2));
        }

        private void showLoginPrompt() {
            showNotice("Masuk ke akun KeeyX untuk mengirim dan membaca chat dunia.");
            TextView login = label("MASUK / DAFTAR", 14, ThemeManager.onColor(ui.ACCENT), true);
            login.setGravity(Gravity.CENTER);
            login.setPadding(0, ui.dp(14), 0, ui.dp(14));
            login.setBackground(round(ui.ACCENT, ui.ACCENT, 10));
            messageList.addView(login, new LinearLayout.LayoutParams(-1, ui.dp(46)));
            login.setOnClickListener(v -> KxAccount.emailLogin(a, () -> {
                if (!detached) {
                    messageList.removeAllViews();
                    status.setText("Membuka chat…");
                    loadMessages();
                }
            }));
            sendButton.setEnabled(false);
            composer.setEnabled(false);
        }

        private void loadMessages() {
            if (detached || loading || api == null || !KxAccount.hasLogin(a)) {
                schedulePoll();
                return;
            }
            loading = true;
            final String selectedRoom = room;
            final long cursor = lastId;
            io.execute(() -> {
                try {
                    String token = KxAccount.prepareCloudAccessToken(a);
                    if (token == null) throw new IllegalStateException("Sesi akun berakhir. Login kembali.");
                    JSONArray rows = api.messages(token, selectedRoom, cursor);
                    main.post(() -> {
                        loading = false;
                        if (detached) return;
                        if (!room.equals(selectedRoom)) {
                            loadMessages();
                            return;
                        }
                        appendMessages(rows);
                        status.setText("● Terhubung  •  Pesan tersimpan di server");
                        sendButton.setEnabled(true);
                        composer.setEnabled(true);
                        schedulePoll();
                    });
                } catch (Exception failure) {
                    main.post(() -> {
                        loading = false;
                        if (detached) return;
                        status.setText("Koneksi chat terganggu: " + safe(failure.getMessage()));
                        schedulePoll();
                    });
                }
            });
        }

        private void appendMessages(JSONArray rows) {
            if (rows == null) return;
            if (rows.length() > 0) {
                View emptyState = messageList.findViewWithTag("kx-world-chat-empty");
                if (emptyState != null) messageList.removeView(emptyState);
            }
            boolean nearBottom = scroll.getChildCount() == 0
                    || scroll.getScrollY() + scroll.getHeight() >= scroll.getChildAt(0).getHeight() - ui.dp(80);
            for (int i = 0; i < rows.length(); i++) {
                JSONObject row = rows.optJSONObject(i);
                if (row == null) continue;
                long id = row.optLong("id", 0L);
                if (id <= lastId) continue;
                lastId = id;
                addMessage(row);
            }
            if (messageList.getChildCount() == 0) {
                TextView empty = label("Belum ada pesan. Jadilah yang pertama menyapa!", 14, ui.MUTED, false);
                empty.setTag("kx-world-chat-empty");
                empty.setGravity(Gravity.CENTER);
                empty.setPadding(ui.dp(12), ui.dp(36), ui.dp(12), ui.dp(36));
                messageList.addView(empty);
            }
            if (nearBottom) scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
        }

        private void addMessage(JSONObject row) {
            final long messageId = row.optLong("id", 0L);
            final String authorId = row.optString("author_account_id", "");
            final String me = KxAccount.accountId(a);
            final boolean own = me != null && me.equals(authorId);
            LinearLayout card = new LinearLayout(a);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(ui.dp(12), ui.dp(9), ui.dp(12), ui.dp(9));
            card.setBackground(round(own ? KxUi.mix(ui.PANEL, ui.ACCENT, 0.18f) : ui.PANEL,
                    ui.LINE, 12));
            TextView author = label(row.optString("author_name", "Pemain KeeyX"),
                    11, own ? ui.ACCENT : ui.MUTED, true);
            card.addView(author);
            TextView body = label(row.optString("body", ""), 14, ui.TEXT, false);
            body.setPadding(0, ui.dp(5), 0, ui.dp(3));
            card.addView(body);
            TextView time = label(formatTime(row.optString("created_at", "")), 10, ui.MUTED, false);
            time.setGravity(Gravity.END);
            card.addView(time);
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    own ? (int) (a.getResources().getDisplayMetrics().widthPixels * 0.82f) : -1, -2);
            lp.gravity = own ? Gravity.END : Gravity.START;
            lp.topMargin = ui.dp(5);
            lp.bottomMargin = ui.dp(5);
            messageList.addView(card, lp);
            if (!own && !authorId.isEmpty()) {
                card.setOnLongClickListener(v -> {
                    new AlertDialog.Builder(a)
                            .setTitle(row.optString("author_name", "Pemain KeeyX"))
                            .setItems(new String[]{"Laporkan pesan", "Blokir pemain"}, (dialog, which) -> {
                                if (which == 0) report(messageId);
                                else block(authorId);
                            }).show();
                    return true;
                });
            }
        }

        private void sendMessage() {
            if (sending || detached || api == null) return;
            String message = composer.getText().toString().trim();
            if (message.isEmpty()) return;
            if (message.length() > 500) {
                status.setText("Pesan maksimal 500 karakter.");
                return;
            }
            sending = true;
            sendButton.setEnabled(false);
            final String selectedRoom = room;
            io.execute(() -> {
                try {
                    String token = KxAccount.prepareCloudAccessToken(a);
                    if (token == null) throw new IllegalStateException("Sesi akun berakhir. Login kembali.");
                    JSONObject row = api.send(token, selectedRoom, message);
                    main.post(() -> {
                        sending = false;
                        sendButton.setEnabled(true);
                        if (detached || !room.equals(selectedRoom)) return;
                        composer.setText("");
                        if (row != null) {
                            JSONArray one = new JSONArray().put(row);
                            appendMessages(one);
                            scroll.post(() -> scroll.fullScroll(View.FOCUS_DOWN));
                        } else loadMessages();
                    });
                } catch (Exception failure) {
                    main.post(() -> {
                        sending = false;
                        sendButton.setEnabled(true);
                        if (!detached) status.setText(safe(failure.getMessage()));
                    });
                }
            });
        }

        private void report(long messageId) {
            final String[] labels = {"Spam", "Pelecehan", "Kebencian", "Konten tidak pantas", "Lainnya"};
            final String[] reasons = {"spam", "harassment", "hate", "inappropriate", "other"};
            new AlertDialog.Builder(a).setTitle("Laporkan pesan")
                    .setItems(labels, (dialog, which) -> io.execute(() -> {
                        try {
                            String token = KxAccount.prepareCloudAccessToken(a);
                            if (token == null) throw new IllegalStateException("Sesi akun berakhir.");
                            api.report(token, messageId, reasons[which]);
                            main.post(() -> toast("Laporan terkirim ke moderator KeeyX."));
                        } catch (Exception e) { main.post(() -> toast(safe(e.getMessage()))); }
                    })).show();
        }

        private void block(String accountId) {
            new AlertDialog.Builder(a)
                    .setTitle("Blokir pemain?")
                    .setMessage("Pesan dari pemain ini tidak akan ditampilkan lagi di perangkat akunmu.")
                    .setNegativeButton("Batal", null)
                    .setPositiveButton("Blokir", (d, w) -> io.execute(() -> {
                        try {
                            String token = KxAccount.prepareCloudAccessToken(a);
                            if (token == null) throw new IllegalStateException("Sesi akun berakhir.");
                            api.block(token, accountId);
                            main.post(() -> {
                                toast("Pemain diblokir.");
                                messageList.removeAllViews();
                                lastId = 0L;
                                loadMessages();
                            });
                        } catch (Exception e) { main.post(() -> toast(safe(e.getMessage()))); }
                    })).show();
        }

        private String formatTime(String value) {
            try {
                return DateTimeFormatter.ofPattern("HH:mm")
                        .withZone(ZoneId.systemDefault()).format(Instant.parse(value));
            } catch (Exception ignored) { return ""; }
        }

        private String safe(String value) {
            if (value == null || value.trim().isEmpty()) return "Permintaan chat gagal.";
            return value.length() > 120 ? value.substring(0, 120) : value;
        }

        private void toast(String value) {
            if (!a.isFinishing()) Toast.makeText(a, value, Toast.LENGTH_SHORT).show();
        }

        private void schedulePoll() {
            main.removeCallbacks(poll);
            if (!detached && api != null && KxAccount.hasLogin(a))
                main.postDelayed(poll, POLL_MS);
        }

        private void close() {
            if (detached) return;
            detached = true;
            main.removeCallbacks(poll);
            io.shutdownNow();
        }
    }
}
