package cz.darkwest.ellie;

import android.content.Context;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.widget.ListView;

/** ListView, ve kterem jde radek odtahnout do strany (smazani). */
public class SwipeListView extends ListView {
    public interface OnSwipe { void swiped(int position); }

    private final int slop;
    private OnSwipe onSwipe;
    private float downX, downY;
    private int downPos = INVALID_POSITION;
    private View child;
    private boolean swiping;

    public SwipeListView(Context c) {
        super(c);
        slop = ViewConfiguration.get(c).getScaledTouchSlop();
    }

    public void setOnSwipe(OnSwipe s) { onSwipe = s; }

    @Override
    public boolean onInterceptTouchEvent(MotionEvent ev) {
        if (ev.getActionMasked() == MotionEvent.ACTION_DOWN) start(ev);
        else if (ev.getActionMasked() == MotionEvent.ACTION_MOVE && check(ev)) return true;
        return super.onInterceptTouchEvent(ev);
    }

    private void start(MotionEvent ev) {
        downX = ev.getX(); downY = ev.getY(); swiping = false;
        downPos = pointToPosition((int) downX, (int) downY);
        child = downPos == INVALID_POSITION || !getAdapter().isEnabled(downPos) ? null
                : getChildAt(downPos - getFirstVisiblePosition());
    }

    private boolean check(MotionEvent ev) {
        if (swiping) return true;
        if (child == null) return false;
        float dx = ev.getX() - downX, dy = ev.getY() - downY;
        if (Math.abs(dx) > slop * 2 && Math.abs(dx) > Math.abs(dy) * 2) {
            swiping = true;
            MotionEvent cancel = MotionEvent.obtain(ev);
            cancel.setAction(MotionEvent.ACTION_CANCEL);
            super.onTouchEvent(cancel); // zrusi klepnuti a zvyrazneni radku
            cancel.recycle();
            getParent().requestDisallowInterceptTouchEvent(true);
        }
        return swiping;
    }

    @Override
    public boolean onTouchEvent(MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case MotionEvent.ACTION_DOWN: start(ev); break;
            case MotionEvent.ACTION_MOVE:
                if (check(ev)) {
                    float dx = ev.getX() - downX;
                    child.setTranslationX(dx);
                    child.setAlpha(Math.max(0.2f, 1 - Math.abs(dx) / getWidth()));
                    return true;
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (swiping) {
                    final View v = child;
                    final int pos = downPos;
                    float dx = ev.getX() - downX;
                    swiping = false; child = null;
                    if (ev.getActionMasked() == MotionEvent.ACTION_UP && Math.abs(dx) > getWidth() * 0.35f) {
                        v.animate().translationX(Math.signum(dx) * getWidth()).alpha(0).setDuration(150)
                                .withEndAction(() -> {
                                    v.setTranslationX(0); v.setAlpha(1);
                                    if (onSwipe != null) onSwipe.swiped(pos);
                                }).start();
                    } else {
                        v.animate().translationX(0).alpha(1).setDuration(150).start();
                    }
                    return true;
                }
                break;
        }
        return super.onTouchEvent(ev);
    }
}
