package com.github.jvsena42.loopky.ui.study

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.Surface
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.ui.platform.LocalContext
import com.github.jvsena42.loopky.domain.model.JapaneseAnswerSupport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.jvsena42.loopky.R
import com.github.jvsena42.loopky.domain.model.TypedAnswerOutcome
import com.github.jvsena42.loopky.presentation.study.TypeMiss
import com.github.jvsena42.loopky.ui.components.rememberReduceMotion
import com.github.jvsena42.loopky.ui.theme.LoopkyTheme
import kotlinx.coroutines.delay

/**
 * The input the answer is written into, drawn **on the card back** — in the very space the answer
 * itself occupies once it is revealed. The card is where the question is, so it is where the
 * answer gets written; putting the field below the card made it read as a search box.
 *
 * [cardKey] re-focuses the field per card, so a session of typing is not one tap of setup per
 * card. [languageTag] is the *back's* language when the deck happens to have declared one — the
 * keyboard then comes up with that layout, and its accented keys within reach. Purely additive:
 * typing works with no pair declared at all, which is the whole reason the mode is not gated on
 * one (`Deck.speechReady`).
 */
@Composable
internal fun TypeAnswerInput(
    value: String,
    languageTag: String?,
    cardKey: Int,
    onValueChange: (String) -> Unit,
    onCheck: (Boolean) -> Unit,
    expectedText: String = "",
    showGiveUp: Boolean = true,
    onGiveUp: () -> Unit,
    modifier: Modifier = Modifier,
    lastMiss: TypeMiss? = null,
) {
    val colors = LoopkyTheme.colors
    val japanese = JapaneseAnswerSupport.isJapanese(languageTag)
    var mode by remember(cardKey) { mutableStateOf(JapaneseAnswerSupport.scriptMode(expectedText)) }
    var readingMatching by remember { mutableStateOf(true) }
    var selectedCandidate by remember(cardKey, value, mode) { mutableStateOf<String?>(null) }
    val converted = when {
        !japanese || mode == "Direct" -> value
        mode == "Katakana" -> JapaneseAnswerSupport.fromRomaji(value, true)
        mode == "Kanji" -> selectedCandidate ?: JapaneseAnswerSupport.fromRomaji(value)
        else -> JapaneseAnswerSupport.fromRomaji(value)
    }
    val context = LocalContext.current
    val candidates by produceState<List<String>>(emptyList(), value, mode) {
        this.value = emptyList()
        this.value = if (japanese && mode == "Kanji" && value.isNotBlank()) {
            val reading = JapaneseAnswerSupport.fromRomaji(value)
            withContext(Dispatchers.IO) { runCatching { AndroidJapaneseDictionary.candidates(context, reading) }.getOrDefault(emptyList()) }
        } else emptyList()
    }
    val checkAnswer = { if (japanese && converted.isNotBlank()) onValueChange(converted); onCheck(japanese && readingMatching) }
    val focusRequester = remember { FocusRequester() }
    // Not on composition: this field appears as the card crosses 90°, and taking focus there raises
    // the keyboard *during* the turn. The IME is a window — showing it makes SurfaceFlinger allocate
    // its surface, and every frame the card is drawing then blocks behind that swap. Traced at
    // ~430 ms of `dequeueBuffer`/`present` landing squarely mid-flip, which is the stutter that was
    // visible on every typing card. So the field waits for the card to land, and the keyboard comes
    // up after it rather than through it.
    val reduceMotion = rememberReduceMotion()
    LaunchedEffect(cardKey) {
        if (!reduceMotion) delay(REMAINING_FLIP_MS)
        focusRequester.requestFocus()
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (japanese) {
            Text("Expected writing: " + JapaneseAnswerSupport.scriptMode(expectedText), fontSize = 16.sp, color = colors.accentSecondary, fontWeight = FontWeight.Bold)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = readingMatching, onClick = { readingMatching = true },
                    modifier = Modifier.weight(1f), label = { Text("Reading", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) })
                FilterChip(selected = !readingMatching, onClick = { readingMatching = false },
                    modifier = Modifier.weight(1f), label = { Text("Strict script", modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) })
            }
            // Two rows instead of a clipped horizontal strip: all four writing modes are visible.
            listOf(listOf("Hiragana", "Katakana"), listOf("Kanji", "Direct")).forEach { modes ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    modes.forEach { option ->
                        FilterChip(selected = mode == option, onClick = { mode = option },
                            modifier = Modifier.weight(1f), label = { Text(option, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.Center) })
                    }
                }
            }
        }
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            placeholder = {
                Text(
                    text = stringResource(R.string.study_type_placeholder),
                    fontSize = 18.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            },
            keyboardOptions = KeyboardOptions(
                imeAction = ImeAction.Done,
                hintLocales = (if (japanese && mode != "Direct") "en" else languageTag)?.let { LocaleList(it) },
            ),
            keyboardActions = KeyboardActions(onDone = { checkAnswer() }),
            shape = RoundedCornerShape(16.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = colors.accentPrimary,
                unfocusedBorderColor = colors.borderSubtle,
                focusedContainerColor = colors.surfaceCard,
                unfocusedContainerColor = colors.surfaceCard,
                focusedTextColor = colors.foregroundPrimary,
                unfocusedTextColor = colors.foregroundPrimary,
                cursorColor = colors.accentPrimary,
            ),
            textStyle = LocalTextStyle.current.copy(
                fontSize = 22.sp,
                fontWeight = FontWeight.W700,
                textAlign = TextAlign.Center,
            ),
            modifier = Modifier
                .heightIn(min = 64.dp)
                .testTag("study_type_input")
                .fillMaxWidth()
                .focusRequester(focusRequester),
        )
        if (japanese && mode != "Direct") {
            Text(converted, color = colors.accentSecondary, fontSize = 23.sp)
            if (mode == "Kanji" && value.isNotBlank()) {
                Text(if (candidates.isEmpty()) "Kanji suggestions will appear for a matching reading" else "Kanji candidates · swipe to see more", fontSize = 14.sp, color = colors.foregroundMuted)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    candidates.forEach { candidate ->
                        FilterChip(selected = selectedCandidate == candidate, onClick = { selectedCandidate = candidate }, label = { Text(candidate) })
                    }
                }
            }
        }
        // Between the field and Check, because it is about what is still in the field. What was
        // typed is not repeated back: it has not been cleared, so it is right there.
        //
        // It grows in rather than appearing: the line sits above Check, so a hard cut moves the
        // button out from under the finger that is already reaching for it.
        AnimatedVisibility(visible = lastMiss != null) {
            val outcome = lastMiss?.outcome
            Text(
                text = when (outcome) {
                    TypedAnswerOutcome.NearMiss -> stringResource(R.string.study_type_near_miss)
                    else -> stringResource(R.string.study_type_wrong)
                },
                fontSize = 17.sp,
                fontWeight = FontWeight.W700,
                textAlign = TextAlign.Center,
                color = when (outcome) {
                    TypedAnswerOutcome.NearMiss -> colors.srsHard
                    else -> colors.srsAgain
                },
                modifier = Modifier.fillMaxWidth().background(colors.srsAgain.copy(alpha = 0.16f), RoundedCornerShape(10.dp)).padding(12.dp).testTag("study_type_miss"),
            )
        }
        Button(
            onClick = checkAnswer,
            enabled = value.isNotBlank(),
            modifier = Modifier
                .testTag("study_type_check")
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(16.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = colors.accentPrimary,
                contentColor = colors.foregroundOnAccent,
            ),
        ) {
            Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
            Text(
                text = stringResource(R.string.study_type_check),
                fontSize = 15.sp,
                fontWeight = FontWeight.W700,
                modifier = Modifier.padding(start = 6.dp),
            )
        }
        // Directly under Check, quiet next to it: the two things you can do with a card you are
        // stuck on belong together, and the escape reads as the smaller of them.
        if (showGiveUp) GiveUpButton(onGiveUp = onGiveUp)
    }
}

