package scrdeck

import java.awt.Color
import java.awt.Desktop
import java.awt.Dimension
import java.awt.Graphics
import java.awt.Graphics2D
import java.awt.GraphicsDevice.WindowTranslucency
import java.awt.GraphicsEnvironment
import java.awt.Insets
import java.awt.Point
import java.awt.Rectangle
import java.awt.RenderingHints
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import javax.swing.*

private const val GAP = 8
private val panelColor = Color(0x2B2D30)
private val hoverColor = Color(0x43454A)
private val iconColor = Color(0xDFE1E5)
private val recordColor = Color(0xFF6B68)

/** The icon toolbar that stays attached to the side of the phone window, like the Android emulator's. */
class Toolbar(private val deck: Deck) : JWindow() {
    private val screenshot = button(DeckIcon.SCREENSHOT, "Screenshot") { deck.takeScreenshot() }
    private val record = button(DeckIcon.RECORD, "Record") { deck.toggleRecording() }
    private val toast = Toast()

    private val follower = Executors.newSingleThreadScheduledExecutor { Thread(it).apply { isDaemon = true } }
    private val moving = AtomicBoolean()
    private var finder: WindowFinder? = runCatching { WindowFinder.forThisSystem() }.getOrNull()
    @Volatile private var following: Target? = null
    private var docked = false
    private var onLeft = false

    private class Target(val pid: Long, val title: String, val since: Long = System.nanoTime())

    init {
        isAlwaysOnTop = true
        focusableWindowState = false
        rootPane.putClientProperty("Window.shadow", false)
        contentPane = RoundedPanel().apply {
            layout = BoxLayout(this, BoxLayout.Y_AXIS)
            border = BorderFactory.createEmptyBorder(6, 6, 6, 6)
            add(key(DeckIcon.POWER, "Power", AndroidKey.POWER))
            add(key(DeckIcon.VOLUME_UP, "Volume up", AndroidKey.VOLUME_UP))
            add(key(DeckIcon.VOLUME_DOWN, "Volume down", AndroidKey.VOLUME_DOWN))
            add(divider())
            add(screenshot)
            add(record)
            add(divider())
            add(key(DeckIcon.BACK, "Back", AndroidKey.BACK))
            add(key(DeckIcon.HOME, "Home", AndroidKey.HOME))
            add(key(DeckIcon.RECENTS, "Recent apps", AndroidKey.RECENTS))
            add(divider())
            add(button(DeckIcon.SETTINGS, "Settings") { SettingsDialog(deck).isVisible = true })
        }
        makeTranslucent(this)
        allowDragging()
        pack()
        follower.scheduleWithFixedDelay(::follow, 0, 33, TimeUnit.MILLISECONDS)
    }

    fun refresh() {
        record.icon = if (deck.recording) DeckIcon.STOP else DeckIcon.RECORD
        record.foreground = if (deck.recording) recordColor else iconColor
        record.toolTipText = if (deck.recording) "Stop recording" else "Record"
        screenshot.isEnabled = !deck.busy

        val pid = deck.mirrorPid
        val phone = deck.mirrored
        if (pid == null || phone == null) {
            following = null
            docked = false
            isVisible = false
            toast.isVisible = false
        } else if (following?.pid != pid) {
            following = Target(pid, phone.model)
            docked = false
        }
    }

    fun show(message: Message) {
        if (isVisible) toast.show(message, this)
    }

    /** A spot for another window, on the side of the toolbar that faces away from the phone. */
    fun spotFor(size: Dimension): Point {
        val screen = graphicsConfiguration.bounds
        val left = if (onLeft) x - GAP - size.width else x + width + GAP
        return Point(
            left.coerceIn(screen.x, maxOf(screen.x, screen.x + screen.width - size.width)),
            y.coerceIn(screen.y, maxOf(screen.y, screen.y + screen.height - size.height)),
        )
    }

    private fun follow() {
        val target = following ?: return
        if (!moving.compareAndSet(false, true)) return
        val window = try {
            finder?.find(target.pid, target.title)
        } catch (e: Throwable) {
            // Without window positions the toolbar still works, floating on its own.
            finder = null
            null
        }
        SwingUtilities.invokeLater {
            moving.set(false)
            if (following === target) if (window != null) dock(window) else undocked(target)
        }
    }

    private fun dock(window: PhoneWindow) {
        docked = true
        val phone = toJavaUnits(window.bounds)
        val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().screenDevices
            .map { it.defaultConfiguration.bounds }
            .maxByOrNull { it.intersection(phone).run { if (isEmpty) 0 else width * height } } ?: return
        var left = phone.x + phone.width + GAP
        onLeft = left + width > screen.x + screen.width
        if (onLeft) left = phone.x - GAP - width
        val spot = Rectangle(left.coerceIn(screen.x, screen.x + screen.width - width), phone.y, width, height)
        if (location != spot.location) {
            location = spot.location
            toast.placeBeside(this)
        }
        // Step aside when another app's window covers this spot, as if the toolbar were part of the phone window.
        val covered = window.inFront.any { toJavaUnits(it).intersects(spot) }
        if (isVisible == covered) isVisible = !covered
        if (covered) toast.isVisible = false
    }

