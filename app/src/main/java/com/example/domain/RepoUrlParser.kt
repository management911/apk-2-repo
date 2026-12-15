package com.example.domain

data class ParsedGitHubRepo(
    val owner: String,
    val repo: String,
    val branch: String? = null,
) {
    val fullName: String get() = "$owner/$repo"
    val canonicalUrl: String get() = "https://github.com/$owner/$repo"
}

object RepoUrlParser {

    private val fullUrlRegex = Regex(
        """^(?:https?://)?(?:www\.)?github\.com/([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\.git)?(?:/tree/([^/?#]+))?(?:[/?#].*)?$"""
    )
    private val sshRegex = Regex(
        """^git@github\.com:([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\.git)?$"""
    )
    private val shorthandRegex = Regex(
        """^([A-Za-z0-9_.-]+)/([A-Za-z0-9_.-]+?)(?:\.git)?$"""
    )

    fun parse(rawInput: String): ParsedGitHubRepo? {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return null

        val match = fullUrlRegex.matchEntire(trimmed)
            ?: sshRegex.matchEntire(trimmed)
            ?: shorthandRegex.matchEntire(trimmed)
            ?: return null

        val owner = match.groupValues[1]
        val repo = match.groupValues[2].removeSuffix(".git")
        val branch = match.groupValues.getOrNull(3)?.takeIf { it.isNotBlank() }

        if (owner.isBlank() || repo.isBlank()) return null
        // Reject reserved GitHub non-repo paths
        val reservedOwners = setOf("features", "marketplace", "explore", "topics", "orgs", "settings", "login", "signup")
        if (owner.lowercase() in reservedOwners) return null

        return ParsedGitHubRepo(owner = owner, repo = repo, branch = branch)
    }
}
