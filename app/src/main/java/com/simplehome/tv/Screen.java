package com.simplehome.tv;

import android.app.Activity;
import android.content.Intent;

/**
 * Base for screens that slide in over the one below (Settings, App Selection, the pickers, setup):
 * they slide in from the right while the screen underneath dims and shrinks back slightly,
 * and slide away again when you go back.
 */
public abstract class Screen extends Activity {

    /** Opens another screen with the slide-in animation. */
    static void open(Activity from, Intent intent) {
        from.startActivity(intent);
        from.overridePendingTransition(R.anim.screen_in, R.anim.screen_push);
    }

    @Override
    protected void onResume() {
        super.onResume();
        Ui.applyStatusBar(this);   // follow Settings › Customisation › status bar on every screen
    }

    /** The remote's arrows move the highlight the SimpleLauncher way (see Nav). */
    @Override
    public boolean dispatchKeyEvent(android.view.KeyEvent event) {
        if (Nav.handle(this, event)) return true;
        return super.dispatchKeyEvent(event);
    }

    @Override
    public void finish() {
        super.finish();
        overridePendingTransition(R.anim.screen_pop, R.anim.screen_out);
    }
}
