package app.channelsplus.setup

import android.accessibilityservice.AccessibilityService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.widget.Toast
import java.util.concurrent.atomic.AtomicBoolean

/** The setup flow never runs from accessibility events or background refreshes. */
class ProjectivySetupService : AccessibilityService() {
    private class SetupStopped(message: String) : Exception(message)
    private class RowPlacementStopped(val row: String, detail: String) : Exception(detail)
    private data class Header(val name: String, val node: AccessibilityNodeInfo)

    private val running = AtomicBoolean(false)
    private val mainHandler = Handler(Looper.getMainLooper())
    private var overlay: SetupProgressOverlay? = null
    private val removeOverlayTask = Runnable { removeOverlay() }

    override fun onServiceConnected() {
        instance = this
    }

    override fun onAccessibilityEvent(event: android.view.accessibility.AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        mainHandler.post { removeOverlay() }
        return super.onUnbind(intent)
    }

    private fun begin(rows: List<String>, skippedRows: List<String>) {
        if (rows.isEmpty() || !running.compareAndSet(false, true)) return
        Thread {
            try {
                val memory = SetupMemory(this)
                var plan = memory.plan(rows)
                if (plan.turnOn.size < rows.size) {
                    val row = rows.first { it !in plan.turnOn }
                    val look = lookAtRows(row, first = row == rows.first(), count = rows.size)
                    if (!look.found) {
                        // Projectivy lost its settings, so start over.
                        Log.i(TAG, "Remembered rows are not on the home screen; setting up every row")
                        memory.forget()
                        plan = memory.plan(rows)
                    } else {
                        // Rows moved or hidden in Projectivy are put back.
                        val checked = SetupMemory.reconcile(plan, rows, look.shown, look.firstInPlace)
                        if (checked != plan) {
                            Log.i(TAG, "Home screen differs from the last setup: turn on ${checked.turnOn.size - plan.turnOn.size} more, arrange from ${checked.arrangeFrom}")
                        }
                        plan = checked
                    }
                }
                Log.i(TAG, "Home screen setup plan: turn on ${plan.turnOn.size} of ${rows.size}, arrange from ${plan.arrangeFrom}")
                turnOnRows(rows, plan.turnOn, memory)
                val placementFailures = mutableListOf<String>()
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.TIRAMISU) {
                    // Only the rows already in place stay remembered while others move, in case setup stops.
                    memory.rememberOrder(rows.take(plan.arrangeFrom))
                    placementFailures += moveRows(rows, plan.arrangeFrom)
                    val placed = rows.takeWhile { it !in placementFailures }
                    memory.rememberOrder(placed)
                }
                Log.i(TAG, "Home screen setup finished: rows=${rows.size}")
                mainHandler.post {
                    overlay?.finished()
                    if (placementFailures.isNotEmpty()) {
                        Toast.makeText(
                            this,
                            "Couldn't arrange ${placementFailures.joinToString(", ")}. Try Update now again.",
                            Toast.LENGTH_LONG,
                        ).show()
                    } else if (skippedRows.isNotEmpty()) {
                        Toast.makeText(this, "Could not publish: ${skippedRows.joinToString(", ")}", Toast.LENGTH_LONG).show()
                    }
                    mainHandler.postDelayed(removeOverlayTask, FINISHED_SCREEN_MS)
                }
            } catch (error: Exception) {
                val reason = if (error is SetupStopped) error.message else error.javaClass.simpleName
                Log.w(TAG, "Home screen setup stopped: $reason")
                mainHandler.post { removeOverlay() }
                mainHandler.post { Toast.makeText(this, "Couldn't arrange your rows. Try Update now again.", Toast.LENGTH_LONG).show() }
            } finally {
                running.set(false)
            }
        }.start()
    }

    private fun showProgress(rows: Int) {
        if (rows <= 0) return
        mainHandler.post { showOverlay(SetupProgressOverlay(this, rows)) }
    }

    private fun showOverlay(value: SetupProgressOverlay) {
        removeOverlay()
        runCatching {
            overlay = value.also { it.show() }
            mainHandler.postDelayed(removeOverlayTask, OVERLAY_LIMIT_MS)
        }.onFailure {
            overlay = null
            Log.w(TAG, "Setup progress screen unavailable: ${it.javaClass.simpleName}")
        }
    }

    private fun advance(description: String) {
        mainHandler.post { overlay?.advance(description) }
    }

    private fun removeOverlay() {
        mainHandler.removeCallbacks(removeOverlayTask)
        overlay?.remove()
        overlay = null
    }

    /** What the home screen shows from [row] down; [firstInPlace] only means something for the first row. */
    private class Look(val found: Boolean, val firstInPlace: Boolean, val shown: List<String>)

    /**
     * Looks at the Projectivy home screen from [row], which an earlier run set up, down through
     * [count] rows. The [first] row should still sit right under Continue Watching, or at the top
     * without it. Only Up and Down move the focus here; nothing is opened.
     */
    private fun lookAtRows(row: String, first: Boolean, count: Int): Look = try {
        goHome()
        enterRail()
        if (!focusHeader(row)) {
            Log.i(TAG, "Looked for $row; rows on screen: ${names().joinToString(" | ")}; focused: ${focusedName()}")
            Look(found = false, firstInPlace = false, shown = emptyList())
        } else {
            var inPlace = true
            if (first) {
                press(GLOBAL_ACTION_DPAD_UP)
                val above = focusedName()
                inPlace = above == row || above == ProjectivyRowOrder.CONTINUE_WATCHING
                if (above != row) press(GLOBAL_ACTION_DPAD_DOWN)
            }
            Look(found = true, firstInPlace = inPlace, shown = namesDown(count))
        }
    } catch (error: SetupStopped) {
        Log.i(TAG, "Could not look for $row: ${error.message}")
        Look(found = false, firstInPlace = false, shown = emptyList())
    }

    /** Up to [count] row names from the focused header down, pressing Down until the rail ends. */
    private fun namesDown(count: Int): List<String> {
        val seen = listOfNotNull(focusedName()).toMutableList()
        var unchanged = 0
        while (seen.size < count && unchanged < MAX_UNCHANGED_PRESSES) {
            press(GLOBAL_ACTION_DPAD_DOWN)
            val name = focusedName()
            if (name == null || name == seen.lastOrNull()) unchanged++ else { unchanged = 0; seen += name }
        }
        return seen
    }

    private fun turnOnRows(rows: List<String>, turnOn: List<String>, memory: SetupMemory) {
        rows.filter { it !in turnOn }.forEach { advance("$it is already on") }
        if (turnOn.isEmpty()) return
        openChannelSettings()
        val appName = applicationInfo.loadLabel(packageManager).toString()
        turnOn.forEach { row ->
            openRowSettings(appName, row)
            val visible = await("the Visible switch") { clickableParent(titleNode(it, "Visible")) }
            if (!isSwitchOn(visible)) {
                click(visible)
                await("$row to turn on") { root -> clickableParent(titleNode(root, "Visible"))?.takeIf(::isSwitchOn) }
            }
            press(GLOBAL_ACTION_BACK)
            memory.rememberTurnedOn(listOf(row))
            Log.i(TAG, "Projectivy row enabled: $row")
            advance("Turned on $row")
        }
    }

    private fun openRowSettings(appName: String, row: String) {
        repeat(MAX_GROUP_RETRIES) {
            try {
                showRowSettings(appName, row)
                return
            } catch (error: SetupStopped) {
                Log.i(TAG, "Retrying $row from the home screen: ${error.message}")
                // Newly published rows become visible after Projectivy returns to its home screen.
                goHome()
                openChannelSettings()
            }
        }
        showRowSettings(appName, row)
    }

    private fun showRowSettings(appName: String, row: String) {
        click(await("the app channel group") { titleNode(it, appName) })
        if (heading() != row) {
            click(findRowScrolling(row))
            await("settings for $row") { root -> row.takeIf { heading(root) == it } }
        }
    }

    private fun openChannelSettings() {
        startActivity(Intent(ACTION_SETTINGS).setPackage(PROJECTIVY).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        click(await("Projectivy channel settings") { titleNode(it, "Edit channels") })
    }

    private fun goHome() {
        leaveSettings()
        val launch = packageManager.getLeanbackLaunchIntentForPackage(PROJECTIVY)
            ?: throw SetupStopped("Projectivy is not installed")
        startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        await("the Projectivy home screen") { root -> root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.takeIf { heading(root) == null } }
        SystemClock.sleep(HOME_SETTLE_MS)
    }

    private fun moveRows(rows: List<String>, arrangeFrom: Int): List<String> {
        rows.take(arrangeFrom).forEach { advance("$it is already in place") }
        if (arrangeFrom >= rows.size) return emptyList()
        goHome()
        enterRail()
        val hasContinueWatching = focusHeader(ProjectivyRowOrder.CONTINUE_WATCHING)
        val failures = mutableListOf<String>()
        ProjectivyRowOrder.placements(rows, hasContinueWatching).drop(arrangeFrom).forEach { (row, anchor) ->
            try {
                placeRow(row, anchor)
                advance("Arranged $row")
            } catch (stopped: RowPlacementStopped) {
                Log.w(TAG, "Could not arrange ${stopped.row}: ${stopped.message}")
                failures += stopped.row
                advance("Could not arrange ${stopped.row}")
            }
        }
        rows.firstOrNull()?.let { returnToRows(if (hasContinueWatching) ProjectivyRowOrder.CONTINUE_WATCHING else it) }
        return failures
    }

    private fun returnToRows(row: String) {
        try {
            if (!focusHeader(row)) throw SetupStopped("$row was not found")
            press(GLOBAL_ACTION_DPAD_RIGHT)
        } catch (error: SetupStopped) {
            // Row placement has completed; a focus handoff failure does not undo it.
            Log.i(TAG, "Could not return focus to the rows: ${error.message}")
        }
    }

    private fun leaveSettings() {
        repeat(MAX_SETTINGS_DEPTH) {
            if (projectivyRoot()?.findAccessibilityNodeInfosByViewId(HEADING).isNullOrEmpty()) return
            press(GLOBAL_ACTION_BACK)
        }
    }

    private fun enterRail() {
        repeat(MAX_RAIL_PRESSES) {
            if (headers().any { it.node.isFocused }) return
            press(GLOBAL_ACTION_DPAD_LEFT)
        }
        throw SetupStopped("Projectivy row headers did not open")
    }

    private fun focusHeader(row: String): Boolean {
        var direction = GLOBAL_ACTION_DPAD_DOWN
        var unchanged = 0
        repeat(MAX_NAVIGATION_PRESSES) {
            val before = headers()
            val focused = before.indexOfFirst { it.node.isFocused }
            val target = before.indexOfFirst { it.name == row }
            if (target >= 0 && target == focused) return true
            if (target >= 0 && focused >= 0) direction = if (target < focused) GLOBAL_ACTION_DPAD_UP else GLOBAL_ACTION_DPAD_DOWN
            press(direction)
            unchanged = if (focusedName() == before.getOrNull(focused)?.name) unchanged + 1 else 0
            if (unchanged >= MAX_UNCHANGED_PRESSES) {
                if (direction == GLOBAL_ACTION_DPAD_UP) return false
                direction = GLOBAL_ACTION_DPAD_UP
                unchanged = 0
            }
        }
        return false
    }

    private fun placeRow(row: String, anchor: String?) {
        if (!focusHeader(row)) throw SetupStopped("$row was not found")
        val initial = settledNames()
        if (anchor != null && ProjectivyRowOrder.isDirectlyBelow(initial, row, anchor)) return
        click(await("the row reorder control") { it.findAccessibilityNodeInfosByViewId(HEADER_REORDER).firstOrNull() })
        try {
            var unchanged = 0
            var before = settledNames()
            repeat(MAX_MOVES) {
                val move = ProjectivyRowOrder.nextMove(before, row, anchor)
                Log.i(TAG, "Projectivy row order headers before move: ${before.joinToString(" | ")}; move=$move")
                when (move) {
                    null -> return
                    ProjectivyRowOrder.Move.RowNotVisible -> throw SetupStopped("$row was not moved because its header was not visible")
                    ProjectivyRowOrder.Move.DownAndStop -> {
                        press(GLOBAL_ACTION_DPAD_DOWN)
                        val after = settledNames()
                        Log.i(TAG, "Projectivy row order headers after safety move: ${after.joinToString(" | ")}; move=DownAndStop")
                        if (anchor != null && ProjectivyRowOrder.isDirectlyBelow(after, row, anchor)) {
                            Log.i(TAG, "Projectivy row placed after safety move: $row directly below $anchor")
                            return
                        }
                        throw RowPlacementStopped(row, "row appeared above Continue Watching; moved down once and stopped")
                    }
                    else -> Unit
                }
                press(if (move == ProjectivyRowOrder.Move.Up) GLOBAL_ACTION_DPAD_UP else GLOBAL_ACTION_DPAD_DOWN)
                val after = settledNames()
                Log.i(TAG, "Projectivy row order headers after move: ${after.joinToString(" | ")}; move=$move")
                unchanged = if (after == before) unchanged + 1 else 0
                if (unchanged >= MAX_UNCHANGED_PRESSES) {
                    if (anchor == null) return
                    throw SetupStopped("$row stopped moving")
                }
                // The settled order after this move is the order before the next one.
                before = after
            }
            throw SetupStopped("$row did not reach its place")
        } finally {
            press(GLOBAL_ACTION_BACK)
        }
    }

    private fun findRowScrolling(row: String): AccessibilityNodeInfo {
        await("Projectivy row list") { it.findAccessibilityNodeInfosByViewId(LIST).firstOrNull() }
        for (action in listOf(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD, AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD)) {
            repeat(MAX_SCROLLS) {
                val root = projectivyRoot() ?: throw SetupStopped("Projectivy closed its settings")
                titleNode(root, row)?.let { return it }
                val list = root.findAccessibilityNodeInfosByViewId(LIST).firstOrNull()
                if (list?.performAction(action) == true) SystemClock.sleep(STEP_MS)
            }
        }
        throw SetupStopped("$row was not found in Projectivy settings")
    }

    private fun projectivyRoot(): AccessibilityNodeInfo? =
        rootInActiveWindow?.takeIf { it.packageName?.toString() == PROJECTIVY }

    private fun <T : Any> await(label: String, find: (AccessibilityNodeInfo) -> T?): T {
        val deadline = SystemClock.uptimeMillis() + WAIT_MS
        while (SystemClock.uptimeMillis() < deadline) {
            projectivyRoot()?.let(find)?.let { return it }
            SystemClock.sleep(POLL_MS)
        }
        // Projectivy's own labels only, to see which screen it was on instead.
        Log.i(TAG, "Waiting for $label; on screen: ${screen().take(300)}")
        throw SetupStopped("Timed out waiting for $label")
    }

    private fun heading(root: AccessibilityNodeInfo? = projectivyRoot()): String? =
        root?.findAccessibilityNodeInfosByViewId(HEADING)?.firstOrNull()?.text?.toString()

    private fun titleNode(root: AccessibilityNodeInfo, text: String): AccessibilityNodeInfo? =
        root.findAccessibilityNodeInfosByViewId(TITLE).firstOrNull { it.text?.toString()?.replace('￼', ' ')?.trim() == text }

    private fun clickableParent(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? =
        generateSequence(node) { it.parent }.firstOrNull { it.isClickable }

    private fun isSwitchOn(node: AccessibilityNodeInfo): Boolean =
        node.findAccessibilityNodeInfosByViewId(SWITCH).firstOrNull()?.isChecked == true

    private fun click(node: AccessibilityNodeInfo) {
        val target = clickableParent(node) ?: throw SetupStopped("A Projectivy setting was not clickable")
        if (!target.performAction(AccessibilityNodeInfo.ACTION_CLICK)) throw SetupStopped("Projectivy rejected a setting click")
        SystemClock.sleep(STEP_MS)
    }

    private fun press(action: Int) {
        if (projectivyRoot() == null) throw SetupStopped("Another app opened during setup")
        if (!performGlobalAction(action)) throw SetupStopped("Android rejected a navigation action")
        SystemClock.sleep(STEP_MS)
    }

    /** Projectivy's own labels on screen: its heading, settings and switches, rows and focus. */
    private fun screen(): String {
        val root = projectivyRoot() ?: return ""
        val titles = root.findAccessibilityNodeInfosByViewId(TITLE).joinToString("|") { it.text?.toString().orEmpty() }
        val switches = root.findAccessibilityNodeInfosByViewId(SWITCH).joinToString("") { if (it.isChecked) "1" else "0" }
        val focused = root.findFocus(AccessibilityNodeInfo.FOCUS_INPUT)?.let { node ->
            Rect().also(node::getBoundsInScreen).toShortString() + node.contentDescription
        }
        return listOf(heading(root), titles, switches, names().joinToString("|"), focused).joinToString("#")
    }

    private fun headers(): List<Header> = projectivyRoot()
        ?.findAccessibilityNodeInfosByViewId(HEADER_ICON)
        ?.mapNotNull { icon ->
            val header = icon.parent ?: return@mapNotNull null
            val label = header.contentDescription?.toString()?.takeIf(String::isNotBlank) ?: return@mapNotNull null
            Header(label, header)
        }
        ?.sortedBy { header -> Rect().also(header.node::getBoundsInScreen).top }
        .orEmpty()

    private fun names() = headers().map(Header::name)

    private fun settledNames(): List<String> {
        var previous = names()
        repeat(MAX_SETTLE_READS) {
            SystemClock.sleep(SETTLE_READ_MS)
            val current = names()
            if (current == previous) return current
            previous = current
        }
        return previous
    }

    private fun focusedName() = headers().firstOrNull { it.node.isFocused }?.name

    companion object {
        private const val TAG = "ChannelsPlusSetup"
        private const val PROJECTIVY = "com.spocky.projengmenu"
        private const val ACTION_SETTINGS = "tv.projectivy.SETTINGS"
        private const val HEADING = "$PROJECTIVY:id/decor_title"
        private const val HEADER_ICON = "$PROJECTIVY:id/header_icon"
        private const val HEADER_REORDER = "$PROJECTIVY:id/header_reorder"
        private const val TITLE = "android:id/title"
        private const val SWITCH = "android:id/switch_widget"
        private const val LIST = "android:id/list"
        private const val WAIT_MS = 10_000L
        private const val POLL_MS = 250L
        private const val STEP_MS = 900L
        private const val HOME_SETTLE_MS = 3_000L
        private const val MAX_SETTINGS_DEPTH = 4
        private const val MAX_RAIL_PRESSES = 6
        private const val MAX_NAVIGATION_PRESSES = 60
        private const val MAX_MOVES = 60
        private const val MAX_UNCHANGED_PRESSES = 3
        private const val MAX_SCROLLS = 20
        private const val MAX_GROUP_RETRIES = 3
        private const val MAX_SETTLE_READS = 8
        private const val SETTLE_READ_MS = 300L
        private const val FINISHED_SCREEN_MS = 2_500L
        private const val OVERLAY_LIMIT_MS = 30 * 60_000L

        @Volatile private var instance: ProjectivySetupService? = null

        fun isEnabled(context: Context): Boolean {
            val enabled = runCatching {
                Settings.Secure.getInt(context.contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1
            }.getOrDefault(false)
            if (!enabled) return false
            val expected = ComponentName(context, ProjectivySetupService::class.java).flattenToString()
            val services = Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                .orEmpty().split(':')
            return services.any { it.equals(expected, ignoreCase = true) }
        }

        fun isReady(context: Context): Boolean = isEnabled(context) && instance != null

        fun isInstalled(context: Context): Boolean = runCatching {
            context.packageManager.getApplicationInfo(PROJECTIVY, 0)
        }.isSuccess

        /** Returns false unless the user has enabled this service and Android has connected it. */
        fun showProgress(context: Context, rows: Int): Boolean {
            if (!isReady(context)) return false
            val service = instance ?: return false
            service.showProgress(rows)
            return true
        }

        fun reportPublishedRow(title: String, success: Boolean) {
            instance?.advance(if (success) "Published $title" else "Could not publish $title")
        }

        /** Starts only after the explicit Add to home screen / Update now action publishes rows. */
        fun start(rows: List<String>, skippedRows: List<String> = emptyList()): Boolean {
            val service = instance ?: return false
            service.begin(rows, skippedRows)
            return true
        }

        fun cancelProgress() {
            instance?.let { service -> service.mainHandler.post { service.removeOverlay() } }
        }

    }
}
