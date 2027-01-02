package app.shake.zero;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.LinearLayout;

/** A chain: bubbles under each other, and behind them paperclips from each one to the next. The shorter the messages, the longer and more slanted it gets. */
final class Clips extends LinearLayout {
    static final String BUBBLE = "bubble"; private final Paint k = new Paint(Paint.ANTI_ALIAS_FLAG); private final Path clip = new Path(); private final float d = getResources().getDisplayMetrics().density;
    Clips(Context c) {
        super(c); setOrientation(VERTICAL); k.setStyle(Paint.Style.STROKE); k.setStrokeCap(Paint.Cap.ROUND);
        clip.moveTo(39, 14.5f); clip.lineTo(17, 14.5f); clip.arcTo(new RectF(12.5f, 5.5f, 21.5f, 14.5f), 90, 180); clip.lineTo(45, 5.5f); clip.arcTo(new RectF(38.5f, 5.5f, 51.5f, 18.5f), 270, 180); clip.lineTo(11, 18.5f); clip.arcTo(new RectF(2.5f, 1.5f, 19.5f, 18.5f), 90, 180); clip.lineTo(40, 1.5f);
    }
    private RectF at(View row) { View b = row.findViewWithTag(BUBBLE); if (b == null) return null; float x = row.getLeft() + b.getLeft(), y = row.getTop() + b.getTop(); return new RectF(x, y, x + b.getWidth(), y + b.getHeight()); }
    @Override protected void dispatchDraw(Canvas c) {
        c.save(); c.scale(d, d); RectF a = null;
        for (int i = 0; i < getChildCount(); i++) {
            RectF b = at(getChildAt(i)); if (b == null) continue; b = new RectF(b.left / d, b.top / d, b.right / d, b.bottom / d); if (a != null) between(c, a, b); a = b;
        }
        c.restore(); super.dispatchDraw(c);
    }
    private void between(Canvas c, RectF a, RectF b) {
        boolean right = b.left + b.right >= a.left + a.right; float from = Math.max(a.left, b.left), to = Math.min(a.right, b.right), x1, x2, y1 = a.bottom - 8, y2 = b.top + 8;
        if (to - from < 100) { x1 = right ? a.right - 20 : a.left + 20; x2 = right ? b.left + 20 : b.right - 20; } else { float mid = (from + to) / 2, s = right ? 30 : -30; x1 = mid - s; x2 = mid + s; }
        float w = (float) Math.sqrt((x2 - x1) * (x2 - x1) + (y2 - y1) * (y2 - y1)) + 24; int n = Math.max(2, Math.round((w - 54) / 43) + 1); float step = (w - 54) / (n - 1);
        c.save(); c.translate((x1 + x2) / 2, (y1 + y2) / 2); c.rotate((float) Math.toDegrees(Math.atan2(y2 - y1, x2 - x1))); c.translate(-w / 2, -10);
        for (int i = 0; i < n; i++) { c.save(); c.translate(i * step, 0); c.rotate(i % 2 == 0 ? -7 : 7, 27, 10); k.setColor(0xff8a9199); k.setStrokeWidth(2.6f); c.drawPath(clip, k); k.setColor(0xfff2f4f6); k.setStrokeWidth(.9f); c.translate(0, -.5f); c.drawPath(clip, k); c.restore(); }
        c.restore();
    }
}
