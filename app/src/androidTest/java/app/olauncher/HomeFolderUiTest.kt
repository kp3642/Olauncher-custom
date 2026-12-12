package app.olauncher

import android.content.Context
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.navigation.findNavController
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.Espresso.pressBack
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.longClick
import androidx.test.espresso.action.ViewActions.typeText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.contrib.RecyclerViewActions
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.withContentDescription
import androidx.test.espresso.matcher.ViewMatchers.withHint
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import app.olauncher.data.Constants
import app.olauncher.data.FolderApp
import app.olauncher.data.HomeFolder
import app.olauncher.data.Prefs
import org.hamcrest.Matcher
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * UI tests for home folders, call/message icons and icon settings.
 * State is seeded through Prefs before launch so tests don't depend on
 * long setup flows or specific installed apps.
 */
@RunWith(AndroidJUnit4::class)
class HomeFolderUiTest {

    private val context: Context get() = ApplicationProvider.getApplicationContext()
    private var scenario: ActivityScenario<MainActivity>? = null

    @Before
    fun setUp() {
        clearPrefs()
        // Skip first-run flow (it pops the system launcher selector)
        prefs().firstOpen = false
        prefs().firstOpenTime = System.currentTimeMillis()
    }

    @After
    fun tearDown() {
        scenario?.close()
        scenario = null
        clearPrefs()
    }

    // ---------- helpers ----------

    private fun clearPrefs() {
        context.getSharedPreferences("app.olauncher", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    private fun prefs() = Prefs(context)

    private fun seedFolders(vararg names: String) {
        val folders = names.mapIndexed { index, name ->
            HomeFolder(
                id = "test-folder-$index",
                name = name,
                apps = listOf(
                    FolderApp(
                        label = "Settings",
                        appPackage = "com.android.settings",
                        activityClassName = null,
                        user = "UserHandle{0}",
                    )
                ),
            )
        }
        prefs().saveHomeFolders(folders)
    }

    private fun launch(): ActivityScenario<MainActivity> {
        val launched = ActivityScenario.launch(MainActivity::class.java)
        scenario = launched
        waitForView(withId(R.id.callButton))
        return launched
    }

    /** Polls until a view matching [matcher] is displayed, or fails after [timeoutMs]. */
    private fun waitForView(matcher: Matcher<View>, timeoutMs: Long = 10_000) {
        val deadline = SystemClock.uptimeMillis() + timeoutMs
        var lastError: Throwable? = null
        while (SystemClock.uptimeMillis() < deadline) {
            try {
                onView(matcher).check(matches(isDisplayed()))
                return
            } catch (e: Throwable) {
                lastError = e
                Thread.sleep(200)
            }
        }
        throw AssertionError("View not displayed within ${timeoutMs}ms: $matcher", lastError)
    }

    private fun viewCenter(matcher: Matcher<View>): Pair<Float, Float> {
        var center = 0f to 0f
        onView(matcher).check { view, _ ->
            val location = IntArray(2)
            view.getLocationOnScreen(location)
            center = (location[0] + view.width / 2f) to (location[1] + view.height / 2f)
        }
        return center
    }

    /**
     * Long-presses at ([startX], [startY]) then drags horizontally by [dx]
     * pixels in steps, using raw pointer events from the test thread so the
     * app's long-press timer can fire while the finger is held down.
     */
    private fun longPressDrag(startX: Float, startY: Float, dx: Float) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val downTime = SystemClock.uptimeMillis()
        fun send(action: Int, x: Float, y: Float) {
            val event = MotionEvent.obtain(
                downTime, SystemClock.uptimeMillis(), action, x, y, 0
            )
            instrumentation.sendPointerSync(event)
            event.recycle()
        }
        send(MotionEvent.ACTION_DOWN, startX, startY)
        Thread.sleep(700) // past the long-press timeout
        val steps = 12
        for (step in 1..steps) {
            send(MotionEvent.ACTION_MOVE, startX + dx * step / steps, startY)
            Thread.sleep(40)
        }
        Thread.sleep(200)
        send(MotionEvent.ACTION_UP, startX + dx, startY)
        instrumentation.waitForIdleSync()
    }

    private fun folderOrder(): List<String> = prefs().getHomeFolders().map { it.name }

    // ---------- home screen basics ----------

    @Test
    fun homeShowsPhoneAndMessageIcons_folderRowHiddenWithoutFolders() {
        launch()

        onView(withId(R.id.callButton)).check(matches(isDisplayed()))
        onView(withId(R.id.messageButton)).check(matches(isDisplayed()))
        onView(withId(R.id.folderScroll)).check(matches(
            androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility(
                androidx.test.espresso.matcher.ViewMatchers.Visibility.GONE
            )
        ))
    }

    @Test
    fun seededFoldersAppearInBottomRow() {
        seedFolders("Alpha", "Beta")
        launch()

        waitForView(withContentDescription("Alpha"))
        waitForView(withContentDescription("Beta"))
        onView(withId(R.id.folderScroll)).check(matches(isDisplayed()))
    }

    // ---------- folder overlay ----------

    @Test
    fun tapFolderShowsApps_tapOutsideDismisses() {
        seedFolders("Alpha")
        launch()

        onView(withContentDescription("Alpha")).perform(click())
        waitForView(withId(R.id.folderOverlay))
        // Folder title is upper-cased in the overlay; seeded app is listed
        waitForView(withText("Settings"))

        // Tap the scrim well above the card
        val (overlayX, _) = viewCenter(withId(R.id.folderOverlay))
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val downTime = SystemClock.uptimeMillis()
        for (action in listOf(MotionEvent.ACTION_DOWN, MotionEvent.ACTION_UP)) {
            val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, overlayX, 60f, 0)
            instrumentation.sendPointerSync(event)
            event.recycle()
        }
        instrumentation.waitForIdleSync()
        Thread.sleep(300)

        onView(withId(R.id.folderOverlay)).check(matches(
            androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility(
                androidx.test.espresso.matcher.ViewMatchers.Visibility.GONE
            )
        ))
    }

