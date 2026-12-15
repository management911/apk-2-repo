package com.example

import com.example.data.remote.GitHubOwnerDto
import com.example.data.remote.GitHubReleaseAssetDto
import com.example.data.remote.GitHubReleaseDto
import com.example.data.remote.GitHubRepoDto
import com.example.data.remote.GitHubTreeNodeDto
import com.example.domain.CompatibilityVerdict
import com.example.domain.FetchedBuildFiles
import com.example.domain.ProjectAnalyzer
import com.example.domain.ProjectStack
import com.example.domain.RepoUrlParser
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProjectAnalyzerTest {

    private fun fakeRepo(name: String = "sample-app", owner: String = "octocat", language: String? = "Kotlin") = GitHubRepoDto(
        id = 1L,
        name = name,
        fullName = "$owner/$name",
        description = "Test repo",
        htmlUrl = "https://github.com/$owner/$name",
        defaultBranch = "main",
        stargazersCount = 42,
        language = language,
        owner = GitHubOwnerDto(login = owner),
    )

    @Test
    fun `parses valid and invalid github urls`() {
        val full = RepoUrlParser.parse("https://github.com/android/nowinandroid")
        assertNotNull(full)
        assertEquals("android", full?.owner)
        assertEquals("nowinandroid", full?.repo)

        val branch = RepoUrlParser.parse("https://github.com/user/my-app.git/tree/develop")
        assertEquals("my-app", branch?.repo)
        assertEquals("develop", branch?.branch)

        val shorthand = RepoUrlParser.parse("flutter/samples")
        assertEquals("flutter", shorthand?.owner)
        assertEquals("samples", shorthand?.repo)

        assertNull(RepoUrlParser.parse("https://gitlab.com/user/repo"))
        assertNull(RepoUrlParser.parse("not a url"))
    }

    @Test
    fun `detects native android app and extracts sdk specs`() {
        val tree = listOf(
            GitHubTreeNodeDto("build.gradle.kts", "blob"),
            GitHubTreeNodeDto("app/build.gradle.kts", "blob"),
            GitHubTreeNodeDto("app/src/main/AndroidManifest.xml", "blob"),
            GitHubTreeNodeDto("gradlew", "blob"),
            GitHubTreeNodeDto("app/src/main/java/MainActivity.kt", "blob"),
        )
        val files = FetchedBuildFiles(
            appGradleContent = """
                plugins { id("com.android.application") }
                android {
                    namespace = "com.demo.app"
                    compileSdk = 35
                    defaultConfig {
                        applicationId = "com.demo.app"
                        minSdk = 24
                        targetSdk = 35
                    }
                }
            """.trimIndent(),
            manifestContent = "<manifest><application /></manifest>",
        )
        val releases = listOf(
            GitHubReleaseDto(
                id = 10L,
                tagName = "v1.0.0",
                htmlUrl = "https://github.com/octocat/sample-app/releases/tag/v1.0.0",
                assets = listOf(
                    GitHubReleaseAssetDto(
                        id = 100L,
                        name = "app-release.apk",
                        size = 5_242_880L,
                        downloadCount = 12,
                        browserDownloadUrl = "https://github.com/octocat/sample-app/releases/download/v1.0.0/app-release.apk",
                    )
                ),
            )
        )

        val result = ProjectAnalyzer.analyze(fakeRepo(), "main", tree, files, releases)
        assertEquals(CompatibilityVerdict.CONVERTIBLE_NATIVE, result.verdict)
        assertEquals(ProjectStack.NATIVE_ANDROID, result.stack)
        assertTrue(result.canConvert)
        assertEquals("com.demo.app", result.androidSpecs?.applicationId)
        assertEquals("24", result.androidSpecs?.minSdk)
        assertEquals("35", result.androidSpecs?.targetSdk)
        assertEquals(1, result.releaseApks.size)
        assertNotNull(result.generatedWorkflowYaml)
    }

    @Test
    fun `detects flutter project with android target`() {
        val tree = listOf(
            GitHubTreeNodeDto("pubspec.yaml", "blob"),
            GitHubTreeNodeDto("lib/main.dart", "blob"),
            GitHubTreeNodeDto("android/app/build.gradle", "blob"),
            GitHubTreeNodeDto("android/gradlew", "blob"),
        )
        val result = ProjectAnalyzer.analyze(fakeRepo("flutter-demo"), "main", tree, FetchedBuildFiles(), emptyList())
        assertEquals(CompatibilityVerdict.CONVERTIBLE_CROSS_PLATFORM, result.verdict)
        assertEquals(ProjectStack.FLUTTER, result.stack)
        assertTrue(result.canConvert)
    }

    @Test
    fun `detects flutter missing android as convertible with minor mods`() {
        val tree = listOf(
            GitHubTreeNodeDto("pubspec.yaml", "blob"),
            GitHubTreeNodeDto("lib/main.dart", "blob"),
        )
        val result = ProjectAnalyzer.analyze(fakeRepo("flutter-web"), "main", tree, FetchedBuildFiles(), emptyList())
        assertEquals(CompatibilityVerdict.CONVERTIBLE_WITH_MODS, result.verdict)
        assertEquals(ProjectStack.FLUTTER, result.stack)
        assertTrue(result.canConvert)
        assertTrue(result.adaptationSteps.isNotEmpty())
        assertTrue(result.generatedWorkflowYaml!!.contains("flutter create --platforms=android"))
    }

    @Test
    fun `detects android library only as convertible with minor mods`() {
        val tree = listOf(
            GitHubTreeNodeDto("build.gradle.kts", "blob"),
            GitHubTreeNodeDto("library/build.gradle.kts", "blob"),
        )
        val files = FetchedBuildFiles(
            rootGradleContent = """plugins { id("com.android.library") }""",
        )
        val result = ProjectAnalyzer.analyze(fakeRepo("ui-lib"), "main", tree, files, emptyList())
        assertEquals(CompatibilityVerdict.CONVERTIBLE_WITH_MODS, result.verdict)
        assertEquals(ProjectStack.ANDROID_LIBRARY_ONLY, result.stack)
        assertTrue(result.canConvert)
        assertTrue(result.adaptationSteps.isNotEmpty())
    }

    @Test
    fun `detects python flet or kivy mobile app as convertible with real workflow`() {
        val tree = listOf(
            GitHubTreeNodeDto("requirements.txt", "blob"),
            GitHubTreeNodeDto("main.py", "blob"),
        )
        val files = FetchedBuildFiles(requirementsContent = "flet==0.24.0")
        val result = ProjectAnalyzer.analyze(fakeRepo("flet-mobile", language = "Python"), "main", tree, files, emptyList())
        assertEquals(CompatibilityVerdict.CONVERTIBLE_WITH_MODS, result.verdict)
        assertEquals(ProjectStack.PYTHON_MOBILE, result.stack)
        assertTrue(result.canConvert)
        assertNotNull(result.generatedWorkflowYaml)
        assertTrue(result.generatedWorkflowYaml!!.contains("flet build apk"))
    }

    @Test
    fun `routes ios swift repo to ai native android rebuild`() {
        val tree = listOf(
            GitHubTreeNodeDto("Package.swift", "blob"),
            GitHubTreeNodeDto("Sources/App.swift", "blob"),
            GitHubTreeNodeDto("MyApp.xcodeproj/project.pbxproj", "blob"),
        )
        val result = ProjectAnalyzer.analyze(
            fakeRepo("ios-app", language = "Swift"),
            "main",
            tree,
            FetchedBuildFiles(sourceContextSnippet = "Sources/App.swift"),
            emptyList(),
        )
        assertEquals(CompatibilityVerdict.AI_REBUILD_ANDROID, result.verdict)
        assertEquals(ProjectStack.IOS_ONLY, result.stack)
        assertTrue(result.canConvert)
        assertNotNull(result.sourceContextSnippet)
    }

    @Test
    fun `routes python backend cli repo to ai native android rebuild`() {
        val tree = listOf(
            GitHubTreeNodeDto("requirements.txt", "blob"),
            GitHubTreeNodeDto("app.py", "blob"),
        )
        val files = FetchedBuildFiles(requirementsContent = "flask==3.0.0")
        val result = ProjectAnalyzer.analyze(fakeRepo("flask-api", language = "Python"), "main", tree, files, emptyList())
        assertEquals(CompatibilityVerdict.AI_REBUILD_ANDROID, result.verdict)
        assertEquals(ProjectStack.BACKEND_OR_CLI, result.stack)
        assertTrue(result.canConvert)
    }

    @Test
    fun `routes docs repo with detailed readme to ai native android rebuild`() {
        val tree = listOf(
            GitHubTreeNodeDto("README.md", "blob"),
        )
        val files = FetchedBuildFiles(
            readmeContent = "A fast password strength checker and generator utility that scores entropy and hashes keys safely.",
        )
        val result = ProjectAnalyzer.analyze(fakeRepo("pass-check", language = null), "main", tree, files, emptyList())
        assertEquals(CompatibilityVerdict.AI_REBUILD_ANDROID, result.verdict)
        assertTrue(result.canConvert)
    }

    @Test
    fun `generates compilable gradle android workflow for ai rebuilt tool`() {
        val yaml = com.example.domain.WorkflowGenerator.generateAiRebuiltWorkflow(
            repoName = "hash-tool",
            appTitle = "Hash Tool",
            mainActivityKt = "package com.repo2apk.generated\nclass MainActivity : androidx.appcompat.app.AppCompatActivity() {}",
            usesInternet = true,
        )
        assertTrue(yaml.contains("gradle assembleDebug --no-daemon"))
        assertTrue(yaml.contains("android.permission.INTERNET"))
        assertTrue(yaml.contains("com.repo2apk.generated"))
        assertTrue(yaml.contains("class MainActivity"))

        val projectFiles = com.example.domain.WorkflowGenerator.generateAiAndroidProjectFiles(
            repoName = "hash-tool",
            appTitle = "Hash\$Tool\nApp",
            mainActivityKt = "package com.repo2apk.generated\nclass MainActivity : androidx.appcompat.app.AppCompatActivity() {}",
            usesInternet = false,
        )
        assertTrue(projectFiles.containsKey("settings.gradle"))
        assertTrue(projectFiles.containsKey("app/build.gradle"))
        assertTrue(projectFiles.containsKey("app/src/main/AndroidManifest.xml"))
        assertTrue(projectFiles.containsKey("app/src/main/java/com/repo2apk/generated/MainActivity.kt"))
        assertFalse(projectFiles.getValue("app/src/main/AndroidManifest.xml").contains("\$Tool"))
    }

    @Test
    fun `includes inspected code files in detectedFiles`() {
        val tree = listOf(
            GitHubTreeNodeDto("package.json", "blob"),
            GitHubTreeNodeDto("src/server.js", "blob"),
        )
        val files = FetchedBuildFiles(
            packageJsonContent = """{"name": "demo"}""",
            inspectedCodeFiles = listOf("src/server.js"),
        )
        val result = ProjectAnalyzer.analyze(fakeRepo("node-tool", language = "JavaScript"), "main", tree, files, emptyList())
        assertTrue(result.detectedFiles.contains("package.json"))
        assertTrue(result.detectedFiles.contains("src/server.js"))
    }

    @Test
    fun `rejects truly empty repo without readme`() {
        val tree = listOf(
            GitHubTreeNodeDto("README.md", "blob"),
            GitHubTreeNodeDto("LICENSE", "blob"),
        )
        val result = ProjectAnalyzer.analyze(fakeRepo("docs-only", language = null), "main", tree, FetchedBuildFiles(), emptyList())
        assertEquals(CompatibilityVerdict.NOT_CONVERTIBLE, result.verdict)
        assertEquals(ProjectStack.DOCS_OR_EMPTY, result.stack)
        assertFalse(result.canConvert)
        assertNull(result.generatedWorkflowYaml)
    }
}
