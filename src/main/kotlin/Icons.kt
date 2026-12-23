package scrdeck

import java.awt.BasicStroke
import java.awt.Component
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.geom.Ellipse2D
import java.awt.geom.Line2D
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import javax.swing.Icon
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** Line icons drawn on a 20 by 20 grid in the button's own colour, so they stay sharp on any display. */
enum class DeckIcon(private val draw: Graphics2D.() -> Unit) : Icon {
    POWER({
        draw(java.awt.geom.Arc2D.Double(3.5, 4.0, 13.0, 13.0, 125.0, 290.0, java.awt.geom.Arc2D.OPEN))
        line(10.0, 2.5, 10.0, 9.5)
    }),
    VOLUME_UP({ speaker(); line(12.5, 10.0, 18.5, 10.0); line(15.5, 7.0, 15.5, 13.0) }),
    VOLUME_DOWN({ speaker(); line(12.5, 10.0, 18.5, 10.0) }),
    SCREENSHOT({
        path(2.0 to 6.0, 6.0 to 6.0, 7.5 to 3.5, 12.5 to 3.5, 14.0 to 6.0, 18.0 to 6.0, 18.0 to 16.0, 2.0 to 16.0)
        draw(circle(10.0, 10.7, 3.0))
    }),
    RECORD({ draw(circle(10.0, 10.0, 7.5)); fill(circle(10.0, 10.0, 3.5)) }),
    STOP({ draw(circle(10.0, 10.0, 7.5)); fill(RoundRectangle2D.Double(7.0, 7.0, 6.0, 6.0, 1.5, 1.5)) }),
    BACK({ path(14.0 to 4.0, 5.0 to 10.0, 14.0 to 16.0) }),
    HOME({ draw(circle(10.0, 10.0, 6.0)) }),
    RECENTS({ draw(RoundRectangle2D.Double(4.5, 4.5, 11.0, 11.0, 2.0, 2.0)) }),
    PLAY({ fill(Path2D.Double().apply { moveTo(6.0, 4.0); lineTo(16.0, 10.0); lineTo(6.0, 16.0); closePath() }) }),
    STOP_SQUARE({ fill(RoundRectangle2D.Double(5.0, 5.0, 10.0, 10.0, 3.0, 3.0)) }),
    FOLDER({ path(2.5 to 4.5, 7.5 to 4.5, 9.5 to 6.5, 17.5 to 6.5, 17.5 to 16.0, 2.5 to 16.0) }),
    SETTINGS({
        val gear = Path2D.Double()
        for (i in 0 until 32) {
            val angle = 2 * PI * (i - 0.5) / 32
            val radius = if (i % 4 < 2) 8.0 else 6.0
            val x = 10 + radius * cos(angle)
            val y = 10 + radius * sin(angle)
            if (i == 0) gear.moveTo(x, y) else gear.lineTo(x, y)
        }
        gear.closePath()
        draw(gear)
        draw(circle(10.0, 10.0, 2.5))
    });

    override fun getIconWidth() = 20
    override fun getIconHeight() = 20

    override fun paintIcon(c: Component, g: Graphics, x: Int, y: Int) {
        val g2 = g.create() as Graphics2D
        g2.translate(x, y)
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
        g2.stroke = BasicStroke(1.5f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND)
        g2.color = c.foreground
        g2.draw()
        g2.dispose()
    }
}

private fun circle(x: Double, y: Double, r: Double) = Ellipse2D.Double(x - r, y - r, 2 * r, 2 * r)
private fun Graphics2D.line(x1: Double, y1: Double, x2: Double, y2: Double) = draw(Line2D.Double(x1, y1, x2, y2))

private fun Graphics2D.path(vararg points: Pair<Double, Double>) {
    val path = Path2D.Double()
    points.forEachIndexed { i, (x, y) -> if (i == 0) path.moveTo(x, y) else path.lineTo(x, y) }
    if (points.size > 3) path.closePath()
    draw(path)
}

private fun Graphics2D.speaker() =
    path(1.5 to 7.5, 4.5 to 7.5, 9.0 to 4.0, 9.0 to 16.0, 4.5 to 12.5, 1.5 to 12.5)
