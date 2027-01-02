package app.shake.zero;

import android.graphics.*;
import android.media.*;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.io.*;

/** The audio recorder, like the Sound Recorder that came with Android 2.0. It writes WAV: every phone, SHAKE!! and the Mac can play that. */
class Record extends Over {
    interface Done { void made(File f); }
    private static final int MOST = 120; private static final int[] RATES = {16000, 22050, 11025, 8000, 44100};
    private final Handler hand = new Handler(); private final File file; private final Done done; private final TextView time, word; private final ImageView led; private final ImageButton rec, play, stop; private final Button use; private final Meter meter;
    private volatile boolean on; private volatile int loud; private volatile long bytes; private int rate; private Thread job; private MediaPlayer sound; private boolean used;
    Record(Main m, File file, Done done) {
        super(m); this.file = file; this.done = done; TextView t = Look.pad(Look.text(m, "Record audio", 14, -1, true), 6, 0, 6, 0); t.setShadowLayer(3, 0, 0, 0xbb000000); t.setGravity(Gravity.CENTER_VERTICAL); t.setBackgroundResource(R.drawable.title_bar);
        time = Look.text(m, "0:00", 56, -1, false); time.setGravity(Gravity.CENTER); led = Look.size(Look.image(m, R.drawable.rec_idle_led), 12, 12, 0); word = Look.gap(Look.size(Look.text(m, "", 18, -1, false), Look.WRAP, Look.WRAP, 0), 8, 0, 0, 0); LinearLayout says = Look.box(m, false, led, word); says.setGravity(Gravity.CENTER);
        LinearLayout mid = Look.box(m, true, time, says, Look.gap(Look.size(meter = new Meter(m), 200, 80, 0), 0, 24, 0, 0)); mid.setGravity(Gravity.CENTER); mid.setBackgroundResource(R.drawable.rec_gradient_bg);
        rec = key(R.drawable.rec_record, "Record", () -> start()); play = key(R.drawable.rec_play, "Play", () -> play()); stop = key(R.drawable.rec_stop, "Stop", () -> halt()); use = Look.button(m, "Put in", () -> { halt(); if (bytes == 0) return; used = true; m.over(null); done.made(file); });
        LinearLayout keys = Look.pad(Look.box(m, false, rec, play, stop), 4, 4, 4, 0), low = Look.pad(Look.box(m, false, Look.size(use, 0, Look.WRAP, 1), Look.size(Look.button(m, "Cancel", () -> back()), 0, Look.WRAP, 1)), 4, 5, 4, 0); low.setBackgroundResource(R.drawable.bottom_bar); keys.setBackgroundColor(0xff000000);
        addView(Look.box(m, true, Look.size(t, Look.FILL, 25, 0), Look.size(mid, Look.FILL, 0, 1), keys, low), new LayoutParams(Look.FILL, Look.FILL)); show();
    }
    private ImageButton key(int icon, String label, Runnable go) { ImageButton b = new ImageButton(m); b.setImageResource(icon); b.setColorFilter(icon == R.drawable.rec_record ? 0xffcc0000 : 0xff404040, PorterDuff.Mode.SRC_ATOP); b.setBackgroundResource(R.drawable.btn_default); b.setContentDescription(label); b.setOnClickListener(v -> go.run()); return Look.size(b, 0, 56, 1); }
    private static String clock(long s) { return s / 60 + (s % 60 < 10 ? ":0" : ":") + s % 60; }
    private long length() { return rate == 0 ? 0 : bytes / (2L * rate); }
    private void able(View v, boolean yes) { v.setEnabled(yes); v.setFocusable(yes); if (v instanceof ImageButton) ((ImageButton) v).setAlpha(yes ? 255 : 80); else ((Button) v).setTextColor(yes ? 0xff000000 : 0xff909090); }
    private void show() {
        boolean has = bytes > 0 && !on; able(rec, !on && sound == null); able(play, has && sound == null); able(stop, on || sound != null); able(use, has); led.setImageResource(on ? R.drawable.rec_recording_led : R.drawable.rec_idle_led); led.setVisibility(on ? VISIBLE : GONE);
        word.setText(on ? "Recording" : sound != null ? "Playing" : has ? "Recorded. Listen, or put it in." : "Press the circle to record."); tick();
    }
    private final Runnable again = new Runnable() { @Override public void run() { tick(); } };
    private void tick() {
        hand.removeCallbacks(again); long s = length(); if (sound != null) try { s = sound.getCurrentPosition() / 1000; } catch (IllegalStateException ignored) {} time.setText(clock(s)); meter.invalidate(); if (on || sound != null) hand.postDelayed(again, 70);
    }
    private AudioRecord mic() {
        for (int r : RATES) try { int n = AudioRecord.getMinBufferSize(r, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT); if (n <= 0) continue; AudioRecord a = new AudioRecord(MediaRecorder.AudioSource.MIC, r, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(n, r)); if (a.getState() == AudioRecord.STATE_INITIALIZED) { rate = r; return a; } a.release(); } catch (RuntimeException ignored) {} // half a second of room
        return null;
    }
    private void start() {
        if (on || !New.mayHear(m)) return; quiet(); bytes = 0; loud = 0; final AudioRecord a = mic(); boolean ok = a != null; if (ok) try { a.startRecording(); ok = a.getRecordingState() == AudioRecord.RECORDSTATE_RECORDING; } catch (IllegalStateException e) { ok = false; }
        if (!ok) { if (a != null) a.release(); show(); m.say("Couldn't use the microphone. Another app might have it."); return; }
        final int hz = rate; on = true; job = new Thread(() -> {
            String bad = null; RandomAccessFile f = null;
            try {
                f = new RandomAccessFile(file, "rw"); f.setLength(0); f.write(new byte[44]); byte[] b = new byte[hz / 10 / 2 * 2]; long all = 0;
                while (on && all < 2L * hz * MOST) { int n = a.read(b, 0, b.length); if (n <= 0) { bad = "The microphone stopped."; break; } int top = 0; for (int i = 0; i + 1 < n; i += 2) top = Math.max(top, Math.abs((short) (b[i] & 255 | b[i + 1] << 8))); loud = top; f.write(b, 0, n); bytes = all += n; }
                f.seek(0); f.write(head(hz, (int) all));
            } catch (IOException e) { bad = "There's no room left on this phone."; bytes = 0; } finally { try { a.stop(); } catch (IllegalStateException ignored) {} a.release(); if (f != null) try { f.close(); } catch (IOException ignored) {} }
            final String why = bad; on = false; loud = 0; hand.post(() -> { if (why != null) m.say(why); show(); });
        }, "record"); job.start(); show();
    }
    private static byte[] head(int hz, int n) { java.nio.ByteBuffer b = java.nio.ByteBuffer.allocate(44).order(java.nio.ByteOrder.LITTLE_ENDIAN); b.putInt(0x46464952).putInt(36 + n).putInt(0x45564157).putInt(0x20746d66).putInt(16).putShort((short) 1).putShort((short) 1).putInt(hz).putInt(2 * hz).putShort((short) 2).putShort((short) 16).putInt(0x61746164).putInt(n); return b.array(); }
    private void quiet() { if (sound != null) { sound.release(); sound = null; } }
    private void halt() { quiet(); on = false; if (job != null) { try { job.join(3000); } catch (InterruptedException ignored) {} job = null; } show(); }
    private void play() {
        quiet(); try { sound = new MediaPlayer(); FileInputStream f = new FileInputStream(file); try { sound.setDataSource(f.getFD()); } finally { f.close(); } sound.setOnCompletionListener(p -> { quiet(); show(); }); sound.prepare(); sound.start(); } catch (Exception e) { quiet(); m.say("Couldn't play it."); } show();
    }
    @Override void back() { m.over(null); }
    @Override void rest(boolean yes) { if (yes) halt(); }
    @Override void stop() { halt(); hand.removeCallbacksAndMessages(null); if (!used) file.delete(); }

