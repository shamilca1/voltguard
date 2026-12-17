package dev.voltguard

import android.Manifest
import android.app.*
import android.content.*
import android.hardware.biometrics.BiometricPrompt
import android.net.Uri
import android.os.*
import android.provider.Settings as AndroidSettings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.runtime.*
import androidx.lifecycle.compose.collectAsStateWithLifecycle

class MainActivity : ComponentActivity() {
    private val prefs by lazy { Settings(this) }
    private var options by mutableStateOf(Options())
    private var issue by mutableStateOf<String?>(null)
    private var testing by mutableStateOf(false)
    private var preview: AlarmController? = null
    private var prompt: CancellationSignal? = null
    private val handler = Handler(Looper.getMainLooper())
    private val monitor = PowerMonitor(this) {
        if (Session.service == null) Session.fail("Cannot read external power. Reopen VoltGuard.")
    }
    private val camera = registerForActivityResult(RequestPermission()) {
        if (it) save(options.copy(flash = true)) else toast("Camera permission needed for flashlight.")
    }
    private val notifications = registerForActivityResult(RequestPermission()) {
        refresh()
        if (it) arm() else Session.fail("Allow notifications in Android app settings and retry.")
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        system<NotificationManager>().createNotificationChannel(
            NotificationChannel(CHANNEL, "Charger monitoring", NotificationManager.IMPORTANCE_LOW))
        options = prefs.read()
        setContent {
            val guard by Session.state.collectAsStateWithLifecycle()
            VoltGuard(guard, options, issue, testing, ::save, ::testAlarm, ::act, ::openSettings)
        }
    }
    override fun onStart() {
        super.onStart()
        runCatching {
            monitor.start {
                if (Session.service == null && !Session.pending) Session.state.value = Session.state.value.signal(it)
            }
        }.onFailure { if (Session.service == null) Session.fail("Power unavailable. Reopen VoltGuard.") }
    }
    override fun onResume() {
        super.onResume()
        refresh()
    }
    private fun refresh() { issue = problem(options) }
    override fun onStop() {
        monitor.close()
        endTest()
        super.onStop()
    }
    override fun onDestroy() {
        prompt?.cancel()
        super.onDestroy()
    }
    private fun toast(text: String) = Toast.makeText(this,text,Toast.LENGTH_LONG).show()
    private fun save(o: Options) {
        if (Session.state.value.running || Session.pending) return
        if (o.flash && !granted(Manifest.permission.CAMERA)) {
            camera.launch(Manifest.permission.CAMERA)
            return
        }
        endTest()
        options = o
        prefs.save(o)
        refresh()
    }
    private fun testAlarm() {
        if (testing) return endTest()
        if (Session.state.value.running || Session.pending) return
        refresh()
        runCatching {
            preview = AlarmController(this, options)
            preview!!.prepare()
            check(preview!!.play())
            testing = true
            handler.postDelayed({ endTest() }, 3000)
        }.onFailure {
            endTest()
            toast("Alarm test failed. Check volume and disable flashlight.")
        }
    }
    private fun endTest() {
        handler.removeCallbacksAndMessages(null)
        preview?.close()
        preview = null
        testing = false
    }
    private fun openSettings() {
        val action = when {
            issue?.startsWith("Set a device") == true -> AndroidSettings.ACTION_SECURITY_SETTINGS
            issue?.contains("alarm volume") == true || issue?.startsWith("Turn off") == true -> AndroidSettings.ACTION_SOUND_SETTINGS
            else -> AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS
        }
        val intent = Intent(action)
        if (action == AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS) intent.data = Uri.parse("package:$packageName")
        runCatching { startActivity(intent) }.onFailure { toast("Open Android settings manually.") }
    }
    private fun act() {
        val phase = Session.state.value.phase
        when (phase) {
            Phase.Arming -> Session.service?.stop(false, phase)
            Phase.Protected, Phase.Alarm -> authenticate(phase)
            Phase.Unavailable -> {
                runCatching { Session.state.value = Guard(connection = monitor.read()).idle() }
                    .onSuccess { if (Session.state.value.phase == Phase.Ready) arm() }
                    .onFailure { toast("Unable to read power.") }
            }
            Phase.Ready -> arm()
            else -> Unit
        }
    }
    private fun arm() {
        if (Session.pending || Session.service != null || !Session.state.value.connection.powered) return
        endTest()
        if (Build.VERSION.SDK_INT >= 33 && !granted(Manifest.permission.POST_NOTIFICATIONS)) {
            notifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            return
        }
        refresh()
        issue?.let { Session.fail(it); return }
        Session.pending = true
        runCatching {
            checkNotNull(startForegroundService(Intent(this, GuardService::class.java)))
            Handler(Looper.getMainLooper()).postDelayed({
                if (Session.pending) Session.fail("Monitoring did not start. Check background restrictions and retry.")
            }, 8000)
        }
            .onFailure { Session.fail("Service blocked. Allow background activity and retry.") }
    }
    private fun authenticate(expected: Phase) {
        val service = Session.service ?: return
        if (prompt != null) return
        val signal = CancellationSignal()
        prompt = signal
        runCatching {
            BiometricPrompt.Builder(this).setTitle(if (expected == Phase.Alarm) "Stop alarm" else "Disarm protection")
                .setAllowedAuthenticators(options.methods).build()
                .authenticate(signal, mainExecutor, object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                        prompt = null
                        if (!signal.isCanceled) service.stop(true, expected)
                    }
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                        prompt = null
                        toast(errString.toString())
                    }
                })
        }.onFailure { prompt = null; toast("Authentication unavailable. Retry with device credentials.") }
    }
}