    @Test
    fun backPressDismissesFolderOverlay() {
        seedFolders("Alpha")
        launch()

        onView(withContentDescription("Alpha")).perform(click())
        waitForView(withId(R.id.folderOverlay))

        pressBack()
        Thread.sleep(300)

        onView(withId(R.id.folderOverlay)).check(matches(
            androidx.test.espresso.matcher.ViewMatchers.withEffectiveVisibility(
                androidx.test.espresso.matcher.ViewMatchers.Visibility.GONE
            )
        ))
    }

    @Test
    fun longPressFolderShowsRenameEditDeleteMenu() {
        seedFolders("Alpha")
        launch()

        onView(withContentDescription("Alpha")).perform(longClick())

        waitForView(withText(R.string.rename))
        onView(withText(R.string.edit_apps)).check(matches(isDisplayed()))
        onView(withText(R.string.delete_folder)).check(matches(isDisplayed()))
    }

    // ---------- drag reorder ----------

    @Test
    fun dragFolderReordersAndPersists() {
        seedFolders("Alpha", "Beta", "Gamma")
        val launched = launch()
        waitForView(withContentDescription("Alpha"))

        val (alphaX, alphaY) = viewCenter(withContentDescription("Alpha"))
        val (gammaX, _) = viewCenter(withContentDescription("Gamma"))
        // Drag Alpha past Gamma
        longPressDrag(alphaX, alphaY, dx = (gammaX - alphaX) + 80f)
        Thread.sleep(500)

        assertEquals(listOf("Beta", "Gamma", "Alpha"), folderOrder())

        // Order survives activity recreation
        launched.recreate()
        waitForView(withContentDescription("Alpha"))
        assertEquals(listOf("Beta", "Gamma", "Alpha"), folderOrder())
    }