/**
 * The way out of a card you cannot answer, sitting under Check on the card back.
 *
 * Always on offer while answering, with no confirm step — a mode that can trap a session is worse
 * than no mode. It reveals the answer and says nothing about how the card should be graded.
 */
@Composable
internal fun GiveUpButton(onGiveUp: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(onClick = onGiveUp, modifier = modifier.testTag("study_give_up")) {
        Text(
            text = stringResource(R.string.study_type_give_up),
            fontSize = 13.sp,
            fontWeight = FontWeight.W600,
            color = LoopkyTheme.colors.foregroundMuted,
        )
    }
}

/**
 * "Correct!", under the answer on the card back.
 *
 * The only Check outcome that gets a line on an open card, because it is the only one that opens
 * it — a miss is reported next to the input it wants you to fix, and giving up says nothing at
 * all, the answer being the only thing that button promised. Reporting, not scoring: nothing here
 * pre-selects or tints an SRS button.
 */
@Composable
internal fun TypeCorrectNote(modifier: Modifier = Modifier) {
    Text(
        text = stringResource(R.string.study_type_correct),
        fontSize = 15.sp,
        fontWeight = FontWeight.W700,
        textAlign = TextAlign.Center,
        color = LoopkyTheme.colors.srsGood,
        modifier = modifier.fillMaxWidth().background(LoopkyTheme.colors.srsGood.copy(alpha = 0.16f), RoundedCornerShape(10.dp)).padding(12.dp).testTag("study_type_result"),
    )
}

