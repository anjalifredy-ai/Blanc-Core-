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
import dev.blanc.core.launch.Account
import dev.blanc.core.launch.GameLauncher
import dev.blanc.core.launch.GameOptions
import dev.blanc.core.runtime.PerformanceProfile
import dev.blanc.core.runtime.RuntimeLayout
import java.io.File

/**
 * Full-screen game surface with on-screen controls. Runs in the ":game" process and starts
 * Minecraft through libpojavexec (see PojavRuntime). Output and errors go to
 * <files>/blanc/logs/latest.log.
 */
class GameActivity : Activity(), SurfaceHolder.Callback {
    private var started = false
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

    /** Back button = Escape in game. */
    @Suppress("DEPRECATION")
    override fun onBackPressed() {
        if (controls.gameControlsActive) {
            sendBridgeKey(ControlsOverlay.KEY_ESCAPE, true)
            sendBridgeKey(ControlsOverlay.KEY_ESCAPE, false)
        } else {
            super.onBackPressed()
        }
    }

    /** Resolve the Java bridge at runtime so Kotlin compilation doesn't need its source symbol. */
    private fun sendBridgeKey(key: Int, down: Boolean) {
        val bridge = Class.forName("org.lwjgl.glfw.CallbackBridge")
        bridge.getMethod(
            "sendKey",
            Int::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
            Boolean::class.javaPrimitiveType,
            Int::class.javaPrimitiveType,
        ).invoke(null, key, 0, down, 0)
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

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
    }

    override fun surfaceCreated(holder: SurfaceHolder) {}

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        if (started) return
        started = true
        startGame(holder.surface, width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {}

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

        val memInfo = ActivityManager.MemoryInfo()
        (getSystemService(ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memInfo)
        val totalRamMb = (memInfo.totalMem / (1024 * 1024)).toInt()
        var profile = PerformanceProfile.forDevice(totalRamMb, Runtime.getRuntime().availableProcessors())
        // RAM chosen in Settings (0 = automatic)
        val ramPref = getSharedPreferences("blanc", MODE_PRIVATE).getInt(MainActivity.PREF_RAM, 0)
        if (ramPref > 0) profile = profile.copy(maxRamMb = ramPref)
        val account = AccountStore(File(root, "accounts.json")).selectedAccount() ?: Account.offline("Player")
        val nativeDir = applicationInfo.nativeLibraryDir

        // Big stack: HotSpot's main thread needs it.
        Thread(null, {
            val code = try {
                val gameDir = File(root, "game")
                val prepared = GameLauncher(BlancCore(root), layout).prepare(
                    version,
                    GameOptions(
                        gameDir = gameDir,
                        account = account,
                        width = width,
                        height = height,
                        profile = profile,
                        // java.library.path: LWJGL natives + this app's native libs (libpojavexec)
                        nativesDir = File("${layout.lwjglDir.absolutePath}:$nativeDir"),
                        extraJvmArgs = PojavRuntime.bridgeJvmArgs(layout, width, height),
                    ),
                )
                PojavRuntime.launch(this, surface, prepared, gameDir, logFile, width, height) {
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
