package app.olauncher.data

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * A single app (or pinned shortcut) stored inside a home folder.
 * [user] keeps the UserHandle string form used everywhere else in Prefs,
 * so work-profile apps launch in the right profile.
 */
data class FolderApp(
    val label: String,
    val appPackage: String,
    val activityClassName: String?,
    val user: String,
    val isShortcut: Boolean = false,
    val shortcutId: String = "",
) {
    /** Stable identity used for checkbox selection state. */
    val key: String get() = folderAppKey(appPackage, user, shortcutId)
}

/** A 1-level folder shown in the bottom row of the home screen. */
data class HomeFolder(
    val id: String = UUID.randomUUID().toString(),
    var name: String,
    var apps: List<FolderApp> = emptyList(),
)

fun folderAppKey(appPackage: String, user: String, shortcutId: String): String =
    "$appPackage|$user|$shortcutId"

fun List<HomeFolder>.toJson(): String {
    val foldersArray = JSONArray()
    for (folder in this) {
        val appsArray = JSONArray()
        for (app in folder.apps) {
            appsArray.put(
                JSONObject()
                    .put("label", app.label)
                    .put("package", app.appPackage)
                    .put("activity", app.activityClassName ?: "")
                    .put("user", app.user)
                    .put("isShortcut", app.isShortcut)
                    .put("shortcutId", app.shortcutId)
            )
        }
        foldersArray.put(
            JSONObject()
                .put("id", folder.id)
                .put("name", folder.name)
                .put("apps", appsArray)
        )
    }
    return foldersArray.toString()
}

fun homeFoldersFromJson(json: String): MutableList<HomeFolder> {
    val folders = mutableListOf<HomeFolder>()
    if (json.isBlank()) return folders
    try {
        val foldersArray = JSONArray(json)
        for (i in 0 until foldersArray.length()) {
            val folderObject = foldersArray.getJSONObject(i)
            val apps = mutableListOf<FolderApp>()
            val appsArray = folderObject.optJSONArray("apps") ?: JSONArray()
            for (j in 0 until appsArray.length()) {
                val appObject = appsArray.getJSONObject(j)
                val appPackage = appObject.optString("package")
                if (appPackage.isBlank()) continue
                apps.add(
                    FolderApp(
                        label = appObject.optString("label"),
                        appPackage = appPackage,
                        activityClassName = appObject.optString("activity").ifBlank { null },
                        user = appObject.optString("user"),
                        isShortcut = appObject.optBoolean("isShortcut", false),
                        shortcutId = appObject.optString("shortcutId"),
                    )
                )
            }
            folders.add(
                HomeFolder(
                    id = folderObject.optString("id").ifBlank { UUID.randomUUID().toString() },
                    name = folderObject.optString("name").ifBlank { "Folder" },
                    apps = apps,
                )
            )
        }
    } catch (e: Exception) {
        e.printStackTrace()
    }
    return folders
}
