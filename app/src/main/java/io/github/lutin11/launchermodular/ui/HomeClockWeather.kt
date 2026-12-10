package io.github.lutin11.launchermodular.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import io.github.lutin11.launchermodular.R
import io.github.lutin11.launchermodular.data.HomeSettings
import io.github.lutin11.launchermodular.data.WEATHER_STYLE_LIGHT

@Composable
internal fun ClockWidget(
    modifier: Modifier,
    analog: Boolean,
    now: LocalDateTime,
    onToggle: () -> Unit
) {
    val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).format(now)
    val date = DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).format(now)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onToggle() }
            .padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (analog) {
            // A square filling the widget works in portrait, but in landscape
            // the home row is as wide as the screen: the dial then became
            // taller than the screen. Cap it to a share of the window height
            // there so it stays a widget instead of a full-screen circle.
            // LocalWindowInfo rather than Configuration: observable, it
            // recomposes on resize (lint ConfigurationScreenWidthHeight);
            // its size is in pixels, converted through the density.
            val windowSize = LocalWindowInfo.current.containerSize
            val maxDiameter =
                with(LocalDensity.current) { (windowSize.height * 0.45f).toDp() }
            BoxWithConstraints(
                modifier = Modifier.fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                val diameter =
                    if (windowSize.width > windowSize.height)
                        minOf(maxWidth, maxDiameter)
                    else
                        maxWidth
                Box(
                    modifier = Modifier
                        .size(diameter)
                        .padding(6.dp)
                ) {
                    AnalogClock(now)
                }
            }
        } else {
            Text(
                text = time,
                fontSize = 40.sp,
                fontWeight = FontWeight.Light,
                color = MaterialTheme.colorScheme.onBackground
            )
        }
        Text(
            text = date,
            fontSize = 11.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AnalogClock(now: LocalDateTime) {
    val hands = MaterialTheme.colorScheme.onBackground
    val accent = MaterialTheme.colorScheme.primary
    val ring = MaterialTheme.colorScheme.onSurfaceVariant
    Canvas(modifier = Modifier.fillMaxSize()) {
        val radius = size.minDimension / 2f - 2.dp.toPx()
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            color = ring,
            radius = radius,
            center = center,
            style = Stroke(width = 1.5.dp.toPx())
        )
        val hourAngle = ((now.hour % 12) + now.minute / 60f) * 30f
        val minuteAngle = (now.minute + now.second / 60f) * 6f
        val secondAngle = now.second * 6f
        rotate(hourAngle, pivot = center) {
            drawLine(
                color = hands,
                start = center,
                end = Offset(center.x, center.y - radius * 0.48f),
                strokeWidth = 5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        rotate(minuteAngle, pivot = center) {
            drawLine(
                color = hands,
                start = center,
                end = Offset(center.x, center.y - radius * 0.72f),
                strokeWidth = 3.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        rotate(secondAngle, pivot = center) {
            drawLine(
                color = accent,
                start = center,
                end = Offset(center.x, center.y - radius * 0.80f),
                strokeWidth = 1.5.dp.toPx(),
                cap = StrokeCap.Round
            )
        }
        drawCircle(color = accent, radius = 3.dp.toPx(), center = center)
    }
}

@Composable
internal fun WeatherCard(
    modifier: Modifier = Modifier,
    settings: HomeSettings,
    weather: WeatherInfo?,
    unavailable: Boolean,
    expanded: Boolean,
    onToggle: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val configured = settings.weatherApiKey.isNotBlank() && settings.weatherCity.isNotBlank()
    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable {
                if (configured) onToggle() else onOpenSettings()
            }
            .padding(horizontal = 8.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        // The icon follows the width of the weather column: it stays
        // proportional to the analog clock and a little smaller when the
        // Home page uses the digital clock.
        val iconSize = if (settings.analogClock)
            (maxWidth.value * 0.30f).coerceIn(44f, 72f)
        else
            (maxWidth.value * 0.22f).coerceIn(36f, 54f)
        // Both styles are drawn one and a half times the base size (user
        // feedback: the icon must be more proportional to the clock). The
        // light box adds x1.15 because the SVG canvas carries inner margins
        // the emoji has not (measured on screen: 126 px of glyph against
        // 145 px of emoji for the same nominal size), so both styles stay
        // identical on screen.
        val emojiSize = iconSize * 1.5f
        val lightIconSize = emojiSize * 1.15f

        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            when {
                !configured -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = stringResource(R.string.weather_not_configured),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    TextButton(onClick = onOpenSettings) {
                        Text(stringResource(R.string.configure), fontSize = 11.sp)
                    }
                }
                weather != null -> Column(
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    if (settings.weatherIconStyle == WEATHER_STYLE_LIGHT &&
                        weatherLightIcon(weather.iconCode) != 0
                    ) {
                        // Same glyphs as the original clickable widget; the
                        // monochrome assets are tinted with the text colour,
                        // like the QML ColorOverlay does.
                        Icon(
                            painter = painterResource(weatherLightIcon(weather.iconCode)),
                            contentDescription = weather.description,
                            tint = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.size(lightIconSize.dp)
                        )
                    } else {
                        Text(
                            text = weatherEmoji(weather.iconCode),
                            fontSize = emojiSize.sp
                        )
                    }
                    Text(
                        text = weather.temperature,
                        color = MaterialTheme.colorScheme.onBackground,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = weather.city,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = weather.description,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center
                    )
                    if (expanded) {
                        Spacer(Modifier.height(8.dp))
                        WeatherDetail(stringResource(R.string.feels_like), weather.feelsLike)
                        WeatherDetail(stringResource(R.string.humidity), weather.humidity)
                        if (weather.wind.isNotEmpty())
                            WeatherDetail(stringResource(R.string.wind), weather.wind)
                        WeatherDetail(stringResource(R.string.pressure), weather.pressure)
                    }
                }
                else -> Text(
                    text = stringResource(
                        if (unavailable) R.string.weather_unavailable
                        else R.string.weather_loading
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
private fun WeatherDetail(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 1.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 9.sp
        )
        Text(
            text = value,
            color = MaterialTheme.colorScheme.onBackground,
            fontSize = 9.sp
        )
    }
}

private fun weatherEmoji(iconCode: String): String = when {
    iconCode.startsWith("01") -> "☀️"
    iconCode.startsWith("02") || iconCode.startsWith("03") -> "⛅"
    iconCode.startsWith("04") -> "☁️"
    iconCode.startsWith("09") || iconCode.startsWith("10") -> "🌧️"
    iconCode.startsWith("11") -> "⛈️"
    iconCode.startsWith("13") -> "❄️"
    iconCode.startsWith("50") -> "🌫️"
    else -> "🌡️"
}

/**
 * Light (UBports) weather glyph for an OpenWeatherMap icon code, generated
 * from `qml/widgets/weather/assets` by `tools/svg_to_vectordrawable.py`.
 * Returns 0 when the code is unknown, so the caller can fall back to emoji.
 */
@DrawableRes
private fun weatherLightIcon(iconCode: String): Int = when (iconCode) {
    "01d" -> R.drawable.weather_light_01d
    "01n" -> R.drawable.weather_light_01n
    "02d" -> R.drawable.weather_light_02d
    "02n" -> R.drawable.weather_light_02n
    "03d" -> R.drawable.weather_light_03d
    "03n" -> R.drawable.weather_light_03n
    "04d" -> R.drawable.weather_light_04d
    "04n" -> R.drawable.weather_light_04n
    "09d" -> R.drawable.weather_light_09d
    "09n" -> R.drawable.weather_light_09n
    "10d" -> R.drawable.weather_light_10d
    "10n" -> R.drawable.weather_light_10n
    "11d" -> R.drawable.weather_light_11d
    "11n" -> R.drawable.weather_light_11n
    "13d" -> R.drawable.weather_light_13d
    "13n" -> R.drawable.weather_light_13n
    "50d" -> R.drawable.weather_light_50d
    "50n" -> R.drawable.weather_light_50n
    else -> 0
}
