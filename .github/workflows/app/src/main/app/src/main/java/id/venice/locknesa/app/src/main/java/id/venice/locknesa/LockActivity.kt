package id.venice.locknesa

import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity

class LockActivity : AppCompatActivity() {

    companion object {
        @Volatile var isForeground = false
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var dpm: DevicePolicyManager
    private val admin by lazy { ComponentName(this, AdminReceiver::class.java) }

    private lateinit var input: EditText
    private lateinit var msg: TextView
    private lateinit var panelLocked: LinearLayout
    private lateinit var panelUnlocked: LinearLayout

    private val reassert = Runnable {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        if (Prefs.isLocked(this) &&
            pm.isInteractive &&
            System.currentTimeMillis() > Prefs.pausedUntil(this) &&
            !isFinishing
        ) {
            bringToFront()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_DISMISS_KEYGUARD
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        }

        setContentView(R.layout.activity_lock)

        input = findViewById(R.id.input)
        msg = findViewById(R.id.msg)
        panelLocked = findViewById(R.id.panelLocked)
        panelUnlocked = findViewById(R.id.panelUnlocked)

        findViewById<Button>(R.id.btnUnlock).setOnClickListener { tryUnlock() }
        findViewById<Button>(R.id.btnLockAgain).setOnClickListener { lockNow() }
        findViewById<Button>(R.id.btnSettings).setOnClickListener { open(Settings.ACTION_SETTINGS) }
        findViewById<Button>(R.id.btnHomeSettings).setOnClickListener { open(Settings.ACTION_HOME_SETTINGS) }
        findViewById<Button>(R.id.btnAccessibility).setOnClickListener { open(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
        findViewById<Button>(R.id.btnPause).setOnClickListener {
            Prefs.pause(this, 30_000L)
            msg.text = "Penjaga dijeda 30 detik"
        }

        LockService.start(this)
        applyState()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        applyState()
    }

    override fun onResume() {
        super.onResume()
        isForeground = true
        handler.removeCallbacks(reassert)
        applyState()
        if (Prefs.isLocked(this)) input.requestFocus()
    }

    override fun onPause() {
        super.onPause()
        isForeground = false
        handler.removeCallbacks(reassert)
        if (Prefs.isLocked(this) && !isChangingConfigurations) {
            handler.postDelayed(reassert, 450L)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Prefs.isLocked(this)) {
            handler.removeCallbacks(reassert)
            handler.postDelayed(reassert, 300L)
        }
    }

    /** Menelan Back, Recents, Menu, dan Escape selama terkunci. */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (Prefs.isLocked(this)) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BACK,
                KeyEvent.KEYCODE_APP_SWITCH,
                KeyEvent.KEYCODE_MENU,
                KeyEvent.KEYCODE_ESCAPE -> return true
            }
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onDestroy() {
        handler.removeCallbacks(reassert)
        super.onDestroy()
    }

    private fun applyState() {
        val locked = Prefs.isLocked(this)
        panelLocked.visibility = if (locked) View.VISIBLE else View.GONE
        panelUnlocked.visibility = if (locked) View.GONE else View.VISIBLE
        if (locked) {
            msg.text = ""
            input.setText("")
            enterKiosk()
        } else {
            exitKiosk()
        }
    }

    private fun enterKiosk() {
        try {
            if (dpm.isDeviceOwnerApp(packageName)) {
                dpm.setLockTaskPackages(admin, arrayOf(packageName))
                dpm.setKeyguardDisabled(admin, true)
            }
            startLockTask()
        } catch (t: Throwable) {
            // tanpa device owner / pinning dimatikan: tetap jalan dengan overlay + HOME
        }
    }

    private fun exitKiosk() {
        try {
            stopLockTask()
        } catch (t: Throwable) {
        }
        try {
            if (dpm.isDeviceOwnerApp(packageName)) dpm.setKeyguardDisabled(admin, false)
        } catch (t: Throwable) {
        }
    }

    private fun bringToFront() {
        try {
            startActivity(
                Intent(this, LockActivity::class.java).addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                )
            )
        } catch (t: Throwable) {
        }
    }

    private fun lockNow() {
        Prefs.setLocked(this, true)
        applyState()
        LockService.start(this)
        try {
            if (dpm.isAdminActive(admin)) dpm.lockNow()
        } catch (t: Throwable) {
        }
    }

    private fun tryUnlock() {
        if (input.text.toString() == Prefs.password(this)) {
            Prefs.setLocked(this, false)
            applyState()
            LockService.start(this)
        } else {
            msg.text = "Sandi salah. Coba lagi."
            input.setText("")
            try {
                val v = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    v.vibrate(VibrationEffect.createOneShot(200, VibrationEffect.DEFAULT_AMPLITUDE))
                } else {
                    @Suppress("DEPRECATION")
                    v.vibrate(200)
                }
            } catch (t: Throwable) {
            }
        }
    }

    private fun open(action: String) {
        try {
            startActivity(Intent(action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (t: Throwable) {
        }
    }
}
