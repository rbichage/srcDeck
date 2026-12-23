package scrdeck

import java.awt.BasicStroke
import java.awt.BorderLayout
import java.awt.Color
import java.awt.Component
import java.awt.Cursor
import java.awt.Dimension
import java.awt.Font
import java.awt.GradientPaint
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.RenderingHints
import java.awt.event.FocusAdapter
import java.awt.event.FocusEvent
import java.awt.geom.Ellipse2D
import java.awt.geom.Path2D
import java.awt.geom.RoundRectangle2D
import javax.swing.*

fun Graphics.smooth(draw: Graphics2D.() -> Unit) {
    val g2 = create() as Graphics2D
    g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
    g2.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE)
    g2.draw()
    g2.dispose()
}

fun label(text: String, color: Color, size: Float = 14f, bold: Boolean = false) = JLabel(text).apply {
    foreground = color
    font = font.deriveFont(if (bold) Font.BOLD else Font.PLAIN, size)
}

/** A rounded card. Its rows stack top to bottom with a line between them. */
class Card(private val theme: Theme) : JPanel() {
    init {
        layout = BoxLayout(this, BoxLayout.Y_AXIS)
        isOpaque = false
        border = BorderFactory.createEmptyBorder(1, 1, 1, 1)
        alignmentX = LEFT_ALIGNMENT
    }

    fun addRow(row: JComponent) {
        row.isOpaque = false
        row.alignmentX = LEFT_ALIGNMENT
        val inside = row.border
        if (componentCount > 0) row.border = BorderFactory.createCompoundBorder(BorderFactory.createMatteBorder(1, 0, 0, 0, theme.line), inside)
        add(row)
    }

    /** A setting: its name on the left, its control on the right. */
    fun addSetting(name: String, control: JComponent, detail: JLabel? = null) {
        val text = Box.createVerticalBox().apply {
            add(Box.createVerticalGlue())
            add(label(name, theme.text))
            detail?.let(::add)
            add(Box.createVerticalGlue())
        }
        addRow(JPanel(BorderLayout(16, 0)).apply {
            border = BorderFactory.createEmptyBorder(9, 18, 9, 14)
            add(text, BorderLayout.CENTER)
            add(control, BorderLayout.EAST)
        })
        control.accessibleContext.accessibleName = name
    }

    override fun getMaximumSize() = Dimension(Int.MAX_VALUE, preferredSize.height)

    override fun paintComponent(g: Graphics) = g.smooth {
        val shape = RoundRectangle2D.Double(0.5, 0.5, width - 1.0, height - 1.0, 34.0, 34.0)
        color = theme.card
        fill(shape)
        color = theme.line
        draw(shape)
    }
}

/** A rounded button, filled with the accent colour when it's the main action. */
class ActionButton(private val theme: Theme, text: String, icon: Icon? = null, private val main: Boolean = false, action: () -> Unit) :
    JButton(text, icon) {
    init {
        foreground = if (main) theme.onAccent else theme.text
        font = font.deriveFont(Font.BOLD, 14f)
        iconTextGap = 8
        isContentAreaFilled = false
        isBorderPainted = false
        isRolloverEnabled = true
        border = BorderFactory.createEmptyBorder(0, 18, 0, 18)
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        repaintOnFocus()
        addActionListener { action() }
    }

    override fun getPreferredSize() = if (isPreferredSizeSet) super.getPreferredSize() else Dimension(super.getPreferredSize().width, 40)
    override fun getMaximumSize(): Dimension = preferredSize

    override fun paintComponent(g: Graphics) {
        g.smooth {
            val shape = RoundRectangle2D.Double(1.5, 1.5, width - 3.0, height - 3.0, 20.0, 20.0)
            val base = if (main) theme.accent else theme.control
            color = if (isEnabled && (model.isRollover || model.isPressed)) base.mix(theme.text, 0.1) else base
            fill(shape)
            color = if (hasFocus()) theme.accent.mix(theme.text, if (main) 0.5 else 0.0) else if (main) base else theme.line
            stroke = BasicStroke(if (hasFocus()) 2f else 1f)
            draw(shape)
        }
        super.paintComponent(g)
    }
}

/** An on and off switch. */
class Switch(private val theme: Theme, on: Boolean, private val changed: (Boolean) -> Unit) : JCheckBox() {
    init {
        isSelected = on
        isOpaque = false
        cursor = Cursor.getPredefinedCursor(Cursor.HAND_CURSOR)
        preferredSize = Dimension(50, 36)
        repaintOnFocus()
        addActionListener { changed(isSelected) }
    }

