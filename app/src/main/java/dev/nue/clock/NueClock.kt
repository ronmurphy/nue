// SPDX-License-Identifier: GPL-3.0-or-later
package dev.nue.clock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.ProvideTextStyle
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.min
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import dev.victorialauncher.R
import dev.victorialauncher.data.HomeAlignment
import dev.victorialauncher.data.NueSettings
import dev.victorialauncher.ui.common.TouchAnchoredMenu
import dev.victorialauncher.ui.common.recordTouchPosition
import dev.victorialauncher.ui.theme.OutlinedText
import dev.victorialauncher.ui.theme.haloFor
import dev.victorialauncher.ui.theme.wallpaperAccent
import dev.victorialauncher.widget.ClockWidgetAgenda
import dev.victorialauncher.widget.ClockWidgetBattery
import dev.victorialauncher.widget.ClockWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** The widest the hours can be next to the size of their digits, bold and in a wide font. */
private const val TWO_DIGITS = 1.35f

private val AGENDA_HOURS = 24
private val AGENDA_LINES = 2

/** nue's clock, in the home screen's own font and color. Draws nothing when it is [ClockStyle.OFF]. */
@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun NueClock(
    nue: NueSettings,
    contentColor: Color,
    alignment: HomeAlignment,
    sidePaddingDp: Int,
    onEditLayout: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    /** In Edit layout a touch moves the clock instead of opening things. */
    arranging: Boolean = false,
    /** Told where the writing is, which is narrower than the row. */
    onPlaced: (LayoutCoordinates) -> Unit = {},
) {
    if (nue.clock == ClockStyle.OFF) return
    val context = LocalContext.current
    val now = rememberNow()
    val is24 = DateFormat.is24HourFormat(context)
    val locale = context.resources.configuration.locales[0]
    fun date(skeleton: String) = now.time.format(
        DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(locale, skeleton), locale),
    )

    var events by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(nue.clockEvents, now) {
        events = if (!nue.clockEvents) emptyList() else withContext(Dispatchers.IO) {
            ClockWidgetAgenda.events(context, AGENDA_LINES, AGENDA_HOURS, relative = false).map { it.text }
        }
    }

    val touch = remember { mutableStateOf(Offset.Zero) }
    var menuAt by remember { mutableStateOf<DpOffset?>(null) }
    val density = LocalDensity.current
    fun Modifier.opens(intent: () -> Intent) = if (arranging) this else combinedClickable(
        onLongClick = { menuAt = with(density) { DpOffset(touch.value.x.toDp(), touch.value.y.toDp()) } },
        onClick = { runCatching { context.startActivity(intent()) } },
    )

    val across = when (alignment) {
        HomeAlignment.LEFT -> Alignment.Start
        HomeAlignment.CENTER -> Alignment.CenterHorizontally
        HomeAlignment.RIGHT -> Alignment.End
    }
    val textAlign = when (alignment) {
        HomeAlignment.LEFT -> TextAlign.Start
        HomeAlignment.CENTER -> TextAlign.Center
        HomeAlignment.RIGHT -> TextAlign.End
    }
    val scale = nue.clockSizePercent / 100f
    val spokenTime = Modifier.clearAndSetSemantics { contentDescription = ClockText.spoken(now.time, is24, locale) }

    @Composable
    fun Line(text: String, size: TextUnit, weight: FontWeight, opens: () -> Intent) = OutlinedText(
        text, contentColor, size * scale, Modifier.opens(opens),
        fontWeight = weight, textAlign = textAlign, maxLines = 2, overflow = TextOverflow.Ellipsis,
    )

    @Composable
    fun Details(tall: Boolean) {
        val small = if (tall) 21.sp else 16.sp
        val weight = if (tall) FontWeight.Bold else FontWeight.Medium
        if (nue.clockDate) {
            if (tall) {
                Line(date("EEEE"), 25.sp, FontWeight.Bold, ClockWidgetProvider::calendarIntent)
                Line(date("MMMMd"), 25.sp, FontWeight.Bold, ClockWidgetProvider::calendarIntent)
            } else {
                Line(date("EEEEMMMMd"), 20.sp, FontWeight.SemiBold, ClockWidgetProvider::calendarIntent)
            }
        }
        if (nue.clockBattery) now.battery?.let {
            Line(stringResource(R.string.nue_clock_battery_at, it), small, weight) { ClockWidgetProvider.batteryIntent(context) }
        }
        if (!tall) events.forEach { Line(it, small, weight, ClockWidgetProvider::calendarIntent) }
    }

    val corner = when (alignment) {
        HomeAlignment.LEFT -> Alignment.TopStart
        HomeAlignment.CENTER -> Alignment.TopCenter
        HomeAlignment.RIGHT -> Alignment.TopEnd
    }
    Box(modifier.fillMaxWidth().recordTouchPosition(touch).padding(horizontal = sidePaddingDp.dp, vertical = 12.dp), corner) {
        when (nue.clock) {
            ClockStyle.LINES -> Column(
                Modifier.onGloballyPositioned(onPlaced), Arrangement.spacedBy(4.dp), across,
            ) {
                BoxWithConstraints {
                    // Five characters, the colon a narrow one.
                    val size = min((76 * scale).dp, maxWidth / (TWO_DIGITS * 2.2f))
                    Column(horizontalAlignment = across) {
                        Digits(
                            ClockText.time(now.time, is24), size, FontWeight.Light, contentColor,
                            spokenTime.opens { ClockWidgetProvider.clockIntent(context) },
                        )
                    }
                }
                Details(tall = false)
            }

            ClockStyle.TALL -> Column(Modifier.onGloballyPositioned(onPlaced), Arrangement.spacedBy(6.dp), across) {
                BoxWithConstraints {
                    val size = min((136 * scale).dp, maxWidth / TWO_DIGITS)
                    // The details go under the digits when large text leaves them no room beside.
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(18.dp, across),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Column(spokenTime.opens { ClockWidgetProvider.clockIntent(context) }) {
                            Digits(ClockText.hours(now.time, is24), size, FontWeight.Bold, contentColor)
                            Digits(ClockText.minutes(now.time), size, FontWeight.Bold, wallpaperAccent(contentColor), halo = haloFor(contentColor))
                        }
                        Column(
                            Modifier.align(Alignment.CenterVertically),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                            horizontalAlignment = across,
                        ) { Details(tall = true) }
                    }
                }
                events.forEach { Line(it, 21.sp, FontWeight.Bold, ClockWidgetProvider::calendarIntent) }
            }

            ClockStyle.OFF -> Unit
        }
        TouchAnchoredMenu(menuAt != null, menuAt ?: DpOffset.Zero, { menuAt = null }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_edit_layout)) },
                leadingIcon = { Icon(Icons.Filled.Edit, contentDescription = null) },
                onClick = { menuAt = null; onEditLayout() },
            )
            DropdownMenuItem(
                text = { Text(stringResource(R.string.action_open_settings)) },
                leadingIcon = { Icon(Icons.Filled.Settings, contentDescription = null) },
                onClick = { menuAt = null; onOpenSettings() },
            )
        }
    }
}

