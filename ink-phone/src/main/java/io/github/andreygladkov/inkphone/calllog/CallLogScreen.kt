package io.github.andreygladkov.inkphone.calllog

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import android.telecom.TelecomManager
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import androidx.core.view.isInvisible
import io.github.andreygladkov.ink.eink.InkStyle
import io.github.andreygladkov.ink.ui.BackToStart
import io.github.andreygladkov.ink.ui.InkButton
import io.github.andreygladkov.ink.ui.InkPagedList
import io.github.andreygladkov.ink.ui.InkTextView
import io.github.andreygladkov.ink.ui.InkTitledButton
import io.github.andreygladkov.ink.ui.PermissionGate
import io.github.andreygladkov.ink.ui.Picking
import io.github.andreygladkov.ink.ui.PickingBar
import io.github.andreygladkov.ink.ui.iconButton
import io.github.andreygladkov.ink.ui.twoLines
import io.github.andreygladkov.inkphone.PageRowSwitch
import io.github.andreygladkov.inkphone.R
import io.github.andreygladkov.inkphone.TabScreen
import io.github.andreygladkov.inkphone.call.CallLauncher
import io.github.andreygladkov.inkphone.call.messageAndCallButtons
import io.github.andreygladkov.inkphone.contacts.ContactCardActivity
import io.github.andreygladkov.inkphone.settings.opensSettings
import java.time.ZoneId
import java.util.concurrent.Executors
import kotlin.math.roundToInt

