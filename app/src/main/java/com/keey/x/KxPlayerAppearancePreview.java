package com.keey.x;

import android.content.Context;
import android.graphics.Color;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Player appearance editor with a live figure and individual kit/sock/boot/accessory controls. */
public final class KxPlayerAppearancePreview extends LinearLayout {
    public interface Listener {
        void onAppearanceChanged(String kitId, String bootsId, String hairId, String tattooId,
                String sleeveId, String accessoriesId, String socksId, String movementStyleId);
        default void onAccessoriesChanged(String accessoriesId) { }
    }

    private final Listener listener;
    private final int[] kitColors;
    private final LinearLayout options;
    private final LinearLayout previewBlock;
    private final FrameLayout playerPreview;
    private final LinearLayout[] rows = new LinearLayout[8];
    private final int[] selected = new int[8];
    private final String[][] ids = {
            {"home_red", "away_white", "goalkeeper"},
            {"short", "long"},
            {"classic_black", "white", "red", "blue", "gold"},
            {"middle", "long", "short", "noguard"},
            {"default", "short", "curly"},
            {"none", "pattern_01", "pattern_02"},
            {"none", "wristband", "gloves", "captain_armband", "face_mask", "headband", "ankle_tape"},
            {"natural", "power", "agile", "classic"}
    };
    private final String[][] labels = {
            {"Kandang", "Tandang", "Kiper"},
            {"Lengan pendek", "Lengan panjang"},
            {"Hitam klasik", "Putih", "Merah", "Biru", "Emas"},
            {"Sedang", "Panjang", "Pendek", "Tanpa pelindung"},
            {"Default", "Pendek", "Keriting"},
            {"Tanpa tato", "Pola 1", "Pola 2"},
            {"Tanpa aksesori", "Wristband", "Sarung tangan", "Ban kapten", "Face mask", "Headband", "Ankle tape"},
            {"Natural", "Power", "Agile", "Classic"}
    };

    private final KxUi uiRef;
    private final FilamentMatchSceneView figure;
    private final KxPlayerFigure fallbackFigure;
    private float lastPreviewTouchX;
    private String kitId = "home_red", bootsId = "classic_black", hairId = "default";
    private String tattooId = "none", sleeveId = "short", accessoriesId = "none";
    private String socksId = "middle", movementStyleId = "natural";

    public KxPlayerAppearancePreview(Context context, KxUi ui, String playerId, String playerName,
            int number, boolean goalkeeper, String cardId, int heightCm, int weightKg,
            int[] colors, Listener callback) {
        super(context);
        setOrientation(VERTICAL);
        setPadding(ui.dp(12), ui.dp(12), ui.dp(12), ui.dp(12));
        setBackground(ui.rect(ui.PANEL, 16, ui.LINE));
        listener = callback;
        uiRef = ui;
        kitColors = (colors == null || colors.length < 2)
                ? new int[]{ui.ACCENT, Color.WHITE} : colors.clone();

        TextView heading = ui.text("PENAMPILAN PEMAIN", 12, ui.MUTED, true);
        addView(heading, ui.margins(0, 0, 0, 6));

        playerPreview = new FrameLayout(context);
        playerPreview.setBackground(ui.rect(ui.PANEL2, 14, ui.LINE));
        fallbackFigure = new KxPlayerFigure(context);
        fallbackFigure.setPlayer(playerName, number, goalkeeper);
        fallbackFigure.setCard(cardId);
        playerPreview.addView(fallbackFigure, new FrameLayout.LayoutParams(-1, -1));

        // The editor uses the articulated scene mesh; keep the Canvas figure as a device fallback.
        figure = new FilamentMatchSceneView(context, true, goalkeeper ? 0 : 1);
        if (figure.isReady()) fallbackFigure.setVisibility(View.GONE);
        else figure.setVisibility(View.GONE);
        playerPreview.addView(figure, new FrameLayout.LayoutParams(-1, -1));
        View.OnTouchListener rotatePreview = (view, event) -> {
            switch (event.getActionMasked()) {
                case MotionEvent.ACTION_DOWN:
                    lastPreviewTouchX = event.getX();
                    return true;
                case MotionEvent.ACTION_MOVE:
                    float delta = event.getX() - lastPreviewTouchX;
                    lastPreviewTouchX = event.getX();
                    figure.rotateEditorPreview(-delta * 0.012f);
                    return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    return true;
                default:
                    return true;
            }
        };
        figure.setOnTouchListener(rotatePreview);
        playerPreview.setOnTouchListener(rotatePreview);
        previewBlock = ui.vbox();
        previewBlock.addView(playerPreview, new LayoutParams(-1, ui.dp(280)));
        TextView hint = ui.text("Model pemain 3D. Geser ke kiri atau kanan untuk memutar pemain.", 10, ui.MUTED, false);
        hint.setGravity(Gravity.CENTER);
        previewBlock.addView(hint, ui.margins(0, 0, 0, 10));
        addView(previewBlock, new LayoutParams(-1, -2));

        options = ui.vbox();
        addGroup(ui, "SERAGAM", 0);
        addGroup(ui, "MODEL LENGAN JERSEY", 1);
        addGroup(ui, "WARNA SEPATU (PREVIEW)", 2);
        addGroup(ui, "KAUS KAKI", 3);
        addGroup(ui, "RAMBUT", 4);
        addGroup(ui, "TATO", 5);
        addGroup(ui, "AKSESORI PEMAIN", 6);
        addGroup(ui, "GAYA GERAK", 7);
        addView(options, new LayoutParams(-1, -2));
        refreshFigure();
    }

