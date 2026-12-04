package com.sierra.launcher.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.sierra.launcher.data.weather.WeatherCondition
import kotlin.math.cos
import kotlin.math.sin

@Composable
fun ZuneWeatherIcon(
    condition: WeatherCondition,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp
) {
    Canvas(modifier = modifier.size(size)) {
        val strokePx = (size.toPx() * 0.095f).coerceAtLeast(1.5.dp.toPx())
        val stroke = Stroke(
            width = strokePx,
            cap = StrokeCap.Round,
            join = StrokeJoin.Round
        )

        when (condition) {
            WeatherCondition.SUNNY -> drawSunny(tint, stroke)
            WeatherCondition.PARTLY_CLOUDY -> drawPartlyCloudy(tint, stroke)
            WeatherCondition.CLOUDY -> drawCloudOutline(tint, stroke, yOffsetFactor = 0.06f)
            WeatherCondition.FOGGY -> drawFoggy(tint, stroke)
            WeatherCondition.RAINY -> {
                drawCloudOutline(tint, stroke, yOffsetFactor = -0.08f, scaleFactor = 0.92f)
                drawRainDrops(tint, stroke.width)
            }

            WeatherCondition.SNOWY -> {
                drawCloudOutline(tint, stroke, yOffsetFactor = -0.08f, scaleFactor = 0.92f)
                drawSnowCrystals(tint, stroke.width)
            }

            WeatherCondition.THUNDERSTORM -> {
                drawCloudOutline(tint, stroke, yOffsetFactor = -0.10f, scaleFactor = 0.90f)
                drawLightningBolt(tint, stroke)
            }
        }
    }
}

private fun DrawScope.drawSunny(tint: Color, stroke: Stroke) {
    val cx = size.width / 2f
    val cy = size.height / 2f
    val r = size.minDimension * 0.22f
    drawCircle(color = tint, radius = r, center = Offset(cx, cy), style = stroke)

    val innerRay = size.minDimension * 0.33f
    val outerRay = size.minDimension * 0.45f
    for (i in 0 until 8) {
        val angle = Math.toRadians((i * 45.0))
        val cosA = cos(angle).toFloat()
        val sinA = sin(angle).toFloat()
        drawLine(
            color = tint,
            start = Offset(cx + cosA * innerRay, cy + sinA * innerRay),
            end = Offset(cx + cosA * outerRay, cy + sinA * outerRay),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawPartlyCloudy(tint: Color, stroke: Stroke) {
    val sunCenter = Offset(size.width * 0.34f, size.height * 0.34f)
    val sunR = size.minDimension * 0.16f
    drawArc(
        color = tint,
        startAngle = 135f,
        sweepAngle = 240f,
        useCenter = false,
        topLeft = Offset(sunCenter.x - sunR, sunCenter.y - sunR),
        size = Size(sunR * 2f, sunR * 2f),
        style = stroke
    )
    val rayAngles = listOf(180.0, 225.0, 270.0, 315.0)
    for (deg in rayAngles) {
        val rad = Math.toRadians(deg)
        val r1 = size.minDimension * 0.23f
        val r2 = size.minDimension * 0.31f
        drawLine(
            color = tint,
            start = Offset(sunCenter.x + cos(rad).toFloat() * r1, sunCenter.y + sin(rad).toFloat() * r1),
            end = Offset(sunCenter.x + cos(rad).toFloat() * r2, sunCenter.y + sin(rad).toFloat() * r2),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    }
    drawCloudOutline(tint, stroke, yOffsetFactor = 0.10f, xOffsetFactor = 0.05f, scaleFactor = 0.86f)
}

private fun DrawScope.drawCloudOutline(
    tint: Color,
    stroke: Stroke,
    yOffsetFactor: Float = 0f,
    xOffsetFactor: Float = 0f,
    scaleFactor: Float = 1f
) {
    val w = size.width * scaleFactor
    val h = size.height * scaleFactor
    val ox = (size.width - w) / 2f + size.width * xOffsetFactor
    val oy = (size.height - h) / 2f + size.height * yOffsetFactor

    val path = Path().apply {
        moveTo(ox + w * 0.25f, oy + h * 0.70f)
        lineTo(ox + w * 0.76f, oy + h * 0.70f)
        cubicTo(
            ox + w * 0.90f, oy + h * 0.70f,
            ox + w * 0.90f, oy + h * 0.46f,
            ox + w * 0.75f, oy + h * 0.45f
        )
        cubicTo(
            ox + w * 0.73f, oy + h * 0.24f,
            ox + w * 0.44f, oy + h * 0.22f,
            ox + w * 0.38f, oy + h * 0.40f
        )
        cubicTo(
            ox + w * 0.20f, oy + h * 0.39f,
            ox + w * 0.12f, oy + h * 0.69f,
            ox + w * 0.25f, oy + h * 0.70f
        )
        close()
    }
    drawPath(path = path, color = tint, style = stroke)
}

private fun DrawScope.drawFoggy(tint: Color, stroke: Stroke) {
    val rows = listOf(
        Triple(0.28f, 0.18f, 0.82f),
        Triple(0.50f, 0.12f, 0.88f),
        Triple(0.72f, 0.22f, 0.78f)
    )
    for ((yFrac, xStart, xEnd) in rows) {
        drawLine(
            color = tint,
            start = Offset(size.width * xStart, size.height * yFrac),
            end = Offset(size.width * xEnd, size.height * yFrac),
            strokeWidth = stroke.width,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawRainDrops(tint: Color, strokeWidth: Float) {
    val xs = listOf(0.32f, 0.52f, 0.72f)
    for (xFrac in xs) {
        drawLine(
            color = tint,
            start = Offset(size.width * xFrac, size.height * 0.71f),
            end = Offset(size.width * (xFrac - 0.06f), size.height * 0.89f),
            strokeWidth = strokeWidth,
            cap = StrokeCap.Round
        )
    }
}

private fun DrawScope.drawSnowCrystals(tint: Color, strokeWidth: Float) {
    val centers = listOf(
        Offset(size.width * 0.33f, size.height * 0.81f),
        Offset(size.width * 0.52f, size.height * 0.85f),
        Offset(size.width * 0.71f, size.height * 0.81f)
    )
    val arm = size.minDimension * 0.065f
    for (c in centers) {
        drawLine(tint, Offset(c.x - arm, c.y), Offset(c.x + arm, c.y), strokeWidth, StrokeCap.Round)
        drawLine(tint, Offset(c.x, c.y - arm), Offset(c.x, c.y + arm), strokeWidth, StrokeCap.Round)
    }
}

private fun DrawScope.drawLightningBolt(tint: Color, stroke: Stroke) {
    val bolt = Path().apply {
        moveTo(size.width * 0.53f, size.height * 0.62f)
        lineTo(size.width * 0.42f, size.height * 0.78f)
        lineTo(size.width * 0.55f, size.height * 0.78f)
        lineTo(size.width * 0.46f, size.height * 0.94f)
    }
    drawPath(bolt, color = tint, style = stroke)
}
