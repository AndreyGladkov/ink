package io.github.andreygladkov.inkbrowser.prompts

import android.content.Context
import android.os.SystemClock
import android.webkit.MimeTypeMap
import androidx.core.net.toUri
import io.github.andreygladkov.inkbrowser.InkDisplay
import io.github.andreygladkov.inkbrowser.R
import org.mozilla.geckoview.AllowOrDeny
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSession.PromptDelegate
import org.mozilla.geckoview.GeckoSession.PromptDelegate.AuthPrompt.AuthOptions
import org.mozilla.geckoview.GeckoSession.PromptDelegate.BasePrompt
import org.mozilla.geckoview.GeckoSession.PromptDelegate.PromptResponse
import io.github.andreygladkov.ink.R as InkR

/** The engine's questions of one page, put to the screen one at a time. */
class PagePrompts(private val context: Context, private val url: () -> String, private val share: (String, String?) -> Boolean, private val onAsked: () -> Unit) : PromptDelegate {
    private class Waiting(var question: Question, val drop: () -> Unit)

    private val waiting = ArrayDeque<Waiting>()
    private var messageClosedAt: Long? = null
    private var isSilenced = false

    val question: Question? get() = waiting.firstOrNull()?.question

    fun onNewPage() {
        messageClosedAt = null
        isSilenced = false
        waiting.toList().forEach { it.drop() }
    }

    override fun onAlertPrompt(session: GeckoSession, prompt: PromptDelegate.AlertPrompt) = message(prompt) { finish ->
        Question.Message(site(), prompt.message.orEmpty(), R.string.prompt_understood, null, onSilence = silence(finish, prompt),
            onCancel = { finish { prompt.dismiss() } }) { finish { prompt.dismiss() } }
    }

    override fun onButtonPrompt(session: GeckoSession, prompt: PromptDelegate.ButtonPrompt) = message(prompt) { finish ->
        Question.Message(asker(), prompt.message.orEmpty(), R.string.prompt_ok, InkR.string.editor_cancel, onSilence = silence(finish, prompt),
            onCancel = { finish { prompt.confirm(PromptDelegate.ButtonPrompt.Type.NEGATIVE) } }) { finish { prompt.confirm(PromptDelegate.ButtonPrompt.Type.POSITIVE) } }
    }

    override fun onTextPrompt(session: GeckoSession, prompt: PromptDelegate.TextPrompt) = message(prompt) { finish ->
        Question.Message(asker(), prompt.message.orEmpty(), R.string.prompt_ok, InkR.string.editor_cancel, listOf(Question.Field(null, prompt.defaultValue.orEmpty())),
            silence(finish, prompt), onCancel = { finish { prompt.dismiss() } }) { (text) -> finish { prompt.confirm(text) } }
    }

    override fun onAuthPrompt(session: GeckoSession, prompt: PromptDelegate.AuthPrompt) = ask(prompt) { finish ->
        val options = prompt.authOptions
        val onlyPassword = options.flags and AuthOptions.Flags.ONLY_PASSWORD != 0
        val name = Question.Field(R.string.prompt_user, options.username.orEmpty())
        val password = Question.Field(R.string.prompt_password, options.password.orEmpty(), isSecret = true)
        val failed = options.flags and AuthOptions.Flags.PREVIOUS_FAILED != 0
        Question.Message(options.uri?.toUri()?.host?.let(::asking) ?: asker(), context.getString(if (failed) R.string.prompt_login_failed else R.string.prompt_login), R.string.prompt_enter,
            InkR.string.editor_cancel, if (onlyPassword) listOf(password) else listOf(name, password), onCancel = { finish { prompt.dismiss() } }) { typed ->
            finish { if (onlyPassword) prompt.confirm(typed[0]) else prompt.confirm(typed[0], typed[1]) }
        }
    }

    override fun onBeforeUnloadPrompt(session: GeckoSession, prompt: PromptDelegate.BeforeUnloadPrompt) = ask(prompt) { finish ->
        Question.Message(asker(), context.getString(R.string.prompt_leave), R.string.prompt_leave_confirm, R.string.prompt_stay,
            onCancel = { finish { prompt.confirm(AllowOrDeny.DENY) } }) { finish { prompt.confirm(AllowOrDeny.ALLOW) } }
    }