    // Regression: dragging a single folder left crashed the launcher.
    @Test
    fun singleFolderDragLeftDoesNotCrash() {
        seedFolders("Only")
        launch()
        waitForView(withContentDescription("Only"))

        val (x, y) = viewCenter(withContentDescription("Only"))
        longPressDrag(x, y, dx = -300f)
        Thread.sleep(500)

        // Still alive, folder unchanged, home still usable
        assertEquals(listOf("Only"), folderOrder())
        onView(withId(R.id.callButton)).check(matches(isDisplayed()))
        onView(withContentDescription("Only")).check(matches(isDisplayed()))
    }

    @Test
    fun singleFolderDragRightDoesNotCrash() {
        seedFolders("Only")
        launch()
        waitForView(withContentDescription("Only"))

        val (x, y) = viewCenter(withContentDescription("Only"))
        longPressDrag(x, y, dx = 300f)
        Thread.sleep(500)

        assertEquals(listOf("Only"), folderOrder())
        onView(withContentDescription("Only")).check(matches(isDisplayed()))
    }

    // ---------- create folder flow ----------

    @Test
    fun createFolderViaCheckboxSelection() {
        val slotNameBefore = prefs().appName1
        launch()

        // Long-press first home slot -> app list with Folder option
        onView(withId(R.id.homeApp1)).perform(longClick())
        waitForView(withId(R.id.tvFolderOption))
        onView(withId(R.id.tvFolderOption)).perform(click())

        // Check the first two apps in the list
        waitForView(withId(R.id.recyclerView))
        Thread.sleep(1000) // app list loads asynchronously
        onView(withId(R.id.recyclerView)).perform(
            RecyclerViewActions.actionOnItemAtPosition<androidx.recyclerview.widget.RecyclerView.ViewHolder>(
                0, click()
            )
        )
        onView(withId(R.id.recyclerView)).perform(
            RecyclerViewActions.actionOnItemAtPosition<androidx.recyclerview.widget.RecyclerView.ViewHolder>(
                1, click()
            )
        )
        onView(withId(R.id.tvFolderDone)).perform(click())

        // Name dialog
        waitForView(withHint(R.string.folder_name))
        onView(withHint(R.string.folder_name))
            .perform(typeText("TestFolder"), closeSoftKeyboard())
        onView(withText(R.string.done)).perform(click())

        // Back home: folder appears in bottom row with both apps inside
        waitForView(withContentDescription("TestFolder"))
        val folders = prefs().getHomeFolders()
        assertEquals(1, folders.size)
        assertEquals("TestFolder", folders[0].name)
        assertEquals(2, folders[0].apps.size)

        // The long-pressed home slot was not consumed by folder creation
        assertEquals(slotNameBefore, prefs().appName1)
    }

    // ---------- icon settings ----------

    @Test
    fun iconSizeAndColorSettingsApply() {
        seedFolders("Alpha")
        val launched = launch()
        waitForView(withContentDescription("Alpha"))

        val smallWidth = viewWidth(withId(R.id.callButton))

        // Go to Settings
        launched.onActivity { activity ->
            activity.findNavController(R.id.nav_host_fragment)
                .navigate(R.id.action_mainFragment_to_settingsFragment)
        }
        waitForView(withId(R.id.iconSize))

        // Icon size -> Large
        onView(withId(R.id.iconSize)).perform(click())
        waitForView(withText(R.string.large))
        onView(withText(R.string.large)).perform(click())
        assertEquals(Constants.IconSize.LARGE, prefs().iconSize)

        // Icon color -> Black
        onView(withId(R.id.iconColor)).perform(click())
        waitForView(withText(R.string.black))
        onView(withText(R.string.black)).perform(click())
        assertEquals(Constants.IconColor.BLACK, prefs().iconColor)

        // Back home: call button grew
        pressBack()
        waitForView(withId(R.id.callButton))
        Thread.sleep(500)
        val largeWidth = viewWidth(withId(R.id.callButton))
        assertTrue(
            "Call button should grow from Small ($smallWidth) to Large ($largeWidth)",
            largeWidth > smallWidth
        )
    }

    private fun viewWidth(matcher: Matcher<View>): Int {
        var width = 0
        onView(matcher).check { view, _ -> width = view.width }
        return width
    }
}
