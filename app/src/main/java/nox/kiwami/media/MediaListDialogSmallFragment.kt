package nox.kiwami.media

import android.app.Dialog
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.lifecycleScope
import java.io.Serializable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import nox.kiwami.BottomSheetDialogFragment
import nox.kiwami.R
import nox.kiwami.Refresh
import nox.kiwami.connections.tracking.TrackerHub
import nox.kiwami.settings.saving.PrefManager
import nox.kiwami.snackString
import nox.kiwami.ui.components.KiwamiDropdown
import nox.kiwami.ui.theme.Kiwami
import nox.kiwami.ui.theme.KiwamiTheme
import nox.kiwami.util.getSerialized

class MediaListDialogSmallFragment : BottomSheetDialogFragment() {

    private lateinit var media: Media

    companion object {
        fun newInstance(m: Media): MediaListDialogSmallFragment =
            MediaListDialogSmallFragment().apply {
                arguments = Bundle().apply {
                    putSerializable("media", m as Serializable)
                }
            }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        arguments?.let {
            media = it.getSerialized("media")!!
        }
    }

    private var busy by mutableStateOf(false)

    override fun onCreateDialog(savedInstanceState: Bundle?): Dialog {
        val dialog = super.onCreateDialog(savedInstanceState)
        SheetMotion.expand(dialog)
        return dialog
    }

