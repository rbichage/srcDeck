package scrdeck

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.Structure
import com.sun.jna.platform.WindowUtils
import com.sun.jna.platform.mac.CoreFoundation.CFArrayRef
import com.sun.jna.platform.mac.CoreFoundation.CFDictionaryRef
import com.sun.jna.platform.mac.CoreFoundation.CFNumberRef
import com.sun.jna.platform.mac.CoreFoundation.CFStringRef
import com.sun.jna.platform.unix.X11
import com.sun.jna.platform.win32.User32
import com.sun.jna.platform.win32.WinDef
import com.sun.jna.platform.win32.WinUser
import com.sun.jna.ptr.IntByReference
import com.sun.jna.ptr.PointerByReference
import java.awt.Rectangle

/** Where the phone window is, and the windows known to be in front of it. */
data class PhoneWindow(val bounds: Rectangle, val inFront: List<Rectangle> = emptyList())

/** Finds scrcpy's window on screen. Bounds are in the system's own units: scaled on macOS, physical pixels elsewhere. */
fun interface WindowFinder {
    fun find(pid: Long, title: String): PhoneWindow?

    companion object {
        fun forThisSystem(): WindowFinder = when {
            isMac -> MacWindows()
            isWindows -> WinWindows
            else -> X11Windows()
        }
    }
}

/** Reading window bounds needs no Screen Recording or Accessibility permission. */
private class MacWindows : WindowFinder {
    @Structure.FieldOrder("x", "y", "width", "height")
    class CGRect : Structure() {
        @JvmField var x = 0.0
        @JvmField var y = 0.0
        @JvmField var width = 0.0
        @JvmField var height = 0.0
    }

    @Suppress("FunctionName")
    interface CoreGraphics : Library {
        fun CGWindowListCopyWindowInfo(options: Int, relativeTo: Int): CFArrayRef?
        fun CGRectMakeWithDictionaryRepresentation(dictionary: CFDictionaryRef, rect: CGRect): Byte
    }

    private val graphics = Native.load("CoreGraphics", CoreGraphics::class.java)
    private val pidKey = CFStringRef.createCFString("kCGWindowOwnerPID")
    private val layerKey = CFStringRef.createCFString("kCGWindowLayer")
    private val alphaKey = CFStringRef.createCFString("kCGWindowAlpha")
    private val boundsKey = CFStringRef.createCFString("kCGWindowBounds")
    private val ownPid = ProcessHandle.current().pid()

    override fun find(pid: Long, title: String): PhoneWindow? {
        val list = graphics.CGWindowListCopyWindowInfo(ON_SCREEN_ONLY or NO_DESKTOP, 0) ?: return null
        try {
            // The list runs front to back.
            val inFront = mutableListOf<Rectangle>()
            for (i in 0 until list.count) {
                val info = CFDictionaryRef(list.getValueAtIndex(i))
                if (number(info, layerKey) != 0.0 || number(info, alphaKey) == 0.0) continue
                val bounds = bounds(info) ?: continue
                when (number(info, pidKey)?.toLong()) {
                    pid -> return PhoneWindow(bounds, inFront)
                    ownPid -> {}
                    else -> inFront += bounds
                }
            }
            return null
        } finally {
            list.release()
        }
    }

    private fun value(info: CFDictionaryRef, key: CFStringRef): Pointer? = info.getValue(key)
    private fun number(info: CFDictionaryRef, key: CFStringRef): Double? = value(info, key)?.let { CFNumberRef(it).doubleValue() }

    private fun bounds(info: CFDictionaryRef): Rectangle? {
        val dictionary = value(info, boundsKey) ?: return null
        val rect = CGRect()
        if (graphics.CGRectMakeWithDictionaryRepresentation(CFDictionaryRef(dictionary), rect) == 0.toByte()) return null
        return Rectangle(rect.x.toInt(), rect.y.toInt(), rect.width.toInt(), rect.height.toInt())
    }

    private companion object {
        const val ON_SCREEN_ONLY = 1
        const val NO_DESKTOP = 16
    }
}

private object WinWindows : WindowFinder {
    override fun find(pid: Long, title: String): PhoneWindow? {
        var found: Rectangle? = null
        User32.INSTANCE.EnumWindows({ window, _ ->
            val owner = IntByReference()
            User32.INSTANCE.GetWindowThreadProcessId(window, owner)
            if (owner.value.toLong() == pid && isPhone(window, title)) {
                val rect = WinDef.RECT()
                if (User32.INSTANCE.GetWindowRect(window, rect)) found = rect.toRectangle()
            }
            found == null
        }, null)
        return found?.let { PhoneWindow(it) }
    }

    /** The scrcpy process can also own a console window, so check the title too. */
    private fun isPhone(window: WinDef.HWND, title: String): Boolean {
        val style = User32.INSTANCE.GetWindowLong(window, WinUser.GWL_STYLE)
        return User32.INSTANCE.IsWindowVisible(window) && style and WinUser.WS_MINIMIZE == 0 && WindowUtils.getWindowTitle(window) == title
    }
}

/** X11 only. Wayland doesn't tell apps where other windows are, so there the toolbar floats by itself. */
private class X11Windows : WindowFinder {
    private val x11 = X11.INSTANCE
    private val display = x11.XOpenDisplay(null) ?: error("No X11 display")

    override fun find(pid: Long, title: String): PhoneWindow? =
        search(x11.XDefaultRootWindow(display), title, 0, 0, depth = 0)?.let { PhoneWindow(it) }

    /** Window managers wrap each window in their own frame, so look a few levels down. */
    private fun search(parent: X11.Window, title: String, left: Int, top: Int, depth: Int): Rectangle? {
        val children = PointerByReference()
        val count = IntByReference()
        if (x11.XQueryTree(display, parent, X11.WindowByReference(), X11.WindowByReference(), children, count) == 0) return null
        val list = children.value ?: return null
        val ids = list.getLongArray(0, count.value)
        x11.XFree(list)
        for (id in ids) {
            val window = X11.Window(id)
            val at = X11.XWindowAttributes()
            if (x11.XGetWindowAttributes(display, window, at) == 0 || at.map_state != X11.IsViewable) continue
            val x = left + at.x + at.border_width
            val y = top + at.y + at.border_width
            if (name(window) == title) return Rectangle(x, y, at.width, at.height)
            if (depth < 3) search(window, title, x, y, depth + 1)?.let { return it }
        }
        return null
    }

    private fun name(window: X11.Window): String? {
        val name = PointerByReference()
        if (x11.XFetchName(display, window, name) == 0) return null
        val text = name.value ?: return null
        return text.getString(0).also { x11.XFree(text) }
    }
}