class CallLogScreen(private val activity: Activity, private val onMissedRead: () -> Unit) : LinearLayout(activity), TabScreen {
    private val repository = CallLogRepository(activity.contentResolver)
    private val labels = CallLabels(activity)
    private val permission = PermissionGate(activity, Manifest.permission.READ_CALL_LOG, REQUEST_CALL_LOG)
    private val main = Handler(Looper.getMainLooper())
    private val density = resources.displayMetrics.density
    private val list = InkPagedList(activity).apply { opensSettings(activity) }
    private val filter = PageRowSwitch(
        activity, list,
        start = PageRowSwitch.Option(R.drawable.ic_list, R.string.filter_all),
        end = PageRowSwitch.Option(R.drawable.ic_call_missed, R.string.filter_missed),
    ) { show() }
    override val pageRow = list.detachFooter()
    private val message = InkTextView(activity).apply { gravity = Gravity.CENTER }
    private val action = InkButton(activity).apply { visibility = GONE }
    private val state = LinearLayout(activity).apply {
        orientation = VERTICAL
        gravity = Gravity.CENTER
        visibility = GONE
        setBackgroundColor(InkStyle.of(activity).background)
        val padding = dp(PADDING_DP)
        setPadding(padding, padding, padding, padding)
        addView(message, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(action, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            gravity = Gravity.CENTER_HORIZONTAL
            topMargin = padding
        })
    }
    private val picking = Picking<Long>()
    private val back = BackToStart(activity) { stopPicking() }
    override val overTabs = PickingBar(activity, ::stopPicking, onPickAll = {
        picking.pickAll(shown.map(::key))
        show()
    }, onClearAll = {
        picking.clear()
        show()
    }, onDelete = ::deletePicked).apply { isInvisible = true }
    private var shown: List<CallLogGroup> = emptyList()
    private var entries: List<CallLogEntry> = emptyList()
    private var isLoaded = false
    private val reload = Runnable { load() }
    private val observer = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            main.removeCallbacks(reload)
            main.postDelayed(reload, RELOAD_DEBOUNCE_MS)
        }
    }

    init {
        orientation = VERTICAL
        addView(FrameLayout(activity).apply {
            addView(list)
            addView(state)
        }, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        refresh()
    }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        activity.contentResolver.unregisterContentObserver(observer)
        main.removeCallbacks(reload)
        back.isAway = false
    }

    override fun onResume() = refresh()

    override fun onShown() {
        // On a cold start this comes before the window is attached; a posted action waits for that.
        post { if (isShown && permission.isGranted) markMissedRead() }
    }

    override fun onHidden() = stopPicking()

    override fun onBackPressed() = back.onBackPressed()

    override fun onPermissionsResult() = refresh()

    private fun refresh() {
        if (!permission.isGranted) {
            state.visibility = VISIBLE
            message.setText(R.string.call_log_permission_rationale)
            action.visibility = VISIBLE
            permission.bind(action)
            return
        }
        activity.contentResolver.unregisterContentObserver(observer)
        activity.contentResolver.registerContentObserver(CallLog.Calls.CONTENT_URI, true, observer)
        load()
    }

    private fun load() {
        loader.execute {
            val loaded = repository.load()
            main.post {
                if (isLoaded && loaded == entries) return@post
                isLoaded = true
                entries = loaded
                show()
            }
        }
    }

    // TelecomManager lets the default dialer cancel the notification without MODIFY_PHONE_STATE.
    @SuppressLint("MissingPermission")
    private fun markMissedRead() {
        val canWrite = activity.checkSelfPermission(Manifest.permission.WRITE_CALL_LOG) == PackageManager.PERMISSION_GRANTED
        loader.execute {
            if (canWrite) runCatching { repository.markMissedRead() }
            if (CallLauncher.isDefaultDialer(activity)) {
                runCatching { activity.getSystemService(TelecomManager::class.java).cancelMissedCallsNotification() }
            }
            main.post(onMissedRead)
        }
    }

    private fun key(group: CallLogGroup) = group.latest.id

    private fun startPicking(group: CallLogGroup) {
        if (activity.checkSelfPermission(Manifest.permission.WRITE_CALL_LOG) != PackageManager.PERMISSION_GRANTED) {
            activity.requestPermissions(arrayOf(Manifest.permission.WRITE_CALL_LOG), REQUEST_CALL_LOG)
            return
        }
        picking.start(key(group))
        show()
    }

    private fun stopPicking() {
        if (!picking.isActive) return
        picking.stop()
        show()
    }

    private fun toggle(group: CallLogGroup) {
        picking.toggle(key(group))
        show()
    }

    private fun deletePicked() {
        val ids = shown.filter { key(it) in picking }.flatMap { group -> group.entries.map { it.id } }
        val deleted = ids.toSet()
        entries = entries.filter { it.id !in deleted }
        picking.stop()
        show()
        loader.execute {
            runCatching { repository.delete(ids) }
            main.post(reload)
        }
    }

    private fun showPicking() {
        val keys = shown.map(::key)
        picking.keepOnly(keys)
        if (keys.isEmpty()) picking.stop()
        back.isAway = picking.isActive
        filter.isHidden = picking.isActive
        overTabs.isInvisible = !picking.isActive
        if (picking.isActive) overTabs.show(picking.size, picking.allPicked(keys))
    }

    private fun show() {
        val visible = if (filter.isEndSelected) entries.filter { it.type == CallType.MISSED } else entries
        val groups = CallLogGrouping.group(visible, ZoneId.systemDefault())
        shown = groups
        showPicking()
        val anchor = list.firstPosition.takeIf { it < groups.size } ?: 0
        list.setAdapter(adapter(groups), anchor)
        if (groups.isEmpty()) {
            state.visibility = VISIBLE
            message.setText(R.string.call_log_empty)
            action.visibility = GONE
        } else {
            state.visibility = GONE
        }
    }

    private fun adapter(groups: List<CallLogGroup>) = object : InkPagedList.Adapter {
        override val count = groups.size
        override fun itemId(position: Int) = groups[position].latest.id
        override fun createView(position: Int): View = row(groups[position])
    }

    private fun row(group: CallLogGroup): View {
        val entry = group.latest
        val count = if (group.count > 1) " (${group.count})" else ""
        return LinearLayout(activity).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            addView(InkTitledButton(activity, labels.title(entry), InkTitledButton.NAME_LINES, count) { title, _ -> twoLines(title, labels.summary(entry)) }.apply {
                isBold = entry.type == CallType.MISSED
                setPadding(paddingLeft, dp(InkPagedList.ROW_PADDING_DP), paddingRight, dp(InkPagedList.ROW_PADDING_DP))
                when {
                    picking.isActive -> setOnClickListener { toggle(group) }
                    entry.number.isEmpty() -> isClickable = false
                    else -> setOnClickListener { activity.startActivity(ContactCardActivity.intentForNumber(activity, entry.number)) }
                }
                if (!picking.isActive) setOnLongClickListener {
                    startPicking(group)
                    true
                }
            }, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            if (picking.isActive) {
                val picked = key(group) in picking
                addView(iconButton(activity, if (picked) R.drawable.ic_check_box else R.drawable.ic_check_box_blank, labels.title(entry)).apply {
                    setOnClickListener { toggle(group) }
                }, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(GAP_DP) })
            } else if (entry.number.isNotEmpty()) {
                addView(messageAndCallButtons(activity, entry.number), LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(GAP_DP) })
            }
        }
    }

    private fun dp(value: Float) = (value * density).roundToInt()

    companion object {
        const val REQUEST_CALL_LOG = 2
        private const val PADDING_DP = 24f
        private const val GAP_DP = 8f
        private const val RELOAD_DEBOUNCE_MS = 500L
        private val loader = Executors.newSingleThreadExecutor()
    }
}
