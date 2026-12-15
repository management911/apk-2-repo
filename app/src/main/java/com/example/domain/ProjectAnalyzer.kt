package com.example.domain

import com.example.data.remote.GitHubRepoDto
import com.example.data.remote.GitHubReleaseDto
import com.example.data.remote.GitHubTreeNodeDto

data class FetchedBuildFiles(
    val appGradleContent: String? = null,
    val rootGradleContent: String? = null,
    val manifestContent: String? = null,
    val pubspecContent: String? = null,
    val packageJsonContent: String? = null,
    val settingsGradleContent: String? = null,
    val requirementsContent: String? = null,
    val readmeContent: String? = null,
    val sourceContextSnippet: String? = null,
    val inspectedCodeFiles: List<String> = emptyList(),
)

object ProjectAnalyzer {

    fun analyze(
        repo: GitHubRepoDto,
        branch: String,
        treeNodes: List<GitHubTreeNodeDto>,
        files: FetchedBuildFiles,
        releases: List<GitHubReleaseDto>,
    ): InspectionResult {
        val blobPaths = treeNodes.filter { it.type == "blob" }.map { it.path }
        val lowerPaths = blobPaths.map { it.lowercase() }

        fun hasPath(suffix: String): Boolean = lowerPaths.any { it.endsWith(suffix.lowercase()) }

        val hasGradleWrapper = hasPath("/gradlew") || lowerPaths.contains("gradlew")
        val hasAppGradle = hasPath("app/build.gradle") || hasPath("app/build.gradle.kts")
        val hasAndroidManifest = hasPath("androidmanifest.xml")
        val hasPubspec = lowerPaths.contains("pubspec.yaml")
        val hasAndroidDir = lowerPaths.any { it.startsWith("android/") }
        val hasPackageJson = lowerPaths.contains("package.json")
        val hasCapacitorConfig = lowerPaths.any {
            it == "capacitor.config.ts" || it == "capacitor.config.json" || it == "capacitor.config.js"
        }
        val hasCordovaConfig = lowerPaths.contains("config.xml") && hasPackageJson
        val hasIndexHtml = lowerPaths.contains("index.html") || lowerPaths.contains("public/index.html")
        val hasBuildozerSpec = lowerPaths.contains("buildozer.spec")
        val hasIosProject = lowerPaths.any {
            it.endsWith(".xcodeproj/project.pbxproj") ||
                it.endsWith(".xcworkspace/contents.xcworkspacedata") ||
                it == "package.swift"
        }
        val hasPython = lowerPaths.any { it == "requirements.txt" || it == "pyproject.toml" || it == "setup.py" }
        val hasRust = lowerPaths.contains("cargo.toml")
        val hasGo = lowerPaths.contains("go.mod")
        val hasJavaPom = lowerPaths.contains("pom.xml")

        val existingWorkflows = blobPaths.filter {
            it.startsWith(".github/workflows/", ignoreCase = true) &&
                (it.endsWith(".yml", ignoreCase = true) || it.endsWith(".yaml", ignoreCase = true))
        }

        val combinedGradle = listOfNotNull(files.appGradleContent, files.rootGradleContent).joinToString("\n")
        val isAndroidAppPlugin = combinedGradle.contains("com.android.application") ||
            combinedGradle.contains("libs.plugins.android.application") ||
            combinedGradle.contains("com.android.build.gradle.AppPlugin")
        val isAndroidLibraryOnly = !isAndroidAppPlugin &&
            (combinedGradle.contains("com.android.library") || combinedGradle.contains("libs.plugins.android.library"))

        val packageJsonLower = files.packageJsonContent?.lowercase().orEmpty()
        val isReactNative = hasPackageJson &&
            (packageJsonLower.contains("\"react-native\"") || packageJsonLower.contains("\"expo\""))
        val isWebFramework = hasPackageJson &&
            (packageJsonLower.contains("\"vite\"") ||
                packageJsonLower.contains("\"react-scripts\"") ||
                packageJsonLower.contains("\"next\"") ||
                packageJsonLower.contains("\"vue\"") ||
                packageJsonLower.contains("\"@angular/core\"") ||
                packageJsonLower.contains("\"svelte\""))

        val reqLower = files.requirementsContent?.lowercase().orEmpty()
        val isFletPython = reqLower.contains("flet")
        val isKivyPython = reqLower.contains("kivy") || reqLower.contains("kivymd") || hasBuildozerSpec

        val detectedFiles = mutableListOf<String>()
        listOf(
            "settings.gradle.kts", "settings.gradle",
            "build.gradle.kts", "build.gradle",
            "app/build.gradle.kts", "app/build.gradle",
            "app/src/main/AndroidManifest.xml",
            "gradlew", "pubspec.yaml", "package.json",
            "capacitor.config.ts", "capacitor.config.json",
            "index.html", "buildozer.spec", "requirements.txt",
            "Package.swift", "Cargo.toml", "go.mod", "pom.xml"
        ).forEach { candidate ->
            blobPaths.firstOrNull { it.equals(candidate, ignoreCase = true) }?.let { detectedFiles.add(it) }
        }
        if (detectedFiles.isEmpty()) {
            detectedFiles.addAll(blobPaths.take(6))
        }
        detectedFiles.addAll(files.inspectedCodeFiles)

        val releaseApks = releases.flatMap { rel ->
            rel.assets
                .filter { it.name.endsWith(".apk", ignoreCase = true) }
                .map { asset ->
                    ReleaseApkAsset(
                        name = asset.name,
                        tagName = rel.tagName,
                        sizeBytes = asset.size,
                        downloadCount = asset.downloadCount,
                        downloadUrl = asset.browserDownloadUrl,
                        releaseHtmlUrl = rel.htmlUrl,
                    )
                }
        }

        val reasons = mutableListOf<BilingualText>()
        val adaptationSteps = mutableListOf<BilingualText>()
        val verdict: CompatibilityVerdict
        val stack: ProjectStack
        var androidSpecs: DetectedAndroidSpecs? = null
        var libraryModuleName: String? = null

        when {
            // 1. Native Android Application -> Directly convertible
            (isAndroidAppPlugin || (hasAppGradle && hasAndroidManifest)) && !hasPubspec && !isReactNative -> {
                verdict = CompatibilityVerdict.CONVERTIBLE_NATIVE
                stack = ProjectStack.NATIVE_ANDROID
                androidSpecs = parseAndroidSpecs(
                    appGradle = files.appGradleContent.orEmpty(),
                    rootGradle = files.rootGradleContent.orEmpty(),
                    manifest = files.manifestContent.orEmpty(),
                    hasGradleWrapper = hasGradleWrapper,
                    treePaths = lowerPaths,
                    buildSystem = if (hasPath("build.gradle.kts")) "Gradle (Kotlin DSL)" else "Gradle (Groovy)",
                )
                reasons.add(
                    BilingualText(
                        ar = "المشروع قابل للتحويل مباشرة: يحتوي على تطبيق أندرويد أصلي (com.android.application) وملف AndroidManifest.xml.",
                        en = "Directly convertible: native Android application (com.android.application) and AndroidManifest.xml detected.",
                    )
                )
                if (!hasGradleWrapper) {
                    adaptationSteps.add(
                        BilingualText(
                            ar = "ملف gradlew غير موجود؛ سيستخدم سير العمل Gradle المثبت على الخادم.",
                            en = "gradlew is absent; the build workflow automatically invokes system Gradle.",
                        )
                    )
                }
            }

            // 2. Flutter with Android target -> Directly convertible
            hasPubspec && hasAndroidDir -> {
                verdict = CompatibilityVerdict.CONVERTIBLE_CROSS_PLATFORM
                stack = ProjectStack.FLUTTER
                androidSpecs = parseAndroidSpecs(
                    appGradle = files.appGradleContent.orEmpty(),
                    rootGradle = files.rootGradleContent.orEmpty(),
                    manifest = files.manifestContent.orEmpty(),
                    hasGradleWrapper = hasPath("android/gradlew"),
                    treePaths = lowerPaths,
                    buildSystem = "Flutter + Gradle",
                )
                reasons.add(
                    BilingualText(
                        ar = "المشروع قابل للتحويل مباشرة: مشروع Flutter يمتلك مجلد android/ مكتمل لبناء ملف APK.",
                        en = "Directly convertible: Flutter project includes a complete android/ directory for APK builds.",
                    )
                )
            }

            // 3. React Native / Expo with Android target -> Directly convertible
            isReactNative && hasAndroidDir -> {
                verdict = CompatibilityVerdict.CONVERTIBLE_CROSS_PLATFORM
                stack = ProjectStack.REACT_NATIVE
                androidSpecs = parseAndroidSpecs(
                    appGradle = files.appGradleContent.orEmpty(),
                    rootGradle = files.rootGradleContent.orEmpty(),
                    manifest = files.manifestContent.orEmpty(),
                    hasGradleWrapper = hasPath("android/gradlew"),
                    treePaths = lowerPaths,
                    buildSystem = "React Native + Gradle",
                )
                reasons.add(
                    BilingualText(
                        ar = "المشروع قابل للتحويل مباشرة: مشروع React Native يضم مجلد android/ جاهزاً لتجميع APK.",
                        en = "Directly convertible: React Native project includes an android/ Gradle target.",
                    )
                )
            }

            // 4. Capacitor / Cordova with Android target -> Directly convertible
            (hasCapacitorConfig || hasCordovaConfig) && hasAndroidDir -> {
                verdict = CompatibilityVerdict.CONVERTIBLE_CROSS_PLATFORM
                stack = ProjectStack.CAPACITOR_CORDOVA
                androidSpecs = parseAndroidSpecs(
                    appGradle = files.appGradleContent.orEmpty(),
                    rootGradle = files.rootGradleContent.orEmpty(),
                    manifest = files.manifestContent.orEmpty(),
                    hasGradleWrapper = hasPath("android/gradlew"),
                    treePaths = lowerPaths,
                    buildSystem = "Capacitor / Cordova + Gradle",
                )
                reasons.add(
                    BilingualText(
                        ar = "المشروع قابل للتحويل مباشرة: تطبيق Capacitor/Cordova يحتوي على منصة أندرويد جاهزة.",
                        en = "Directly convertible: Capacitor/Cordova project contains a configured android/ platform.",
                    )
                )
            }

            // 5. Flutter missing android/ -> Convertible with minor modification
            hasPubspec && !hasAndroidDir -> {
                verdict = CompatibilityVerdict.CONVERTIBLE_WITH_MODS
                stack = ProjectStack.FLUTTER
                reasons.add(
                    BilingualText(
                        ar = "يمكن التحويل مع تعديل بسيط في الكود: مشروع Flutter يفتقد مجلد android/ فقط.",
                        en = "Convertible with minor modification: Flutter project is only missing its android/ platform directory.",
                    )
                )
                adaptationSteps.add(
                    BilingualText(
                        ar = "تشغيل الأمر flutter create --platforms=android . لتوليد مجلد أندرويد ثم بناء APK من الكود الفعلي.",
                        en = "Run `flutter create --platforms=android .` to generate the Android target and compile the real app APK.",
                    )
                )
            }

            // 6. React Native / Expo missing android/ -> Convertible with minor modification
            isReactNative && !hasAndroidDir -> {
                verdict = CompatibilityVerdict.CONVERTIBLE_WITH_MODS
                stack = ProjectStack.REACT_NATIVE
                reasons.add(
                    BilingualText(
                        ar = "يمكن التحويل مع تعديل بسيط في الكود: مشروع React Native/Expo يحتاج لتوليد مجلد android/.",
                        en = "Convertible with minor modification: React Native/Expo project needs Android prebuild generation.",
                    )
                )
                adaptationSteps.add(
                    BilingualText(
                        ar = "تشغيل npx expo prebuild --platform android لإنشاء مشروع Gradle وتجميع ملف APK من الكود الأصلي.",
                        en = "Run `npx expo prebuild --platform android` to scaffold Gradle and compile the APK.",
                    )
                )
            }

            // 7. Android Library Module Only -> Convertible with minor modification (attach app module)
            isAndroidLibraryOnly -> {
                verdict = CompatibilityVerdict.CONVERTIBLE_WITH_MODS
                stack = ProjectStack.ANDROID_LIBRARY_ONLY
                libraryModuleName = extractLibraryModuleName(files.settingsGradleContent, blobPaths)
                reasons.add(
                    BilingualText(
                        ar = "يمكن التحويل مع تعديل بسيط في الكود: المستودع مبني كمكتبة أندرويد (com.android.library) ولا يحتوي على وحدة تطبيق.",
                        en = "Convertible with minor modification: repository is an Android library module (com.android.library) without a runnable app module.",
                    )
                )
                adaptationSteps.add(
                    BilingualText(
                        ar = "إرفاق وحدة تطبيق (:repo2apk-app) مرتبطة بالمكتبة (:$libraryModuleName) لتجميع ملف APK فعلي.",
                        en = "Attach an app module (`:repo2apk-app`) depending on `:$libraryModuleName` to compile a real APK.",
                    )
                )
            }

            // 8. Web App -> Convertible with minor adaptation (Capacitor packaging real web app)
            (hasIndexHtml || isWebFramework) -> {
                verdict = CompatibilityVerdict.CONVERTIBLE_WITH_MODS
                stack = ProjectStack.WEB_APP
                reasons.add(
                    BilingualText(
                        ar = "يمكن التحويل مع تعديل بسيط في الكود: تطبيق ويب (HTML/JS) يتم تغليفه فعلياً بـ Capacitor لإنتاج ملف APK.",
                        en = "Convertible with minor modification: Web App (HTML/JS) packaged directly via Capacitor Android into a real APK.",
                    )
                )
                adaptationSteps.add(
                    BilingualText(
                        ar = "بناء ملفات الويب الفعلية وإضافتها إلى منصة @capacitor/android لتجميع ملف APK كامل.",
                        en = "Build the actual web assets and package them with `@capacitor/android` into a real APK.",
                    )
                )
            }

            // 9. Python Mobile (Kivy / Buildozer / Flet) -> Real APK compilation
            isKivyPython || isFletPython -> {
                verdict = CompatibilityVerdict.CONVERTIBLE_WITH_MODS
                stack = ProjectStack.PYTHON_MOBILE
                reasons.add(
                    BilingualText(
                        ar = "يمكن التحويل مع تعديل بسيط في الكود: تطبيق Python مدعوم بإطار ${if (isFletPython) "Flet" else "Kivy/Buildozer"} قابل للبناء كـ APK.",
                        en = "Convertible with minor modification: Python app using ${if (isFletPython) "Flet" else "Kivy/Buildozer"} can be compiled directly to APK.",
                    )
                )
                adaptationSteps.add(
                    BilingualText(
                        ar = if (isFletPython) {
                            "استخدام أداة `flet build apk` لبناء التطبيق مباشرة إلى ملف APK."
                        } else {
                            "استخدام `buildozer android debug` لبناء حزمة APK من كود Python الفعلي."
                        },
                        en = if (isFletPython) {
                            "Run `flet build apk` to compile the Python Flet app into a real APK."
                        } else {
                            "Run `buildozer android debug` to compile the Python app into a real APK."
                        },
                    )
                )
            }

            // 10. iOS Only -> Rebuild matching Android app from tool logic
            hasIosProject -> {
                verdict = CompatibilityVerdict.AI_REBUILD_ANDROID
                stack = ProjectStack.IOS_ONLY
                reasons.add(
                    BilingualText(
                        ar = "لا توجد ملفات أندرويد (مشروع iOS/Swift) — سيتم تحليل آلية عمل الأداة وبناء تطبيق أندرويد مماثل لإنتاج ملف APK.",
                        en = "No Android files found (iOS/Swift project) — analyzing tool behavior to build a matching native Android APK.",
                    )
                )
            }

            // 11. Backend / CLI / Script Tool -> Rebuild matching Android app from tool logic
            hasPython || hasRust || hasGo || hasJavaPom -> {
                verdict = CompatibilityVerdict.AI_REBUILD_ANDROID
                stack = ProjectStack.BACKEND_OR_CLI
                val tech = when {
                    hasPython -> "Python"
                    hasRust -> "Rust (Cargo)"
                    hasGo -> "Go"
                    else -> "Java Maven"
                }
                reasons.add(
                    BilingualText(
                        ar = "لا توجد ملفات أندرويد (مشروع $tech) — سيتم فحص آلية عمل الأداة وتوليد تطبيق أندرويد يؤدي نفس الوظيفة لإنتاج ملف APK.",
                        en = "No Android files found ($tech project) — analyzing tool logic to build an equivalent native Android APK.",
                    )
                )
            }

            // 12. Docs-only with meaningful README/description vs truly empty
            blobPaths.isEmpty() || blobPaths.all {
                it.endsWith(".md", ignoreCase = true) ||
                    it.endsWith(".txt", ignoreCase = true) ||
                    it.equals("LICENSE", ignoreCase = true)
            } -> {
                val hasMeaningfulDocs = (!files.readmeContent.isNullOrBlank() &&
                    files.readmeContent.trim().length >= 80) ||
                    (!repo.description.isNullOrBlank() && repo.description.trim().length >= 40)
                if (hasMeaningfulDocs) {
                    verdict = CompatibilityVerdict.AI_REBUILD_ANDROID
                    stack = ProjectStack.DOCS_OR_EMPTY
                    reasons.add(
                        BilingualText(
                            ar = "لا توجد ملفات أندرويد — تم العثور على شرح للمشروع، وسيتم تحليل فكرة الأداة وبناء تطبيق أندرويد مماثل وإنتاج APK.",
                            en = "No Android files found — analyzing project documentation to build an equivalent native Android APK.",
                        )
                    )
                } else {
                    verdict = CompatibilityVerdict.NOT_CONVERTIBLE
                    stack = ProjectStack.DOCS_OR_EMPTY
                    reasons.add(
                        BilingualText(
                            ar = "لا يمكن تحويل هذا المشروع إلى APK: المستودع فارغ أو لا يحتوي على كود أو شرح كافٍ لعمل الأداة.",
                            en = "Cannot be converted to APK: repository is empty or lacks sufficient code/documentation.",
                        )
                    )
                }
            }

            // 13. Other Non-Android Codebases -> Rebuild matching Android app from tool logic
            else -> {
                verdict = CompatibilityVerdict.AI_REBUILD_ANDROID
                stack = ProjectStack.UNSUPPORTED
                reasons.add(
                    BilingualText(
                        ar = "لا توجد ملفات أندرويد في صفحة المشروع — سيتم تحليل الكود لمعرفة كيف تعمل الأداة وبناء تطبيق أندرويد مماثل لإنتاج APK.",
                        en = "No Android files found in this project — analyzing source files to understand how the tool works and build a matching Android APK.",
                    )
                )
            }
        }

        if (releaseApks.isNotEmpty()) {
            reasons.add(
                BilingualText(
                    ar = "الميزة الإضافية: المطور نشر ${releaseApks.size} ملف/ملفات APK جاهزة للتنزيل المباشر في Releases.",
                    en = "Bonus: Author published ${releaseApks.size} ready-to-download .apk asset(s) in GitHub Releases.",
                )
            )
        }

        val workflowYaml = if (
            verdict != CompatibilityVerdict.NOT_CONVERTIBLE &&
            verdict != CompatibilityVerdict.AI_REBUILD_ANDROID
        ) {
            WorkflowGenerator.generate(
                repoName = repo.name,
                defaultBranch = branch,
                stack = stack,
                specs = androidSpecs,
                hasPackageJson = hasPackageJson,
                hasAndroidDir = hasAndroidDir,
                libraryModuleName = libraryModuleName,
                usesFlet = isFletPython,
            )
        } else {
            null
        }

        return InspectionResult(
            owner = repo.owner.login,
            repo = repo.name,
            fullName = repo.fullName,
            htmlUrl = repo.htmlUrl,
            description = repo.description.orEmpty(),
            avatarUrl = repo.owner.avatarUrl,
            defaultBranch = branch,
            stars = repo.stargazersCount,
            primaryLanguage = repo.language,
            verdict = verdict,
            stack = stack,
            reasons = reasons,
            adaptationSteps = adaptationSteps,
            detectedFiles = detectedFiles.distinct(),
            androidSpecs = androidSpecs,
            releaseApks = releaseApks,
            existingWorkflows = existingWorkflows,
            generatedWorkflowYaml = workflowYaml,
            sourceContextSnippet = files.sourceContextSnippet,
        )
    }

