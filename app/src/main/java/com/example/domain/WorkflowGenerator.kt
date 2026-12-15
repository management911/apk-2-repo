package com.example.domain

object WorkflowGenerator {

    fun generate(
        repoName: String,
        defaultBranch: String,
        stack: ProjectStack,
        specs: DetectedAndroidSpecs?,
        hasPackageJson: Boolean,
        hasAndroidDir: Boolean,
        libraryModuleName: String? = null,
        usesFlet: Boolean = false,
    ): String {
        val safeName = repoName.replace(Regex("[^A-Za-z0-9._-]"), "-").lowercase()
        val javaVersion = specs?.javaVersion ?: "17"

        return when (stack) {
            ProjectStack.NATIVE_ANDROID -> """
name: Repo2APK Build ($safeName)

on:
  workflow_dispatch:
  push:
    branches: [ "$defaultBranch" ]

jobs:
  build-apk:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up JDK $javaVersion
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '$javaVersion'

      - name: Setup Gradle
        uses: gradle/actions/setup-gradle@v4

      - name: Build Debug APK
        run: |
          if [ -f "./gradlew" ]; then
            chmod +x ./gradlew
            ./gradlew assembleDebug --no-daemon
          else
            gradle assembleDebug --no-daemon
          fi

      - name: Upload APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: $safeName-debug-apk
          path: "**/build/outputs/apk/**/*.apk"
          if-no-files-found: error
            """.trimIndent()

            ProjectStack.ANDROID_LIBRARY_ONLY -> {
                val modName = libraryModuleName?.trimStart(':') ?: "library"
                """
name: Repo2APK Library Wrapper Build ($safeName)

on:
  workflow_dispatch:

jobs:
  build-library-apk:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up JDK $javaVersion
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '$javaVersion'

      - name: Setup Gradle
        uses: gradle/actions/setup-gradle@v4

      - name: Attach Launcher App Module & Build APK
        run: |
          mkdir -p repo2apk-app/src/main/java/com/repo2apk/launcher
          cat << 'EOF' > repo2apk-app/build.gradle
          apply plugin: 'com.android.application'
          android {
              namespace 'com.repo2apk.launcher'
              compileSdk 34
              defaultConfig {
                  applicationId 'com.repo2apk.$safeName'
                  minSdk 24
                  targetSdk 34
                  versionCode 1
                  versionName '1.0'
              }
          }
          dependencies {
              implementation project(':$modName')
          }
          EOF
          cat << 'EOF' > repo2apk-app/src/main/AndroidManifest.xml
          <manifest xmlns:android="http://schemas.android.com/apk/res/android">
              <application android:label="$safeName">
                  <activity android:name="com.repo2apk.launcher.LauncherActivity" android:exported="true">
                      <intent-filter>
                          <action android:name="android.intent.action.MAIN" />
                          <category android:name="android.intent.category.LAUNCHER" />
                      </intent-filter>
                  </activity>
              </application>
          </manifest>
          EOF
          cat << 'EOF' > repo2apk-app/src/main/java/com/repo2apk/launcher/LauncherActivity.java
          package com.repo2apk.launcher;
          import android.app.Activity;
          import android.os.Bundle;
          import android.widget.TextView;
          public class LauncherActivity extends Activity {
              @Override protected void onCreate(Bundle b) {
                  super.onCreate(b);
                  TextView tv = new TextView(this);
                  tv.setText("$safeName");
                  setContentView(tv);
              }
          }
          EOF
          [ -f settings.gradle ] && echo "include ':repo2apk-app'" >> settings.gradle || true
          [ -f settings.gradle.kts ] && echo 'include(":repo2apk-app")' >> settings.gradle.kts || true
          chmod +x ./gradlew || true
          ./gradlew :repo2apk-app:assembleDebug --no-daemon

      - name: Upload APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: $safeName-apk
          path: "repo2apk-app/build/outputs/apk/**/*.apk"
          if-no-files-found: error
                """.trimIndent()
            }

            ProjectStack.FLUTTER -> {
                val createAndroidStep = if (!hasAndroidDir) {
                    "          flutter create --platforms=android .\n"
                } else {
                    ""
                }
                """
name: Repo2APK Flutter Build ($safeName)

on:
  workflow_dispatch:

jobs:
  build-flutter-apk:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up JDK $javaVersion
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '$javaVersion'

      - name: Set up Flutter
        uses: subosito/flutter-action@v2
        with:
          channel: 'stable'

      - name: Build Flutter APK
        run: |
${createAndroidStep}          flutter pub get
          flutter build apk --debug

      - name: Upload APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: $safeName-flutter-apk
          path: "build/app/outputs/flutter-apk/*.apk"
          if-no-files-found: error
                """.trimIndent()
            }

            ProjectStack.REACT_NATIVE, ProjectStack.CAPACITOR_CORDOVA -> {
                val prebuildStep = if (!hasAndroidDir) {
                    "      - name: Generate Android Platform Folder\n        run: npx expo prebuild --platform android --non-interactive || true\n\n"
                } else {
                    ""
                }
                """
name: Repo2APK Hybrid Android Build ($safeName)

on:
  workflow_dispatch:

jobs:
  build-hybrid-apk:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Setup Node.js
        uses: actions/setup-node@v4
        with:
          node-version: '20'

      - name: Set up JDK $javaVersion
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '$javaVersion'

      - name: Install JS dependencies
        run: npm ci || npm install

$prebuildStep      - name: Assemble Android Debug APK
        run: |
          cd android
          chmod +x ./gradlew
          ./gradlew assembleDebug --no-daemon

      - name: Upload APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: $safeName-android-apk
          path: "android/app/build/outputs/apk/**/*.apk"
          if-no-files-found: error
                """.trimIndent()
            }

            ProjectStack.WEB_APP -> {
                val webBuildStep = if (hasPackageJson) {
                    """
      - name: Install & Build Web App
        run: |
          npm install
          npm run build || true
          WEB_DIR="dist"
          [ -d "build" ] && WEB_DIR="build"
          [ -d "out" ] && WEB_DIR="out"
          [ ! -d "${'$'}WEB_DIR" ] && WEB_DIR="."
          echo "WEB_DIR=${'$'}WEB_DIR" >> ${'$'}GITHUB_ENV
                    """.trimIndent()
                } else {
                    """
      - name: Prepare Static Web Directory
        run: |
          mkdir -p www-dist
          cp -r *.html *.js *.css assets public www-dist/ 2>/dev/null || true
          echo "WEB_DIR=www-dist" >> ${'$'}GITHUB_ENV
                    """.trimIndent()
                }
                """
name: Repo2APK Web Wrapper Build ($safeName)

on:
  workflow_dispatch:

jobs:
  wrap-web-apk:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Setup Node.js & JDK 17
        uses: actions/setup-node@v4
        with:
          node-version: '20'
      - uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '17'

$webBuildStep

      - name: Package with Capacitor Android
        run: |
          npm install @capacitor/core @capacitor/cli @capacitor/android
          npx cap init "$safeName" "com.repo2apk.$safeName" --web-dir "${'$'}WEB_DIR"
          npx cap add android
          npx cap sync android
          cd android && chmod +x ./gradlew && ./gradlew assembleDebug --no-daemon

      - name: Upload APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: $safeName-wrapped-apk
          path: "android/app/build/outputs/apk/**/*.apk"
          if-no-files-found: error
                """.trimIndent()
            }

            ProjectStack.PYTHON_MOBILE -> {
                if (usesFlet) {
                    """
name: Repo2APK Python Flet Build ($safeName)

on:
  workflow_dispatch:

jobs:
  build-flet-apk:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up Python & Flutter
        uses: actions/setup-python@v5
        with:
          python-version: '3.11'
      - uses: subosito/flutter-action@v2
        with:
          channel: 'stable'

      - name: Build Flet APK
        run: |
          pip install flet
          [ -f requirements.txt ] && pip install -r requirements.txt || true
          flet build apk

      - name: Upload APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: $safeName-flet-apk
          path: "build/apk/*.apk"
          if-no-files-found: error
                    """.trimIndent()
                } else {
                    """
name: Repo2APK Python Buildozer Build ($safeName)

on:
  workflow_dispatch:

jobs:
  build-python-apk:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up Python
        uses: actions/setup-python@v5
        with:
          python-version: '3.11'

      - name: Install Buildozer & System Dependencies
        run: |
          sudo apt-get update
          sudo apt-get install -y git zip unzip openjdk-17-jdk python3-pip autoconf libtool pkg-config zlib1g-dev libncurses5-dev libncursesw5-dev libtinfo5 cmake libffi-dev libssl-dev
          pip install buildozer cython

      - name: Build Python Android APK
        run: |
          [ ! -f buildozer.spec ] && buildozer init || true
          yes | buildozer android debug

      - name: Upload APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: $safeName-python-apk
          path: "bin/*.apk"
          if-no-files-found: error
                    """.trimIndent()
                }
            }

            else -> ""
        }
    }