    override fun onStart() {
        super.onStart()
        SheetMotion.style(dialog)
    }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, state: Bundle?): View =
        ComposeView(requireActivity()).apply {
            id = android.R.id.edit
            setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnViewTreeLifecycleDestroyed)
            setContent { KiwamiTheme { Editor() } }
        }

    @Composable
    private fun Editor() {
        val colors = Kiwami.colors
        val statuses = stringArrayResource(R.array.status)
        val labels = stringArrayResource(if (media.manga == null) R.array.status_anime else R.array.status_manga)
        val total = media.anime?.totalEpisodes ?: media.manga?.totalChapters
        var choice by rememberSaveable { mutableIntStateOf(statuses.indexOf(media.userStatus).coerceAtLeast(0)) }
        var expanded by remember { mutableStateOf(false) }
        var progress by rememberSaveable { mutableStateOf(media.userProgress?.toString().orEmpty()) }
        var score by rememberSaveable { mutableStateOf(if (media.userScore == 0) "" else (media.userScore / 10.0).toString()) }
        var hidden by rememberSaveable {
            mutableStateOf(media.id.toString() in PrefManager.getCustomVal<Set<String>>("removeList", emptySet()))
        }
        var privateEntry by rememberSaveable { mutableStateOf(media.isListPrivate) }
        val reveal = remember { Animatable(0f) }
        LaunchedEffect(Unit) { reveal.animateTo(1f, tween(250)) }
        val field = OutlinedTextFieldDefaults.colors(focusedTextColor = colors.onSurface,
            unfocusedTextColor = colors.onSurface, focusedBorderColor = colors.primary,
            unfocusedBorderColor = colors.outline, cursorColor = colors.primary,
            focusedLabelColor = colors.primary, unfocusedLabelColor = colors.onSurfaceVariant,
            focusedSuffixColor = colors.onSurfaceVariant, unfocusedSuffixColor = colors.onSurfaceVariant)
        Column(Modifier.fillMaxWidth().background(colors.surface).navigationBarsPadding().imePadding()
            .verticalScroll(rememberScrollState()).padding(20.dp).graphicsLayer {
                alpha = reveal.value
                translationY = (1f - alpha) * 18.dp.toPx()
            }, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(stringResource(R.string.list_editor), color = colors.onSurface, fontFamily = cardBold, fontSize = 22.sp)
            KiwamiDropdown(labels.toList(), choice, expanded, { expanded = it }, { choice = it }) { expandStatus ->
                Box(Modifier.fillMaxWidth().border(1.dp, colors.outline, Kiwami.shapes.card)
                    .clickable(enabled = !busy, onClick = expandStatus).padding(16.dp)) {
                    Text(stringResource(R.string.status), color = colors.onSurfaceVariant)
                    Text(labels[choice], Modifier.align(Alignment.CenterEnd), color = colors.primary)
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(progress, { value ->
                    if (value.isEmpty() || (value.all { it.isDigit() } &&
                            value.toIntOrNull()?.let { it <= (total ?: Int.MAX_VALUE) } == true)) {
                        progress = value
                        if (total != null && value.toIntOrNull() == total && labels.size > 2) choice = 2
                    }
                }, Modifier.weight(1f), enabled = !busy, singleLine = true, colors = field,
                    label = { Text(stringResource(R.string.progress)) }, suffix = { Text(" / ${total ?: '?'}") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                TextButton(enabled = !busy, onClick = {
                    val value = progress.toIntOrNull() ?: 0
                    if (value < (total ?: 5000)) {
                        progress = (value + 1).toString()
                        if (choice == 0) choice = 1
                        if (value + 1 == total) choice = 2
                    }
                }) { Text("+1", color = colors.primary) }
                TextButton(enabled = !busy, onClick = {
                    progress.toIntOrNull()?.takeIf { it > 0 }?.let { progress = (it - 1).toString() }
                }) { Text("-1", color = colors.primary) }
            }
            OutlinedTextField(score, { value ->
                val text = value.replace(',', '.')
                if (text.isEmpty() || (text.length <= 4 && text.all { it.isDigit() || it == '.' } &&
                        text.toDoubleOrNull()?.let { it in 0.0..10.0 } == true)) score = text
            }, Modifier.fillMaxWidth(), enabled = !busy, singleLine = true, colors = field,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                label = { Text(stringResource(R.string.score)) }, suffix = { Text(stringResource(R.string.score_suffix)) })
            Toggle(R.string.list_private, privateEntry) { privateEntry = it }
            Toggle(R.string.hide_in_home_screen, hidden) { hidden = it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(enabled = !busy, onClick = { deleteEntry() }) {
                    Text(stringResource(R.string.delete), color = colors.error)
                }
                Button(enabled = !busy, colors = ButtonDefaults.buttonColors(containerColor = colors.primary,
                    contentColor = colors.onPrimary), onClick = {
                    saveEntry(progress.toIntOrNull(), score.toDoubleOrNull()?.times(10)?.toInt(),
                        statuses[choice], privateEntry, hidden)
                }) { Text(stringResource(R.string.save)) }
            }
        }
    }

    @Composable
    private fun Toggle(label: Int, checked: Boolean, change: (Boolean) -> Unit) {
        val colors = Kiwami.colors
        Row(Modifier.fillMaxWidth().clickable(!busy) { change(!checked) }, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(label), Modifier.weight(1f), color = colors.onSurface)
            Switch(checked, change, enabled = !busy, colors = SwitchDefaults.colors(
                checkedTrackColor = colors.primary, checkedThumbColor = colors.onPrimary,
                uncheckedTrackColor = colors.surface, uncheckedThumbColor = colors.onSurfaceVariant))
        }
    }

    private fun deleteEntry() {
        if (busy) return
        busy = true
        media.deleteFromList(viewLifecycleOwner.lifecycleScope, onSuccess = {
            withContext(Dispatchers.Main) { finishUpdate(R.string.deleted_from_list) }
        }, onError = { error ->
            withContext(Dispatchers.Main) {
                busy = false
                snackString(getString(R.string.delete_fail_reason, error.message))
            }
        }, onNotFound = {
            withContext(Dispatchers.Main) {
                busy = false
                snackString(getString(R.string.no_list_id))
            }
        })
    }

    private fun saveEntry(progress: Int?, score: Int?, status: String, privateEntry: Boolean, hidden: Boolean) {
        if (busy) return
        busy = true
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                withContext(Dispatchers.IO) {
                    TrackerHub.saveEntry(mediaID = media.id, progress = progress, progressVolumes = media.userProgressVolumes,
                        score = score, status = status, private = privateEntry, isAnime = media.anime != null)
                    val ids = PrefManager.getCustomVal<Set<String>>("removeList", emptySet())
                    val id = media.id.toString()
                    if ((id in ids) != hidden) PrefManager.setCustomVal("removeList", if (hidden) ids + id else ids - id)
                }
                media.isListPrivate = privateEntry
                finishUpdate(R.string.list_updated)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                busy = false
                snackString(getString(R.string.library_save_failed))
            }
        }
    }

    private fun finishUpdate(message: Int) {
        Refresh.all()
        snackString(getString(message))
        dismissAllowingStateLoss()
    }
}
