package com.example.securedialer.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

enum class PermissionStatus { GRANTED, DENIED, PERMANENTLY_DENIED }

object PermissionHandler {

    val REQUIRED: Array<String> = arrayOf(
        Manifest.permission.CALL_PHONE,
        Manifest.permission.READ_PHONE_STATE,
        Manifest.permission.READ_CONTACTS,
        Manifest.permission.WRITE_CONTACTS, // star / delete contacts (same runtime group as READ_CONTACTS)
        Manifest.permission.READ_CALL_LOG,  // Recents tab
        Manifest.permission.WRITE_CALL_LOG, // same runtime group as READ_CALL_LOG: one prompt
    )

    fun isGranted(context: Context, permission: String): Boolean =
        ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED

    fun missing(context: Context): List<String> =
        REQUIRED.filterNot { isGranted(context, it) }

    fun hasAll(context: Context): Boolean = missing(context).isEmpty()

    fun canCall(context: Context): Boolean = isGranted(context, Manifest.permission.CALL_PHONE)

    /** Only meaningful after at least one request has been made. */
    fun isPermanentlyDenied(activity: Activity, permissions: List<String>): Boolean =
        permissions.isNotEmpty() && permissions.none {
            ActivityCompat.shouldShowRequestPermissionRationale(activity, it)
        }

    fun openAppSettings(context: Context) {
        context.startActivity(
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        )
    }
}

@Immutable
class DialerPermissionState(
    val status: PermissionStatus,
    val missing: List<String>,
    val request: () -> Unit,
    val openSettings: () -> Unit,
)

@Composable
fun rememberDialerPermissionState(onResult: (allGranted: Boolean) -> Unit = {}): DialerPermissionState {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasRequested by rememberSaveable { mutableStateOf(false) }
    var refreshTick by remember { mutableStateOf(0) } // forces re-evaluation

    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        refreshTick++
        onResult(PermissionHandler.hasAll(context))
    }

    // Re-check when returning from system Settings.
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshTick++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    @Suppress("UNUSED_EXPRESSION") refreshTick
    val missing = PermissionHandler.missing(context)
    val activity = context.findActivity()
    val status = when {
        missing.isEmpty() -> PermissionStatus.GRANTED
        hasRequested && activity != null && PermissionHandler.isPermanentlyDenied(activity, missing) ->
            PermissionStatus.PERMANENTLY_DENIED
        else -> PermissionStatus.DENIED
    }

    return DialerPermissionState(
        status = status,
        missing = missing,
        request = {
            hasRequested = true
            launcher.launch(missing.toTypedArray())
        },
        openSettings = { PermissionHandler.openAppSettings(context) },
    )
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
