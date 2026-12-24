package com.justin.skyclock.content

import android.content.Context
import android.app.Activity
import android.content.ContextWrapper
import android.content.pm.ApplicationInfo
import android.os.SystemClock
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import com.pico.spatial.ui.foundation.material.backgroundMaterial
import com.pico.spatial.ui.platform.Material
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.edit
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.pico.spatial.ui.design.PicoTheme
import com.pico.spatial.ui.design.Text
import com.pico.spatial.ui.platform.resize.SpatialContainerUtils
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

internal enum class Menu {
    HIDDEN, MAIN, FACE, SIZE;

    val clockOpensControls get() = this == HIDDEN
    val autoHide get() = this == MAIN

    companion object {
        fun onLaunch(savedFace: String?) =
            if (savedFace != null && Face.restore(savedFace).name != savedFace) FACE else MAIN
    }
}

@Composable
fun HomePage(modifier: Modifier) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("sky", Context.MODE_PRIVATE) }
    // A launch preview never overwrites a deliberate face selection.
    val activity = remember(context) {
        generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull()
    }
    val savedFace = remember(prefs) { prefs.getString("face", "CLOUD") }
    val launchFace = remember(activity) {
        val requested = activity?.intent?.getStringExtra("previewFace")
        Face.entries.find { it.name == requested }
    }
    var face by remember { mutableStateOf(launchFace ?: Face.restore(savedFace)) }
    LaunchedEffect(prefs) {
        val restored = Face.restore(savedFace)
        if (savedFace != null && restored.name != savedFace && prefs.getString("face", null) == savedFace) {
            prefs.edit { putString("face", restored.name) }
        }
    }
    // A debug launch can open either real mode without changing the user's default.
    val previewFocus = remember(activity) {
        activity?.intent?.takeIf {
            context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 &&
                it.hasExtra("previewFocus")
        }?.getBooleanExtra("previewFocus", false)
    }
    var focus by remember { mutableStateOf(previewFocus ?: prefs.getBoolean("focus", false)) }
    val boot = remember(context) {
        try {
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, -1)
        } catch (_: SecurityException) {
            -1
        }
    }
    var wall by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var elapsed by remember { mutableLongStateOf(SystemClock.elapsedRealtime()) }
    var timer by remember {
        mutableStateOf(SavedTimer(
            prefs.getString("phase", null),
            prefs.getString("status", null),
            prefs.getLong("value", 0L),
            prefs.getLong("elapsedDeadline", 0L),
            prefs.getInt("boot", -1)
        ).restore(wall, elapsed, boot))
    }
    var menu by remember {
        val showBar = activity?.intent?.getBooleanExtra("showControls", false) == true
        mutableStateOf(when {
            activity?.intent?.getBooleanExtra("showFacePicker", false) == true -> Menu.FACE
            launchFace != null && !showBar -> Menu.HIDDEN
            else -> Menu.onLaunch(savedFace)
        })
    }
    var revision by remember { mutableIntStateOf(0) }
    var rejected by remember { mutableStateOf(false) }

    fun open(target: Menu) {
        menu = target
        revision++
        rejected = false
    }
    fun refresh() {
        wall = System.currentTimeMillis()
        elapsed = SystemClock.elapsedRealtime()
        val updated = timer.at(elapsed)
        if (timer != updated && focus && (menu == Menu.HIDDEN || menu == Menu.MAIN)) open(Menu.MAIN)
        timer = updated
    }
    LaunchedEffect(focus, timer) {
        val saved = timer.save(wall, elapsed, boot)
        prefs.edit {
            if (previewFocus == null) putBoolean("focus", focus)
            putString("phase", saved.phase)
            putString("status", saved.status)
            putLong("value", saved.value)
            putLong("elapsedDeadline", saved.deadline)
            putInt("boot", saved.boot)
        }
    }
    LaunchedEffect(menu, revision) {
        if (menu.autoHide) {
            delay(10_000)
            if (menu.autoHide) menu = Menu.HIDDEN
        }
    }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle, timer, focus) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                refresh()
                val wait = when {
                    !focus -> minOf(5000L, 60_000L - wall % 60_000L)
                    timer.status == Status.RUNNING -> (timer.left(elapsed) - 1L) % 1000L + 1L
                    else -> break
                }
                delay(wait)
            }
        }
    }
    val value = if (focus) timer.display(elapsed)
        else localDisplay(Instant.ofEpochMilli(wall).atZone(ZoneId.systemDefault()).toLocalTime())
    val density = LocalDensity.current
    BoxWithConstraints(modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
        val controls = menu != Menu.HIDDEN
        val timerSpace = if (focus) 56.dp else 0.dp
        // A ray near the lower edge can land on the clock instead of the
        // detached toolbar. Never let it toggle a visible menu out of existence.
        val clockInput = if (menu.clockOpensControls) {
            Modifier.clickable(remember { MutableInteractionSource() }, indication = null,
                role = Role.Button, onClickLabel = "显示设置") { open(Menu.MAIN) }
        } else Modifier
        Box(Modifier.fillMaxSize().padding(bottom = timerSpace).then(clockInput)) {
            ClockArt(face, value, Modifier.matchParentSize(), countdown = focus, controlsVisible = controls)
        }
        if (focus) {
            Row(Modifier.padding(bottom = 4.dp).height(48.dp)
                .clip(CircleShape).backgroundMaterial(style = Material.Regular)
                .padding(horizontal = 22.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalAlignment = Alignment.CenterVertically) {
                Text(timer.label, color = PicoTheme.colorScheme.labelPrimary, style = PicoTheme.typography.bodyMedium)
                Box(Modifier.size(180.dp, 6.dp).background(PicoTheme.colorScheme.labelPrimary.copy(alpha = .17f), CircleShape)) {
                    val progress = 1f - timer.left(elapsed).toFloat() / timer.duration
                    Box(Modifier.fillMaxWidth(progress).fillMaxHeight()
                        .background(if (timer.phase == Phase.REST) Color(0xFF4599DF) else Color(0xFFF58A49), CircleShape))
                }
            }
        }
        // The SDK attaches this surface outside the clock's measurement bounds.
        if (controls) GlassToolbar {
            when (menu) {
                Menu.MAIN -> {
                    val modeWidth = BarLayout.mode(focus)
                    GlassGroup(active = if (focus) 1 else 0, cell = modeWidth) {
                        Choice("时间", modeWidth, !focus) { focus = false; refresh(); open(Menu.MAIN) }
                        Choice("番茄钟", modeWidth, focus) { focus = true; refresh(); open(Menu.MAIN) }
                    }
                    if (focus) GlassGroup {
                        Choice(timer.action, BarLayout.play, primary = true) {
                            wall = System.currentTimeMillis()
                            elapsed = SystemClock.elapsedRealtime()
                            timer = timer.advance(elapsed)
                            open(Menu.MAIN)
                        }
                        Choice("重置", BarLayout.reset) { timer = Timer(); open(Menu.MAIN) }
                    }
                    GlassGroup {
                        Choice("表盘", BarLayout.setting(focus)) { open(Menu.FACE) }
                        Choice("大小", BarLayout.setting(focus)) { open(Menu.SIZE) }
                        if (focus) Choice("收起", BarLayout.close(true)) { open(Menu.HIDDEN) }
                    }
                    if (!focus) GlassGroup {
                        Choice("收起", BarLayout.close(false)) { open(Menu.HIDDEN) }
                    }
                }
                Menu.FACE -> {
                    GlassGroup { Choice("返回") { open(Menu.MAIN) } }
                    GlassGroup(active = face.ordinal, cell = BarLayout.face) {
                        Face.entries.forEach { option ->
                            Choice(option.title, BarLayout.face, face == option) {
                                face = option
                                prefs.edit { putString("face", option.name) }
                            }
                        }
                    }
                    GlassGroup { Choice("完成") { open(Menu.HIDDEN) } }
                }
                Menu.SIZE -> {
                    val presets = listOf("小" to 990, "大" to 1800, "超大" to 2250, "巨幕" to 2700)
                    val selected = presets.indexOfFirst { kotlin.math.abs(this@BoxWithConstraints.maxWidth.value - it.second) < 2f }
                    GlassGroup { Choice("返回") { open(Menu.MAIN) } }
                    GlassGroup(active = selected, cell = BarLayout.size) {
                        presets.forEachIndexed { index, (name, w) ->
                            Choice(name, BarLayout.size, selected == index) {
                                open(Menu.SIZE)
                                rejected = !with(density) {
                                    SpatialContainerUtils.resizeCurrentWindowContainer(
                                        context, w.dp.roundToPx(), (w * 17 / 45).dp.roundToPx()
                                    )
                                }
                            }
                        }
                    }
                    GlassGroup {
                        if (rejected) BarLabel("请拖动边角", PicoTheme.typography.bodyMedium,
                            Modifier.width(BarLayout.hint.dp))
                        Choice("完成") { open(Menu.HIDDEN) }
                    }
                }
                Menu.HIDDEN -> Unit
            }
        }
    }
}
