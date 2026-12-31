package io.github.andreygladkov.inkbrowser

import org.mozilla.geckoview.GeckoSession.PermissionDelegate.ContentPermission

/** The sites shown with their trackers. The engine keeps them, but a page loaded right after a change still brings the answer before it, so the changes since the start of the app are kept here too. */
class TrackerExceptions(private val keep: (ContentPermission, Int) -> Unit) {
    private val changed = mutableMapOf<String, Boolean>()

    fun has(site: ContentPermission): Boolean = changed[site.uri] ?: (site.value == ContentPermission.VALUE_ALLOW)

    fun change(site: ContentPermission) {
        val isException = !has(site)
        changed[site.uri] = isException
        keep(site, if (isException) ContentPermission.VALUE_ALLOW else ContentPermission.VALUE_DENY)
    }
}
