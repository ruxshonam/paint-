package com.example.ar

import android.app.Activity
import android.content.Context
import android.util.Log
import com.google.ar.core.ArCoreApk
import com.google.ar.core.Config
import com.google.ar.core.Session

enum class ArAvailability {
  CHECKING,
  READY,
  NEEDS_INSTALL,
  UNSUPPORTED,
}

class ArSessionManager(private val context: Context) {
  var session: Session? = null
    private set

  private var installRequested = false

  fun checkAvailability(): ArAvailability {
    return try {
      when (ArCoreApk.getInstance().checkAvailability(context)) {
        ArCoreApk.Availability.SUPPORTED_INSTALLED -> ArAvailability.READY
        ArCoreApk.Availability.SUPPORTED_APK_TOO_OLD,
        ArCoreApk.Availability.SUPPORTED_NOT_INSTALLED -> ArAvailability.NEEDS_INSTALL
        else -> ArAvailability.UNSUPPORTED
      }
    } catch (t: Throwable) {
      Log.w(TAG, "ARCore availability check failed, falling back to Camera+3D mode", t)
      ArAvailability.UNSUPPORTED
    }
  }

  fun tryCreateOrResume(activity: Activity, requestInstallIfNeeded: Boolean = false): ArAvailability {
    return try {
      val availability = checkAvailability()
      if (availability == ArAvailability.UNSUPPORTED) {
        return ArAvailability.UNSUPPORTED
      }
      if (availability == ArAvailability.NEEDS_INSTALL && !requestInstallIfNeeded) {
        return ArAvailability.NEEDS_INSTALL
      }

      val installStatus =
          ArCoreApk.getInstance().requestInstall(activity, !installRequested)
      if (installStatus == ArCoreApk.InstallStatus.INSTALL_REQUESTED) {
        installRequested = true
        return ArAvailability.NEEDS_INSTALL
      }

      if (session == null) {
        val created = Session(activity)
        val config =
            Config(created).apply {
              updateMode = Config.UpdateMode.LATEST_CAMERA_IMAGE
              planeFindingMode = Config.PlaneFindingMode.HORIZONTAL_AND_VERTICAL
              focusMode = Config.FocusMode.AUTO
            }
        created.configure(config)
        session = created
      }
      session?.resume()
      ArAvailability.READY
    } catch (t: Throwable) {
      Log.w(TAG, "Unable to initialize ARCore session, using fallback mode", t)
      closeSession()
      ArAvailability.UNSUPPORTED
    }
  }

  fun pauseSession() {
    runCatching { session?.pause() }
  }

  fun closeSession() {
    runCatching { session?.close() }
    session = null
  }

  companion object {
    private const val TAG = "ArSessionManager"
  }
}
