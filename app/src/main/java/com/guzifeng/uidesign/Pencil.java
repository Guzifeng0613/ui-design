package com.guzifeng.uidesign;

import android.content.*;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.util.DisplayMetrics;

/** OPPO Pad 5 Pro + Pencil 3 Pro. Both ColorOS paths use the same monotonic debounce. */
final class Pencil extends BroadcastReceiver {
    private static final String PRIMARY = "com.oplus.ipemanager.action.PENCIL_DOUBLE_CLICK";
    private static final String EXTRA = "com.oplus.pen.action.PENCIL_DOUBLE_CLICK";
    private static final String PERMISSION = "com.oplus.ipemanager.permission.receiver.DOUBLE_CLICK";
    private final Runnable toggle;
    private long last = -1000;
    private boolean active;
    Pencil(Runnable onDoubleTap) { toggle = onDoubleTap; }

    void attach(Context context) {
        if (active) return;
        IntentFilter filter = new IntentFilter(PRIMARY); filter.addAction(EXTRA);
        try {
            context.registerReceiver(this,filter,PERMISSION,null,Context.RECEIVER_EXPORTED);
            active = true;
        } catch (SecurityException | IllegalArgumentException ignored) {
            // Devices without the OEM service still have the keyboard and toolbar paths.
        }
    }
    void detach(Context context) {
        if (active) { context.unregisterReceiver(this); active = false; }
    }
    @Override public void onReceive(Context context, Intent intent) {
        if (PRIMARY.equals(intent.getAction()) || EXTRA.equals(intent.getAction())) toggle();
    }
    boolean key(KeyEvent e) {
        if (e.getKeyCode() != 718) return false;
        if (e.getAction() == KeyEvent.ACTION_DOWN && e.getRepeatCount() == 0) toggle();
        return true;
    }
    private void toggle() {
        long now = SystemClock.uptimeMillis();
        if (now-last < Interaction.DEBOUNCE_MS) return;
        last = now;
        toggle.run();
    }
    static boolean pen(int t) {
        return t == MotionEvent.TOOL_TYPE_STYLUS || t == MotionEvent.TOOL_TYPE_ERASER;
    }
    static boolean direct(int t) { return pen(t) || t == MotionEvent.TOOL_TYPE_MOUSE; }
    static boolean palm(MotionEvent e, int i, DisplayMetrics metrics) {
        int t = e.getToolType(i);
        if (direct(t)) return false;
        float dpi = metrics.xdpi > 0 ? metrics.xdpi : metrics.densityDpi;
        return Interaction.isPalm(t, Math.max(e.getTouchMajor(i),e.getTouchMinor(i)),dpi);
    }
}