/** Sized in dp: they are far past what the system's text size is there to help with, and have to fit. */
@Composable
private fun Digits(text: String, size: Dp, weight: FontWeight, color: Color, modifier: Modifier = Modifier, halo: Color = haloFor(color)) {
    val style = LocalTextStyle.current
    ProvideTextStyle(style.copy(lineHeight = 0.86.em, letterSpacing = (-0.03).em, fontFeatureSettings = "tnum")) {
        OutlinedText(
            text, color, with(LocalDensity.current) { size.toSp() }, modifier,
            fontWeight = weight, maxLines = 1, overflow = TextOverflow.Visible, halo = halo,
        )
    }
}

/** The time, and the battery with it, as both are news the system hands out. */
private data class Now(val time: LocalDateTime, val battery: Int?)

/** Told by the system when the minute, the date, the zone or the battery changes, only while on screen. */
@Composable
private fun rememberNow(): Now {
    val context = LocalContext.current
    fun read() = Now(LocalDateTime.now().withSecond(0).withNano(0), ClockWidgetBattery.percent(context))
    var now by remember { mutableStateOf(read()) }
    LifecycleStartEffect(context) {
        now = read()
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                now = read()
            }
        }
        ContextCompat.registerReceiver(
            context, receiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_TIME_TICK)
                addAction(Intent.ACTION_TIME_CHANGED)
                addAction(Intent.ACTION_TIMEZONE_CHANGED)
                addAction(Intent.ACTION_DATE_CHANGED)
                addAction(Intent.ACTION_BATTERY_CHANGED)
            },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        onStopOrDispose { context.unregisterReceiver(receiver) }
    }
    return now
}
