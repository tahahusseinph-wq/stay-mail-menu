package com.meel.pos.data

import android.util.Base64
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Reads and writes the menu repository through the GitHub API.
 * Several files are saved in one commit, so GitHub Pages publishes them together.
 */
class GitHubRepo(
    private val owner: String,
    private val repo: String,
    private val branch: String,
    private val token: String,
) {
    private val api = "https://api.github.com/repos/$owner/$repo"
    private val jsonType = "application/json; charset=utf-8".toMediaType()
    private val http = OkHttpClient.Builder()
        .connectTimeout(20, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .build()

    val isConfigured: Boolean
        get() = owner.isNotBlank() && repo.isNotBlank() && token.isNotBlank()

    private fun call(method: String, path: String, body: JSONObject? = null): JSONObject {
        val reqBody = when {
            body != null -> body.toString().toRequestBody(jsonType)
            method == "GET" -> null
            else -> "".toRequestBody(jsonType)
        }
        val req = Request.Builder()
            .url(api + path)
            .header("Accept", "application/vnd.github+json")
            .header("X-GitHub-Api-Version", "2022-11-28")
            .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
            .method(method, reqBody)
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IOException("GitHub ${res.code}: ${text.take(200)}")
            return if (text.isBlank()) JSONObject() else JSONObject(text)
        }
    }

    /** Reads a file from the branch, bypassing caches. */
    fun fetchText(path: String): String {
        val req = Request.Builder()
            .url("https://raw.githubusercontent.com/$owner/$repo/$branch/$path?t=${System.currentTimeMillis()}")
            .header("Cache-Control", "no-cache")
            .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
            .build()
        http.newCall(req).execute().use { res ->
            val text = res.body?.string().orEmpty()
            if (!res.isSuccessful) throw IOException("تعذّر تحميل $path (${res.code})")
            return text
        }
    }

    /** Downloads a binary file from the branch (product photos). */
    fun fetchBytes(path: String): ByteArray {
        val req = Request.Builder()
            .url("https://raw.githubusercontent.com/$owner/$repo/$branch/$path")
            .apply { if (token.isNotBlank()) header("Authorization", "Bearer $token") }
            .build()
        http.newCall(req).execute().use { res ->
            if (!res.isSuccessful) throw IOException("تعذّر تحميل الصورة (${res.code})")
            return res.body?.bytes() ?: ByteArray(0)
        }
    }

    fun loadMenu(): MenuFile = MenuFile.parse(fetchText("data-pub.js"))

    /** Saves and deletes files in one commit. Keys are paths in the repo, values are file bytes. */
    fun commit(message: String, files: Map<String, ByteArray>, deletes: List<String> = emptyList()): String {
        val parent = call("GET", "/git/ref/heads/$branch")
            .getJSONObject("object").getString("sha")
        val baseTree = call("GET", "/git/commits/$parent")
            .getJSONObject("tree").getString("sha")

        val tree = JSONArray()
        for ((path, bytes) in files) {
            val blob = call(
                "POST", "/git/blobs",
                JSONObject()
                    .put("content", Base64.encodeToString(bytes, Base64.NO_WRAP))
                    .put("encoding", "base64"),
            )
            tree.put(
                JSONObject()
                    .put("path", path)
                    .put("mode", "100644")
                    .put("type", "blob")
                    .put("sha", blob.getString("sha")),
            )
        }
        // A null sha in a tree entry removes that file from the repository
        for (path in deletes) {
            tree.put(
                JSONObject()
                    .put("path", path)
                    .put("mode", "100644")
                    .put("type", "blob")
                    .put("sha", JSONObject.NULL),
            )
        }
        val newTree = call(
            "POST", "/git/trees",
            JSONObject().put("base_tree", baseTree).put("tree", tree),
        )
        val commit = call(
            "POST", "/git/commits",
            JSONObject()
                .put("message", message)
                .put("tree", newTree.getString("sha"))
                .put("parents", JSONArray().put(parent)),
        )
        call(
            "PATCH", "/git/refs/heads/$branch",
            JSONObject().put("sha", commit.getString("sha")).put("force", false),
        )
        return commit.getString("sha")
    }
}