    override fun onRepostConfirmPrompt(session: GeckoSession, prompt: PromptDelegate.RepostConfirmPrompt) = ask(prompt) { finish ->
        Question.Message(asker(), context.getString(R.string.prompt_repost), R.string.prompt_repost_confirm, InkR.string.editor_cancel,
            onCancel = { finish { prompt.confirm(AllowOrDeny.DENY) } }) { finish { prompt.confirm(AllowOrDeny.ALLOW) } }
    }

    override fun onChoicePrompt(session: GeckoSession, prompt: PromptDelegate.ChoicePrompt) = ask(prompt) { finish -> choice(prompt, finish) }

    override fun onDateTimePrompt(session: GeckoSession, prompt: PromptDelegate.DateTimePrompt) = ask(prompt) { finish ->
        val kind = when (prompt.type) {
            PromptDelegate.DateTimePrompt.Type.MONTH -> MomentRequest.Kind.MONTH
            PromptDelegate.DateTimePrompt.Type.WEEK -> MomentRequest.Kind.WEEK
            PromptDelegate.DateTimePrompt.Type.TIME -> MomentRequest.Kind.TIME
            PromptDelegate.DateTimePrompt.Type.DATETIME_LOCAL -> MomentRequest.Kind.DATE_TIME
            else -> MomentRequest.Kind.DATE
        }
        Question.Moment(MomentRequest(kind, prompt.defaultValue.orEmpty(), prompt.minValue.orEmpty(), prompt.maxValue.orEmpty()), { finish { prompt.dismiss() } }) {
            finish { prompt.confirm(it) }
        }
    }

    override fun onColorPrompt(session: GeckoSession, prompt: PromptDelegate.ColorPrompt) = ask(prompt) { finish ->
        Question.Choice(context.getString(R.string.prompt_color), PageColors.options(context, prompt.defaultValue.orEmpty(), prompt.predefinedValues.orEmpty().filterNotNull()),
            typed = PageColors::typed, onCancel = { finish { prompt.dismiss() } }) { (color) -> finish { prompt.confirm(color) } }
    }

    override fun onSharePrompt(session: GeckoSession, prompt: PromptDelegate.SharePrompt): GeckoResult<PromptResponse> {
        val shared = listOf(prompt.text, prompt.uri).filterNot { it.isNullOrBlank() }.joinToString("\n").ifEmpty { prompt.title.orEmpty() }
        if (shared.isEmpty() || !share(shared, prompt.title)) return GeckoResult.fromValue(prompt.dismiss())
        return GeckoResult.fromValue(prompt.confirm(PromptDelegate.SharePrompt.Result.SUCCESS))
    }

    override fun onFilePrompt(session: GeckoSession, prompt: PromptDelegate.FilePrompt): GeckoResult<PromptResponse> {
        if (prompt.type == PromptDelegate.FilePrompt.Type.FOLDER) return GeckoResult.fromValue(prompt.dismiss())
        return ask(prompt) { finish ->
            val types = AcceptedFiles.types(prompt.mimeTypes.orEmpty().filterNotNull(), MimeTypeMap.getSingleton()::getMimeTypeFromExtension)
            val camera = when {
                "image/*" !in types && "image/jpeg" !in types -> Question.Camera.NONE
                prompt.capture != PromptDelegate.FilePrompt.Capture.NONE -> Question.Camera.WANTED
                else -> Question.Camera.OFFERED
            }
            Question.Files(types, prompt.type == PromptDelegate.FilePrompt.Type.MULTIPLE, camera, { finish { prompt.dismiss() } }) { files ->
                finish { prompt.confirm(context, files.map { it.toUri() }.toTypedArray()) }
            }
        }
    }

    private fun choice(prompt: PromptDelegate.ChoicePrompt, finish: (() -> PromptResponse) -> Unit): Question.Choice {
        val isMultiple = prompt.type == PromptDelegate.ChoicePrompt.Type.MULTIPLE
        return Question.Choice(prompt.title?.ifBlank { null } ?: prompt.message.orEmpty(), prompt.choices.flatMap { lines(it, isEnabled = true) }, isMultiple,
            onCancel = { finish { prompt.dismiss() } }) { ids -> finish { if (isMultiple) prompt.confirm(ids.toTypedArray()) else prompt.confirm(ids.single()) } }
    }