    /** The needle moves as it did in the real one. */
    private class Meter extends View {
        private final Bitmap back = BitmapFactory.decodeResource(getResources(), R.drawable.rec_vumeter); private final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG); private double at;
        Meter(Main m) { super(m); }
        @Override protected void onDraw(Canvas c) {
            float u = getResources().getDisplayMetrics().density, w = getWidth(), h = getHeight(), x = w / 2, y = h - 13 * u, l = h * .8f; p.setColor(-1); c.drawBitmap(back, null, new RectF(0, 0, w, w * back.getHeight() / back.getWidth()), p);
            double a = Math.PI / 8, b = a + Math.PI * .75 * loud / 32768; at = b > at ? b : Math.max(a, Math.max(b, at - .18)); float dx = (float) (Math.cos(at) * l), dy = (float) (Math.sin(at) * l); p.setStrokeWidth(2 * u);
            p.setColor(0x3c000000); c.drawLine(x + 2 * u - dx, y + 2 * u - dy, x + 2 * u, y + 2 * u, p); c.drawCircle(x + 2 * u, y + 2 * u, 3.5f * u, p); p.setColor(0xffee0000); c.drawLine(x - dx, y - dy, x, y, p); c.drawCircle(x, y, 3.5f * u, p);
        }
    }
}
