package id.venice.locknesa

import android.Manifest
import android.app.admin.DevicePolicyManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.app.ActivityCompat

class MainActivity : AppCompatActivity() {

    private lateinit var dpm: DevicePolicyManager
    private val admin by lazy { ComponentName(this, AdminReceiver::class.java) }
    private lateinit var status: TextView
    private lateinit var passInput: EditText

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        dpm = getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        setContentView(R.layout.activity_main)

        status = findViewById(R.id.status)
        passInput = findViewById(R.id.passInput)
        passInput.setText(Prefs.password(this))

        findViewById<Button>(R.id.btnAdmin).setOnClickListener { requestAdmin() }
        findViewById<Button>(R.id.btnAcc).setOnClickListener { open(Settings.ACTION_ACCESSIBILITY_SETTINGS) }
        findViewById<Button>(R.id.btnOverlay).setOnClickListener { requestOverlay() }
        findViewById<Button>(R.id.btnHome).setOnClickListener { open(Settings.ACTION_HOME_SETTINGS) }
        findViewById<Button>(R.id.btnAppInfo).setOnClickListener { openAppInfo() }
        findViewById<Button>(R.id.btnLock).setOnClickListener { startLock() }
        findViewById<Button>(R.id.btnRelease).setOnClickListener { release() }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ActivityCompat.requestPermissions(this, arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun refresh() {
        val sb = StringBuilder()
        sb.append(if (dpm.isAdminActive(admin)) "[ OK ] " else "[ -- ] ").append("1. Admin perangkat\n")
        sb.append(if (isAccEnabled()) "[ OK ] " else "[ -- ] ").append("2. Layanan aksesibilitas\n")
        sb.append(if (Settings.canDrawOverlays(this)) "[ OK ] " else "[ -- ] ").append("3. Izin overlay\n")
        sb.append(if (isDefaultHome()) "[ OK ] " else "[ -- ] ").append("4. Jadi launcher (HOME)\n")
        sb.append(if (dpm.isDeviceOwnerApp(packageName)) "[ OK ] " else "[ -- ] ")
            .append("5. Device owner (opsional, kunci penuh)")
        status.text = sb.toString()
    }

    private fun isAccEnabled(): Boolean {
        val flat = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return flat.split(':').any { it.contains(packageName) && it.contains("GuardService") }
    }

    private fun isDefaultHome(): Boolean {
        val i = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val r = packageManager.resolveActivity(i, PackageManager.MATCH_DEFAULT_ONLY) ?: return false
        return r.activityInfo?.packageName == packageName
    }

    private fun requestAdmin() {
        try {
            startActivity(
                Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                    .putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, admin)
                    .putExtra(DevicePolicyManager.EXTRA_ADD_EXPLANATION, "Dipakai untuk mengunci perangkat.")
            )
        } catch (t: Throwable) {
        }
    }

    private fun requestOverlay() {
        if (Settings.canDrawOverlays(this)) return
        try {
            startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (t: Throwable) {
        }
    }

    private fun openAppInfo() {
        try {
            startActivity(
                Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                )
            )
        } catch (t: Throwable) {
        }
    }

    private fun startLock() {
        val p = passInput.text.toString().ifBlank { Prefs.DEFAULT_PASS }
        Prefs.setPassword(this, p)
        Prefs.setLocked(this, true)
        LockService.start(this)
        startActivity(Intent(this, LockActivity::class.java))
        finish()
    }

    private fun release() {
        Prefs.setLocked(this, false)
        LockService.stop(this)
        refresh()
    }

    private fun open(action: String) {
        try {
            startActivity(Intent(action))
        } catch (t: Throwable) {
        }
    }
}
