package io.github.andreygladkov.inkchats

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import io.github.andreygladkov.ink.eink.StemFit
import io.github.andreygladkov.inkchats.notify.ChatNotifications
import io.github.andreygladkov.inkchats.service.ConnectionService
import io.github.andreygladkov.inkchats.td.Session
import io.github.andreygladkov.inkchats.td.TdClient
import io.github.andreygladkov.inkchats.td.Telegram
import io.github.andreygladkov.inkchats.td.TelegramKey
import org.drinkless.tdlib.TdApi

open class InkChatsApp : Application() {
    val session: Session by lazy {
        Session(this, telegramKey(), ::connect).also {
            val notifications = ChatNotifications(this, it)
            it.observe(notifications::apply)
            it.start()
        }
    }
    private var startedActivities = 0

    protected open fun connect(onUpdate: (TdApi.Object) -> Unit): Telegram = TdClient(onUpdate)

    protected open fun telegramKey(): TelegramKey? = TelegramKey.ofBuild()

    override fun onCreate() {
        super.onCreate()
        StemFit.attach(this)
        ChatNotifications.createChannel(this)
        ConnectionService.createChannel(this)
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) = countStarted(1)
            override fun onActivityStopped(activity: Activity) = countStarted(-1)
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    private fun countStarted(change: Int) {
        startedActivities += change
        session.isOnline = startedActivities > 0
    }
}

val Context.session: Session get() = (applicationContext as InkChatsApp).session
