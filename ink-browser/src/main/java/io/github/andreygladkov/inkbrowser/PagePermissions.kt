package io.github.andreygladkov.inkbrowser

import android.Manifest
import io.github.andreygladkov.inkbrowser.prompts.PagePrompts
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PermissionDelegate
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission
import org.mozilla.geckoview.GeckoSession.PermissionDelegate.MediaSource

/** Of all a site may ask to be allowed, only the location, the camera and the microphone are put to the reader; the rest is refused, as the engine does by itself. */
class PagePermissions(private val location: SiteLocation, private val prompts: PagePrompts, private val askAndroid: ((Boolean) -> Unit) -> Unit, private val askAndroidForMedia: (List<String>, (Boolean) -> Unit) -> Unit, private val onAnswered: () -> Unit) : PermissionDelegate {
    private val waiting = mutableMapOf<String, MutableList<GeckoResult<Int>>>()

    /**
     * The engine keeps the answer but asks again each time, and leaves it to the browser to repeat what was answered before.
     * It keeps a refusal by Android as one by the reader, so Android is asked before the engine gets its answer.
     */
    override fun onContentPermissionRequest(session: GeckoSession, permission: ContentPermission): GeckoResult<Int>? {
        if (permission.permission != SiteLocation.GEOLOCATION) return super.onContentPermissionRequest(session, permission)
        val result = GeckoResult<Int>()
        val alike = waiting[permission.uri]
        if (alike != null) alike += result
        else {
            waiting[permission.uri] = mutableListOf(result)
            decide(permission.uri)
        }
        return result
    }

    private fun decide(site: String) {
        val before = location.isAllowed(site)
        when {
            before == false -> answer(site, ContentPermission.VALUE_DENY)
            before == true && location.isGranted() -> answer(site, ContentPermission.VALUE_ALLOW)
            before == true -> allow(site)
            else -> prompts.askToAllow(site, R.string.location_ask) { reply ->
                when (reply) {
                    PagePrompts.Answer.YES -> allow(site)
                    PagePrompts.Answer.NO -> answer(site, ContentPermission.VALUE_DENY)
                    PagePrompts.Answer.DROPPED -> answer(site, ContentPermission.VALUE_PROMPT)
                }
            }
        }
    }

    private fun allow(site: String) = askAndroid { isGranted -> answer(site, if (isGranted) ContentPermission.VALUE_ALLOW else ContentPermission.VALUE_PROMPT) }

    private fun answer(site: String, value: Int) {
        location.remember(site, value)
        waiting.remove(site)?.forEach { it.complete(value) }
        onAnswered()
    }

    /** The engine asks for the exact place only, while the reader may have given Android the approximate one. */
    override fun onAndroidPermissionsRequest(session: GeckoSession, permissions: Array<String>?, callback: PermissionDelegate.Callback) {
        val asked = permissions.orEmpty().toList()
        if (asked.isNotEmpty() && MEDIA.containsAll(asked)) return askAndroidForMedia(asked) { isGranted -> if (isGranted) callback.grant() else callback.reject() }
        val isLocation = permissions?.all { it == Manifest.permission.ACCESS_FINE_LOCATION || it == Manifest.permission.ACCESS_COARSE_LOCATION } == true
        if (isLocation && location.isGranted()) callback.grant() else callback.reject()
    }

    /** Asked each time, as the engine keeps no answer to this. Android's own question comes before it. */
    override fun onMediaPermissionRequest(session: GeckoSession, uri: String, video: Array<MediaSource>?, audio: Array<MediaSource>?, callback: PermissionDelegate.MediaCallback) {
        val camera = video?.firstOrNull { it.source == MediaSource.SOURCE_CAMERA }
        val microphone = audio?.firstOrNull { it.source == MediaSource.SOURCE_MICROPHONE }
        val isMissing = !video.isNullOrEmpty() && camera == null || !audio.isNullOrEmpty() && microphone == null
        if (isMissing || camera == null && microphone == null) return callback.reject()
        val question = when {
            microphone == null -> R.string.camera_ask
            camera == null -> R.string.microphone_ask
            else -> R.string.camera_and_microphone_ask
        }
        prompts.askToAllow(uri, question) { reply -> if (reply == PagePrompts.Answer.YES) callback.grant(camera, microphone) else callback.reject() }
    }

    private companion object {
        val MEDIA = setOf(Manifest.permission.CAMERA, Manifest.permission.RECORD_AUDIO)
    }
}
