package uz.dublaj

import android.app.Application
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import timber.log.Timber
import uz.dublaj.monetization.BillingManager

/**
 * Application ViewModelStoreOwner: asosiy ViewModel Activity yopilganda (Orqaga tugmasi, so'nggi ilovalardan
 * olib tashlash) yo'qolmaydi. Aks holda ishlab turgan dublyaj/tarjima ViewModel bilan birga bekor bo'lardi.
 * Jarayon ishlab turgan vaqtda (foreground servis bilan) ish davom etadi.
 */
class DublajApp : Application(), ViewModelStoreOwner {
    override val viewModelStore: ViewModelStore = ViewModelStore()

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
        uz.dublaj.util.CrashLogger.install(this)
        // Ovoz modeli APK ichida: birinchi ishga tushishda (yoki yangilanganda) ilova papkasiga ko'chiriladi
        try {
            uz.dublaj.util.AssetModelInstaller.installIfNeeded(this, uz.dublaj.util.WorkDir(this))
        } catch (e: Throwable) {
            Timber.w(e, "Ovoz modelini o'rnatib bo'lmadi")
        }
        // AdsManager.init — rozilikdan keyin MainActivity'da (ConsentManager)
        BillingManager.start(this)
    }
}
