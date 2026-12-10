package com.osstudio.tahir.engine

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.content.ContentValues
import android.content.Intent
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.content.FileProvider
import com.osstudio.tahir.model.ApkArtifactInfo
import com.osstudio.tahir.model.FileTreeNode
import com.osstudio.tahir.model.ProjectType
import java.io.BufferedInputStream
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class WorkspaceManager(private val context: Context) {

    val projectsRoot: File = File(context.filesDir, "projects").apply { mkdirs() }
    val apkRootDir: File = File(context.getExternalFilesDir(null) ?: context.filesDir, "OsStudio_Output").apply { mkdirs() }

    private val ignoredDirs = setOf(".git", "build", ".gradle", ".idea", ".dart_tool", "node_modules")

    fun projectApkDir(projectName: String): File {
        val safe = projectName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "App" }
        return File(apkRootDir, safe).apply { mkdirs() }
    }

    fun listProjects(): List<File> {
        return projectsRoot.listFiles()
            ?.filter { it.isDirectory }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    fun detectProjectType(projectDir: File): ProjectType {
        if (File(projectDir, "pubspec.yaml").exists()) return ProjectType.FLUTTER
        if (File(projectDir, "build.gradle.kts").exists() ||
            File(projectDir, "build.gradle").exists() ||
            File(projectDir, "settings.gradle.kts").exists() ||
            File(projectDir, "settings.gradle").exists()
        ) {
            return ProjectType.ANDROID_GRADLE
        }
        return ProjectType.UNKNOWN
    }

    fun buildFileTree(projectDir: File, expandedPaths: Set<String>): List<FileTreeNode> {
        val result = mutableListOf<FileTreeNode>()
        fun traverse(dir: File, depth: Int) {
            val children = dir.listFiles()
                ?.filter { !ignoredDirs.contains(it.name) }
                ?.sortedWith(compareByDescending<File> { it.isDirectory }.thenBy { it.name.lowercase(Locale.ROOT) })
                ?: return

            for (child in children) {
                val rel = child.relativeTo(projectDir).path.replace("\\", "/")
                result.add(FileTreeNode(child, rel, depth, child.isDirectory))
                if (child.isDirectory && expandedPaths.contains(rel)) {
                    traverse(child, depth + 1)
                }
            }
        }
        traverse(projectDir, 0)
        return result
    }

    fun collectPushableFiles(projectDir: File): List<File> {
        val list = mutableListOf<File>()
        fun walk(dir: File) {
            val children = dir.listFiles() ?: return
            for (child in children) {
                if (child.isDirectory) {
                    if (!ignoredDirs.contains(child.name)) walk(child)
                } else {
                    if (!child.name.endsWith(".apk") && !child.name.endsWith(".aab") && child.length() < 15 * 1024 * 1024) {
                        list.add(child)
                    }
                }
            }
        }
        walk(projectDir)
        return list
    }

    fun importUrisIntoFolder(uris: List<Uri>, targetDir: File): Result<List<File>> = runCatching {
        if (!targetDir.exists()) targetDir.mkdirs()
        val imported = mutableListOf<File>()
        uris.forEachIndexed { idx, uri ->
            var displayName: String? = null
            runCatching {
                context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                    if (c.moveToFirst()) displayName = c.getString(0)
                }
            }
            val safeName = (displayName ?: "imported_${System.currentTimeMillis()}_$idx")
                .substringAfterLast("/")
                .substringAfterLast("\\")
                .ifBlank { "imported_file_$idx" }
            val dest = File(targetDir, safeName)
            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(dest).use { output -> input.copyTo(output) }
            } ?: error("Cannot read selected file: $safeName")
            imported.add(dest)
        }
        imported
    }

    fun createNewFile(projectDir: File, relativePath: String, isDirectory: Boolean): File {
        val clean = relativePath.trim().trimStart('/')
        val target = File(projectDir, clean)
        if (isDirectory) {
            target.mkdirs()
        } else {
            target.parentFile?.mkdirs()
            if (!target.exists()) target.writeText("")
        }
        return target
    }

    fun deleteFileOrDir(target: File): Boolean = target.deleteRecursively()

    fun importZipStream(projectName: String, inputStream: InputStream): File {
        val safeName = projectName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "ImportedApp" }
        val tempDir = File(context.cacheDir, "zip_extract_${System.currentTimeMillis()}").apply { mkdirs() }
        val destDir = File(projectsRoot, safeName)
        if (destDir.exists()) destDir.deleteRecursively()
        destDir.mkdirs()

        ZipInputStream(BufferedInputStream(inputStream)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val entryName = entry.name
                if (!entryName.contains("..") && !entryName.startsWith("__MACOSX")) {
                    val outFile = File(tempDir, entryName)
                    if (entry.isDirectory) {
                        outFile.mkdirs()
                    } else {
                        outFile.parentFile?.mkdirs()
                        FileOutputStream(outFile).use { fos -> zis.copyTo(fos) }
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        val topItems = tempDir.listFiles()?.filter { it.name != "__MACOSX" } ?: emptyList()
        val sourceRoot = if (topItems.size == 1 && topItems.first().isDirectory) topItems.first() else tempDir
        sourceRoot.copyRecursively(destDir, overwrite = true)
        tempDir.deleteRecursively()
        return destDir
    }

    fun createConfiguredProject(
        projectName: String,
        packageName: String,
        minSdk: Int,
        targetSdk: Int,
        permissions: List<String>,
        isFlutter: Boolean,
        logoUri: Uri?
    ): File {
        if (isFlutter) {
            val dir = createFlutterTemplateProject(projectName)
            injectPermissionsIntoFlutterManifest(dir, permissions)
            return dir
        }

        val safeName = projectName.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "OsApp" }
        val pkg = packageName.trim().ifBlank { "com.osstudio.${safeName.lowercase(Locale.ROOT)}" }
        val pkgPath = pkg.replace(".", "/")
        val finalMin = minSdk.coerceIn(21, 37)
        val finalTarget = targetSdk.coerceIn(finalMin, 37)
        val finalCompile = maxOf(finalTarget, 35)

        val dir = File(projectsRoot, safeName).apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }

        File(dir, "settings.gradle.kts").writeText(
            """pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "$safeName"
include(":app")
"""
        )

        File(dir, "build.gradle.kts").writeText(
            """plugins {
    id("com.android.application") version "8.7.2" apply false
    id("org.jetbrains.kotlin.android") version "2.0.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.0.21" apply false
}
"""
        )

        File(dir, "gradle.properties").writeText(
            """org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8
android.useAndroidX=true
kotlin.code.style=official
"""
        )

        val appBuild = File(dir, "app/build.gradle.kts")
        appBuild.parentFile?.mkdirs()
        appBuild.writeText(
            """plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "$pkg"
    compileSdk = $finalCompile

    defaultConfig {
        applicationId = "$pkg"
        minSdk = $finalMin
        targetSdk = $finalTarget
        versionCode = 1
        versionName = "1.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.material3:material3")
}
"""
        )

        var iconAttr = ""
        if (writeCustomAppLogoToMipmaps(dir, logoUri)) {
            iconAttr = "\n        android:icon=\"@mipmap/ic_launcher\"\n        android:roundIcon=\"@mipmap/ic_launcher_round\""
        }

        val permLines = permissions.distinct().joinToString("\n") { perm ->
            """    <uses-permission android:name="$perm" />"""
        }

        val manifest = File(dir, "app/src/main/AndroidManifest.xml")
        manifest.parentFile?.mkdirs()
        manifest.writeText(
            """<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
$permLines

    <application
        android:label="$safeName"$iconAttr
        android:theme="@android:style/Theme.Material.NoActionBar">
        <activity
            android:name=".MainActivity"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
    </application>
</manifest>
"""
        )

        val mainAct = File(dir, "app/src/main/java/$pkgPath/MainActivity.kt")
        mainAct.parentFile?.mkdirs()
        mainAct.writeText(
            """package $pkg

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            Box(
                modifier = Modifier.fillMaxSize().background(Color(0xFF070B12)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "$safeName • Built with OS Studio",
                    color = Color(0xFF06B6D4),
                    fontSize = 18.sp
                )
            }
        }
    }
}
"""
        )

        ensureWorkflowInjected(dir, releaseBuild = false)
        return dir
    }

    private fun createFlutterTemplateProject(projectName: String): File {
        val safeName = projectName.replace(Regex("[^a-zA-Z0-9_]"), "_").lowercase(Locale.ROOT).ifBlank { "os_flutter_app" }
        val dir = File(projectsRoot, safeName).apply {
            if (exists()) deleteRecursively()
            mkdirs()
        }

        File(dir, "pubspec.yaml").writeText(
            """name: $safeName
description: Flutter project created in OS Studio.
publish_to: 'none'
version: 1.0.0+1

environment:
  sdk: '>=3.4.0 <4.0.0'

dependencies:
  flutter:
    sdk: flutter

flutter:
  uses-material-design: true
"""
        )

        val mainDart = File(dir, "lib/main.dart")
        mainDart.parentFile?.mkdirs()
        mainDart.writeText(
            """import 'package:flutter/material.dart';

void main() => runApp(const OsFlutterApp());

class OsFlutterApp extends StatelessWidget {
  const OsFlutterApp({super.key});

  @override
  Widget build(BuildContext context) {
    return MaterialApp(
      title: '$safeName',
      theme: ThemeData.dark(useMaterial3: true),
      home: const Scaffold(
        backgroundColor: Color(0xFF070B12),
        body: Center(
          child: Text(
            'Built with OS Studio',
            style: TextStyle(color: Color(0xFF06B6D4), fontSize: 18),
          ),
        ),
      ),
    );
  }
}
"""
        )
        ensureWorkflowInjected(dir, releaseBuild = false)
        return dir
    }

    private fun injectPermissionsIntoFlutterManifest(dir: File, permissions: List<String>) {
        if (permissions.isEmpty()) return
        val manifest = File(dir, "android/app/src/main/AndroidManifest.xml")
        manifest.parentFile?.mkdirs()
        val permLines = permissions.distinct().joinToString("\n") { """    <uses-permission android:name="$it" />""" }
        manifest.writeText(
            """<manifest xmlns:android="http://schemas.android.com/apk/res/android">
$permLines
    <application android:label="${dir.name}" android:name="${'$'}{applicationName}">
        <activity android:name=".MainActivity" android:exported="true" />
    </application>
</manifest>
"""
        )
    }

    fun ensureWorkflowInjected(projectDir: File, releaseBuild: Boolean, buildAabBundle: Boolean = false): File {
        val workflowFile = File(projectDir, ".github/workflows/os_forge_build.yml")
        workflowFile.parentFile?.mkdirs()
        val type = detectProjectType(projectDir)

        val signReleaseShell = """
          RAW_APK="${'$'}(find app/build/outputs/apk/release -type f -name '*.apk' 2>/dev/null | head -n 1 || true)"
          if [ -z "${'$'}RAW_APK" ]; then RAW_APK="${'$'}(find build/app/outputs/flutter-apk -type f -name '*.apk' 2>/dev/null | head -n 1 || true)"; fi
          if [ -z "${'$'}RAW_APK" ]; then echo "No release APK found!"; exit 1; fi
          mkdir -p os_signed_out
          BUILD_TOOLS="${'$'}(ls -d "${'$'}{ANDROID_HOME}/build-tools/"* | sort -V | tail -n 1)"
          if [ -n "${'$'}OS_KEYSTORE_B64" ]; then
            printf "%s" "${'$'}OS_KEYSTORE_B64" | base64 -d > os_release.p12
            KS_FILE="os_release.p12"
          else
            keytool -genkeypair -v -keystore os_release.p12 -storetype PKCS12 -alias os_key -keyalg RSA -keysize 2048 -validity 10000 -storepass osstudio1234 -keypass osstudio1234 -dname "CN=OsStudio, OU=Mobile, O=DeveloperTahir, L=Kolkata, S=WB, C=IN"
            KS_FILE="os_release.p12"
          fi
          "${'$'}{BUILD_TOOLS}/zipalign" -v -p 4 "${'$'}RAW_APK" os_signed_out/aligned.apk
          "${'$'}{BUILD_TOOLS}/apksigner" sign --ks "${'$'}KS_FILE" --ks-key-alias os_key --ks-pass pass:osstudio1234 --key-pass pass:osstudio1234 --out os_signed_out/app-release-signed.apk os_signed_out/aligned.apk
          rm -f os_signed_out/aligned.apk os_release.jks
        """.trimIndent()

        val yaml = if (type == ProjectType.FLUTTER) {
            if (releaseBuild) {
                """name: OS Studio Flutter Signed Release Build
on:
  push:
    branches: [ main, master ]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          java-version: '21'
          distribution: 'temurin'
      - uses: subosito/flutter-action@v2
        with:
          channel: 'stable'
      - run: flutter pub get
      - run: flutter build apk --release --android-skip-build-dependency-validation
      - name: Zipalign & Sign Release APK
        env:
          OS_KEYSTORE_B64: ${'$'}{{ secrets.OS_KEYSTORE_B64 }}
        run: |
${signReleaseShell.prependIndent("          ")}
      - uses: actions/upload-artifact@v4
        with:
          name: os-forge-apk
          path: |
            os_signed_out/app-release-signed.apk
            app/build/outputs/bundle/release/*.aab
"""
            } else {
                """name: OS Studio Flutter Debug Build
on:
  push:
    branches: [ main, master ]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          java-version: '21'
          distribution: 'temurin'
      - uses: subosito/flutter-action@v2
        with:
          channel: 'stable'
      - run: flutter pub get
      - run: flutter build apk --debug --android-skip-build-dependency-validation
      - uses: actions/upload-artifact@v4
        with:
          name: os-forge-apk
          path: build/app/outputs/flutter-apk/*.apk
"""
            }
        } else {
            if (releaseBuild) {
                """name: OS Studio Android Signed Release Build
on:
  push:
    branches: [ main, master ]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          java-version: '21'
          distribution: 'temurin'
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '8.9'
      - name: Build Release APK
        run: |
          if [ -f ./gradlew ]; then chmod +x gradlew && ./gradlew assembleRelease ${if (buildAabBundle) "bundleRelease" else ""} --stacktrace; else gradle assembleRelease ${if (buildAabBundle) "bundleRelease" else ""} --stacktrace; fi
      - name: Zipalign & Sign Release APK
        env:
          OS_KEYSTORE_B64: ${'$'}{{ secrets.OS_KEYSTORE_B64 }}
        run: |
${signReleaseShell.prependIndent("          ")}
      - uses: actions/upload-artifact@v4
        with:
          name: os-forge-apk
          path: |
            os_signed_out/app-release-signed.apk
            app/build/outputs/bundle/release/*.aab
"""
            } else {
                """name: OS Studio Android Debug Build
on:
  push:
    branches: [ main, master ]
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          java-version: '21'
          distribution: 'temurin'
      - uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '8.9'
      - name: Build Debug APK
        run: |
          if [ -f ./gradlew ]; then chmod +x gradlew && ./gradlew assembleDebug --stacktrace; else gradle assembleDebug --stacktrace; fi
      - uses: actions/upload-artifact@v4
        with:
          name: os-forge-apk
          path: app/build/outputs/apk/debug/*.apk
"""
            }
        }
        workflowFile.writeText(yaml)
        return workflowFile
    }

    fun bumpVersionCode(projectDir: File): Boolean {
        val candidates = listOf(File(projectDir, "app/build.gradle.kts"), File(projectDir, "app/build.gradle"))
        for (file in candidates) {
            if (!file.exists()) continue
            val content = file.readText()
            val regex = Regex("(versionCode\\s*=?\\s*)(\\d+)")
            val match = regex.find(content) ?: continue
            val next = (match.groupValues[2].toIntOrNull() ?: 1) + 1
            file.writeText(content.replaceFirst(regex, "${match.groupValues[1]}$next"))
            return true
        }
        return false
    }

    fun listDownloadedApks(projectName: String? = null): List<ApkArtifactInfo> {
        val pm = context.packageManager
        val searchRoot = if (projectName != null) projectApkDir(projectName) else apkRootDir
        val apks = searchRoot.walkTopDown()
            .filter { it.isFile && it.name.endsWith(".apk", ignoreCase = true) }
            .sortedByDescending { it.lastModified() }
            .toList()

        return apks.map { file ->
            val sizeMb = String.format(Locale.US, "%.2f MB", file.length() / (1024.0 * 1024.0))
            val info = try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    pm.getPackageArchiveInfo(file.absolutePath, PackageManager.PackageInfoFlags.of(0))
                } else {
                    @Suppress("DEPRECATION")
                    pm.getPackageArchiveInfo(file.absolutePath, 0)
                }
            } catch (_: Exception) {
                null
            }
            val vCode = if (info != null) {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode.toString()
                else {
                    @Suppress("DEPRECATION")
                    info.versionCode.toString()
                }
            } else "N/A"

            ApkArtifactInfo(
                file = file,
                fileName = file.name,
                sizeMb = sizeMb,
                packageName = info?.packageName ?: "Unknown Package",
                versionName = info?.versionName ?: "1.0",
                versionCode = vCode
            )
        }
    }

    fun createInstallIntent(apkFile: File): Intent {
        val uri: Uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", apkFile)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    fun exportApkToPublicDownloads(apkFile: File): Result<String> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, apkFile.name)
                put(MediaStore.Downloads.MIME_TYPE, "application/vnd.android.package-archive")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/OsStudio_APKs")
            }
            val resolver = context.contentResolver
            val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not create file in Downloads")
            resolver.openOutputStream(uri)?.use { out ->
                apkFile.inputStream().use { inp -> inp.copyTo(out) }
            } ?: error("Could not open Downloads stream")
            "Downloads/OsStudio_APKs/${apkFile.name}"
        } else {
            @Suppress("DEPRECATION")
            val pubDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "OsStudio_APKs").apply { mkdirs() }
            val dest = File(pubDir, apkFile.name)
            apkFile.copyTo(dest, overwrite = true)
            dest.absolutePath
        }
    }

    fun deleteApkFile(apkFile: File): Boolean = apkFile.delete()


    /**
     * Injects a silent, button-free Zero-Uninstall GitHub Releases Auto-Updater into the target Android project.
     * Only runs when the user explicitly taps YES in the build confirmation dialog.
     */
    fun injectSilentOtaUpdater(projectDir: File, githubOwner: String, repoName: String): Boolean {
        return runCatching {
            val manifestFile = File(projectDir, "app/src/main/AndroidManifest.xml")
            if (!manifestFile.exists()) return false
            val gradleFile = File(projectDir, "app/build.gradle.kts").takeIf { it.exists() }
                ?: File(projectDir, "app/build.gradle").takeIf { it.exists() }
                ?: return false

            val gradleTxt = gradleFile.readText()
            val pkg = Regex("(?:namespace|applicationId)\\s*=?\\s*\"([^\"]+)\"").find(gradleTxt)?.groupValues?.get(1)
                ?: return false
            val pkgPath = pkg.replace(".", "/")

            // 1. Write file_paths.xml for FileProvider
            val pathsXml = File(projectDir, "app/src/main/res/xml/os_ota_paths.xml")
            pathsXml.parentFile?.mkdirs()
            pathsXml.writeText(
                """<?xml version="1.0" encoding="utf-8"?>
<paths>
    <cache-path name="os_ota_cache" path="." />
    <external-files-path name="os_ota_ext" path="." />
</paths>
"""
            )

            // 2. Ensure permissions + FileProvider exist in AndroidManifest.xml
            var mTxt = manifestFile.readText()
            if (!mTxt.contains("android.permission.INTERNET")) {
                mTxt = mTxt.replace("<application", "    <uses-permission android:name=\"android.permission.INTERNET\" />\n    <application")
            }
            if (!mTxt.contains("android.permission.REQUEST_INSTALL_PACKAGES")) {
                mTxt = mTxt.replace("<application", "    <uses-permission android:name=\"android.permission.REQUEST_INSTALL_PACKAGES\" />\n    <application")
            }
            if (!mTxt.contains("os_ota_paths")) {
                val providerTag = """
        <provider
            android:name="androidx.core.content.FileProvider"
            android:authorities="${'$'}{applicationId}.osota.provider"
            android:exported="false"
            android:grantUriPermissions="true">
            <meta-data
                android:name="android.support.FILE_PROVIDER_PATHS"
                android:resource="@xml/os_ota_paths" />
        </provider>
    </application>"""
                mTxt = mTxt.replace("</application>", providerTag)
            }
            manifestFile.writeText(mTxt)

            // 3. Write self-contained zero-dependency OsAutoUpdater.kt (uses HttpURLConnection so zero extra Gradle deps needed!)
            val updaterFile = File(projectDir, "app/src/main/java/$pkgPath/OsAutoUpdater.kt")
            updaterFile.parentFile?.mkdirs()
            updaterFile.writeText(
                """package $pkg

import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import kotlin.concurrent.thread

object OsAutoUpdater {
    private const val UPDATE_REPO = "$githubOwner/$repoName"

    fun checkSilently(activity: Activity) {
        thread {
            try {
                val conn = URL("https://api.github.com/repos/${'$'}UPDATE_REPO/releases/latest").openConnection() as HttpURLConnection
                conn.setRequestProperty("Accept", "application/vnd.github+json")
                conn.setRequestProperty("User-Agent", "OsOTA")
                conn.connectTimeout = 10000
                conn.readTimeout = 15000
                if (conn.responseCode != 200) return@thread
                val obj = JSONObject(conn.inputStream.bufferedReader().readText())
                val tag = obj.optString("tag_name", "")
                val notes = obj.optString("body", "A new version is available.")
                val assets = obj.optJSONArray("assets") ?: return@thread
                var apkUrl = ""
                for (i in 0 until assets.length()) {
                    val a = assets.getJSONObject(i)
                    if (a.optString("name").endsWith(".apk", true)) {
                        apkUrl = a.optString("browser_download_url")
                        break
                    }
                }
                if (apkUrl.isBlank()) return@thread
                val localVer = activity.packageManager.getPackageInfo(activity.packageName, 0).versionName ?: "1.0"
                if (isNewer(tag, localVer)) {
                    activity.runOnUiThread {
                        if (!activity.isFinishing) {
                            AlertDialog.Builder(activity)
                                .setTitle("Update Available (${'$'}tag)")
                                .setMessage(notes)
                                .setPositiveButton("Update Now") { _, _ -> downloadAndInstall(activity, apkUrl) }
                                .setNegativeButton("Later", null)
                                .show()
                        }
                    }
                }
            } catch (_: Exception) {}
        }
    }

    private fun downloadAndInstall(activity: Activity, url: String) {
        thread {
            try {
                val outFile = File(activity.cacheDir, "os_update.apk")
                val conn = URL(url).openConnection() as HttpURLConnection
                conn.instanceFollowRedirects = true
                conn.inputStream.use { inp -> FileOutputStream(outFile).use { out -> inp.copyTo(out) } }
                val uri = FileProvider.getUriForFile(activity, "${'$'}{activity.packageName}.osota.provider", outFile)
                val intent = Intent(Intent.ACTION_VIEW).apply {
                    setDataAndType(uri, "application/vnd.android.package-archive")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
                }
                activity.runOnUiThread { activity.startActivity(intent) }
            } catch (_: Exception) {}
        }
    }

    private fun isNewer(remote: String, local: String): Boolean {
        val r = remote.lowercase().removePrefix("v").split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        val l = local.lowercase().removePrefix("v").split(".").map { it.filter(Char::isDigit).toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(r.size, l.size)) {
            val rv = r.getOrElse(i) { 0 }
            val lv = l.getOrElse(i) { 0 }
            if (rv != lv) return rv > lv
        }
        return false
    }
}
"""
            )

            // 4. Hook OsAutoUpdater.checkSilently(this) into MainActivity.kt onCreate if present
            val mainAct = File(projectDir, "app/src/main/java/$pkgPath/MainActivity.kt")
            if (mainAct.exists()) {
                var actTxt = mainAct.readText()
                if (!actTxt.contains("OsAutoUpdater.checkSilently")) {
                    actTxt = actTxt.replace(
                        "super.onCreate(savedInstanceState)",
                        "super.onCreate(savedInstanceState)\n        OsAutoUpdater.checkSilently(this)"
                    )
                    mainAct.writeText(actTxt)
                }
            }
            true
        }.getOrDefault(false)
    }


    fun resolveZipDisplayName(uri: Uri): String {
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        val raw = cursor.getString(idx).orEmpty().trim()
                        val cleaned = raw.removeSuffix(".zip").removeSuffix(".ZIP").trim()
                        if (cleaned.isNotBlank()) return cleaned
                    }
                }
            }
        }
        val seg = uri.lastPathSegment?.substringAfterLast("/")?.removeSuffix(".zip").orEmpty().trim()
        return if (seg.isNotBlank() && !seg.all { it.isDigit() }) seg else "AndroidProject"
    }

    fun detectProjectRealName(projectDir: File): String? {
        val settingsKts = File(projectDir, "settings.gradle.kts")
        if (settingsKts.exists()) {
            Regex("rootProject\\.name\\s*=\\s*\"([^\"]+)\"").find(settingsKts.readText())?.groupValues?.get(1)?.trim()?.let {
                if (it.isNotBlank()) return it
            }
        }
        val settingsGroovy = File(projectDir, "settings.gradle")
        if (settingsGroovy.exists()) {
            Regex("""rootProject\.name\s*=\s*['"]([^'"]+)['"]""").find(settingsGroovy.readText())?.groupValues?.get(1)?.trim()?.let {
                if (it.isNotBlank()) return it
            }
        }
        val pubspec = File(projectDir, "pubspec.yaml")
        if (pubspec.exists()) {
            Regex("""^name:\s*([a-zA-Z0-9_-]+)""", RegexOption.MULTILINE).find(pubspec.readText())?.groupValues?.get(1)?.trim()?.let {
                if (it.isNotBlank()) return it
            }
        }
        return null
    }

    fun importZipFromUriSmart(uri: Uri, inputStream: InputStream): File {
        val zipBaseName = resolveZipDisplayName(uri)
        val extracted = importZipStream(zipBaseName, inputStream)
        val detected = detectProjectRealName(extracted)
        if (!detected.isNullOrBlank() && (zipBaseName.equals("AndroidProject", true) || zipBaseName.startsWith("document"))) {
            val safeDetected = detected.replace(Regex("[^a-zA-Z0-9._-]"), "_")
            val renamed = File(projectsRoot, safeDetected)
            if (renamed.absolutePath != extracted.absolutePath) {
                if (renamed.exists()) renamed.deleteRecursively()
                if (extracted.renameTo(renamed)) return renamed
            }
        }
        return extracted
    }

    fun createWebToApkProject(
        websiteUrl: String,
        appName: String,
        packageName: String,
        minSdk: Int,
        targetSdk: Int,
        permissions: List<String>,
        fullscreen: Boolean,
        pullToRefresh: Boolean,
        logoUri: Uri?
    ): File {
        val cleanUrl = websiteUrl.trim().let { if (it.startsWith("http://") || it.startsWith("https://")) it else "https://$it" }
        val safeName = appName.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "WebApp" }
        val pkg = packageName.trim().ifBlank { "com.osstudio.${safeName.lowercase(Locale.ROOT)}" }
        val dir = createConfiguredProject(
            projectName = safeName,
            packageName = pkg,
            minSdk = minSdk,
            targetSdk = targetSdk,
            permissions = (permissions + listOf("android.permission.INTERNET", "android.permission.ACCESS_NETWORK_STATE")).distinct(),
            isFlutter = false,
            logoUri = logoUri
        )

        val pkgPath = pkg.replace(".", "/")
        val mainAct = File(dir, "app/src/main/java/$pkgPath/MainActivity.kt")
        mainAct.writeText(
            """package $pkg

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView

class MainActivity : ComponentActivity() {
    private var webViewRef: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ${if (fullscreen) "window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN" else ""}

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val wv = webViewRef
                if (wv != null && wv.canGoBack()) wv.goBack() else finish()
            }
        })

        setContent {
            var loadingProgress by remember { mutableStateOf(0) }
            var offlineError by remember { mutableStateOf(false) }

            Box(modifier = Modifier.fillMaxSize().background(Color(0xFF070B12))) {
                AndroidView(
                    modifier = Modifier.fillMaxSize(),
                    factory = { ctx ->
                        WebView(ctx).apply {
                            settings.javaScriptEnabled = true
                            settings.domStorageEnabled = true
                            settings.databaseEnabled = true
                            settings.loadWithOverviewMode = true
                            settings.useWideViewPort = true
                            settings.cacheMode = WebSettings.LOAD_DEFAULT
                            webChromeClient = object : WebChromeClient() {
                                override fun onProgressChanged(view: WebView?, newProgress: Int) {
                                    loadingProgress = newProgress
                                }
                            }
                            webViewClient = object : WebViewClient() {
                                override fun onReceivedError(view: WebView?, request: WebResourceRequest?, error: WebResourceError?) {
                                    if (request?.isForMainFrame == true) offlineError = true
                                }
                                override fun onPageFinished(view: WebView?, url: String?) {
                                    loadingProgress = 100
                                }
                            }
                            loadUrl("$cleanUrl")
                            webViewRef = this
                        }
                    }
                )

                if (loadingProgress in 1..99) {
                    LinearProgressIndicator(
                        progress = { loadingProgress / 100f },
                        modifier = Modifier.fillMaxWidth().align(Alignment.TopCenter),
                        color = Color(0xFF06B6D4)
                    )
                }

                ${if (pullToRefresh) """
                SmallFloatingActionButton(
                    onClick = { offlineError = false; webViewRef?.reload() },
                    containerColor = Color(0xFF0E1522),
                    contentColor = Color(0xFF06B6D4),
                    modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp)
                ) {
                    Text("R", fontWeight = FontWeight.Bold)
                }
                """ else ""}

                if (offlineError) {
                    Column(
                        modifier = Modifier.fillMaxSize().background(Color(0xFF070B12)).padding(24.dp),
                        verticalArrangement = Arrangement.Center,
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No Internet Connection", color = Color.White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(10.dp))
                        Button(onClick = { offlineError = false; webViewRef?.reload() }) {
                            Text("Retry")
                        }
                    }
                }
            }
        }
    }
}
"""
        )
        return dir
    }

    fun quickRebrandProject(
        projectDir: File,
        newAppName: String,
        newPackageId: String,
        newVersionName: String,
        newVersionCode: String,
        logoUri: Uri?
    ): Int {
        var count = 0
        val manifest = File(projectDir, "app/src/main/AndroidManifest.xml")
        if (manifest.exists()) {
            var mTxt = manifest.readText()
            if (newAppName.isNotBlank()) {
                mTxt = mTxt.replace(Regex("android:label=\"[^\"]*\""), "android:label=\"$newAppName\"")
                count++
            }
            if (writeCustomAppLogoToMipmaps(projectDir, logoUri)) {
                if (mTxt.contains("android:icon=")) {
                    mTxt = mTxt.replace(Regex("android:icon=\"[^\"]*\""), "android:icon=\"@mipmap/ic_launcher\"")
                } else {
                    mTxt = mTxt.replace("<application", "<application\n        android:icon=\"@mipmap/ic_launcher\"")
                }
                if (mTxt.contains("android:roundIcon=")) {
                    mTxt = mTxt.replace(Regex("android:roundIcon=\"[^\"]*\""), "android:roundIcon=\"@mipmap/ic_launcher_round\"")
                } else {
                    mTxt = mTxt.replace("<application", "<application\n        android:roundIcon=\"@mipmap/ic_launcher_round\"")
                }
                count++
            }
            manifest.writeText(mTxt)
        }

        val gradleFiles = listOf(File(projectDir, "app/build.gradle.kts"), File(projectDir, "app/build.gradle"))
        for (g in gradleFiles) {
            if (!g.exists()) continue
            var txt = g.readText()
            if (newPackageId.isNotBlank()) {
                txt = txt.replace(Regex("applicationId\\s*=?\\s*\"[^\"]*\""), "applicationId = \"$newPackageId\"")
                count++
            }
            if (newVersionName.isNotBlank()) {
                txt = txt.replace(Regex("versionName\\s*=?\\s*\"[^\"]*\""), "versionName = \"$newVersionName\"")
                count++
            }
            if (newVersionCode.toIntOrNull() != null) {
                txt = txt.replace(Regex("""versionCode\s*=?\s*\d+"""), """versionCode = ${newVersionCode.toInt()}""")
                count++
            }
            g.writeText(txt)
        }
        return count
    }

    fun generatePlayStoreKit(projectDir: File, appName: String, devName: String, contactEmail: String): Pair<String, String> {
        val manifest = File(projectDir, "app/src/main/AndroidManifest.xml")
        val perms = if (manifest.exists()) {
            Regex("""android\.permission\.([A-Z0-9_]+)""").findAll(manifest.readText()).map { it.groupValues[1] }.distinct().toList()
        } else listOf("INTERNET")

        val listing = buildString {
            appendLine("# Play Store Listing — $appName")
            appendLine("\n## Short Description (80 chars)")
            appendLine("$appName — Fast, modern, lightweight Android app crafted by $devName.")
            appendLine("\n## Full Description")
            appendLine("Experience $appName, designed for speed, reliability, and a clean mobile-first interface.")
            appendLine("\nKey Highlights:")
            appendLine("- Fast & responsive native performance")
            appendLine("- Clean modern UI optimized for all Android screens")
            appendLine("- Lightweight package with secure architecture")
            appendLine("\nPermissions Used: ${perms.joinToString(", ")}")
            appendLine("Support: ${contactEmail.ifBlank { "support@example.com" }}")
        }

        val privacyHtml = """<!DOCTYPE html>
<html lang="en">
<head><meta charset="utf-8"><title>Privacy Policy - $appName</title></head>
<body style="font-family:sans-serif;max-width:720px;margin:24px auto;padding:16px;line-height:1.6;">
<h1>Privacy Policy for $appName</h1>
<p>Developer: $devName</p>
<p>$appName respects your privacy. This application does not sell or share personal data with unauthorized third parties.</p>
<h2>Permissions Used</h2>
<ul>${perms.joinToString("") { "<li>$it</li>" }}</ul>
<h2>Contact</h2>
<p>For privacy inquiries, contact: ${contactEmail.ifBlank { "support@example.com" }}</p>
</body>
</html>"""

        File(projectDir, "PLAY_STORE_KIT.md").writeText(listing)
        File(projectDir, "PRIVACY_POLICY.html").writeText(privacyHtml)
        return Pair(listing, privacyHtml)
    }


    fun replaceAppLogoEverywhere(projectDir: File, logoUri: Uri): Result<String> = runCatching {
        val resDir = File(projectDir, "app/src/main/res")
        if (!resDir.exists()) resDir.mkdirs()

        // 1. Delete conflicting XML adaptive launcher icons so PNG icon ALWAYS wins on Android 8-15
        listOf(
            "mipmap-anydpi-v26/ic_launcher.xml",
            "mipmap-anydpi-v26/ic_launcher_round.xml",
            "drawable/ic_launcher.xml",
            "drawable/ic_launcher_round.xml",
            "drawable/ic_launcher_foreground.xml"
        ).forEach { rel ->
            val f = File(resDir, rel)
            if (f.exists()) f.delete()
        }

        // 2. Decode & write crisp scaled PNGs across all 5 densities + nodpi
        val rawBytes = context.contentResolver.openInputStream(logoUri)?.use { it.readBytes() }
            ?: error("Unable to read selected logo image")
        val bmp = BitmapFactory.decodeByteArray(rawBytes, 0, rawBytes.size)
            ?: error("Invalid image format")

        val densities = mapOf(
            "mipmap-mdpi" to 48,
            "mipmap-hdpi" to 72,
            "mipmap-xhdpi" to 96,
            "mipmap-xxhdpi" to 144,
            "mipmap-xxxhdpi" to 192
        )
        densities.forEach { (folder, px) ->
            val dir = File(resDir, folder).apply { mkdirs() }
            val scaled = Bitmap.createScaledBitmap(bmp, px, px, true)
            FileOutputStream(File(dir, "ic_launcher.png")).use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
            FileOutputStream(File(dir, "ic_launcher_round.png")).use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
            if (scaled != bmp) scaled.recycle()
        }
        val nodpiDir = File(resDir, "drawable-nodpi").apply { mkdirs() }
        val hiRes = Bitmap.createScaledBitmap(bmp, 512, 512, true)
        FileOutputStream(File(nodpiDir, "ic_app_logo.png")).use { hiRes.compress(Bitmap.CompressFormat.PNG, 100, it) }
        if (hiRes != bmp) hiRes.recycle()
        bmp.recycle()

        // 3. Force AndroidManifest.xml to point to @mipmap/ic_launcher & @mipmap/ic_launcher_round
        val manifest = File(projectDir, "app/src/main/AndroidManifest.xml")
        if (manifest.exists()) {
            var mTxt = manifest.readText()
            mTxt = if (mTxt.contains("android:icon=")) {
                mTxt.replace(Regex("android:icon=\"[^\"]*\""), "android:icon=\"@mipmap/ic_launcher\"")
            } else {
                mTxt.replace("<application", "<application\n        android:icon=\"@mipmap/ic_launcher\"")
            }
            mTxt = if (mTxt.contains("android:roundIcon=")) {
                mTxt.replace(Regex("android:roundIcon=\"[^\"]*\""), "android:roundIcon=\"@mipmap/ic_launcher_round\"")
            } else {
                mTxt.replace("<application", "<application\n        android:roundIcon=\"@mipmap/ic_launcher_round\"")
            }
            manifest.writeText(mTxt)
        }
        "Replaced XML/Adaptive & Mipmap icons across all densities + Manifest!"
    }

    fun applyQuickIdentityToProject(
        projectDir: File,
        appName: String,
        packageName: String,
        logoUri: Uri?
    ): List<String> {
        val notes = mutableListOf<String>()
        val cleanName = appName.trim()
        val cleanPkg = packageName.trim()
        val manifest = File(projectDir, "app/src/main/AndroidManifest.xml")
        if (cleanName.isNotBlank() && manifest.exists()) {
            var mTxt = manifest.readText()
            if (mTxt.contains("android:label=")) {
                mTxt = mTxt.replace(Regex("android:label=\"[^\"]*\""), "android:label=\"$cleanName\"")
                manifest.writeText(mTxt)
                notes.add("App Name -> $cleanName")
            }
        }
        val gradleKts = File(projectDir, "app/build.gradle.kts")
        if (cleanPkg.isNotBlank() && cleanPkg.contains(".") && gradleKts.exists()) {
            var gTxt = gradleKts.readText()
            gTxt = gTxt.replace(Regex("applicationId\\s*=\\s*\"[^\"]*\""), "applicationId = \"$cleanPkg\"")
            gradleKts.writeText(gTxt)
            notes.add("Package ID -> $cleanPkg")
        }
        if (logoUri != null) {
            replaceAppLogoEverywhere(projectDir, logoUri).onSuccess {
                notes.add("Custom App Logo applied (XML overridden)")
            }
        }
        return notes
    }

    fun writeCustomAppLogoToMipmaps(projectDir: File, logoUri: Uri?): Boolean {
        if (logoUri == null) return false
        return runCatching {
            val bitmap = context.contentResolver.openInputStream(logoUri)?.use { inp ->
                BitmapFactory.decodeStream(inp)
            } ?: return false

            val resDir = File(projectDir, "app/src/main/res")
            // Remove any adaptive-icon xml that could override custom PNG mipmaps
            File(resDir, "mipmap-anydpi-v26/ic_launcher.xml").delete()
            File(resDir, "mipmap-anydpi-v26/ic_launcher_round.xml").delete()

            val densities = listOf(
                "mipmap-mdpi" to 48,
                "mipmap-hdpi" to 72,
                "mipmap-xhdpi" to 96,
                "mipmap-xxhdpi" to 144,
                "mipmap-xxxhdpi" to 192
            )
            for ((folder, px) in densities) {
                val dir = File(resDir, folder).apply { mkdirs() }
                val scaled = Bitmap.createScaledBitmap(bitmap, px, px, true)
                FileOutputStream(File(dir, "ic_launcher.png")).use { out ->
                    scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                FileOutputStream(File(dir, "ic_launcher_round.png")).use { out ->
                    scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                }
                if (scaled != bitmap) scaled.recycle()
            }
            bitmap.recycle()
            true
        }.getOrDefault(false)
    }


    fun applyR8ShrinkSetting(projectDir: File, enableR8: Boolean) {
        val gFile = File(projectDir, "app/build.gradle.kts").takeIf { it.exists() }
            ?: File(projectDir, "app/build.gradle").takeIf { it.exists() }
            ?: return
        val txt = gFile.readText()
        val updated = txt.replace(Regex("isMinifyEnabled\\s*=\\s*(true|false)"), "isMinifyEnabled = $enableR8")
            .replace(Regex("minifyEnabled\\s+(true|false)"), "minifyEnabled $enableR8")
        if (updated != txt) gFile.writeText(updated)
    }

    fun exportProjectFlatRootZip(projectDir: File): Result<Pair<File, String>> = runCatching {
        val zipName = "${projectDir.name}_flat_root.zip"
        val cacheZip = File(context.cacheDir, zipName)
        val files = collectPushableFiles(projectDir)
        ZipOutputStream(FileOutputStream(cacheZip)).use { zos ->
            files.forEach { file ->
                val rel = file.relativeTo(projectDir).path.replace("\\", "/")
                zos.putNextEntry(ZipEntry(rel))
                file.inputStream().use { it.copyTo(zos) }
                zos.closeEntry()
            }
        }

        val savedLocation = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, zipName)
                put(MediaStore.Downloads.MIME_TYPE, "application/zip")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/OsStudio_Projects")
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            if (uri != null) {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    cacheZip.inputStream().use { inp -> inp.copyTo(out) }
                }
            }
            "Downloads/OsStudio_Projects/$zipName"
        } else {
            @Suppress("DEPRECATION")
            val pubDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "OsStudio_Projects").apply { mkdirs() }
            val dest = File(pubDir, zipName)
            cacheZip.copyTo(dest, overwrite = true)
            dest.absolutePath
        }
        Pair(cacheZip, savedLocation)
    }

    fun exportKeystoreToDownloads(rawBytes: ByteArray, fileName: String = "os_release.p12"): Result<String> = runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Downloads.DISPLAY_NAME, fileName)
                put(MediaStore.Downloads.MIME_TYPE, "application/x-pkcs12")
                put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/OsStudio_Keystore")
            }
            val uri = context.contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
                ?: error("Could not save keystore to Downloads")
            context.contentResolver.openOutputStream(uri)?.use { it.write(rawBytes) }
            "Downloads/OsStudio_Keystore/$fileName"
        } else {
            @Suppress("DEPRECATION")
            val pubDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "OsStudio_Keystore").apply { mkdirs() }
            val dest = File(pubDir, fileName)
            dest.writeBytes(rawBytes)
            dest.absolutePath
        }
    }

    fun createShareFileIntent(file: File, mimeType: String): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        return Intent(Intent.ACTION_SEND).apply {
            type = mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }


    fun generateCustomSplashAndIcon(
        projectDir: File,
        appTitle: String,
        monogram: String,
        colorStartHex: String,
        colorEndHex: String,
        logoUri: Uri?
    ): Boolean {
        return runCatching {
            val size = 512
            val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
            val canvas = android.graphics.Canvas(bmp)

            val c1 = android.graphics.Color.parseColor(colorStartHex)
            val c2 = android.graphics.Color.parseColor(colorEndHex)
            val bgPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                shader = android.graphics.LinearGradient(
                    0f, 0f, size.toFloat(), size.toFloat(),
                    c1, c2, android.graphics.Shader.TileMode.CLAMP
                )
            }
            canvas.drawRoundRect(android.graphics.RectF(0f, 0f, size.toFloat(), size.toFloat()), 110f, 110f, bgPaint)

            // Draw optional user logo or clean centered monogram
            var drewLogo = false
            if (logoUri != null) {
                runCatching {
                    val userBmp = context.contentResolver.openInputStream(logoUri)?.use { BitmapFactory.decodeStream(it) }
                    if (userBmp != null) {
                        val inset = 96
                        val scaled = Bitmap.createScaledBitmap(userBmp, size - inset * 2, size - inset * 2, true)
                        canvas.drawBitmap(scaled, inset.toFloat(), inset.toFloat(), null)
                        if (scaled != userBmp) scaled.recycle()
                        userBmp.recycle()
                        drewLogo = true
                    }
                }
            }
            if (!drewLogo) {
                val textPaint = android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.WHITE
                    textSize = 180f
                    typeface = android.graphics.Typeface.DEFAULT_BOLD
                    textAlign = android.graphics.Paint.Align.CENTER
                }
                val label = monogram.trim().ifBlank { appTitle.take(2).uppercase(Locale.ROOT) }
                val yPos = (size / 2f) - ((textPaint.descent() + textPaint.ascent()) / 2f)
                canvas.drawText(label, size / 2f, yPos, textPaint)
            }

            // Write generated icon to ALL mipmap densities
            val resDir = File(projectDir, "app/src/main/res")
            File(resDir, "mipmap-anydpi-v26/ic_launcher.xml").delete()
            File(resDir, "mipmap-anydpi-v26/ic_launcher_round.xml").delete()
            for ((folder, px) in listOf("mipmap-mdpi" to 48, "mipmap-hdpi" to 72, "mipmap-xhdpi" to 96, "mipmap-xxhdpi" to 144, "mipmap-xxxhdpi" to 192)) {
                val d = File(resDir, folder).apply { mkdirs() }
                val scaled = Bitmap.createScaledBitmap(bmp, px, px, true)
                FileOutputStream(File(d, "ic_launcher.png")).use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
                FileOutputStream(File(d, "ic_launcher_round.png")).use { scaled.compress(Bitmap.CompressFormat.PNG, 100, it) }
                if (scaled != bmp) scaled.recycle()
            }
            bmp.recycle()

            // Write Android 12+ Splash Screen Theme XML
            val splashThemeXml = File(resDir, "values/splash_theme.xml")
            splashThemeXml.parentFile?.mkdirs()
            splashThemeXml.writeText(
                """<?xml version="1.0" encoding="utf-8"?>
<resources>
    <style name="Theme.OsCustomSplash" parent="android:Theme.Material.NoActionBar">
        <item name="android:windowBackground">$colorStartHex</item>
        <item name="android:statusBarColor">$colorStartHex</item>
        <item name="android:navigationBarColor">$colorEndHex</item>
    </style>
</resources>
"""
            )

            // Update AndroidManifest.xml with icon + splash theme
            val manifest = File(projectDir, "app/src/main/AndroidManifest.xml")
            if (manifest.exists()) {
                var mTxt = manifest.readText()
                mTxt = if (mTxt.contains("android:icon=")) {
                    mTxt.replace(Regex("android:icon=\"[^\"]*\""), "android:icon=\"@mipmap/ic_launcher\"")
                } else {
                    mTxt.replace("<application", "<application\n        android:icon=\"@mipmap/ic_launcher\"")
                }
                mTxt = if (mTxt.contains("android:roundIcon=")) {
                    mTxt.replace(Regex("android:roundIcon=\"[^\"]*\""), "android:roundIcon=\"@mipmap/ic_launcher_round\"")
                } else {
                    mTxt.replace("<application", "<application\n        android:roundIcon=\"@mipmap/ic_launcher_round\"")
                }
                mTxt = if (mTxt.contains("android:theme=")) {
                    mTxt.replace(Regex("android:theme=\"[^\"]*\""), "android:theme=\"@style/Theme.OsCustomSplash\"")
                } else {
                    mTxt.replace("<application", "<application\n        android:theme=\"@style/Theme.OsCustomSplash\"")
                }
                manifest.writeText(mTxt)
            }

            // Generate animated Compose OsSplashOverlay.kt inside project package
            val gradleFile = File(projectDir, "app/build.gradle.kts").takeIf { it.exists() }
                ?: File(projectDir, "app/build.gradle").takeIf { it.exists() }
            if (gradleFile != null) {
                val pkg = Regex("(?:namespace|applicationId)\\s*=?\\s*\"([^\"]+)\"").find(gradleFile.readText())?.groupValues?.get(1)
                if (!pkg.isNullOrBlank()) {
                    val splashKt = File(projectDir, "app/src/main/java/${pkg.replace(".", "/")}/OsSplashOverlay.kt")
                    splashKt.parentFile?.mkdirs()
                    splashKt.writeText(
                        """package $pkg

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay

@Composable
fun OsSplashOverlay(onFinished: () -> Unit) {
    var started by remember { mutableStateOf(false) }
    val scale by animateFloatAsState(if (started) 1f else 0.72f, tween(700), label = "splash_scale")
    val alpha by animateFloatAsState(if (started) 1f else 0f, tween(600), label = "splash_alpha")

    LaunchedEffect(Unit) {
        started = true
        delay(1500)
        onFinished()
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(android.graphics.Color.parseColor("$colorStartHex")), Color(android.graphics.Color.parseColor("$colorEndHex"))))),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.scale(scale).alpha(alpha)) {
            Text("${monogram.ifBlank { appTitle.take(2).uppercase(Locale.ROOT) }}", color = Color.White, fontSize = 54.sp, fontWeight = FontWeight.ExtraBold)
            Spacer(Modifier.height(10.dp))
            Text("$appTitle", color = Color.White.copy(alpha = 0.92f), fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
    }
}
"""
                    )
                }
            }
            true
        }.getOrDefault(false)
    }


    fun createHtmlToApkProject(
        htmlContent: String,
        appName: String,
        packageName: String,
        minSdk: Int,
        targetSdk: Int,
        permissions: List<String>,
        fullscreen: Boolean,
        logoUri: Uri?
    ): File {
        val safeName = appName.replace(Regex("[^a-zA-Z0-9_-]"), "").ifBlank { "HtmlApp" }
        val pkg = packageName.trim().ifBlank { "com.osstudio.${safeName.lowercase(Locale.ROOT)}" }
        val dir = createConfiguredProject(
            projectName = safeName,
            packageName = pkg,
            minSdk = minSdk,
            targetSdk = targetSdk,
            permissions = (permissions + listOf("android.permission.INTERNET")).distinct(),
            isFlutter = false,
            logoUri = logoUri
        )

        val assetsHtml = File(dir, "app/src/main/assets/index.html")
        assetsHtml.parentFile?.mkdirs()
        assetsHtml.writeText(
            htmlContent.ifBlank {
                "<!DOCTYPE html><html><head><meta name='viewport' content='width=device-width,initial-scale=1'><title>$safeName</title></head><body style='background:#070B12;color:#06B6D4;font-family:sans-serif;text-align:center;padding:40px;'><h1>$safeName</h1><p>Offline HTML App Built with OS Studio</p></body></html>"
            }
        )

        val pkgPath = pkg.replace(".", "/")
        val mainAct = File(dir, "app/src/main/java/$pkgPath/MainActivity.kt")
        mainAct.writeText(
            """package $pkg

import android.annotation.SuppressLint
import android.os.Bundle
import android.view.View
import android.webkit.WebChromeClient
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

class MainActivity : ComponentActivity() {
    private var webViewRef: WebView? = null

    @SuppressLint("SetJavaScriptEnabled")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        ${if (fullscreen) "window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_FULLSCREEN" else ""}

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                val wv = webViewRef
                if (wv != null && wv.canGoBack()) wv.goBack() else finish()
            }
        })

        setContent {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { ctx ->
                    WebView(ctx).apply {
                        settings.javaScriptEnabled = true
                        settings.domStorageEnabled = true
                        settings.allowFileAccess = true
                        settings.allowContentAccess = true
                        settings.databaseEnabled = true
                        settings.cacheMode = WebSettings.LOAD_DEFAULT
                        webChromeClient = WebChromeClient()
                        webViewClient = WebViewClient()
                        loadUrl("file:///android_asset/index.html")
                        webViewRef = this
                    }
                }
            )
        }
    }
}
"""
        )
        return dir
    }

}