    override fun paintComponent(g: Graphics) = g.smooth {
        val top = (height - 26) / 2.0
        val track = RoundRectangle2D.Double(3.0, top, 44.0, 26.0, 26.0, 26.0)
        color = if (isSelected) theme.accent else theme.switchOff
        fill(track)
        color = if (isSelected) theme.onAccent else Color.WHITE
        fill(Ellipse2D.Double(if (isSelected) 24.0 else 6.0, top + 3, 20.0, 20.0))
        if (hasFocus()) {
            color = theme.text
            stroke = BasicStroke(1.5f)
            draw(RoundRectangle2D.Double(1.0, top - 2, 48.0, 30.0, 30.0, 30.0))
        }
    }
}

/** A drawing of a phone. */
class PhonePicture(private val theme: Theme) : JComponent() {
    init { preferredSize = Dimension(58, 112) }

    override fun paintComponent(g: Graphics) = g.smooth {
        color = Color(0x1B1D21)
        fill(RoundRectangle2D.Double(0.75, 0.75, 56.5, 110.5, 22.0, 22.0))
        color = if (theme == Theme.DARK) Color(0x59606B) else Color(0x1B1D21)
        stroke = BasicStroke(1.5f)
        draw(RoundRectangle2D.Double(0.75, 0.75, 56.5, 110.5, 22.0, 22.0))
        val screen = java.awt.geom.Area(RoundRectangle2D.Double(4.0, 4.0, 50.0, 104.0, 16.0, 16.0))
        fun layer(shape: java.awt.Shape, fill: java.awt.Paint) {
            paint = fill
            fill(java.awt.geom.Area(shape).apply { intersect(screen) })
        }
        layer(screen, GradientPaint(0f, 4f, Color(0x9CC0EC), 0f, 108f, Color(0xC4DAF4)))
        layer(Ellipse2D.Double(32.0, 20.0, 16.0, 16.0), Color(0xFFF3D6))
        layer(outline(4.0, 66.0, 20.0, 38.0, 32.0, 56.0, 42.0, 44.0, 54.0, 62.0, 54.0, 108.0, 4.0, 108.0), Color(0x6E93C4))
        layer(outline(20.0, 38.0, 26.0, 47.0, 20.0, 52.0, 15.0, 47.0), Color(0xEEF4FC))
        layer(Path2D.Double().apply {
            moveTo(4.0, 78.0); curveTo(16.0, 68.0, 28.0, 76.0, 38.0, 72.0); curveTo(46.0, 68.0, 50.0, 67.0, 54.0, 68.0)
            lineTo(54.0, 108.0); lineTo(4.0, 108.0); closePath()
        }, Color(0x2F4F7F))
        layer(Path2D.Double().apply {
            moveTo(4.0, 94.0); curveTo(18.0, 86.0, 34.0, 94.0, 54.0, 86.0); lineTo(54.0, 108.0); lineTo(4.0, 108.0); closePath()
        }, Color(0x1D3357))
        color = Color(0x1B1D21)
        fill(Ellipse2D.Double(27.2, 8.2, 3.6, 3.6))
        color = Color(255, 255, 255, 215)
        fill(RoundRectangle2D.Double(20.0, 103.0, 18.0, 1.8, 1.8, 1.8))
    }

    private fun outline(vararg xy: Double) = Path2D.Double().apply {
        moveTo(xy[0], xy[1])
        for (i in 2 until xy.size step 2) lineTo(xy[i], xy[i + 1])
        closePath()
    }
}

/** A small filled dot that shows a phone's state. */
class Dot(private val color: Color) : Icon {
    override fun getIconWidth() = 8
    override fun getIconHeight() = 8
    override fun paintIcon(c: Component, g: Graphics, x: Int, y: Int) = g.smooth {
        color = this@Dot.color
        fill(Ellipse2D.Double(x.toDouble(), y.toDouble(), 8.0, 8.0))
    }
}

private fun JComponent.repaintOnFocus() = addFocusListener(object : FocusAdapter() {
    override fun focusGained(e: FocusEvent) = repaint()
    override fun focusLost(e: FocusEvent) = repaint()
})

private fun Color.mix(other: Color, amount: Double) = Color(
    (red + (other.red - red) * amount).toInt(), (green + (other.green - green) * amount).toInt(), (blue + (other.blue - blue) * amount).toInt(),
)
