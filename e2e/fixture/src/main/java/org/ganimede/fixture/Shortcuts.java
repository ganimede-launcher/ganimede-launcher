package org.ganimede.fixture;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ShortcutInfo;
import android.content.pm.ShortcutManager;
import android.graphics.drawable.Icon;

import java.util.List;

/**
 * Offers or withdraws a dynamic shortcut, as an app does when a page or a chat comes back (issue 274):
 * `am broadcast -n org.ganimede.fixture/.Shortcuts --es offer page_gone` (`--es withdraw page_gone`: gone again).
 */
public final class Shortcuts extends BroadcastReceiver {
    @Override public void onReceive(Context c, Intent i) {
        ShortcutManager shortcuts = c.getSystemService(ShortcutManager.class);
        String offer = i.getStringExtra("offer"), withdraw = i.getStringExtra("withdraw");
        if (offer != null) shortcuts.addDynamicShortcuts(List.of(new ShortcutInfo.Builder(c, offer).setShortLabel("Pagina vecchia")
                .setIcon(Icon.createWithResource(c, R.drawable.square_icon))
                .setIntent(new Intent(Intent.ACTION_VIEW).setClass(c, Open.class)).build()));
        if (withdraw != null) shortcuts.removeDynamicShortcuts(List.of(withdraw));
    }
}
