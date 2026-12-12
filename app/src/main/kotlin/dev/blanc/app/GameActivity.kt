package dev.blanc.app

import android.app.Activity
import android.app.ActivityManager
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.util.Log
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import dev.blanc.core.BlancCore
import dev.blanc.core.launch.Account
import dev.blanc.core.launch.GameLauncher
import dev.blanc.core.launch.GameOptions
import dev.blanc.core.nativebridge.JvmLauncher
import dev.blanc.core.runtime.PerformanceProfile
import dev.blanc.core.runtime.RuntimeLayout
import java.io.File

/**
 * Full-screen game surface. Runs in the ":game" process.
 *
 * The Surface is handed to the native EGL bridge. The game still cannot draw until the
 * GLFW layer that calls the bridge exists (see docs/CORE_STATUS.md).
 * Output and errors go to <files>/blanc/logs/latest.log (shown by the main screen's log button).
 */
class GameActivity : Activity(), SurfaceHolder.Callback {
    private var started = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes = window.attributes.apply {
                layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
        }
        val view = SurfaceView(this)
        view.holder.addCallback(this)
        setContentView(view)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemUi()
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

    override fun surfaceCreated(holder: SurfaceHolder) {
        RenderBridge.setSurface(holder.surface)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        RenderBridge.setSurface(holder.surface)
        if (started) return
        started = true
        startGame(width, height)
    }

    override fun surfaceDestroyed(holder: SurfaceHolder) {
        RenderBridge.setSurface(null)
    }

    private fun startGame(width: Int, height: Int) {
        val version = intent.getStringExtra("version")
        if (version.isNullOrBlank()) {
            finish()
            return
        }
        val root = File(filesDir, "blanc")
        val logFile = GameLauncher.logFile(RuntimeLayout(root))
        logFile.parentFile?.mkdirs()
        logFile.delete()

        val memInfo = ActivityManager.MemoryInfo()
        (getSystemService(ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memInfo)
        val totalRamMb = (memInfo.totalMem / (1024 * 1024)).toInt()
        val profile = PerformanceProfile.forDevice(totalRamMb, Runtime.getRuntime().availableProcessors())

        // Big stack: HotSpot's main thread needs it.
        Thread(null, {
            val code = try {
                val prepared = GameLauncher(BlancCore(root), RuntimeLayout(root)).prepare(
                    version,
                    GameOptions(
                        gameDir = File(root, "game"),
                        account = Account.offline("Player"),
                        width = width,
                        height = height,
                        profile = profile,
                    ),
                )
                JvmLauncher.launch(
                    prepared.libJvm,
                    prepared.preloadLibs,
                    prepared.envVars,
                    prepared.plan.jvmArgs,
                    prepared.plan.mainClass,
                    prepared.plan.gameArgs,
                )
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