    private fun extractLibraryModuleName(settingsContent: String?, blobPaths: List<String>): String {
        if (!settingsContent.isNullOrBlank()) {
            val match = Regex("""include\s*\(?\s*["']:?([A-Za-z0-9_.-]+)["']""").find(settingsContent)
            val mod = match?.groupValues?.getOrNull(1)
            if (!mod.isNullOrBlank()) return mod
        }
        val gradleDir = blobPaths
            .firstOrNull { it.endsWith("/build.gradle") || it.endsWith("/build.gradle.kts") }
            ?.substringBefore("/")
        return gradleDir ?: "library"
    }

    private fun parseAndroidSpecs(
        appGradle: String,
        rootGradle: String,
        manifest: String,
        hasGradleWrapper: Boolean,
        treePaths: List<String>,
        buildSystem: String,
    ): DetectedAndroidSpecs {
        val combined = "$appGradle\n$rootGradle"

        val appIdMatch = Regex("""applicationId\s*[= ]\s*["']([^"']+)["']""").find(appGradle)
            ?: Regex("""namespace\s*[= ]\s*["']([^"']+)["']""").find(appGradle)
            ?: Regex("""package\s*=\s*["']([^"']+)["']""").find(manifest)

        val minSdkMatch = Regex("""minSdk(?:Version)?\s*[= (]\s*(\d+)""").find(appGradle)
        val targetSdkMatch = Regex("""targetSdk(?:Version)?\s*[= (]\s*(\d+)""").find(appGradle)
        val compileSdkMatch = Regex("""compileSdk(?:Version)?\s*[= (]\s*(\d+)""").find(appGradle)
        val javaVersionMatch = Regex("""JavaVersion\.VERSION_(\d+)""").find(combined)
            ?: Regex("""jvmTarget\s*[= ]\s*["'](\d+)["']""").find(combined)

        val usesKotlin = treePaths.any { it.endsWith(".kt") || it.endsWith(".kts") } ||
            combined.contains("kotlin")
        val usesCompose = combined.contains("compose")

        return DetectedAndroidSpecs(
            applicationId = appIdMatch?.groupValues?.getOrNull(1),
            minSdk = minSdkMatch?.groupValues?.getOrNull(1),
            targetSdk = targetSdkMatch?.groupValues?.getOrNull(1),
            compileSdk = compileSdkMatch?.groupValues?.getOrNull(1),
            buildSystem = buildSystem,
            hasGradleWrapper = hasGradleWrapper,
            usesKotlin = usesKotlin,
            usesCompose = usesCompose,
            javaVersion = javaVersionMatch?.groupValues?.getOrNull(1) ?: "17",
        )
    }
}
