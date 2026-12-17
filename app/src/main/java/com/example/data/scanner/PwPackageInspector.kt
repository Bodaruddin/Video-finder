package com.example.data.scanner

import android.content.Context
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import com.example.data.model.PW_PACKAGE_NAME
import com.example.data.model.PwPackageStatus

class PwPackageInspector(private val context: Context) {

    fun inspectPwPackage(): PwPackageStatus {
        val pm = context.packageManager
        return try {
            val packageInfo: PackageInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(
                    PW_PACKAGE_NAME,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(PW_PACKAGE_NAME, 0)
            }
            val appInfo = packageInfo.applicationInfo
            val appLabel = appInfo?.let { pm.getApplicationLabel(it).toString() }
            val versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                packageInfo.longVersionCode
            } else {
                @Suppress("DEPRECATION")
                packageInfo.versionCode.toLong()
            }

            PwPackageStatus(
                packageName = PW_PACKAGE_NAME,
                isInstalled = true,
                appLabel = appLabel,
                versionName = packageInfo.versionName,
                versionCode = versionCode,
                firstInstallTime = packageInfo.firstInstallTime,
                lastUpdateTime = packageInfo.lastUpdateTime,
                targetSdkVersion = appInfo?.targetSdkVersion,
                apkPath = appInfo?.sourceDir
            )
        } catch (_: PackageManager.NameNotFoundException) {
            PwPackageStatus(
                packageName = PW_PACKAGE_NAME,
                isInstalled = false
            )
        } catch (e: Exception) {
            PwPackageStatus(
                packageName = PW_PACKAGE_NAME,
                isInstalled = false,
                checkError = e.localizedMessage
            )
        }
    }
}
