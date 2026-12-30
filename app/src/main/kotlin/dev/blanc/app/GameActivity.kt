package dev.blanc.app

import android.app.Activity
import android.app.ActivityManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.util.Log
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import dev.blanc.core.BlancCore
import dev.blanc.core.account.AccountStore
import dev.blanc.core.install.VersionResolver
import dev.blanc.core.launch.Account
import dev.blanc.core.launch.GameLauncher
import dev.blanc.core.launch.GameOptions
import dev.blanc.core.runtime.LwjglPick
import dev.blanc.core.runtime.OptionsPreset
import dev.blanc.core.runtime.PerformanceProfile
import dev.blanc.core.runtime.Renderer
import dev.blanc.core.runtime.RuntimeLayout
import org.lwjgl.glfw.CallbackBridge
import java.io.File
import kotlin.math.max

/**
 * Full-screen game surface with on-screen controls. Runs in the ":game" process and starts
 * Minecraft through libpojavexec (see PojavRuntime). Output and errors go to
 * <files>/blanc/logs/latest.log.
 *
 * Performance: on high-resolution screens the game renders at a lower resolution and the system
 * scales it up (see [resolutionScale]); first-run game options are tuned for phones.
 * LWJGL: the pack (3.3.3 or 3.4.1) is chosen from the LWJGL version the game version declares.
 */
class GameActivity : Activity(), SurfaceHolder.Callback {
    private var started = false
    private var sizeApplied = false
    private lateinit var controls: ControlsOverlay

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val surfaceView = SurfaceView(this)
        surfaceView.holder.addCallback(this)
        controls = ControlsOverlay(this)
        val root = FrameLayout(this)
        root.addView(surfaceView, FrameLayout.LayoutParams(-1, -1))
        root.addView(controls, FrameLayout.LayoutParams(-1, -1))
        setContentView(root)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    /** Back button = Escape in game. */
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (controls.gameControlsActive) {
            CallbackBridge.sendKey(ControlsOverlay.KEY_ESCAPE, 0, true, 0)
            CallbackBridge.sendKey(ControlsOverlay.KEY_ESCAPE, 0, false, 0)
        } else {
            super.onBackPressed()
        }
    }

    @Suppress("DEPRECATION")
    private fun hideSystemUi() {
        window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN or
            View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
            View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
            View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
            View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
            View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
    }

    override fun surfaceCreated(holder: SurfaceHolder) {}

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (started) return
        val scale = resolutionScale(max(width, height))
        if (!sizeApplied && scale < 1f) {
            // Render at a lower resolution; the system scales it to the screen. This triggers
            // surfaceChanged again with the smaller size, and the game starts then.
            sizeApplied = true
            controls.cursorScale = scale
            holder.setFixedSize((width * scale).toInt().coerceAtLeast(480), (height * scale).toInt().coerceAtLeast(270))
            return
        }
        started = true
        startGame(holder.surface, width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {}

    /**
     * Render resolution factor. Automatic: 80% on very high-resolution screens (2200 px or more on
     * the long side), 90% from 1800 px, otherwise native. A fixed value (40-100) can be stored in
     * the "res_scale" preference.
     */
    private fun resolutionScale(longSidePx: Int): Float {
        val pref = getSharedPreferences("blanc", MODE_PRIVATE).getInt("res_scale", 0)
        if (pref in 40..100) return pref / 100f
        return when {
            longSidePx >= 2200 -> 0.8f
            longSidePx >= 1800 -> 0.9f
            else -> 1f
        }
    }

    private fun startGame(surface: Surface, width: Int, height: Int) {
        val version = intent.getStringExtra("version")
        if (version.isNullOrBlank()) {
            finish()
            return
        }
        val root = File(filesDir, "blanc")
        val layout = RuntimeLayout(root)
        val logFile = GameLauncher.logFile(layout)
        logFile.parentFile?.mkdirs()
        logFile.writeText("")

        val core = BlancCore(root)
        // LWJGL pack for this game version (3.3.3 for most, 3.4.1 for the newest versions)
        val lwjglDir = try {
            val libs = VersionResolver(core.dirs).resolve(version).json.libraries
            layout.lwjglDirFor(LwjglPick.packFor(libs).dirName)
        } catch (t: Throwable) {
            layout.lwjglDir
        }

        val memInfo = ActivityManager.MemoryInfo()
        (getSystemService(ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memInfo)
        val totalRamMb = (memInfo.totalMem / (1024 * 1024)).toInt()
        var profile = PerformanceProfile.forDevice(totalRamMb, Runtime.getRuntime().availableProcessors())
        // RAM chosen in Settings (0 = automatic)
        val ramPref = getSharedPreferences("blanc", MODE_PRIVATE).getInt(MainActivity.PREF_RAM, 0)
        if (ramPref > 0) profile = profile.copy(maxRamMb = ramPref)
        val account = AccountStore(File(root, "accounts.json")).selectedAccount() ?: Account.offline("Player")
        val nativeDir = applicationInfo.nativeLibraryDir
        val glRenderer = GlRenderer.forVersion(version)
        val tier = profile.tier

        // Big stack: HotSpot's main thread needs it.
        Thread(null, {
            val code = try {
                val gameDir = File(root, "game")
                if (OptionsPreset.writeIfMissing(gameDir, tier)) {
                    logFile.appendText("First run: performance options written (${tier.name})\n")
                }
                logFile.appendText("LWJGL folder: ${lwjglDir.name}\n")
                // The last -D wins, so the freetype path of the chosen pack overrides the default one.
                val jvmExtra = PojavRuntime.bridgeJvmArgs(layout, width, height, glRenderer) +
                    "-Dorg.lwjgl.freetype.libname=${File(lwjglDir, "libfreetype.so").absolutePath}"
                val prepared = GameLauncher(core, layout).prepare(
                    version,
                    GameOptions(
                        gameDir = gameDir,
                        account = account,
                        width = width,
                        height = height,
                        profile = profile,
                        renderer = if (glRenderer == GlRenderer.GL4ES) Renderer.GL4ES else Renderer.MOBILEGL,
                        lwjglDir = lwjglDir,
                        // java.library.path: LWJGL natives + this app's native libs (libpojavexec)
                        nativesDir = File("${lwjglDir.absolutePath}:$nativeDir"),
                        extraJvmArgs = jvmExtra,
                    ),
                )
                PojavRuntime.launch(
                    this, surface, prepared, gameDir, logFile, width, height, glRenderer, lwjglDir,
                ) {
                    controls.gameControlsActive = true
                }
            } catch (t: Throwable) {
                Log.e(TAG, "launch failed", t)
                logFile.appendText("launch failed: ${Log.getStackTraceString(t)}\n")
                -100
            }
            Log.i(TAG, "game exited with $code")
            logFile.appendText("game exited with code $code\n")
            // A JVM cannot be restarted in this process, so end it.
            Process.killProcess(Process.myPid())
        }, "blanc-game", 64L * 1024 * 1024).start()
    }

    private companion object {
        const val TAG = "BlancGame"
    }
}