    fun generateAiAndroidProjectFiles(
        repoName: String,
        appTitle: String,
        mainActivityKt: String,
        usesInternet: Boolean,
    ): Map<String, String> {
        val safeName = repoName.replace(Regex("[^A-Za-z0-9._-]"), "-").lowercase().ifBlank { "tool-app" }
        val safePkgSuffix = safeName.replace(Regex("[^a-z0-9]"), "").ifBlank { "tool" }.take(20)
        val safeTitle = appTitle
            .replace("\r", " ")
            .replace("\n", " ")
            .replace("$", "")
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
            .trim()
            .ifBlank { repoName }

        val internetPermLine = if (usesInternet) {
            "    <uses-permission android:name=\"android.permission.INTERNET\" />\n" +
                "    <uses-permission android:name=\"android.permission.ACCESS_NETWORK_STATE\" />\n"
        } else {
            ""
        }

        val cleanMainActivity = mainActivityKt
            .replace("REPO2APK_KOTLIN_SRC_9821", "REPO2APK_KOTLIN_SRC_SAFE")
            .trimEnd()

        return linkedMapOf(
            "settings.gradle" to """
                pluginManagement {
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
                rootProject.name = "repo2apk-app"
                include ":app"
            """.trimIndent(),
            "gradle.properties" to """
                android.useAndroidX=true
                android.enableJetifier=true
                org.gradle.jvmargs=-Xmx2048m
            """.trimIndent(),
            "build.gradle" to """
                plugins {
                    id 'com.android.application' version '8.5.2' apply false
                    id 'org.jetbrains.kotlin.android' version '1.9.24' apply false
                }
            """.trimIndent(),
            "app/build.gradle" to """
                plugins {
                    id 'com.android.application'
                    id 'org.jetbrains.kotlin.android'
                }
                android {
                    namespace 'com.repo2apk.generated'
                    compileSdk 34
                    defaultConfig {
                        applicationId "com.repo2apk.generated.$safePkgSuffix"
                        minSdk 24
                        targetSdk 34
                        versionCode 1
                        versionName "1.0"
                    }
                    compileOptions {
                        sourceCompatibility JavaVersion.VERSION_17
                        targetCompatibility JavaVersion.VERSION_17
                    }
                    kotlinOptions {
                        jvmTarget = '17'
                    }
                }
                dependencies {
                    implementation 'androidx.core:core-ktx:1.13.1'
                    implementation 'androidx.appcompat:appcompat:1.7.0'
                    implementation 'com.google.android.material:material:1.12.0'
                    implementation 'org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1'
                }
            """.trimIndent(),
            "app/src/main/res/values/themes.xml" to """
                <resources>
                    <style name="Theme.Repo2ApkApp" parent="Theme.Material3.DayNight.NoActionBar" />
                </resources>
            """.trimIndent(),
            "app/src/main/AndroidManifest.xml" to """
                <manifest xmlns:android="http://schemas.android.com/apk/res/android">
                $internetPermLine    <application
                        android:allowBackup="true"
                        android:label="$safeTitle"
                        android:theme="@style/Theme.Repo2ApkApp">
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
            """.trimIndent(),
            "app/src/main/java/com/repo2apk/generated/MainActivity.kt" to cleanMainActivity,
        )
    }