    private fun undocked(target: Target) {
        if (docked) { // minimised, or on another desktop
            isVisible = false
            toast.isVisible = false
        } else if (!isVisible && System.nanoTime() - target.since > TimeUnit.SECONDS.toNanos(6)) {
            val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().maximumWindowBounds
            setLocation(screen.x + screen.width - width - 40, screen.y + (screen.height - height) / 2)
            isVisible = true
        }
    }

    private fun toJavaUnits(r: Rectangle): Rectangle {
        if (isMac) return r
        val scale = graphicsConfiguration.defaultTransform.scaleX
        return Rectangle((r.x / scale).toInt(), (r.y / scale).toInt(), (r.width / scale).toInt(), (r.height / scale).toInt())
    }

    /** Only matters when the toolbar floats: once docked, it snaps back to the phone. */
    private fun allowDragging() {
        val drag = object : MouseAdapter() {
            private var start = Point()
            override fun mousePressed(e: MouseEvent) { start = e.point }
            override fun mouseDragged(e: MouseEvent) {
                if (!docked) setLocation(e.xOnScreen - start.x, e.yOnScreen - start.y)
            }
        }
        contentPane.addMouseListener(drag)
        contentPane.addMouseMotionListener(drag)
    }

    private fun key(icon: DeckIcon, name: String, key: AndroidKey) = button(icon, name) { deck.pressKey(key) }

    private fun button(icon: DeckIcon, name: String, action: () -> Unit) = object : JButton(icon) {
        override fun paintComponent(g: Graphics) {
            if (model.isRollover || model.isPressed) {
                g.color = hoverColor
                (g as Graphics2D).setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
                g.fillRoundRect(0, 0, width, height, 10, 10)
            }
            val shown = this.icon
            shown.paintIcon(this, g, (width - shown.iconWidth) / 2, (height - shown.iconHeight) / 2)
        }
    }.apply {
        toolTipText = name
        accessibleContext.accessibleName = name
        foreground = iconColor
        isContentAreaFilled = false
        isBorderPainted = false
        isFocusable = false
        isRolloverEnabled = true
        margin = Insets(0, 0, 0, 0)
        val size = Dimension(36, 36)
        preferredSize = size
        minimumSize = size
        maximumSize = size
        addActionListener { action() }
    }

    private fun divider() = object : JComponent() {
        init { maximumSize = Dimension(36, 9); preferredSize = maximumSize; alignmentX = LEFT_ALIGNMENT }
        override fun paintComponent(g: Graphics) {
            g.color = hoverColor
            g.fillRect(6, height / 2, width - 12, 1)
        }
    }
}

/** A short message beside the toolbar. Click it to show the file it's about. */
private class Toast : JWindow() {
    private val label = JLabel()
    private var message: Message? = null
    private val timer = Timer(0) { isVisible = false }.apply { isRepeats = false }

    init {
        isAlwaysOnTop = true
        focusableWindowState = false
        rootPane.putClientProperty("Window.shadow", false)
        contentPane = RoundedPanel().apply {
            border = BorderFactory.createEmptyBorder(4, 8, 4, 8)
            add(label)
        }
        makeTranslucent(this)
        val click = object : MouseAdapter() {
            override fun mouseClicked(e: MouseEvent) {
                message?.file?.let(::reveal)
                isVisible = false
            }
        }
        contentPane.addMouseListener(click)
    }

    fun show(message: Message, toolbar: Toolbar) {
        this.message = message
        label.foreground = if (message.isError) recordColor else iconColor
        val text = message.text.take(200).replace("&", "&amp;").replace("<", "&lt;")
        val link = if (message.file != null) " &nbsp;<u>Show file</u>" else ""
        val width = if (message.text.length > 50) " width=260" else ""
        label.text = "<html><div$width>$text$link</div></html>"
        pack()
        placeBeside(toolbar)
        isVisible = true
        timer.initialDelay = if (message.isError || message.file != null) 7000 else 2500
        timer.restart()
    }

    fun placeBeside(toolbar: Toolbar) {
        location = toolbar.spotFor(size)
    }

    private fun reveal(file: java.io.File) {
        val desktop = Desktop.getDesktop()
        if (desktop.isSupported(Desktop.Action.BROWSE_FILE_DIR)) desktop.browseFileDirectory(file)
        else desktop.open(file.parentFile)
    }
}

private class RoundedPanel : JPanel() {
    init { isOpaque = false }

    override fun paintComponent(g: Graphics) {
        val g2 = g.create() as Graphics2D
        g2.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON)
        g2.color = panelColor
        g2.fillRoundRect(0, 0, width, height, 16, 16)
        g2.dispose()
    }
}

private fun makeTranslucent(window: JWindow) {
    val supported = window.graphicsConfiguration.run {
        device.isWindowTranslucencySupported(WindowTranslucency.PERPIXEL_TRANSLUCENT) && isTranslucencyCapable
    }
    window.background = if (supported) Color(0, 0, 0, 0) else panelColor
}
