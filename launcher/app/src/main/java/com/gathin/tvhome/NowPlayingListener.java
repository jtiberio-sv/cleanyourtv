package com.gathin.tvhome;

import android.service.notification.NotificationListenerService;

/**
 * Does nothing with notifications. Android hands the media sessions (what plays and its title) only to an app with an
 * enabled notification listener, so this empty one is what lets NowPlaying read them for the Nave's right screen.
 * Off until `cmd notification allow_listener com.gathin.tvhome/.NowPlayingListener`.
 */
public final class NowPlayingListener extends NotificationListenerService {
}
