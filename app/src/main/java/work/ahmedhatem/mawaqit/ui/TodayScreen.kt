package work.ahmedhatem.mawaqit.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import work.ahmedhatem.mawaqit.today.NextSlot
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import work.ahmedhatem.mawaqit.R
import work.ahmedhatem.mawaqit.engine.FastingInfo
import work.ahmedhatem.mawaqit.engine.HijriDate
import work.ahmedhatem.mawaqit.today.DaySlot
import work.ahmedhatem.mawaqit.today.TodayModel

/** The home screen: date, next time with its countdown, and the six times of the day. */
@Composable
fun TodayScreen(
    model: TodayModel,
    dataAgeDays: Int?,
    /** The 1st of the next month when today may be either the 30th or that 1st (decision 122); null otherwise. */
    otherHijri: HijriDate? = null,
    /** Set when a chosen day (not the live one) is shown: the button that goes back to today. */
    onBackToToday: (() -> Unit)?,
    modifier: Modifier = Modifier,
    /** Whether the screen takes the Hijri month's look (DEC-025, DEC-158). */
    monthStyle: Boolean = true,
) {
    val style = if (monthStyle) MonthStyle.of(model.lookMonth) else MonthStyle.NORMAL
    MonthBackground(style) {
        Column(modifier = modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(R.string.today_title),
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.primary,
            )
            if (onBackToToday != null) {
                Button(onClick = onBackToToday, modifier = Modifier.testTag("back_to_today")) { Text(stringResource(R.string.search_today)) }
            }
            DateBlock(model, otherHijri)
            model.fastingLine(otherHijri)?.let { FastingLine(R.string.fasting_today, it, "fasting") }
            model.tomorrowFastingLine(otherHijri)?.let { FastingLine(R.string.fasting_tomorrow, it, "fasting_tomorrow") }
            model.next?.let { NextBlock(it, style) }
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))) {
                Column(Modifier.padding(vertical = 4.dp)) {
                    for (row in model.rows) {
                        if (row.slot == DaySlot.MAKRUH) {
                            MakruhRowView(row.minute, model.makruhEndsAt, row.isCurrent, row.intensity, if (row.isCurrent) model.remaining else null)
                        } else {
                            TimeRowView(
                                row.slot, ArabicFormat.time(row.minute), row.isCurrent, row.intensity,
                                remaining = if (row.isCurrent) model.remaining else null,
                            )
                        }
                    }
                }
            }
            Text(
                text = stringResource(R.string.place_line, model.placeLabel),
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag("place"),
            )
            if (!model.dstConfirmed) {
                Text(
                    text = stringResource(R.string.dst_unconfirmed),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                    modifier = Modifier.testTag("dst_unconfirmed"),
                )
            }
            if (dataAgeDays != null) {
                Text(
                    text = stringResource(R.string.data_age, dataAgeDays),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag("data_age"),
                )
            }
        }
    }
}

/** One fasting line (DEC-074): the reasons, and «تقديري» when the Hijri date it rests on is not certain. */
@Composable
private fun FastingLine(@StringRes label: Int, info: FastingInfo, tag: String) {
    val reasons = info.reasons.joinToString("، ") { it.arabicName }
    val uncertain = if (info.certain) "" else " " + stringResource(R.string.uncertain_hijri)
    Text(
        text = stringResource(label, reasons) + uncertain,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.testTag(tag),
    )
}

@Composable
private fun DateBlock(model: TodayModel, otherHijri: HijriDate?) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = "${ArabicFormat.weekday(model.date)}، ${ArabicFormat.gregorian(model.date)}",
            style = MaterialTheme.typography.headlineLarge,
            modifier = Modifier.testTag("gregorian"),
        )
        if (otherHijri != null) {
            Text(
                text = stringResource(R.string.hijri_either, ArabicFormat.hijri(model.hijri), ArabicFormat.hijri(otherHijri)),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.testTag("hijri"),
            )
            Text(
                text = stringResource(R.string.hijri_pending),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.testTag("hijri_pending"),
            )
        } else Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = ArabicFormat.hijri(model.hijri),
                style = MaterialTheme.typography.headlineLarge,
                modifier = Modifier.testTag("hijri"),
            )
            if (!model.hijri.certain) {
                Text(
                    text = stringResource(R.string.uncertain_hijri),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.testTag("hijri_uncertain"),
                )
            }
        }
    }
}