    /**
     * Move the live model block to the editor's persistent header so it stays visible
     * while the user switches Profil, Posisi, Kemampuan, Skill, Penampilan, and PESDB.
     */
    public View takePreviewView() {
        if (previewBlock.getParent() == this) removeView(previewBlock);
        return previewBlock;
    }

    /** Use the career club ID to resolve its source-verified PES18 kit atlas. */
    public void setEditorClubId(long clubId) {
        if (figure != null) figure.setEditorClubId(clubId);
    }

    /** Keep the preview compact in short landscape layouts while using more room in portrait. */
    public void setPreviewHeightDp(int heightDp) {
        android.view.ViewGroup.LayoutParams params = playerPreview.getLayoutParams();
        if (params != null) {
            params.height = uiRef.dp(Math.max(160, heightDp));
            playerPreview.setLayoutParams(params);
        }
    }

    public void setInitialAppearance(String kit, String boots, String hair, String tattoo, String sleeve) {
        setInitialAppearance(kit, boots, hair, tattoo, sleeve, "none", "middle", "natural");
    }

    public void setInitialAppearance(String kit, String boots, String hair, String tattoo,
            String sleeve, String accessories) {
        setInitialAppearance(kit, boots, hair, tattoo, sleeve, accessories, "middle", "natural");
    }

    public void setInitialAppearance(String kit, String boots, String hair, String tattoo,
            String sleeve, String accessories, String socks, String movement) {
        String[] values = {kit, sleeve, boots, socks, hair, tattoo, accessories, movement};
        for (int group = 0; group < ids.length; group++) {
            selected[group] = 0;
            for (int i = 0; i < ids[group].length; i++) {
                if (ids[group][i].equals(values[group])) {
                    selected[group] = i;
                    break;
                }
            }
            if (rows[group] != null) paintRow(group);
        }
        syncValues();
        refreshFigure();
    }

    private void addGroup(KxUi ui, String title, int type) {
        LinearLayout group = ui.section(title, null);
        rows[type] = ui.hbox();
        paintRow(type);
        HorizontalScrollView scroller = new HorizontalScrollView(getContext());
        scroller.setHorizontalScrollBarEnabled(false);
        scroller.setFillViewport(false);
        scroller.addView(rows[type], new HorizontalScrollView.LayoutParams(-2, -2));
        group.addView(scroller, new LayoutParams(-1, -2));
        options.addView(group, ui.margins(0, 0, 0, 8));
    }

    private void paintRow(int type) {
        LinearLayout row = rows[type];
        if (row == null) return;
        row.removeAllViews();
        for (int i = 0; i < labels[type].length; i++) {
            final int index = i;
            android.widget.Button button = uiRef.button(labels[type][i], selected[type] == i);
            button.setTextSize(13);
            if (selected[type] != i) {
                button.setBackground(uiRef.ripple(uiRef.rect(uiRef.PANEL2, 10, uiRef.LINE), 10));
                button.setTextColor(uiRef.MUTED);
            }
            button.setOnClickListener(v -> {
                selected[type] = index;
                syncValues();
                paintRow(type);
                refreshFigure();
                notifyChanged();
            });
            button.setMinWidth(uiRef.dp(96));
            LinearLayout.LayoutParams lp = new LayoutParams(-2, uiRef.dp(40));
            if (i > 0) lp.leftMargin = uiRef.dp(5);
            row.addView(button, lp);
        }
    }

    private void syncValues() {
        kitId = ids[0][selected[0]];
        sleeveId = ids[1][selected[1]];
        bootsId = ids[2][selected[2]];
        socksId = ids[3][selected[3]];
        hairId = ids[4][selected[4]];
        tattooId = ids[5][selected[5]];
        accessoriesId = ids[6][selected[6]];
        movementStyleId = ids[7][selected[7]];
    }

    private void refreshFigure() {
        if (figure != null) {
            if (figure.isReady()) {
                figure.setVisibility(View.VISIBLE);
                fallbackFigure.setVisibility(View.GONE);
                figure.setEditorAppearance(kitId, bootsId, hairId, sleeveId, socksId, movementStyleId);
            } else {
                figure.setVisibility(View.GONE);
                fallbackFigure.setVisibility(View.VISIBLE);
            }
        }
        if (fallbackFigure != null) {
            fallbackFigure.setAppearance(kitId, bootsId, hairId, sleeveId, socksId,
                    accessoriesId, !"none".equals(tattooId));
        }
    }

    private void notifyChanged() {
        if (listener != null) {
            listener.onAppearanceChanged(kitId, bootsId, hairId, tattooId,
                    sleeveId, accessoriesId, socksId, movementStyleId);
            listener.onAccessoriesChanged(accessoriesId);
        }
    }

    public String kitId() { return kitId; }
    public String bootsId() { return bootsId; }
    public String hairId() { return hairId; }
    public String tattooId() { return tattooId; }
    public String sleeveId() { return sleeveId; }
    public String accessoriesId() { return accessoriesId; }
    public String socksId() { return socksId; }
    public String movementStyleId() { return movementStyleId; }
}
