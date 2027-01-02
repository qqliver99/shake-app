package app.shake.zero;

import android.widget.FrameLayout;

/** Something that takes the whole screen: a Dual, the full-screen Timeline or the picture editor. */
abstract class Over extends FrameLayout {
    final Main m; Over(Main m) { super(m); this.m = m; setBackgroundColor(0xff000000); setClickable(true); }
    /** The back button. */
    abstract void back();
    /** It's being taken away. */
    void stop() {}
    /** Another app or screen is in front, or not any more. */
    void rest(boolean yes) {}
    void redraw() {}
    void jolt() {}
    void shake() {}
}