    private fun lines(choice: PromptDelegate.ChoicePrompt.Choice, isEnabled: Boolean): List<Option> {
        val canBeChosen = isEnabled && !choice.disabled
        val inside = choice.items
        return when {
            choice.separator -> emptyList()
            inside != null -> listOf(Option(choice.id, choice.label, isHeading = true)) + inside.flatMap { lines(it, canBeChosen) }
            else -> listOf(Option(choice.id, choice.label, choice.selected, canBeChosen))
        }
    }

    private fun site() = InkDisplay.hostOf(url()) ?: context.getString(R.string.prompt_page)

    private fun asker() = asking(site())

    private fun asking(name: String) = context.getString(R.string.prompt_asker, name)

    enum class SaveAnswer { SAVE, REFUSE, DROPPED }

    fun askToSave(from: String?, name: String, size: String?, onAnswer: (SaveAnswer) -> Unit) = askOwn({ onAnswer(SaveAnswer.DROPPED) }) { finish ->
        Question.Message(context.getString(R.string.download_from, from ?: site()), listOfNotNull(name, size).joinToString("\n"), R.string.download_start, InkR.string.editor_cancel,
            onCancel = { finish { onAnswer(SaveAnswer.REFUSE) } }) { finish { onAnswer(SaveAnswer.SAVE) } }
    }

    enum class Answer { YES, NO, DROPPED }

    fun askToAllow(from: String, question: Int, onAnswer: (Answer) -> Unit) = askOwn({ onAnswer(Answer.DROPPED) }) { finish ->
        Question.Message(InkDisplay.hostOf(from)?.let(::asking) ?: asker(), context.getString(question), R.string.location_allow, R.string.location_refuse,
            onCancel = { finish { onAnswer(Answer.NO) } }) { finish { onAnswer(Answer.YES) } }
    }

    fun askToChoose(title: String, choices: List<Pair<Int, () -> Unit>>) = askOwn({}) { finish ->
        Question.Choice(title, choices.map { (label, _) -> Option("$label", context.getString(label)) }, onCancel = { finish {} }) { (chosen) ->
            finish { choices.first { (label, _) -> "$label" == chosen }.second() }
        }
    }

    /** A question of the browser itself about the page. */
    private fun askOwn(onDrop: () -> Unit, question: ((() -> Unit) -> Unit) -> Question) {
        lateinit var asked: Waiting
        val finish = { answer: () -> Unit ->
            if (waiting.remove(asked)) {
                onAsked()
                answer()
            }
        }
        asked = Waiting(question(finish)) { finish(onDrop) }
        waiting += asked
        onAsked()
    }

    /** A page that asks again as soon as it is answered can be silenced until it is loaded again. */
    private fun silence(finish: (() -> PromptResponse) -> Unit, prompt: BasePrompt): (() -> Unit)? = {
        isSilenced = true
        finish { prompt.dismiss() }
    }.takeIf { messageClosedAt?.let { SystemClock.elapsedRealtime() - it < IN_A_ROW_MS } == true }

    private fun message(prompt: BasePrompt, question: ((() -> PromptResponse) -> Unit) -> Question): GeckoResult<PromptResponse> {
        if (isSilenced) return GeckoResult.fromValue(prompt.dismiss())
        return ask(prompt) { finish ->
            question { response ->
                messageClosedAt = SystemClock.elapsedRealtime()
                finish(response)
            }
        }
    }

    private fun ask(prompt: BasePrompt, question: ((() -> PromptResponse) -> Unit) -> Question): GeckoResult<PromptResponse> {
        val result = GeckoResult<PromptResponse>()
        lateinit var asked: Waiting
        val finish = { response: () -> PromptResponse ->
            if (waiting.remove(asked)) {
                if (!prompt.isComplete) result.complete(response())
                onAsked()
            }
        }
        asked = Waiting(question(finish)) { finish { prompt.dismiss() } }
        prompt.delegate = object : PromptDelegate.PromptInstanceDelegate {
            override fun onPromptDismiss(dismissed: BasePrompt) = asked.drop()

            override fun onPromptUpdate(updated: BasePrompt) {
                if (updated !is PromptDelegate.ChoicePrompt || asked !in waiting) return
                val before = asked.question as? Question.Choice ?: return
                val now = choice(updated, finish)
                if (now.options == before.options) return
                asked.question = now.continuing(before)
                onAsked()
            }
        }
        waiting += asked
        onAsked()
        return result
    }

    private companion object {
        const val IN_A_ROW_MS = 1000L
    }
}
