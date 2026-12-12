package app.olauncher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FolderStorageTest {

    @Test
    fun `json round trip preserves folders and apps`() {
        val folders = listOf(
            HomeFolder(
                id = "folder-1",
                name = "Social",
                apps = listOf(
                    FolderApp(
                        label = "Messages",
                        appPackage = "com.google.android.apps.messaging",
                        activityClassName = "com.google.android.apps.messaging.ui.ConversationListActivity",
                        user = "UserHandle{0}",
                    ),
                    FolderApp(
                        label = "Work Mail",
                        appPackage = "com.example.mail",
                        activityClassName = null,
                        user = "UserHandle{10}",
                    ),
                    FolderApp(
                        label = "Pinned Site",
                        appPackage = "com.android.chrome",
                        activityClassName = null,
                        user = "UserHandle{0}",
                        isShortcut = true,
                        shortcutId = "shortcut-42",
                    ),
                ),
            ),
            HomeFolder(id = "folder-2", name = "Empty", apps = emptyList()),
        )

        val restored = homeFoldersFromJson(folders.toJson())

        assertEquals(folders, restored)
    }

    @Test
    fun `empty list round trips`() {
        assertEquals(emptyList<HomeFolder>(), homeFoldersFromJson(emptyList<HomeFolder>().toJson()))
    }

    @Test
    fun `blank json gives empty list`() {
        assertTrue(homeFoldersFromJson("").isEmpty())
        assertTrue(homeFoldersFromJson("   ").isEmpty())
    }

    @Test
    fun `malformed json does not crash and gives empty list`() {
        assertTrue(homeFoldersFromJson("not json").isEmpty())
        assertTrue(homeFoldersFromJson("{broken").isEmpty())
        assertTrue(homeFoldersFromJson("[{\"name\":").isEmpty())
    }

    @Test
    fun `apps without a package are skipped, folder survives`() {
        val json = """[{"id":"f1","name":"Mixed","apps":[
            {"label":"Ghost","package":"","activity":"","user":"UserHandle{0}"},
            {"label":"Real","package":"com.example.real","activity":"","user":"UserHandle{0}"}
        ]}]"""

        val folders = homeFoldersFromJson(json)

        assertEquals(1, folders.size)
        assertEquals(listOf("com.example.real"), folders[0].apps.map { it.appPackage })
    }

    @Test
    fun `missing id and name get defaults`() {
        val folders = homeFoldersFromJson("""[{"apps":[]}]""")

        assertEquals(1, folders.size)
        assertTrue(folders[0].id.isNotBlank())
        assertEquals("Folder", folders[0].name)
    }

    @Test
    fun `blank activity becomes null`() {
        val folders = homeFoldersFromJson(
            """[{"id":"f1","name":"A","apps":[
                {"label":"App","package":"com.example.app","activity":"","user":"UserHandle{0}"}
            ]}]"""
        )

        assertEquals(null, folders[0].apps[0].activityClassName)
    }

    @Test
    fun `folder app key distinguishes package user and shortcut`() {
        val personal = FolderApp("Mail", "com.example.mail", null, "UserHandle{0}")
        val work = FolderApp("Mail", "com.example.mail", null, "UserHandle{10}")
        val shortcut = FolderApp(
            "Mail", "com.example.mail", null, "UserHandle{0}",
            isShortcut = true, shortcutId = "s1",
        )

        assertEquals(3, setOf(personal.key, work.key, shortcut.key).size)
    }
}
