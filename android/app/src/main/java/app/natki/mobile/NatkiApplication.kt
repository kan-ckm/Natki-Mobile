package app.natki.mobile

import android.app.Application
import android.os.Build
import app.natki.mobile.diag.LogCategory
import app.natki.mobile.diag.NatkiCrashHandler
import app.natki.mobile.diag.NatkiLog

class NatkiApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        NatkiLog.init(this)
        NatkiCrashHandler.install(this)
        NatkiLog.info(
            LogCategory.APP,
            "Natki Mobile started (${BuildConfig.VERSION_NAME})",
            "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT})",
        )
    }
}