@Composable
private fun NextBlock(next: NextSlot, style: MonthStyle) {
    val special = style != MonthStyle.NORMAL
    // On the month's background the card is a lighter panel with a gold edge, so it stands out (DEC-158).
    val border = if (special) Modifier.border(2.dp, SacredBorder, CardDefaults.shape) else Modifier
    val onCard = if (special) Color.White else MaterialTheme.colorScheme.onPrimary
    Card(
        colors = CardDefaults.cardColors(containerColor = if (special) Color.White.copy(alpha = 0.18f) else MaterialTheme.colorScheme.primary),
        modifier = Modifier.fillMaxWidth().then(border).testTag("next"),
    ) {
        Box(Modifier.fillMaxWidth()) {
            // The text starts on the right, so the drawing keeps to the left.
            MonthOrnament(style, Modifier.align(AbsoluteAlignment.TopLeft).padding(horizontal = 14.dp))
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                style.label?.let {
                    Text(text = it, style = MaterialTheme.typography.bodySmall, color = onCard, modifier = Modifier.testTag("month_style"))
                }
                Text(
                    text = "${stringResource(R.string.next_label)}: ${next.slot.arabicName}  ${ArabicFormat.time(next.minute)}",
                    style = MaterialTheme.typography.titleLarge,
                    color = onCard,
                )
                Text(
                    text = stringResource(R.string.in_time, ArabicFormat.countdown(next.minutesUntil)),
                    style = MaterialTheme.typography.titleMedium,
                    color = onCard,
                    modifier = Modifier.testTag("countdown"),
                )
            }
        }
    }
}

/** The green of the strength bar (DEC-055): the strength is the opacity, so 100% is the full green and 0% is no colour. */
private val StrengthGreen = androidx.compose.ui.graphics.Color(0xFF2E9E5B)

/** The prohibited time (DEC-076, DEC-079): its own row, kept small, with the same colour strength as the others. */
@Composable
private fun MakruhRowView(startsAt: Int, endsAt: Int, current: Boolean, intensity: Float, remaining: Pair<DaySlot, Int>?) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 1.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(StrengthGreen.copy(alpha = 0.55f * intensity.coerceIn(0f, 1f)))
            .padding(horizontal = 8.dp, vertical = 4.dp)
            .testTag("row_MAKRUH"),
    ) {
        // "وقت النهي عن الصلاة من الشروق 6:27 وحتى 6:52": the word sunrise and its time are bigger than the rest (DEC-080).
        val big = MaterialTheme.typography.titleLarge.toSpanStyle()
        Text(
            text = buildAnnotatedString {
                append(stringResource(R.string.makruh_from) + " ")
                withStyle(big) { append(stringResource(R.string.makruh_sunrise) + " " + ArabicFormat.time(startsAt)) }
                append(" " + stringResource(R.string.makruh_to) + " " + ArabicFormat.time(endsAt))
            },
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.testTag("makruh"),
        )
        if (remaining != null) {
            Text(
                text = stringResource(R.string.remaining_until, ArabicFormat.countdown(remaining.second), remaining.first.arabicName),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("remaining"),
            )
        }
    }
}

@Composable
private fun TimeRowView(
    slot: DaySlot,
    time: String,
    current: Boolean,
    intensity: Float,
    /** For the current row: the row after it and the whole minutes left until it. */
    remaining: Pair<DaySlot, Int>?,
) {
    val shape = RoundedCornerShape(10.dp)
    val background = StrengthGreen.copy(alpha = 0.55f * intensity.coerceIn(0f, 1f))
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 2.dp)
            .clip(shape)
            .background(background)
            .padding(horizontal = 8.dp, vertical = 10.dp)
            .testTag("row_${slot.name}"),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(
                text = slot.arabicName,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
            )
            Text(
                text = time,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = if (current) FontWeight.Bold else FontWeight.Normal,
            )
        }
        if (remaining != null) {
            Text(
                text = stringResource(R.string.remaining_until, ArabicFormat.countdown(remaining.second), remaining.first.arabicName),
                style = MaterialTheme.typography.bodySmall,
                modifier = Modifier.testTag("remaining"),
            )
        }
    }
}
