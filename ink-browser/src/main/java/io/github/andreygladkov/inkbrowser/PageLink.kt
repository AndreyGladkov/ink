package io.github.andreygladkov.inkbrowser

import org.json.JSONObject
import org.mozilla.geckoview.WebExtension

/** The way to the page of a tab: Ink Display inside it finds what scrolls there, turns it and tells its place. */
class PageLink(private val greeting: () -> JSONObject, private val onPosition: (PagePosition?) -> Unit) : WebExtension.MessageDelegate {
    private var port: WebExtension.Port? = null

    override fun onConnect(connected: WebExtension.Port) {
        port = connected
        connected.setDelegate(object : WebExtension.PortDelegate {
            override fun onPortMessage(message: Any, from: WebExtension.Port) {
                if (from === port) PagePosition.of(message)?.let(onPosition)
            }

            override fun onDisconnect(from: WebExtension.Port) {
                if (from !== port) return
                port = null
                onPosition(null)
            }
        })
        connected.postMessage(greeting())
    }

    fun turn(by: Int) = send(JSONObject().put("turn", by))

    fun jump(toEnd: Boolean) = send(JSONObject().put("jump", if (toEnd) "end" else "start"))

    fun greetAgain() = send(greeting())

    /** The engine knows of every sound, also of players the extension cannot find in the page. */
    fun tellSounding(isSounding: Boolean) = send(JSONObject().put("sounding", isSounding))

    private fun send(message: JSONObject) {
        port?.postMessage(message)
    }

    companion object {
        const val NATIVE_APP = "inkbrowser"
    }
}
