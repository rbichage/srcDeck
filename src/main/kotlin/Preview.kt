package scrdeck

import java.awt.BorderLayout
import java.awt.Dimension
import java.awt.Graphics
import java.awt.GridLayout
import java.awt.Image
import java.awt.Point
import java.awt.Toolkit
import java.awt.event.ActionEvent
import java.awt.event.KeyEvent
import javax.swing.*

class PreviewWindow(private val deck: Deck, private val shot: Screenshot, place: (Dimension) -> Point) : JFrame("Screenshot") {
    init {
        defaultCloseOperation = DISPOSE_ON_CLOSE
        val copy = JButton("Copy").apply { addActionListener { deck.copy(shot); dispose() } }
        val save = JButton("Save").apply { addActionListener { deck.save(shot); dispose() } }
        contentPane = JPanel(BorderLayout(0, 12)).apply {
            border = BorderFactory.createEmptyBorder(12, 12, 12, 12)
            add(Picture(shot.image), BorderLayout.CENTER)
            add(JPanel(GridLayout(1, 2, 8, 0)).apply { add(copy); add(save) }, BorderLayout.SOUTH)
        }
        val command = Toolkit.getDefaultToolkit().menuShortcutKeyMaskEx
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_C, command), copy::doClick)
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_S, command), save::doClick)
        bind(KeyStroke.getKeyStroke(KeyEvent.VK_ESCAPE, 0), ::dispose)
        rootPane.defaultButton = copy
        pack()
        isAlwaysOnTop = true
        location = place(size)
    }

    private fun bind(key: KeyStroke, action: () -> Unit) {
        rootPane.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(key, key)
        rootPane.actionMap.put(key, object : AbstractAction() {
            override fun actionPerformed(e: ActionEvent) = action()
        })
    }

    private class Picture(private val image: Image) : JComponent() {
        private var scaled: Image? = null

        init {
            val w = image.getWidth(null)
            val h = image.getHeight(null)
            val scale = minOf(560.0 / maxOf(w, h), 1.0)
            preferredSize = Dimension((w * scale).toInt(), (h * scale).toInt())
        }

        override fun paintComponent(g: Graphics) {
            // Scale to real screen pixels so it stays sharp on Retina and HiDPI displays.
            val density = graphicsConfiguration.defaultTransform.scaleX
            val picture = scaled ?: image.getScaledInstance(
                (preferredSize.width * density).toInt(), (preferredSize.height * density).toInt(), Image.SCALE_SMOOTH,
            ).let { ImageIcon(it).image }.also { scaled = it }
            g.drawImage(picture, (width - preferredSize.width) / 2, 0, preferredSize.width, preferredSize.height, null)
        }
    }
}
