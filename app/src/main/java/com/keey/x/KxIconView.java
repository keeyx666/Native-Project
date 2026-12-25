package com.keey.x;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RectF;
import android.view.View;

/** Ikon garis vektor (grid 24×24) untuk navigasi bergaya game. Tanpa aset gambar. */
public final class KxIconView extends View {
    private final Paint stroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint fill = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path path = new Path();
    private final RectF r = new RectF();
    private String name;

    public KxIconView(Context c, String name, int color) {
        super(c);
        this.name = name == null ? "" : name;
        stroke.setStyle(Paint.Style.STROKE);
        stroke.setStrokeCap(Paint.Cap.ROUND);
        stroke.setStrokeJoin(Paint.Join.ROUND);
        fill.setStyle(Paint.Style.FILL);
        setColor(color);
    }

    public void setColor(int color) {
        stroke.setColor(color);
        fill.setColor(color);
        invalidate();
    }

    public void setIcon(String name) {
        this.name = name == null ? "" : name;
        invalidate();
    }

    @Override protected void onDraw(Canvas c) {
        float s = Math.min(getWidth(), getHeight()) / 24f;
        if (s <= 0) return;
        c.save();
        c.translate((getWidth() - 24 * s) / 2f, (getHeight() - 24 * s) / 2f);
        c.scale(s, s);
        stroke.setStrokeWidth(1.8f);
        path.reset();
        switch (name) {
            // ---- ikon nav index.html: ◉ Ringkasan, orang Pemain, € Keuangan, ♞ Pelatih, ★ Sejarah
            case "drop":
                path.moveTo(12f, 3.2f);
                path.cubicTo(15.4f, 7.5f, 18f, 10.6f, 18f, 13.8f);
                path.cubicTo(18f, 17.1f, 15.3f, 19.8f, 12f, 19.8f);
                path.cubicTo(8.7f, 19.8f, 6f, 17.1f, 6f, 13.8f);
                path.cubicTo(6f, 10.6f, 8.6f, 7.5f, 12f, 3.2f);
                path.close();
                c.drawPath(path, stroke);
                c.drawLine(12f, 6f, 12f, 19f, stroke);
                break;
            case "ring":
                c.drawCircle(12f, 12f, 8.2f, stroke);
                c.drawCircle(12f, 12f, 4.6f, fill);
                break;
            case "person":
                c.drawCircle(12f, 7.5f, 4.2f, fill);
                path.moveTo(3.6f, 21f);
                path.cubicTo(3.6f, 16.4f, 7.4f, 13.4f, 12f, 13.4f);
                path.cubicTo(16.6f, 13.4f, 20.4f, 16.4f, 20.4f, 21f);
                path.close();
                c.drawPath(path, fill);
                break;
            case "euro": case "knight": case "starf": {
                String g = "euro".equals(name) ? "\u20AC" : "knight".equals(name) ? "\u265E" : "\u2605";
                fill.setTextAlign(Paint.Align.CENTER);
                fill.setTextSize(21f);
                fill.setFakeBoldText("euro".equals(name));
                Paint.FontMetrics fm = fill.getFontMetrics();
                c.drawText(g, 12f, 12f - (fm.ascent + fm.descent) / 2f, fill);
                break;
            }
            case "home":
                path.moveTo(3.5f, 11f); path.lineTo(12f, 4f); path.lineTo(20.5f, 11f);
                c.drawPath(path, stroke);
                path.reset();
                path.moveTo(6f, 9.5f); path.lineTo(6f, 20f); path.lineTo(18f, 20f); path.lineTo(18f, 9.5f);
                c.drawPath(path, stroke);
                r.set(10f, 14f, 14f, 20f); c.drawRect(r, stroke);
                break;
            case "club":
                path.moveTo(12f, 3f); path.lineTo(19.5f, 5.5f); path.lineTo(19.5f, 11.5f);
                path.cubicTo(19.5f, 16f, 16.5f, 19.2f, 12f, 21f);
                path.cubicTo(7.5f, 19.2f, 4.5f, 16f, 4.5f, 11.5f); path.lineTo(4.5f, 5.5f); path.close();
                c.drawPath(path, stroke);
                c.drawLine(12f, 7f, 12f, 17f, stroke);
                c.drawLine(8f, 11f, 16f, 11f, stroke);
                break;
            case "transfer":
                c.drawLine(4f, 8f, 18f, 8f, stroke);
                path.moveTo(14.5f, 4.5f); path.lineTo(18f, 8f); path.lineTo(14.5f, 11.5f);
                c.drawPath(path, stroke); path.reset();
                c.drawLine(20f, 16f, 6f, 16f, stroke);
                path.moveTo(9.5f, 12.5f); path.lineTo(6f, 16f); path.lineTo(9.5f, 19.5f);
                c.drawPath(path, stroke);
                break;
            case "dev":
                r.set(2.5f, 8.5f, 6f, 15.5f); c.drawRoundRect(r, 1f, 1f, stroke);
                r.set(18f, 8.5f, 21.5f, 15.5f); c.drawRoundRect(r, 1f, 1f, stroke);
                r.set(6f, 6.5f, 8.5f, 17.5f); c.drawRoundRect(r, 1f, 1f, stroke);
                r.set(15.5f, 6.5f, 18f, 17.5f); c.drawRoundRect(r, 1f, 1f, stroke);
                c.drawLine(8.5f, 12f, 15.5f, 12f, stroke);
                break;
            case "finance":
                c.drawLine(3.5f, 20.5f, 20.5f, 20.5f, stroke);
                r.set(5f, 13f, 8f, 20.5f); c.drawRect(r, stroke);
                r.set(10.5f, 9f, 13.5f, 20.5f); c.drawRect(r, stroke);
                r.set(16f, 5f, 19f, 20.5f); c.drawRect(r, stroke);
                break;
            case "coach":
                r.set(6.5f, 2.5f, 17.5f, 21.5f); c.drawRoundRect(r, 2.5f, 2.5f, stroke);
                c.drawCircle(12f, 9.5f, 2.6f, stroke);
                path.moveTo(8.2f, 17.5f); path.cubicTo(9f, 14.5f, 15f, 14.5f, 15.8f, 17.5f);
                c.drawPath(path, stroke);
                break;
            case "season":
            case "trophy":
                path.moveTo(7f, 4f); path.lineTo(17f, 4f); path.lineTo(17f, 9f);
                path.cubicTo(17f, 12.5f, 14.8f, 14.5f, 12f, 14.5f);
                path.cubicTo(9.2f, 14.5f, 7f, 12.5f, 7f, 9f); path.close();
                c.drawPath(path, stroke); path.reset();
                path.moveTo(7f, 6f); path.lineTo(4f, 6f); path.cubicTo(4f, 9f, 5.5f, 10.5f, 7.4f, 10.8f);
                c.drawPath(path, stroke); path.reset();
                path.moveTo(17f, 6f); path.lineTo(20f, 6f); path.cubicTo(20f, 9f, 18.5f, 10.5f, 16.6f, 10.8f);
                c.drawPath(path, stroke);
                c.drawLine(12f, 14.5f, 12f, 18f, stroke);
                r.set(8f, 18f, 16f, 20.8f); c.drawRect(r, stroke);
                break;
            case "editor":
                path.moveTo(4f, 20f); path.lineTo(5f, 15.5f); path.lineTo(15.5f, 5f); path.lineTo(19f, 8.5f);
                path.lineTo(8.5f, 19f); path.close();
                c.drawPath(path, stroke);
                c.drawLine(13.5f, 7f, 17f, 10.5f, stroke);
                break;
            case "settings": {
                c.drawCircle(12f, 12f, 3f, stroke);
                for (int i = 0; i < 8; i++) {
                    double ang = Math.PI * i / 4.0;
                    float x1 = 12f + (float) Math.cos(ang) * 6.2f, y1 = 12f + (float) Math.sin(ang) * 6.2f;
                    float x2 = 12f + (float) Math.cos(ang) * 8.8f, y2 = 12f + (float) Math.sin(ang) * 8.8f;
                    c.drawLine(x1, y1, x2, y2, stroke);
                }
                c.drawCircle(12f, 12f, 6.2f, stroke);
                break;
            }
            case "rotate":
                r.set(8f, 3f, 16f, 15f); c.drawRoundRect(r, 1.5f, 1.5f, stroke);
                r.set(5f, 15.5f, 19f, 21f); c.drawRoundRect(r, 1.5f, 1.5f, stroke);
                path.moveTo(19.5f, 6f); path.cubicTo(21f, 8f, 21f, 10.5f, 19.5f, 12.5f);
                c.drawPath(path, stroke); path.reset();
                path.moveTo(18f, 11.8f); path.lineTo(19.5f, 12.5f); path.lineTo(20.2f, 11f);
                c.drawPath(path, stroke);
                break;
            case "export":
                c.drawLine(12f, 3.5f, 12f, 14.5f, stroke);
                path.moveTo(7.5f, 10f); path.lineTo(12f, 14.5f); path.lineTo(16.5f, 10f);
                c.drawPath(path, stroke); path.reset();
                path.moveTo(4f, 15f); path.lineTo(4f, 20f); path.lineTo(20f, 20f); path.lineTo(20f, 15f);
                c.drawPath(path, stroke);
                break;
            case "open":
                path.moveTo(3.5f, 6f); path.lineTo(9.5f, 6f); path.lineTo(11.5f, 8f); path.lineTo(20.5f, 8f);
                path.lineTo(20.5f, 19f); path.lineTo(3.5f, 19f); path.close();
                c.drawPath(path, stroke);
                break;
            case "back":
                path.moveTo(15f, 4.5f); path.lineTo(7.5f, 12f); path.lineTo(15f, 19.5f);
                c.drawPath(path, stroke);
                break;
            case "music":
                c.drawCircle(12f, 12f, 8.5f, stroke);
                c.drawCircle(12f, 12f, 2.4f, fill);
                c.drawCircle(12f, 12f, 5f, stroke);
                break;
            case "menu":
                for (int i = 0; i < 3; i++) for (int j = 0; j < 3; j++) c.drawCircle(6f + i * 6f, 6f + j * 6f, 1.5f, fill);
                break;
            case "coin":
                c.drawCircle(12f, 12f, 8.5f, stroke);
                path.moveTo(15f, 8.3f); path.cubicTo(11f, 6.2f, 8f, 8.5f, 8f, 12f);
                path.cubicTo(8f, 15.5f, 11f, 17.8f, 15f, 15.7f);
                c.drawPath(path, stroke);
                c.drawLine(7f, 10.8f, 12.5f, 10.8f, stroke);
                c.drawLine(7f, 13.2f, 12.5f, 13.2f, stroke);
                break;
            case "save":
                path.moveTo(4f, 4f); path.lineTo(16.5f, 4f); path.lineTo(20f, 7.5f); path.lineTo(20f, 20f);
                path.lineTo(4f, 20f); path.close();
                c.drawPath(path, stroke);
                r.set(8f, 4f, 15f, 9f); c.drawRect(r, stroke);
                r.set(7f, 13f, 17f, 20f); c.drawRect(r, stroke);
                break;
            case "calendar":
                r.set(3.5f, 5.5f, 20.5f, 20.5f); c.drawRoundRect(r, 1.5f, 1.5f, stroke);
                c.drawLine(3.5f, 10f, 20.5f, 10f, stroke);
                c.drawLine(8f, 3.5f, 8f, 7f, stroke);
                c.drawLine(16f, 3.5f, 16f, 7f, stroke);
                break;
            case "star":
                path.moveTo(12f, 3.5f); path.lineTo(14.6f, 9f); path.lineTo(20.5f, 9.6f); path.lineTo(16f, 13.6f);
                path.lineTo(17.3f, 19.5f); path.lineTo(12f, 16.5f); path.lineTo(6.7f, 19.5f); path.lineTo(8f, 13.6f);
                path.lineTo(3.5f, 9.6f); path.lineTo(9.4f, 9f); path.close();
                c.drawPath(path, stroke);
                break;
            case "pitch":
                r.set(4f, 3f, 20f, 21f); c.drawRect(r, stroke);
                c.drawLine(4f, 12f, 20f, 12f, stroke);
                c.drawCircle(12f, 12f, 3f, stroke);
                r.set(8.5f, 3f, 15.5f, 6.5f); c.drawRect(r, stroke);
                r.set(8.5f, 17.5f, 15.5f, 21f); c.drawRect(r, stroke);
                break;
            // ---- ikon pemutar musik (putih, digambar vektor: tidak bergantung font/emoji)
            case "prev":
                r.set(5.5f, 5f, 7.8f, 19f); c.drawRect(r, fill);
                path.moveTo(19f, 5f); path.lineTo(9f, 12f); path.lineTo(19f, 19f); path.close();
                c.drawPath(path, fill);
                break;
            case "next":
                r.set(16.2f, 5f, 18.5f, 19f); c.drawRect(r, fill);
                path.moveTo(5f, 5f); path.lineTo(15f, 12f); path.lineTo(5f, 19f); path.close();
                c.drawPath(path, fill);
                break;
            case "play":
                path.moveTo(7.5f, 4.5f); path.lineTo(19f, 12f); path.lineTo(7.5f, 19.5f); path.close();
                c.drawPath(path, fill);
                break;
            case "pause":
                r.set(6f, 4.5f, 10.2f, 19.5f); c.drawRoundRect(r, 1f, 1f, fill);
                r.set(13.8f, 4.5f, 18f, 19.5f); c.drawRoundRect(r, 1f, 1f, fill);
                break;
            case "stop":
                r.set(6f, 6f, 18f, 18f); c.drawRoundRect(r, 1.5f, 1.5f, fill);
                break;
            case "shuffle":
                path.moveTo(3f, 7f); path.lineTo(8f, 7f); path.lineTo(16f, 17f); path.lineTo(20f, 17f);
                c.drawPath(path, stroke); path.reset();
                path.moveTo(3f, 17f); path.lineTo(8f, 17f); path.lineTo(10.4f, 14f);
                c.drawPath(path, stroke); path.reset();
                path.moveTo(13.6f, 10f); path.lineTo(16f, 7f); path.lineTo(20f, 7f);
                c.drawPath(path, stroke); path.reset();
                path.moveTo(17.5f, 4.5f); path.lineTo(20f, 7f); path.lineTo(17.5f, 9.5f);
                c.drawPath(path, stroke); path.reset();
                path.moveTo(17.5f, 14.5f); path.lineTo(20f, 17f); path.lineTo(17.5f, 19.5f);
                c.drawPath(path, stroke);
                break;
            case "repeat":
                path.moveTo(4f, 11f); path.lineTo(4f, 8f); path.quadTo(4f, 6f, 6f, 6f); path.lineTo(19f, 6f);
                c.drawPath(path, stroke); path.reset();
                path.moveTo(16.5f, 3.5f); path.lineTo(19f, 6f); path.lineTo(16.5f, 8.5f);
                c.drawPath(path, stroke); path.reset();
                path.moveTo(20f, 13f); path.lineTo(20f, 16f); path.quadTo(20f, 18f, 18f, 18f); path.lineTo(5f, 18f);
                c.drawPath(path, stroke); path.reset();
                path.moveTo(7.5f, 15.5f); path.lineTo(5f, 18f); path.lineTo(7.5f, 20.5f);
                c.drawPath(path, stroke);
                break;
            case "seq":
                c.drawLine(4f, 12f, 19f, 12f, stroke);
                path.moveTo(14f, 7f); path.lineTo(19f, 12f); path.lineTo(14f, 17f);
                c.drawPath(path, stroke);
                break;
            case "vol":
                path.moveTo(4f, 9.5f); path.lineTo(8f, 9.5f); path.lineTo(13f, 5f); path.lineTo(13f, 19f);
                path.lineTo(8f, 14.5f); path.lineTo(4f, 14.5f); path.close();
                c.drawPath(path, fill);
                r.set(8f, 8f, 17f, 16f); c.drawArc(r, -50f, 100f, false, stroke);
                r.set(5f, 5f, 21f, 19f); c.drawArc(r, -50f, 100f, false, stroke);
                break;
            case "volmute":
                path.moveTo(4f, 9.5f); path.lineTo(8f, 9.5f); path.lineTo(13f, 5f); path.lineTo(13f, 19f);
                path.lineTo(8f, 14.5f); path.lineTo(4f, 14.5f); path.close();
                c.drawPath(path, fill);
                c.drawLine(16f, 9f, 21f, 15f, stroke);
                c.drawLine(21f, 9f, 16f, 15f, stroke);
                break;
            case "close":
                stroke.setStrokeWidth(2.2f);
                c.drawLine(6f, 6f, 18f, 18f, stroke);
                c.drawLine(18f, 6f, 6f, 18f, stroke);
                break;
            case "power":
                stroke.setStrokeWidth(2.4f);
                r.set(5.5f, 5.5f, 18.5f, 18.5f); c.drawArc(r, -50f, 280f, false, stroke);
                c.drawLine(12f, 3.5f, 12f, 12f, stroke);
                break;
            case "launch":
                stroke.setStrokeWidth(2.2f);
                path.moveTo(10f, 5f); path.lineTo(5f, 5f); path.lineTo(5f, 19f); path.lineTo(19f, 19f); path.lineTo(19f, 14f);
                c.drawPath(path, stroke); path.reset();
                c.drawLine(11f, 13f, 20f, 4f, stroke);
                path.moveTo(14f, 4f); path.lineTo(20f, 4f); path.lineTo(20f, 10f);
                c.drawPath(path, stroke);
                break;
            case "yt":
                r.set(2.5f, 5.5f, 21.5f, 18.5f); c.drawRoundRect(r, 4.5f, 4.5f, stroke);
                path.moveTo(10f, 9f); path.lineTo(15.5f, 12f); path.lineTo(10f, 15f); path.close();
                c.drawPath(path, fill);
                break;
            case "video": case "videooff":
                r.set(2.5f, 6.5f, 15f, 17.5f); c.drawRoundRect(r, 2.5f, 2.5f, stroke);
                path.moveTo(15f, 10.5f); path.lineTo(21.5f, 7f); path.lineTo(21.5f, 17f); path.lineTo(15f, 13.5f); path.close();
                c.drawPath(path, fill);
                if ("videooff".equals(name)) { stroke.setStrokeWidth(2.4f); c.drawLine(4f, 20f, 20f, 4f, stroke); }
                break;
            case "bt":
                path.moveTo(7f, 7.5f); path.lineTo(16.5f, 16.5f); path.lineTo(12f, 21f); path.lineTo(12f, 3f);
                path.lineTo(16.5f, 7.5f); path.lineTo(7f, 16.5f);
                c.drawPath(path, stroke);
                break;
            case "bt":
                // Generic Bluetooth audio route.
                path.moveTo(12f, 2.5f); path.lineTo(12f, 21.5f);
                path.moveTo(7f, 7f); path.lineTo(17f, 17f);
                path.moveTo(7f, 17f); path.lineTo(17f, 7f);
                path.moveTo(12f, 2.5f); path.lineTo(18f, 7.5f); path.lineTo(8f, 16.5f);
                path.lineTo(12f, 21.5f); path.lineTo(18f, 16.5f); path.lineTo(8f, 7.5f);
                c.drawPath(path, stroke);
                break;
            case "bt_salon":
                // Bluetooth mark beside a large PA/salon speaker cabinet.
                path.moveTo(2f, 7f); path.lineTo(6.5f, 11f); path.lineTo(2f, 15f);
                path.moveTo(4.5f, 3f); path.lineTo(4.5f, 21f); path.lineTo(8f, 17f);
                path.lineTo(8f, 7f); path.close();
                c.drawPath(path, stroke);
                r.set(10f, 3f, 22.5f, 21f); c.drawRoundRect(r, 2f, 2f, stroke);
                c.drawCircle(16.2f, 8f, 2.2f, stroke);
                c.drawCircle(16.2f, 15.8f, 3.3f, stroke);
                break;
            case "bt_headset":
                // Bluetooth mark with headset cups.
                path.moveTo(7f, 7.5f); path.lineTo(16.5f, 16.5f); path.lineTo(12f, 21f); path.lineTo(12f, 3f);
                path.lineTo(16.5f, 7.5f); path.lineTo(7f, 16.5f); c.drawPath(path, stroke);
                r.set(1.5f, 11f, 6f, 18f); c.drawRoundRect(r, 1.5f, 1.5f, fill);
                r.set(18f, 11f, 22.5f, 18f); c.drawRoundRect(r, 1.5f, 1.5f, fill);
                break;
            case "bt_speaker":
                // Bluetooth mark beside a compact loudspeaker.
                path.moveTo(3f, 7.5f); path.lineTo(9f, 12f); path.lineTo(3f, 16.5f);
                path.moveTo(6f, 4f); path.lineTo(6f, 20f); path.lineTo(10f, 16f); path.lineTo(10f, 8f); path.close();
                c.drawPath(path, stroke);
                r.set(13f, 5f, 21f, 19f); c.drawRoundRect(r, 2f, 2f, stroke);
                c.drawCircle(17f, 12f, 2.5f, stroke);
                break;
            case "bt_tws":
                // True-wireless earbuds: Bluetooth mark plus two separate earbud pods.
                path.moveTo(2.5f, 7f); path.lineTo(7f, 11f); path.lineTo(2.5f, 15f);
                path.moveTo(5f, 3.5f); path.lineTo(5f, 20.5f); path.lineTo(9f, 16.5f);
                path.lineTo(9f, 7.5f); path.close();
                c.drawPath(path, stroke);
                r.set(11f, 5f, 16f, 13f); c.drawRoundRect(r, 2.4f, 2.4f, stroke);
                r.set(17f, 11f, 22f, 19f); c.drawRoundRect(r, 2.4f, 2.4f, stroke);
                c.drawCircle(13.5f, 8f, 0.8f, fill);
                c.drawCircle(19.5f, 14f, 0.8f, fill);
                break;
            case "headset":
                r.set(4f, 3.5f, 20f, 19.5f); c.drawArc(r, 180f, 180f, false, stroke);
                r.set(3.5f, 11.5f, 7.5f, 19f); c.drawRoundRect(r, 1.5f, 1.5f, fill);
                r.set(16.5f, 11.5f, 20.5f, 19f); c.drawRoundRect(r, 1.5f, 1.5f, fill);
                break;
            case "speaker":
                r.set(6.5f, 3f, 17.5f, 21f); c.drawRoundRect(r, 3f, 3f, stroke);
                c.drawCircle(12f, 8f, 1.6f, fill);
                c.drawCircle(12f, 14.8f, 3.2f, stroke);
                break;
            case "battery":
                r.set(2.5f, 7f, 19f, 17f); c.drawRoundRect(r, 2f, 2f, stroke);
                r.set(20.2f, 10f, 22f, 14f); c.drawRect(r, fill);
                r.set(4.8f, 9.3f, 14.5f, 14.7f); c.drawRoundRect(r, 0.8f, 0.8f, fill);
                break;
            default:
                c.drawCircle(12f, 12f, 3f, fill);
                break;
        }
        c.restore();
    }
}
