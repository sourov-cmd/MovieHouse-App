package dev.sourovstore.moviehouse.ui.player

import android.content.Context
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider
import com.google.android.gms.cast.framework.media.CastMediaControlIntent

/**
 * Cast setup (2026-12-02, the owner's word): the app casts to Google's Default Media
 * Receiver, which plays MP4, HLS and DASH itself — so MovieHouse needs no receiver app
 * of its own. The manifest names this class; the framework reads it at startup.
 */
class CastOptionsProvider : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions =
        CastOptions.Builder()
            .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
            .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider>? = null
}
