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
        final java.util.Map<String, String> drafts = new java.util.HashMap<>();
        String room = "global";
        long lastId = 0L;
        boolean detached, loading, sending;
        AlertDialog history;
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
            TextView title = label(a.getString(R.string.world_chat_title), 21, ui.TEXT, true);
            LinearLayout titleRow = new LinearLayout(a);
            titleRow.setGravity(Gravity.CENTER_VERTICAL);
            titleRow.addView(title, new LinearLayout.LayoutParams(0, -2, 1f));
            TextView restrictions = tab(a.getString(R.string.world_chat_restrictions));
            restrictions.setTextColor(ui.ACCENT);
            restrictions.setMinHeight(ui.dp(48));
            restrictions.setOnClickListener(v -> showRestrictions());
            titleRow.addView(restrictions);
            heading.addView(titleRow);
            TextView subtitle = label(a.getString(R.string.world_chat_tip), 12, ui.MUTED, false);
            LinearLayout.LayoutParams subLp = new LinearLayout.LayoutParams(-1, -2);
            subLp.topMargin = ui.dp(4);
            heading.addView(subtitle, subLp);
            root.addView(heading, new LinearLayout.LayoutParams(-1, -2));

            LinearLayout tabs = new LinearLayout(a);
            tabs.setOrientation(LinearLayout.HORIZONTAL);
            tabs.setPadding(0, ui.dp(12), 0, ui.dp(10));
            globalTab = tab("🌐  Global");
            indonesiaTab = tab("🇮🇩  Indonesia");
            tabs.addView(globalTab, new LinearLayout.LayoutParams(0, ui.dp(48), 1f));
            LinearLayout.LayoutParams idLp = new LinearLayout.LayoutParams(0, ui.dp(48), 1f);
            idLp.leftMargin = ui.dp(8);
            tabs.addView(indonesiaTab, idLp);
            root.addView(tabs, new LinearLayout.LayoutParams(-1, -2));
            globalTab.setOnClickListener(v -> switchRoom("global"));
            indonesiaTab.setOnClickListener(v -> switchRoom("indonesia"));
            updateTabs();

            status = label(a.getString(R.string.world_chat_connecting), 12, ui.MUTED, false);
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
            composer.setHint(a.getString(R.string.world_chat_compose));
            composer.setFilters(new InputFilter[]{new InputFilter.LengthFilter(500)});
            composer.setPadding(ui.dp(13), ui.dp(9), ui.dp(13), ui.dp(9));
            composer.setBackground(round(ui.PANEL, ui.LINE, 12));
            compose.addView(composer, new LinearLayout.LayoutParams(0, ui.dp(48), 1f));
            sendButton = new Button(a);
            sendButton.setText(a.getString(R.string.world_chat_send));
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
                showNotice(a.getString(R.string.world_chat_unconfigured));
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
            if (api == null || !KxAccount.hasLogin(a) || sending) return;
            drafts.put(room, composer.getText().toString());
            room = next;
            composer.setText(drafts.get(next));
            lastId = 0L;
            messageList.removeAllViews();
            updateTabs();
            status.setText(a.getString(R.string.world_chat_loading));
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
            showNotice(a.getString(R.string.world_chat_signin));
            TextView login = label(a.getString(R.string.world_chat_login), 14, ThemeManager.onColor(ui.ACCENT), true);
            login.setGravity(Gravity.CENTER);
            login.setPadding(0, ui.dp(14), 0, ui.dp(14));
            login.setBackground(round(ui.ACCENT, ui.ACCENT, 10));
            messageList.addView(login, new LinearLayout.LayoutParams(-1, ui.dp(48)));
            login.setOnClickListener(v -> KxAccount.emailLogin(a, () -> {
                if (!detached) {
                    messageList.removeAllViews();
                    status.setText(a.getString(R.string.world_chat_opening));
                    loadMessages();
                }
            }));
            sendButton.setEnabled(false);
            composer.setEnabled(false);
        }

        private void loadMessages() {
            if (detached) return;
            if (root.getWindowVisibility() != View.VISIBLE) {
                schedulePoll();
                return;
            }
            if (loading || api == null || !KxAccount.hasLogin(a)) {
                schedulePoll();
                return;
            }
            loading = true;
            final String selectedRoom = room;
            final long cursor = lastId;
            submit(() -> {
                try {
                    String token = KxAccount.prepareCloudAccessToken(a);
                    if (token == null) throw new IllegalStateException(a.getString(R.string.world_chat_expired));
                    JSONArray rows = api.messages(token, selectedRoom, cursor);
                    main.post(() -> {
                        loading = false;
                        if (detached) return;
                        if (!room.equals(selectedRoom)) {
                            loadMessages();
                            return;
                        }
                        appendMessages(rows);
                        status.setText(a.getString(R.string.world_chat_connected));
                        sendButton.setEnabled(!sending);
                        composer.setEnabled(true);
                        schedulePoll();
                    });
                } catch (Exception failure) {
                    main.post(() -> {
                        loading = false;
                        if (detached) return;
                        status.setText(safe(failure));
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
                if (messageList.getChildCount() > 150) messageList.removeViewAt(0);
            }
            if (messageList.getChildCount() == 0) {
                TextView empty = label(a.getString(R.string.world_chat_empty), 14, ui.MUTED, false);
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
            TextView author = label(row.optString("author_name", a.getString(R.string.world_chat_player)),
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
                            .setTitle(row.optString("author_name", a.getString(R.string.world_chat_player)))
                            .setItems(new String[]{a.getString(R.string.world_chat_report), a.getString(R.string.world_chat_block_player)}, (dialog, which) -> {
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
                status.setText(a.getString(R.string.world_chat_limit));
                return;
            }
            sending = true;
            sendButton.setEnabled(false);
            final String selectedRoom = room;
            submit(() -> {
                try {
                    String token = KxAccount.prepareCloudAccessToken(a);
                    if (token == null) throw new IllegalStateException(a.getString(R.string.world_chat_expired));
                    api.send(token, selectedRoom, message);
                    main.post(() -> {
                        sending = false;
                        sendButton.setEnabled(true);
                        if (detached || !room.equals(selectedRoom)) return;
                        if (message.equals(composer.getText().toString().trim())) composer.setText("");
                        // Read from the previous cursor so concurrent messages are not skipped.
                        loadMessages();
                    });
                } catch (Exception failure) {
                    main.post(() -> {
                        sending = false;
                        sendButton.setEnabled(true);
                        if (!detached) status.setText(safe(failure));
                    });
                }
            });
        }

        private void submit(Runnable work) {
            if (!detached) io.execute(work);
        }

        private String restrictionToken(String account) throws NativeWorldChatApiClient.ChatError {
            String token = KxAccount.prepareCloudAccessToken(a);
            if (token == null || !account.equals(KxAccount.accountId(a)))
                throw new NativeWorldChatApiClient.ChatError(R.string.world_chat_expired);
            return token;
        }

        private boolean currentDialog(AlertDialog dialog, String account) {
            if (detached || a.isFinishing() || a.isDestroyed() || !dialog.isShowing()) return false;
            if (!account.equals(KxAccount.accountId(a))) {
                dialog.dismiss();
                return false;
            }
            return true;
        }

        private void showRestrictions() {
            if (detached || a.isFinishing() || a.isDestroyed() || (history != null && history.isShowing())) return;
            if (api == null) { toast(a.getString(R.string.world_chat_unconfigured)); return; }
            String account = KxAccount.accountId(a);
            if (account == null || account.isEmpty() || !KxAccount.hasLogin(a)) {
                toast(a.getString(R.string.world_chat_signin));
                return;
            }
            ScrollView viewport = new ScrollView(a);
            LinearLayout list = new LinearLayout(a);
            list.setOrientation(LinearLayout.VERTICAL);
            list.setPadding(ui.dp(18), ui.dp(12), ui.dp(18), ui.dp(12));
            list.setBackgroundColor(ui.BG);
            list.addView(label(a.getString(R.string.world_chat_connecting), 14, ui.TEXT, false));
            viewport.addView(list);
            AlertDialog dialog = new AlertDialog.Builder(a).setTitle(R.string.world_chat_restrictions)
                    .setView(viewport).setNegativeButton(R.string.world_chat_close, null).create();
            history = dialog;
            dialog.setOnDismissListener(d -> { if (history == dialog) history = null; });
            dialog.show();
            submit(() -> {
                try {
                    JSONArray rows = api.restrictions(restrictionToken(account));
                    main.post(() -> {
                        if (!currentDialog(dialog, account)) return;
                        list.removeAllViews();
                        for (int i = 0; i < rows.length(); i++) {
                            JSONObject row = rows.optJSONObject(i);
                            if (row != null) addRestriction(list, row, dialog, account);
                        }
                        if (list.getChildCount() == 0)
                            list.addView(label(a.getString(R.string.world_chat_no_history), 14, ui.TEXT, false));
                    });
                } catch (Exception e) {
                    main.post(() -> {
                        if (!currentDialog(dialog, account)) return;
                        list.removeAllViews();
                        list.addView(label(safe(e), 14, ui.TEXT, false));
                    });
                }
            });
        }

        private void addRestriction(LinearLayout list, JSONObject row, AlertDialog dialog, String account) {
            boolean active = row.optBoolean("active", false);
            String expiry = row.optString("expires_at", "");
            try {
                expiry = DateTimeFormatter.ofLocalizedDateTime(java.time.format.FormatStyle.MEDIUM)
                        .withLocale(a.getResources().getConfiguration().getLocales().get(0))
                        .withZone(ZoneId.systemDefault()).format(Instant.parse(expiry));
            } catch (RuntimeException ignored) { /* Keep the original timestamp. */ }
            TextView title = label(a.getString(active ? R.string.world_chat_active : R.string.world_chat_inactive,
                    expiry), 15, ui.TEXT, true);
            title.setPadding(0, ui.dp(12), 0, ui.dp(4));
            list.addView(title);
            String reason = row.optString("reason", "");
            int reasonId;
            switch (reason) {
                case "spam": reasonId = R.string.world_chat_spam; break;
                case "harassment": reasonId = R.string.world_chat_harass; break;
                case "hate": reasonId = R.string.world_chat_hate; break;
                case "inappropriate": reasonId = R.string.world_chat_inappropriate; break;
                case "other": reasonId = R.string.world_chat_other; break;
                case "admin_moderation": reasonId = R.string.world_chat_moderation; break;
                default: reasonId = 0;
            }
            list.addView(label(reasonId == 0 ? reason : a.getString(reasonId), 14, ui.TEXT, false));
            if (!row.isNull("appeal_status")) {
                int result;
                switch (row.optString("appeal_status")) {
                    case "pending": result = R.string.world_chat_pending; break;
                    case "upheld": result = R.string.world_chat_upheld; break;
                    case "revoked": result = R.string.world_chat_revoked; break;
                    default: result = R.string.world_chat_error;
                }
                list.addView(label(a.getString(result), 14, ui.ACCENT, true));
                if (!row.isNull("decision_reason"))
                    list.addView(label(row.optString("decision_reason"), 14, ui.TEXT, false));
            } else if (active && row.has("appeal_status") && !row.isNull("id")) {
                EditText input = new EditText(a);
                input.setHint(R.string.world_chat_appeal_hint);
                input.setTextColor(ui.TEXT);
                input.setHintTextColor(ui.MUTED);
                input.setFilters(new InputFilter[]{new InputFilter.LengthFilter(1000)}); // 500 supplementary code points
                input.setMaxLines(4);
                list.addView(input);
                Button appeal = new Button(a);
                appeal.setText(R.string.world_chat_appeal);
                list.addView(appeal);
                appeal.setOnClickListener(v -> {
                    String explanation;
                    try { explanation = NativeWorldChatApiClient.appealReason(input.getText().toString()); }
                    catch (NativeWorldChatApiClient.ChatError e) { input.setError(safe(e)); return; }
                    appeal.setEnabled(false);
                    input.setEnabled(false);
                    submit(() -> {
                        try {
                            api.appeal(restrictionToken(account), row.optString("id"), explanation);
                            main.post(() -> {
                                if (!currentDialog(dialog, account)) return;
                                list.removeView(input);
                                appeal.setText(R.string.world_chat_pending);
                            });
                        } catch (Exception e) {
                            main.post(() -> {
                                if (!currentDialog(dialog, account)) return;
                                appeal.setEnabled(true);
                                input.setEnabled(true);
                                input.setError(safe(e));
                            });
                        }
                    });
                });
            }
        }

        private void report(long messageId) {
            final String[] labels = {a.getString(R.string.world_chat_spam), a.getString(R.string.world_chat_harass), a.getString(R.string.world_chat_hate), a.getString(R.string.world_chat_inappropriate), a.getString(R.string.world_chat_other)};
            final String[] reasons = {"spam", "harassment", "hate", "inappropriate", "other"};
            new AlertDialog.Builder(a).setTitle(a.getString(R.string.world_chat_report))
                    .setItems(labels, (dialog, which) -> submit(() -> {
                        try {
                            String token = KxAccount.prepareCloudAccessToken(a);
                            if (token == null) throw new IllegalStateException("Sesi akun berakhir.");
                            api.report(token, messageId, reasons[which]);
                            main.post(() -> toast(a.getString(R.string.world_chat_reported)));
                        } catch (Exception e) { main.post(() -> toast(safe(e))); }
                    })).show();
        }

        private void block(String accountId) {
            new AlertDialog.Builder(a)
                    .setTitle(a.getString(R.string.world_chat_confirm))
                    .setMessage(a.getString(R.string.world_chat_warning))
                    .setNegativeButton(a.getString(R.string.world_chat_cancel), null)
                    .setPositiveButton(a.getString(R.string.world_chat_block), (d, w) -> submit(() -> {
                        try {
                            String token = KxAccount.prepareCloudAccessToken(a);
                            if (token == null) throw new IllegalStateException("Sesi akun berakhir.");
                            api.block(token, accountId);
                            main.post(() -> {
                                toast(a.getString(R.string.world_chat_blocked));
                                messageList.removeAllViews();
                                lastId = 0L;
                                loadMessages();
                            });
                        } catch (Exception e) { main.post(() -> toast(safe(e))); }
                    })).show();
        }

        private String formatTime(String value) {
            try {
                return DateTimeFormatter.ofPattern("HH:mm")
                        .withZone(ZoneId.systemDefault()).format(Instant.parse(value));
            } catch (Exception ignored) { return ""; }
        }

        private String safe(Exception failure) {
            if (failure instanceof NativeWorldChatApiClient.ChatError)
                return a.getString(((NativeWorldChatApiClient.ChatError) failure).message);
            return a.getString(R.string.world_chat_error);
        }

        private void toast(String value) {
            if (!detached && !a.isFinishing()) Toast.makeText(a, value, Toast.LENGTH_SHORT).show();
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
            if (history != null) history.dismiss();
            io.shutdownNow();
        }
    }
}
