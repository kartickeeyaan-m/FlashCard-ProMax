package com.github.jvsena42.loopky.ui.decks

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.github.jvsena42.loopky.R
import com.github.jvsena42.loopky.data.repository.CardRepository
import com.github.jvsena42.loopky.data.repository.DeckRepository
import com.github.jvsena42.loopky.data.repository.SrsRepository
import com.github.jvsena42.loopky.domain.model.SrsGrade
import com.github.jvsena42.loopky.presentation.decks.DeckTileModel
import com.github.jvsena42.loopky.presentation.study.TagStudyGroup
import com.github.jvsena42.loopky.presentation.study.loadTagStudyGroup
import com.github.jvsena42.loopky.presentation.study.resetTagGroup
import com.github.jvsena42.loopky.ui.components.LoopkyPrimaryButton
import com.github.jvsena42.loopky.ui.study.RatingReplayButtons
import com.github.jvsena42.loopky.ui.theme.LoopkyTheme
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import org.koin.compose.koinInject

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PrivateTagChips(decks: List<DeckTileModel>, onOpenTag: (String) -> Unit) {
    val counts = decks.flatMap { deck -> deck.tags.map { it.trim().lowercase() }.filter { it.isNotBlank() }.distinct() }
        .groupingBy { it }.eachCount().toSortedMap()
    if (counts.isEmpty()) return
    val colors = LoopkyTheme.colors
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.private_study_tags), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold,
            color = colors.foregroundPrimary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            for ((tag, count) in counts) {
                Button(onClick = { onOpenTag(tag) },
                    shape = RoundedCornerShape(16.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = colors.surfaceSecondary,
                        contentColor = colors.foregroundPrimary),
                    modifier = Modifier.testTag("private_tag_$tag")) {
                    Text("#$tag · $count", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                }
            }
        }
    }
}

@Composable
internal fun PrivateTagRoute(
    tag: String,
    onBack: () -> Unit,
    onStudy: (SrsGrade?, Boolean) -> Unit,
    onOpenDeck: (String) -> Unit,
) {
    val colors = LoopkyTheme.colors
    val decks = koinInject<DeckRepository>()
    val cards = koinInject<CardRepository>()
    val srs = koinInject<SrsRepository>()
    val scope = rememberCoroutineScope()
    var group by remember(tag) { mutableStateOf<TagStudyGroup?>(null) }
    var loading by remember(tag) { mutableStateOf(true) }
    var error by remember(tag) { mutableStateOf(false) }
    var revision by remember { mutableIntStateOf(0) }
    var shuffle by rememberSaveable(tag) { mutableStateOf(true) }
    var confirmReset by remember { mutableStateOf(false) }
    var resetting by remember { mutableStateOf(false) }
    var resetFailures by remember { mutableStateOf<Int?>(null) }
    BackHandler(enabled = resetting) {}
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { revision++ }
    LaunchedEffect(tag, revision) {
        loading = true
        error = false
        try {
            group = loadTagStudyGroup(tag, decks, cards, srs)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            group = null
            error = true
        } finally {
            loading = false
        }
    }

    Column(
        Modifier.fillMaxSize().background(colors.surfacePrimary).windowInsetsPadding(WindowInsets.safeDrawing)
            .verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            IconButton(onClick = onBack, enabled = !resetting) { Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.private_tag_back), tint = colors.foregroundPrimary) }
            Text("#$tag", fontSize = 28.sp, fontWeight = FontWeight.ExtraBold, color = colors.foregroundPrimary)
        }
        if (loading) {
            CircularProgressIndicator(color = colors.accentPrimary)
        } else if (error) {
            Text(stringResource(R.string.private_tag_load_error), color = colors.danger, fontWeight = FontWeight.Bold)
            LoopkyPrimaryButton(stringResource(R.string.private_tag_retry), { revision++ })
        } else group?.let { current ->
            Text(stringResource(R.string.private_tag_summary, current.decks.size, current.cards.size),
                color = colors.foregroundMuted, fontSize = 16.sp, fontWeight = FontWeight.Medium)
            LoopkyPrimaryButton(
                label = stringResource(R.string.private_tag_study_all, current.cards.size),
                onClick = { onStudy(null, shuffle) },
                enabled = current.cards.isNotEmpty() && !resetting,
                leadingIcon = { Icon(Icons.Default.PlayArrow, contentDescription = null) },
            )
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                Text(stringResource(R.string.private_tag_shuffle), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.foregroundPrimary)
                Switch(checked = shuffle, onCheckedChange = { shuffle = it }, enabled = !resetting)
            }
            RatingReplayButtons(current.gradeCounts, { onStudy(it, shuffle) }, enabled = !resetting)
            Text(stringResource(R.string.private_tag_decks), fontWeight = FontWeight.ExtraBold, fontSize = 20.sp, color = colors.foregroundPrimary)
            current.decks.forEach { deck ->
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).background(colors.surfaceSecondary)
                        .clickable(enabled = !resetting) { onOpenDeck(deck.id) }.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(deck.coverEmoji ?: "📚", fontSize = 26.sp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(deck.title, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = colors.foregroundPrimary)
                        Text(stringResource(R.string.private_rating_card_count, current.cards.count { it.deckId == deck.id }),
                            color = colors.foregroundMuted, fontWeight = FontWeight.Medium)
                    }
                    Icon(Icons.Default.PlayArrow, contentDescription = null, tint = colors.accentPrimary)
                }
            }
            OutlinedButton(
                onClick = { confirmReset = true },
                shape = RoundedCornerShape(20.dp),
                enabled = current.decks.isNotEmpty() && !resetting,
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = colors.danger),
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.private_tag_reset), fontWeight = FontWeight.Bold, fontSize = 16.sp)
            }
        }
        if (resetting) LinearProgressIndicator(Modifier.fillMaxWidth())
        resetFailures?.let { failures ->
            Text(if (failures == 0) stringResource(R.string.private_tag_reset_done)
                else stringResource(R.string.private_tag_reset_failed, failures), color = colors.foregroundPrimary)
        }
    }
    if (confirmReset) AlertDialog(
        onDismissRequest = { confirmReset = false },
        title = { Text(stringResource(R.string.private_tag_reset_title)) },
        text = { Text(stringResource(R.string.private_tag_reset_confirm, group?.decks?.size ?: 0)) },
        confirmButton = { TextButton(onClick = {
            val targets = group ?: return@TextButton
            confirmReset = false
            resetting = true
            scope.launch {
                resetFailures = resetTagGroup(targets, srs).size
                resetting = false
                revision++
            }
        }) { Text(stringResource(R.string.private_tag_reset)) } },
        dismissButton = { TextButton(onClick = { confirmReset = false }) { Text(stringResource(R.string.private_tag_cancel)) } },
    )
}
