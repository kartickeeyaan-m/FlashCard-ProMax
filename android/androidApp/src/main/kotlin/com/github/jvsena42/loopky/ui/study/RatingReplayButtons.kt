package com.github.jvsena42.loopky.ui.study

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.jvsena42.loopky.R
import com.github.jvsena42.loopky.domain.model.SrsGrade
import com.github.jvsena42.loopky.ui.theme.LoopkyTheme

/** Large, filled grade controls using the app's original difficulty palette. */
@Composable
internal fun RatingReplayButtons(counts: Map<SrsGrade, Int>, onReplay: (SrsGrade) -> Unit, enabled: Boolean = true) {
    val colors = LoopkyTheme.colors
    val specs = listOf(
        SrsGrade.Again to colors.srsAgain, SrsGrade.Hard to colors.srsHard,
        SrsGrade.Good to colors.srsGood, SrsGrade.Easy to colors.srsEasy,
    )
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.private_replay_by_rating), color = colors.foregroundPrimary,
            fontSize = 19.sp, fontWeight = FontWeight.ExtraBold)
        specs.chunked(2).forEach { pair ->
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                pair.forEach { (grade, color) ->
                    val count = counts[grade] ?: 0
                    val label = stringResource(when (grade) {
                        SrsGrade.Again -> R.string.srs_grade_again
                        SrsGrade.Hard -> R.string.srs_grade_hard
                        SrsGrade.Good -> R.string.srs_grade_good
                        SrsGrade.Easy -> R.string.srs_grade_easy
                    })
                    Button(
                        onClick = { onReplay(grade) },
                        enabled = enabled && count > 0,
                        shape = RoundedCornerShape(20.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = color,
                            contentColor = if (color.luminance() > 0.179f) Color.Black else Color.White,
                            disabledContainerColor = colors.surfaceCard,
                            disabledContentColor = colors.foregroundMuted,
                        ),
                        contentPadding = PaddingValues(12.dp),
                        modifier = Modifier.weight(1f).heightIn(min = 80.dp).testTag("replay_${grade.name}"),
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(label, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                            Text(stringResource(R.string.private_rating_card_count, count), fontSize = 15.sp,
                                fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }
    }
}