    fun generateAiRebuiltWorkflow(
        repoName: String,
        appTitle: String,
        mainActivityKt: String,
        usesInternet: Boolean,
    ): String {
        val safeName = repoName.replace(Regex("[^A-Za-z0-9._-]"), "-").lowercase().ifBlank { "tool-app" }
        val files = generateAiAndroidProjectFiles(
            repoName = repoName,
            appTitle = appTitle,
            mainActivityKt = mainActivityKt,
            usesInternet = usesInternet,
        )

        fun indentBlock(content: String): String =
            content.lines().joinToString("\n") { "          $it" }

        return """
name: Repo2APK AI-Built Android App ($safeName)

on:
  workflow_dispatch:

jobs:
  build-generated-android-apk:
    runs-on: ubuntu-latest
    steps:
      - name: Checkout repository
        uses: actions/checkout@v4

      - name: Set up JDK 17
        uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '17'

      - name: Setup Android SDK
        uses: android-actions/setup-android@v3

      - name: Setup Gradle 8.7
        uses: gradle/actions/setup-gradle@v4
        with:
          gradle-version: '8.7'

      - name: Scaffold & Compile Native Android App
        run: |
          mkdir -p repo2apk-generated-app/app/src/main/java/com/repo2apk/generated
          mkdir -p repo2apk-generated-app/app/src/main/res/values

          cat << 'EOF' > repo2apk-generated-app/settings.gradle
${indentBlock(files.getValue("settings.gradle"))}
          EOF

          cat << 'EOF' > repo2apk-generated-app/gradle.properties
${indentBlock(files.getValue("gradle.properties"))}
          EOF

          cat << 'EOF' > repo2apk-generated-app/build.gradle
${indentBlock(files.getValue("build.gradle"))}
          EOF

          cat << 'EOF' > repo2apk-generated-app/app/build.gradle
${indentBlock(files.getValue("app/build.gradle"))}
          EOF

          cat << 'EOF' > repo2apk-generated-app/app/src/main/res/values/themes.xml
${indentBlock(files.getValue("app/src/main/res/values/themes.xml"))}
          EOF

          cat << 'EOF' > repo2apk-generated-app/app/src/main/AndroidManifest.xml
${indentBlock(files.getValue("app/src/main/AndroidManifest.xml"))}
          EOF

          cat << 'REPO2APK_KOTLIN_SRC_9821' > repo2apk-generated-app/app/src/main/java/com/repo2apk/generated/MainActivity.kt
${indentBlock(files.getValue("app/src/main/java/com/repo2apk/generated/MainActivity.kt"))}
          REPO2APK_KOTLIN_SRC_9821

          cd repo2apk-generated-app
          gradle assembleDebug --no-daemon

      - name: Upload APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: $safeName-android-apk
          path: "repo2apk-generated-app/app/build/outputs/apk/**/*.apk"
          if-no-files-found: error
        """.trimIndent()
    }
}
