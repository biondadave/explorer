package dev.davide.explorer.data

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import java.io.File

/**
 * One installed package, flattened to what the Apps listing needs. [sourceDir] is
 * the base APK on disk — world-readable for ordinary apps, which is what lets
 * Explorer copy it out without root.
 */
data class InstalledApp(
    val label: String,
    val packageName: String,
    val versionName: String,
    val versionCode: Long,
    val sourceDir: File,
    val splitDirs: List<File>,
    val system: Boolean,
    val size: Long,
    val lastUpdated: Long,
) {
    /** Split (App Bundle) installs cannot be reinstalled from base.apk alone. */
    val hasSplits: Boolean get() = splitDirs.isNotEmpty()

    /** Split installs travel as a .apks zip; a lone base.apk would not install. */
    val bundleName: String get() = exportName.removeSuffix(".apk") + ".apks"

    /** What this app should actually be exported as, given how it was installed. */
    val fileName: String get() = if (hasSplits) bundleName else exportName

    /** "Instagram 26.0.apk" — a filename a human recognises in a share sheet. */
    val exportName: String
        get() {
            val safe = label.replace(Regex("[^A-Za-z0-9 ._-]"), "").trim().ifEmpty { packageName }
            val version = versionName.replace(Regex("[^A-Za-z0-9._-]"), "").ifEmpty { "$versionCode" }
            return "$safe $version.apk"
        }
}

object Apps {

    private const val EXPORT_DIR = "apk_exports"

    fun installed(context: Context, includeSystem: Boolean): List<InstalledApp> {
        val pm = context.packageManager
        @Suppress("DEPRECATION")
        val packages: List<PackageInfo> = try {
            pm.getInstalledPackages(0)
        } catch (e: Exception) {
            return emptyList()
        }

        return packages.mapNotNull { info ->
            val app = info.applicationInfo ?: return@mapNotNull null
            val isSystem = (app.flags and ApplicationInfo.FLAG_SYSTEM) != 0
            if (isSystem && !includeSystem) return@mapNotNull null

            val base = File(app.sourceDir)
            if (!base.isFile) return@mapNotNull null
            val splits = app.splitSourceDirs?.map { File(it) }.orEmpty()

            InstalledApp(
                label = runCatching { pm.getApplicationLabel(app).toString() }
                    .getOrDefault(info.packageName),
                packageName = info.packageName,
                versionName = info.versionName ?: "",
                versionCode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    @Suppress("DEPRECATION") info.versionCode.toLong()
                },
                sourceDir = base,
                splitDirs = splits,
                system = isSystem,
                size = base.length() + splits.sumOf { it.length() },
                lastUpdated = info.lastUpdateTime,
            )
        }
    }

    fun sort(apps: List<InstalledApp>, sortBy: SortKey, ascending: Boolean): List<InstalledApp> {
        val cmp: Comparator<InstalledApp> = when (sortBy) {
            SortKey.NAME -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.label }
            SortKey.SIZE -> compareBy { it.size }
            SortKey.DATE -> compareBy { it.lastUpdated }
            SortKey.PACKAGE -> compareBy(String.CASE_INSENSITIVE_ORDER) { it.packageName }
        }
        return apps.sortedWith(if (ascending) cmp else cmp.reversed())
    }

    enum class SortKey { NAME, SIZE, DATE, PACKAGE }

    private fun exportDir(context: Context): File =
        File(context.cacheDir, EXPORT_DIR).apply { mkdirs() }

    /**
     * Copies the base APK into the cache under a human-readable name so the share
     * sheet shows "Instagram 26.0.apk" rather than every app being "base.apk".
     */
    fun export(context: Context, app: InstalledApp): Result<File> = try {
        val target = File(exportDir(context), app.fileName)
        if (app.hasSplits) {
            // Zip base + every split at the archive root: the .apks layout that
            // split installers expect.
            val result = Archives.compress(listOf(app.sourceDir) + app.splitDirs, target)
            if (result.ok) Result.success(target)
            else Result.failure(IllegalStateException(result.message ?: "Could not build the bundle"))
        } else {
            app.sourceDir.inputStream().use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            Result.success(target)
        }
    } catch (e: Exception) {
        Result.failure(e)
    }

    /** Writes the app into a folder the user picked, bundling splits when present. */
    fun saveTo(app: InstalledApp, destDir: File): OpResult = try {
        val target = FileOps.uniqueTarget(destDir, app.fileName)
        if (app.hasSplits) {
            val result = Archives.compress(listOf(app.sourceDir) + app.splitDirs, target)
            if (result.ok) OpResult(1, 0) else result
        } else {
            app.sourceDir.inputStream().use { input ->
                target.outputStream().use { output -> input.copyTo(output) }
            }
            OpResult(1, 0)
        }
    } catch (e: Exception) {
        OpResult(0, 1, e.message ?: "Could not save the APK")
    }

    /** Yesterday's share copies are dead weight; drop them when the list opens. */
    fun clearExports(context: Context) {
        runCatching { exportDir(context).listFiles()?.forEach { it.delete() } }
    }
}