/**
 * What is left of the card's 700 ms turn once the back face — and with it this field — is composed,
 * which happens as the card passes 90°. See [TypeAnswerInput]: the keyboard waits it out.
 */
private const val REMAINING_FLIP_MS = 350L

/** Visible-side rehearsal is separate from the recall/grade state. */
@Composable
internal fun VisibleJapanesePractice(expected: String, languageTag: String?, position: Int, onClose: () -> Unit) {
    var value by remember { mutableStateOf("") }
    var miss by remember { mutableStateOf<TypeMiss?>(null) }
    var correct by remember { mutableStateOf(false) }
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val context = LocalContext.current
    val chime = remember(context) { SpeakChimePlayer(context) }
    DisposableEffect(chime) { onDispose { chime.release() } }
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Box(Modifier.fillMaxWidth().padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.widthIn(max = 600.dp).fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = LoopkyTheme.colors.surfaceCard,
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                Text("Practice this word", fontSize = 24.sp, fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
                Text(expected, fontSize = 28.sp, fontWeight = FontWeight.Bold)
                TypeAnswerInput(
                    value = value, languageTag = languageTag, cardKey = position,
                    expectedText = expected, showGiveUp = false,
                    onValueChange = { value = it; miss = null; correct = false },
                    onCheck = { reading ->
                        val entered = value
                        scope.launch {
                            val outcome = withContext(Dispatchers.Default) {
                                val exact = com.github.jvsena42.loopky.domain.model.AnswerMatcher.matches(entered, expected,
                                    com.github.jvsena42.loopky.domain.model.AnswerStrictness.Strict)
                                exact || (reading && JapaneseAnswerSupport.matches(entered, expected))
                            }
                            if (value == entered) {
                                correct = outcome
                                miss = if (outcome) null else TypeMiss(entered, TypedAnswerOutcome.Wrong)
                                if (outcome) chime.play()
                            }
                        }
                    },
                    onGiveUp = onClose, lastMiss = miss,
                )
                if (correct) TypeCorrectNote()
                TextButton(onClick = onClose, modifier = Modifier.fillMaxWidth()) { Text("Done") }
                }
            }
        }
    }
}
