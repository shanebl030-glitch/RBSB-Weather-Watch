// Phase B feasibility test (debug builds only): "RBSB update test" in the watch's app list.
// Shows the installed version and the data marker, lists update files with every check, and
// installs only after the user taps Install here AND confirms Android's own screen.
// Intent extra "rbsb.select" = file name opens the confirmation for that file (used by CI; a tap
// is still needed). Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.updatetest

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.sp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material.Chip
import androidx.wear.compose.material.ChipDefaults
import androidx.wear.compose.material.MaterialTheme
import androidx.wear.compose.material.Text

class UpdateTestActivity : ComponentActivity() {
    private val found = mutableStateOf<List<Found>>(emptyList())
    private val confirming = mutableStateOf<Found?>(null)
    private val info = mutableStateOf("")
    private val allowed = mutableStateOf(false)
    private var selectOnce: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val i = installed(this)
        val marker = DataMarker.get(this)
        UpdateLog.add(this, "LAUNCH ${i.versionName} (code ${i.versionCode}) marker=$marker key=${i.signerDigests.firstOrNull()?.take(16)} sdk=${android.os.Build.VERSION.SDK_INT} model=${android.os.Build.MODEL}")
        selectOnce = intent.getStringExtra("rbsb.select")
        setContent { MaterialTheme { Screen() } }
    }

    override fun onResume() {
        super.onResume()
        allowed.value = UpdateEngine.canInstall(this)
        found.value = UpdateEngine.scan(this)
        UpdateLog.add(this, "PERMISSION install unknown apps: ${if (allowed.value) "allowed" else "not allowed"}")
        selectOnce?.let { n -> confirming.value = found.value.firstOrNull { it.file.name == n && it.ok }; selectOnce = null }
    }

    @Composable private fun Screen() {
        val status by UpdateStatus.state.collectAsState()
        val c = confirming.value
        val inst = installed(this)
        ScalingLazyColumn(Modifier.fillMaxWidth(), state = rememberScalingLazyListState()) {
            if (c != null) {
                item { T("Install ${c.candidate.versionName}?", 15) }
                item { T("All checks passed: checksum, same app, newer version, same signing key. The app's data is kept. Android will ask you to confirm too.", 12) }
                item { Btn("Install", ok = true) {
                    UpdateLog.add(this@UpdateTestActivity, "USER tapped Install for ${c.file.name}")
                    confirming.value = null
                    info.value = UpdateEngine.install(this@UpdateTestActivity, c)?.let { "Not installed: $it" } ?: "Installing…"
                } }
                item { Btn("Cancel") { UpdateLog.add(this@UpdateTestActivity, "USER cancelled ${c.file.name}"); confirming.value = null } }
                return@ScalingLazyColumn
            }
            item { T("Update test", 16) }
            item { T("Test build only. Installed: ${inst.versionName}", 12) }
            item { T("Data marker: ${DataMarker.get(this@UpdateTestActivity)}", 11) }
            if (status.isNotEmpty() || info.value.isNotEmpty()) item { T(status.ifEmpty { info.value }, 12, Color(0xFFFFD54F)) }
            item {
                if (allowed.value) T("Installing updates: allowed", 12, Color(0xFF81C784))
                else Btn("Allow installing updates") {
                    if (!UpdateEngine.openInstallPermission(this@UpdateTestActivity)) info.value = "This watch has no 'install unknown apps' screen (noted in the log)."
                }
            }
            if (found.value.isEmpty()) item { T("No update files. Copy them with rbsb-update-test.sh.", 12) }
            found.value.forEach { f ->
                item { T(f.file.name, 12) }
                f.results.forEach { r -> item { T((if (r.ok) "✓ " else "✗ ") + r.check.label + ": " + r.detail, 11, if (r.ok) Color(0xFF81C784) else Color(0xFFE57373)) } }
                if (f.ok) item { Btn("Install ${f.candidate.versionName}", ok = true) { confirming.value = f } }
                else item { T("Refused: not offered for install", 11, Color(0xFFE57373)) }
            }
            item { Btn("Look again") { found.value = UpdateEngine.scan(this@UpdateTestActivity); allowed.value = UpdateEngine.canInstall(this@UpdateTestActivity) } }
            item { T("Created By Shane BlackbuRn", 10) }
        }
    }

    @Composable private fun T(s: String, size: Int, color: Color = Color.White) =
        Text(s, Modifier.fillMaxWidth(), color = color, fontSize = size.sp, textAlign = TextAlign.Center)

    @Composable private fun Btn(label: String, ok: Boolean = false, onClick: () -> Unit) =
        Chip(onClick = onClick, label = { Text(label) }, modifier = Modifier.fillMaxWidth(),
            colors = if (ok) ChipDefaults.primaryChipColors() else ChipDefaults.secondaryChipColors())
}
