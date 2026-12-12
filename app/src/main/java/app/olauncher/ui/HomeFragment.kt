package app.olauncher.ui

import android.app.admin.DevicePolicyManager
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.text.InputType
import android.text.TextUtils
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.view.WindowInsets
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.widget.AppCompatEditText
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.view.setPadding
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.fragment.findNavController
import app.olauncher.MainViewModel
import app.olauncher.R
import app.olauncher.data.AppModel
import app.olauncher.data.Constants
import app.olauncher.data.FolderApp
import app.olauncher.data.HomeFolder
import app.olauncher.data.folderDragTargetIndex
import app.olauncher.data.iconColorArgbFor
import app.olauncher.data.iconSizeDpFor
import app.olauncher.data.moveItem
import app.olauncher.data.shouldStartFolderDrag
import app.olauncher.data.Prefs
import app.olauncher.databinding.FragmentHomeBinding
import app.olauncher.helper.appUsagePermissionGranted
import app.olauncher.helper.createDialog
import app.olauncher.helper.dpToPx
import app.olauncher.helper.expandNotificationDrawer
import app.olauncher.helper.getChangedAppTheme
import app.olauncher.helper.getUserHandleFromString
import app.olauncher.helper.isPackageInstalled
import app.olauncher.helper.openAlarmApp
import app.olauncher.helper.openCalendar
import app.olauncher.helper.openCameraApp
import app.olauncher.helper.openDialerApp
import app.olauncher.helper.openMessagesApp
import app.olauncher.helper.setPlainWallpaperByTheme
import app.olauncher.helper.showPopupMenu
import app.olauncher.helper.showToast
import app.olauncher.listener.OnSwipeTouchListener
import app.olauncher.listener.ViewSwipeTouchListener
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

class HomeFragment : BaseFragment(), View.OnClickListener, View.OnLongClickListener {

    private lateinit var prefs: Prefs
    private lateinit var viewModel: MainViewModel
    private lateinit var deviceManager: DevicePolicyManager

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    // Enabled only while the folder overlay is showing, so back dismisses it
    private val folderBackCallback = object : OnBackPressedCallback(false) {
        override fun handleOnBackPressed() {
            hideFolderOverlay()
        }
    }

    // Folder drag-to-reorder state (long-press a folder, then drag sideways)
    private var folderDragView: View? = null
    private var folderDragFolder: HomeFolder? = null
    private var folderDragStartRawX = 0f
    private var folderDragStartRawY = 0f
    private var folderDragScrollAdjust = 0f
    private var folderLongPressActive = false
    private var folderDragging = false
    private var folderDragMoved = false
    private var folderDragTargetIndex = -1
    private var folderLongPressRunnable: Runnable? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHomeBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = Prefs(requireContext())
        viewModel = activity?.run {
            ViewModelProvider(this)[MainViewModel::class.java]
        } ?: throw Exception("Invalid Activity")

        deviceManager = context?.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

        initObservers()
        setHomeAlignment(prefs.homeAlignment)
        initSwipeTouchListener()
        initClickListeners()
        requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, folderBackCallback)
    }

    override fun onPause() {
        cancelFolderDrag()
        hideFolderOverlay()
        super.onPause()
    }

    override fun onResume() {
        super.onResume()
        populateHomeScreen(false)
        viewModel.isOlauncherDefault()
        if (prefs.showStatusBar) showStatusBar()
        else hideStatusBar()
    }

    override fun onClick(view: View) {
        when (view.id) {
            R.id.lock -> {}
            // Home button for recents feature disabled
            // R.id.recents -> {}
            R.id.clock -> openClockApp()
            R.id.date -> openCalendarApp()
            R.id.tvScreenTime -> openScreenTimeDigitalWellbeing()

            else -> {
                try { // Launch app
                    val appLocation = view.tag.toString().toInt()
                    homeAppClicked(appLocation)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
    }

    private fun openClockApp() {
        if (prefs.clockAppPackage.isBlank())
            openAlarmApp(requireContext())
        else
            launchApp(
                "Clock",
                prefs.clockAppPackage,
                prefs.clockAppClassName,
                prefs.clockAppUser
            )
    }

    private fun openCalendarApp() {
        if (prefs.calendarAppPackage.isBlank())
            openCalendar(requireContext())
        else
            launchApp(
                "Calendar",
                prefs.calendarAppPackage,
                prefs.calendarAppClassName,
                prefs.calendarAppUser
            )
    }

    override fun onLongClick(view: View): Boolean {
        when (view.id) {
            R.id.homeApp1 -> showAppList(Constants.FLAG_SET_HOME_APP_1, prefs.appName1.isNotEmpty(), true)
            R.id.homeApp2 -> showAppList(Constants.FLAG_SET_HOME_APP_2, prefs.appName2.isNotEmpty(), true)
            R.id.homeApp3 -> showAppList(Constants.FLAG_SET_HOME_APP_3, prefs.appName3.isNotEmpty(), true)
            R.id.homeApp4 -> showAppList(Constants.FLAG_SET_HOME_APP_4, prefs.appName4.isNotEmpty(), true)
            R.id.homeApp5 -> showAppList(Constants.FLAG_SET_HOME_APP_5, prefs.appName5.isNotEmpty(), true)
            R.id.homeApp6 -> showAppList(Constants.FLAG_SET_HOME_APP_6, prefs.appName6.isNotEmpty(), true)
            R.id.homeApp7 -> showAppList(Constants.FLAG_SET_HOME_APP_7, prefs.appName7.isNotEmpty(), true)
            R.id.homeApp8 -> showAppList(Constants.FLAG_SET_HOME_APP_8, prefs.appName8.isNotEmpty(), true)
            R.id.clock -> {
                showAppList(Constants.FLAG_SET_CLOCK_APP)
                prefs.clockAppPackage = ""
                prefs.clockAppClassName = ""
                prefs.clockAppUser = ""
            }

            R.id.date -> {
                showAppList(Constants.FLAG_SET_CALENDAR_APP)
                prefs.calendarAppPackage = ""
                prefs.calendarAppClassName = ""
                prefs.calendarAppUser = ""
            }

            R.id.tvScreenTime -> {
                showAppList(Constants.FLAG_SET_SCREEN_TIME_APP)
                prefs.screenTimeAppPackage = ""
                prefs.screenTimeAppClassName = ""
                prefs.screenTimeAppUser = ""
            }

        }
        return true
    }

    private fun initObservers() {
        binding.firstRunTips.visibility =
            if (prefs.firstSettingsOpen) View.VISIBLE else View.GONE

        viewModel.refreshHome.observe(viewLifecycleOwner) {
            populateHomeScreen(it)
        }
        viewModel.isOlauncherDefault.observe(viewLifecycleOwner, Observer {
            if (it != true) {
                if (prefs.dailyWallpaper && prefs.appTheme == AppCompatDelegate.MODE_NIGHT_YES) {
                    prefs.dailyWallpaper = false
                    viewModel.cancelWallpaperWorker()
                }
                prefs.homeBottomAlignment = false
                setHomeAlignment()
            }
        })
        viewModel.homeAppAlignment.observe(viewLifecycleOwner) {
            setHomeAlignment(it)
        }
        viewModel.toggleDateTime.observe(viewLifecycleOwner) {
            populateDateTime()
        }
        viewModel.screenTimeValue.observe(viewLifecycleOwner) {
            it?.let { binding.tvScreenTime.text = it }
        }
        // Home button for recents feature disabled
        // viewModel.showRecentApps.observe(viewLifecycleOwner) {
        //     binding.recents.performClick()
        // }
    }

    private fun initSwipeTouchListener() {
        val context = requireContext()
        binding.mainLayout.setOnTouchListener(getSwipeGestureListener(context))
        binding.homeApp1.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp1))
        binding.homeApp2.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp2))
        binding.homeApp3.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp3))
        binding.homeApp4.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp4))
        binding.homeApp5.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp5))
        binding.homeApp6.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp6))
        binding.homeApp7.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp7))
        binding.homeApp8.setOnTouchListener(getViewSwipeTouchListener(context, binding.homeApp8))
    }

    private fun initClickListeners() {
        binding.lock.setOnClickListener(this)
        // Home button for recents feature disabled
        // binding.recents.setOnClickListener(this)
        binding.clock.setOnClickListener(this)
        binding.date.setOnClickListener(this)
        binding.clock.setOnLongClickListener(this)
        binding.date.setOnLongClickListener(this)
        binding.tvScreenTime.setOnClickListener(this)
        binding.tvScreenTime.setOnLongClickListener(this)
        binding.callButton.setOnClickListener { openDialerApp(requireContext()) }
        binding.messageButton.setOnClickListener { openMessagesApp(requireContext()) }
        // Tap outside the folder card dismisses; taps on the card are consumed
        binding.folderOverlay.setOnClickListener { hideFolderOverlay() }
        binding.folderCard.setOnClickListener { }

        // These fire only on d-pad/keyboard events; touch is consumed by ViewSwipeTouchListener
        binding.homeApp1.setOnClickListener(this)
        binding.homeApp2.setOnClickListener(this)
        binding.homeApp3.setOnClickListener(this)
        binding.homeApp4.setOnClickListener(this)
        binding.homeApp5.setOnClickListener(this)
        binding.homeApp6.setOnClickListener(this)
        binding.homeApp7.setOnClickListener(this)
        binding.homeApp8.setOnClickListener(this)
        binding.homeApp1.setOnLongClickListener(this)
        binding.homeApp2.setOnLongClickListener(this)
        binding.homeApp3.setOnLongClickListener(this)
        binding.homeApp4.setOnLongClickListener(this)
        binding.homeApp5.setOnLongClickListener(this)
        binding.homeApp6.setOnLongClickListener(this)
        binding.homeApp7.setOnLongClickListener(this)
        binding.homeApp8.setOnLongClickListener(this)
    }

    private fun setHomeAlignment(horizontalGravity: Int = prefs.homeAlignment) {
        val verticalGravity = if (prefs.homeBottomAlignment) Gravity.BOTTOM else Gravity.CENTER_VERTICAL
        binding.homeAppsLayout.gravity = horizontalGravity or verticalGravity
        binding.dateTimeLayout.gravity = horizontalGravity
        binding.homeApp1.gravity = horizontalGravity
        binding.homeApp2.gravity = horizontalGravity
        binding.homeApp3.gravity = horizontalGravity
        binding.homeApp4.gravity = horizontalGravity
        binding.homeApp5.gravity = horizontalGravity
        binding.homeApp6.gravity = horizontalGravity
        binding.homeApp7.gravity = horizontalGravity
        binding.homeApp8.gravity = horizontalGravity
    }

    private fun populateDateTime() {
        binding.dateTimeLayout.isVisible = prefs.dateTimeVisibility != Constants.DateTime.OFF
        binding.clock.isVisible = Constants.DateTime.isTimeVisible(prefs.dateTimeVisibility)
        binding.date.isVisible = Constants.DateTime.isDateVisible(prefs.dateTimeVisibility)

//        var dateText = SimpleDateFormat("EEE, d MMM", Locale.getDefault()).format(Date())
        val dateFormat = SimpleDateFormat("EEE, d MMM", Locale.getDefault())
        var dateText = dateFormat.format(Date())

        if (!prefs.showStatusBar) {
            val battery = (requireContext().getSystemService(Context.BATTERY_SERVICE) as BatteryManager)
                .getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)
            if (battery > 0)
                dateText = getString(R.string.day_battery, dateText, battery)
        }
        binding.date.text = dateText.replace(".,", ",")
    }

    @RequiresApi(Build.VERSION_CODES.Q)
    private fun populateScreenTime() {
        if (requireContext().appUsagePermissionGranted().not()) return

        viewModel.getTodaysScreenTime()
        binding.tvScreenTime.visibility = View.VISIBLE

        val isLandscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        val horizontalMargin = if (isLandscape) 64.dpToPx() else 10.dpToPx()
        val marginTop = if (isLandscape) {
            if (prefs.dateTimeVisibility == Constants.DateTime.DATE_ONLY) 36.dpToPx() else 56.dpToPx()
        } else {
            if (prefs.dateTimeVisibility == Constants.DateTime.DATE_ONLY) 45.dpToPx() else 72.dpToPx()
        }
        val params = FrameLayout.LayoutParams(
            FrameLayout.LayoutParams.WRAP_CONTENT,
            FrameLayout.LayoutParams.WRAP_CONTENT
        ).apply {
            topMargin = marginTop
            marginStart = horizontalMargin
            marginEnd = horizontalMargin
            gravity = if (prefs.homeAlignment == Gravity.END) Gravity.START else Gravity.END
        }
        binding.tvScreenTime.layoutParams = params
        binding.tvScreenTime.setPadding(10.dpToPx())
    }

    private fun populateHomeScreen(appCountUpdated: Boolean) {
        if (appCountUpdated) hideHomeApps()
        populateDateTime()
        applyIconSettings()
        populateFolders()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            populateScreenTime()

        val homeAppsNum = prefs.homeAppsNum
        if (homeAppsNum == 0) return

        binding.homeApp1.visibility = View.VISIBLE
        if (!setHomeAppText(binding.homeApp1, prefs.appName1, prefs.appPackage1, prefs.appUser1, prefs.isShortcut1, prefs.shortcutId1)) {
            prefs.appName1 = ""
            prefs.appPackage1 = ""
        }
        if (homeAppsNum == 1) return

        binding.homeApp2.visibility = View.VISIBLE
        if (!setHomeAppText(binding.homeApp2, prefs.appName2, prefs.appPackage2, prefs.appUser2, prefs.isShortcut2, prefs.shortcutId2)) {
            prefs.appName2 = ""
            prefs.appPackage2 = ""
        }
        if (homeAppsNum == 2) return

        binding.homeApp3.visibility = View.VISIBLE
        if (!setHomeAppText(binding.homeApp3, prefs.appName3, prefs.appPackage3, prefs.appUser3, prefs.isShortcut3, prefs.shortcutId3)) {
            prefs.appName3 = ""
            prefs.appPackage3 = ""
        }
        if (homeAppsNum == 3) return

        binding.homeApp4.visibility = View.VISIBLE
        if (!setHomeAppText(binding.homeApp4, prefs.appName4, prefs.appPackage4, prefs.appUser4, prefs.isShortcut4, prefs.shortcutId4)) {
            prefs.appName4 = ""
            prefs.appPackage4 = ""
        }
        if (homeAppsNum == 4) return

        binding.homeApp5.visibility = View.VISIBLE
        if (!setHomeAppText(binding.homeApp5, prefs.appName5, prefs.appPackage5, prefs.appUser5, prefs.isShortcut5, prefs.shortcutId5)) {
            prefs.appName5 = ""
            prefs.appPackage5 = ""
        }
        if (homeAppsNum == 5) return

        binding.homeApp6.visibility = View.VISIBLE
        if (!setHomeAppText(binding.homeApp6, prefs.appName6, prefs.appPackage6, prefs.appUser6, prefs.isShortcut6, prefs.shortcutId6)) {
            prefs.appName6 = ""
            prefs.appPackage6 = ""
        }
        if (homeAppsNum == 6) return

        binding.homeApp7.visibility = View.VISIBLE
        if (!setHomeAppText(binding.homeApp7, prefs.appName7, prefs.appPackage7, prefs.appUser7, prefs.isShortcut7, prefs.shortcutId7)) {
            prefs.appName7 = ""
            prefs.appPackage7 = ""
        }
        if (homeAppsNum == 7) return

        binding.homeApp8.visibility = View.VISIBLE
        if (!setHomeAppText(binding.homeApp8, prefs.appName8, prefs.appPackage8, prefs.appUser8, prefs.isShortcut8, prefs.shortcutId8)) {
            prefs.appName8 = ""
            prefs.appPackage8 = ""
        }
    }

    private fun setHomeAppText(
        textView: TextView,
        appName: String,
        packageName: String,
        userString: String,
        isShortcut: Boolean,
        shortcutId: String?,
    ): Boolean {
        // Get user handle for the app/shortcut
        val userHandle = getUserHandleFromString(requireContext(), userString)

        // If it's a shortcut, verify it still exists
        if (isShortcut) {
            val launcherApps = requireContext().getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps

            // Query for the specific shortcut
            val query = LauncherApps.ShortcutQuery().apply {
                setPackage(packageName)
                setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
            }

            try {
                val shortcuts = launcherApps.getShortcuts(query, userHandle)
                // Check if our shortcut still exists
                if (shortcuts?.any { it.id == shortcutId } == true) {
                    textView.text = appName
                    return true
                }
                textView.text = ""
                return false
            } catch (e: Exception) {
                e.printStackTrace()
                textView.text = ""
                return false
            }
        }

        // Regular app check
        if (isPackageInstalled(requireContext(), packageName, userString)) {
            textView.text = appName
            return true
        }
        textView.text = ""
        return false
    }

    // Icon size (Small = original 28dp) for folder, phone and message icons
    private fun iconSizeDp(): Int = iconSizeDpFor(prefs.iconSize)

    private fun iconTintColor(): Int = iconColorArgbFor(prefs.iconColor)

    private fun applyIconSettings() {
        val iconDp = iconSizeDp()
        val boxPx = (iconDp + 28).dpToPx() // icon + 14dp padding each side
        val tint = ColorStateList.valueOf(iconTintColor())

        binding.callMessageRow.layoutParams = binding.callMessageRow.layoutParams.apply {
            height = boxPx
        }
        for (button in listOf(binding.callButton, binding.messageButton)) {
            button.layoutParams = button.layoutParams.apply {
                width = boxPx
                height = boxPx
            }
            button.imageTintList = tint
        }

        // Keep bottom-aligned home apps clear of the taller bottom bar
        if (resources.configuration.orientation == Configuration.ORIENTATION_PORTRAIT) {
            val bottomPaddingDp = when (prefs.iconSize) {
                Constants.IconSize.LARGE -> 176
                Constants.IconSize.MEDIUM -> 158
                else -> 140
            }
            binding.homeAppsLayout.setPadding(
                binding.homeAppsLayout.paddingLeft,
                binding.homeAppsLayout.paddingTop,
                binding.homeAppsLayout.paddingRight,
                bottomPaddingDp.dpToPx()
            )
        }
    }

    private fun populateFolders() {
        if (_binding == null || !isAdded) return
        val folders = prefs.getHomeFolders()
        for (i in 0 until binding.folderRow.childCount)
            binding.folderRow.getChildAt(i).animate().cancel()
        binding.folderRow.removeAllViews()
        binding.folderScroll.visibility = if (folders.isEmpty()) View.GONE else View.VISIBLE
        for (folder in folders)
            binding.folderRow.addView(createFolderItemView(folder))
    }

    private fun createFolderItemView(folder: HomeFolder): View {
        val context = binding.root.context
        val iconDp = iconSizeDp()
        val itemLayout = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            minimumWidth = (iconDp + 44).dpToPx()
            setPadding(8.dpToPx(), 8.dpToPx(), 8.dpToPx(), 4.dpToPx())
            isClickable = true
            isFocusable = true
            isLongClickable = true
            contentDescription = folder.name
            val selectableBackground = android.util.TypedValue()
            context.theme.resolveAttribute(
                android.R.attr.selectableItemBackgroundBorderless, selectableBackground, true
            )
            setBackgroundResource(selectableBackground.resourceId)
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            )
        }
        val icon = ImageView(context).apply {
            setImageResource(R.drawable.ic_folder_outline)
            imageTintList = ColorStateList.valueOf(iconTintColor())
            layoutParams = LinearLayout.LayoutParams(iconDp.dpToPx(), iconDp.dpToPx())
        }
        val label = TextView(context).apply {
            setTextAppearance(R.style.TextSmall)
            text = folder.name
            gravity = Gravity.CENTER
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            maxWidth = when (prefs.iconSize) {
                Constants.IconSize.LARGE -> 144.dpToPx()
                Constants.IconSize.MEDIUM -> 128.dpToPx()
                else -> 112.dpToPx()
            }
            val labelScale = when (prefs.iconSize) {
                Constants.IconSize.MEDIUM -> 1.15f
                Constants.IconSize.LARGE -> 1.3f
                else -> 1f
            }
            if (labelScale != 1f)
                setTextSize(
                    android.util.TypedValue.COMPLEX_UNIT_PX,
                    resources.getDimension(R.dimen.text_small) * labelScale
                )
        }
        itemLayout.addView(icon)
        itemLayout.addView(label)
        // Touch handles tap (open), long-press (options) and long-press + drag (reorder).
        // Click/long-click listeners stay for keyboard and accessibility activation.
        itemLayout.setOnTouchListener { view, event -> handleFolderTouch(view, folder, event) }
        itemLayout.setOnClickListener { showFolderOverlay(folder) }
        itemLayout.setOnLongClickListener {
            showFolderOptions(itemLayout, folder)
            true
        }
        return itemLayout
    }

    private fun handleFolderTouch(view: View, folder: HomeFolder, event: MotionEvent): Boolean {
        val touchSlop = ViewConfiguration.get(view.context).scaledTouchSlop
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                folderDragView = view
                folderDragFolder = folder
                folderDragStartRawX = event.rawX
                folderDragStartRawY = event.rawY
                folderDragScrollAdjust = 0f
                folderLongPressActive = false
                folderDragging = false
                folderDragMoved = false
                folderDragTargetIndex = (view.parent as? ViewGroup)?.indexOfChild(view) ?: -1
                view.isPressed = true
                val longPressRunnable = Runnable {
                    if (folderDragView == view && view.isAttachedToWindow && _binding != null) {
                        folderLongPressActive = true
                        // Stop the folder row (and home gestures) from stealing the drag
                        view.parent?.requestDisallowInterceptTouchEvent(true)
                        view.performHapticFeedback(HapticFeedbackConstants.LONG_PRESS)
                        view.elevation = 8.dpToPx().toFloat()
                        view.animate().scaleX(1.15f).scaleY(1.15f).alpha(0.85f)
                            .setDuration(120).start()
                    }
                }
                folderLongPressRunnable = longPressRunnable
                view.postDelayed(longPressRunnable, ViewConfiguration.getLongPressTimeout().toLong())
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - folderDragStartRawX
                val dy = event.rawY - folderDragStartRawY
                if (!folderLongPressActive) {
                    // Moved too far for a long-press; let row scrolling take over
                    if (abs(dx) > touchSlop || abs(dy) > touchSlop)
                        cancelPendingFolderLongPress(view)
                } else {
                    if (abs(dx) > touchSlop) folderDragMoved = true
                    // With a single folder there is nothing to reorder:
                    // dragging it is a harmless no-op (no translation, no menu)
                    if (!folderDragging && shouldStartFolderDrag(
                            childCount = (view.parent as? ViewGroup)?.childCount ?: 0,
                            movedBeyondTouchSlop = folderDragMoved
                        )
                    ) folderDragging = true
                    if (folderDragging) updateFolderDrag(view, dx, event.rawX)
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                cancelPendingFolderLongPress(view)
                view.isPressed = false
                when {
                    folderDragging -> finishFolderDrag(view, commit = true)
                    folderLongPressActive && !folderDragMoved -> {
                        resetFolderDragVisuals(view)
                        showFolderOptions(view, folder)
                    }

                    folderLongPressActive -> resetFolderDragVisuals(view)

                    abs(event.rawX - folderDragStartRawX) <= touchSlop &&
                            abs(event.rawY - folderDragStartRawY) <= touchSlop ->
                        showFolderOverlay(folder)
                }
                clearFolderDragState()
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelPendingFolderLongPress(view)
                view.isPressed = false
                if (folderDragging || folderLongPressActive) {
                    resetFolderDragVisuals(view)
                    // Removing the touch target mid-dispatch can crash
                    // ViewGroup touch handling; rebuild after dispatch ends
                    view.post { if (_binding != null && isAdded) populateFolders() }
                }
                clearFolderDragState()
                return true
            }
        }
        return false
    }

    private fun updateFolderDrag(view: View, dx: Float, rawX: Float) {
        val row = binding.folderRow
        val scroll = binding.folderScroll
        if (row.childCount <= 1 || view.parent !== row) return

        // Auto-scroll the row when dragging against either edge
        val edgePx = 48.dpToPx()
        val scrollLocation = IntArray(2)
        scroll.getLocationOnScreen(scrollLocation)
        val maxScrollX = (row.width - scroll.width).coerceAtLeast(0)
        if (rawX < scrollLocation[0] + edgePx && scroll.scrollX > 0) {
            val amount = minOf(16.dpToPx(), scroll.scrollX)
            scroll.scrollBy(-amount, 0)
            folderDragScrollAdjust -= amount
        } else if (rawX > scrollLocation[0] + scroll.width - edgePx && scroll.scrollX < maxScrollX) {
            val amount = minOf(16.dpToPx(), maxScrollX - scroll.scrollX)
            scroll.scrollBy(amount, 0)
            folderDragScrollAdjust += amount
        }

        // Guard the clamp: coerceIn throws if min > max, which can happen
        // if the row has not been laid out at full width yet
        val minTranslationX = -view.left.toFloat()
        val maxTranslationX = (row.width - view.right).toFloat()
        val translationX = if (minTranslationX <= maxTranslationX)
            (dx + folderDragScrollAdjust).coerceIn(minTranslationX, maxTranslationX)
        else 0f
        view.translationX = translationX

        // Insertion index = how many sibling centers the dragged center has passed
        val draggedCenterX = view.left + translationX + view.width / 2f
        val siblingCentersX = (0 until row.childCount)
            .map { row.getChildAt(it) }
            .filter { it != view }
            .map { it.left + it.width / 2f }
        val targetIndex = folderDragTargetIndex(draggedCenterX, siblingCentersX, row.childCount)
        folderDragTargetIndex = targetIndex

        // Shift siblings aside to show where the folder will land
        val fromIndex = row.indexOfChild(view)
        for (i in 0 until row.childCount) {
            val child = row.getChildAt(i)
            if (child == view) continue
            val shift = when {
                fromIndex < targetIndex && i in (fromIndex + 1)..targetIndex -> -view.width.toFloat()
                fromIndex > targetIndex && i in targetIndex until fromIndex -> view.width.toFloat()
                else -> 0f
            }
            if (child.translationX != shift)
                child.animate().translationX(shift).setDuration(150).start()
        }
    }

    private fun finishFolderDrag(view: View, commit: Boolean) {
        val fromIndex = binding.folderRow.indexOfChild(view)
        val targetIndex = folderDragTargetIndex
        val draggedFolderId = folderDragFolder?.id
        resetFolderDragVisuals(view)
        if (commit && draggedFolderId != null && targetIndex != fromIndex &&
            targetIndex in 0 until binding.folderRow.childCount
        ) {
            val folders = prefs.getHomeFolders()
            val folderIndex = folders.indexOfFirst { it.id == draggedFolderId }
            if (folderIndex >= 0 && folders.moveItem(folderIndex, targetIndex))
                prefs.saveHomeFolders(folders)
        }
        // Rebuild the row so order and translations are clean.
        // Deferred: removing the touch target during ACTION_UP dispatch
        // can crash ViewGroup touch handling on the next event.
        view.post { if (_binding != null && isAdded) populateFolders() }
    }

    private fun resetFolderDragVisuals(view: View) {
        view.animate().cancel()
        view.scaleX = 1f
        view.scaleY = 1f
        view.alpha = 1f
        view.elevation = 0f
        view.translationX = 0f
    }

    private fun cancelPendingFolderLongPress(view: View) {
        folderLongPressRunnable?.let { view.removeCallbacks(it) }
        folderLongPressRunnable = null
    }

    private fun clearFolderDragState() {
        folderDragView = null
        folderDragFolder = null
        folderLongPressActive = false
        folderDragging = false
        folderDragMoved = false
        folderDragTargetIndex = -1
        folderDragScrollAdjust = 0f
    }

    private fun cancelFolderDrag() {
        val view = folderDragView ?: return
        cancelPendingFolderLongPress(view)
        view.isPressed = false
        if (folderDragging || folderLongPressActive) {
            resetFolderDragVisuals(view)
            if (_binding != null && isAdded) populateFolders()
        }
        clearFolderDragState()
    }

    private fun showFolderOverlay(folder: HomeFolder) {
        if (_binding == null || !isAdded) return
        binding.folderOverlayTitle.text = folder.name
        binding.folderAppList.removeAllViews()
        val availableApps = folder.apps.filter { isFolderAppAvailable(it) }
        if (availableApps.isEmpty()) {
            binding.folderAppList.addView(TextView(requireContext()).apply {
                setTextAppearance(R.style.TextMedium)
                text = getString(R.string.folder_empty)
                setPadding(0, 8.dpToPx(), 0, 8.dpToPx())
            })
        } else {
            val paddingVertical =
                resources.getDimensionPixelSize(R.dimen.home_app_padding_vertical)
            for (app in availableApps) {
                binding.folderAppList.addView(TextView(requireContext()).apply {
                    setTextAppearance(R.style.TextLarge)
                    text = app.label
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    isClickable = true
                    isFocusable = true
                    setPadding(0, paddingVertical, 0, paddingVertical)
                    setOnClickListener {
                        hideFolderOverlay()
                        launchAppOrShortcut(
                            appName = app.label,
                            packageName = app.appPackage,
                            activityClassName = app.activityClassName,
                            shortcutId = app.shortcutId,
                            isShortcut = app.isShortcut,
                            userString = app.user
                        )
                    }
                })
            }
        }
        binding.folderOverlay.visibility = View.VISIBLE
        folderBackCallback.isEnabled = true
    }

    private fun hideFolderOverlay() {
        folderBackCallback.isEnabled = false
        _binding?.folderOverlay?.visibility = View.GONE
    }

    private fun isFolderAppAvailable(app: FolderApp): Boolean {
        if (app.isShortcut) {
            return try {
                val launcherApps =
                    requireContext().getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
                val query = LauncherApps.ShortcutQuery().apply {
                    setPackage(app.appPackage)
                    setQueryFlags(LauncherApps.ShortcutQuery.FLAG_MATCH_PINNED)
                }
                val userHandle = getUserHandleFromString(requireContext(), app.user)
                launcherApps.getShortcuts(query, userHandle)?.any { it.id == app.shortcutId } == true
            } catch (e: Exception) {
                e.printStackTrace()
                false
            }
        }
        return isPackageInstalled(requireContext(), app.appPackage, app.user)
    }

    private fun showFolderOptions(anchor: View, folder: HomeFolder) {
        if (!isAdded || !anchor.isAttachedToWindow) return
        anchor.showPopupMenu(R.menu.folder_options) { item ->
            when (item.itemId) {
                R.id.folderRename -> renameFolder(folder)
                R.id.folderEditApps -> editFolderApps(folder)
                R.id.folderDelete -> deleteFolder(folder)
            }
        }
    }

    private fun renameFolder(folder: HomeFolder) {
        lateinit var nameEditText: AppCompatEditText
        val dialog = requireContext().createDialog(
            title = R.string.rename,
            action = R.string.done,
            onAction = {
                val name = nameEditText.text.toString().trim()
                if (name.isNotEmpty()) {
                    val folders = prefs.getHomeFolders()
                    folders.firstOrNull { it.id == folder.id }?.let {
                        it.name = name
                        prefs.saveHomeFolders(folders)
                    }
                    populateFolders()
                }
            },
            content = { container ->
                nameEditText = AppCompatEditText(container.context).apply {
                    setTextAppearance(R.style.TextLarge)
                    hint = getString(R.string.folder_name)
                    inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS
                    maxLines = 1
                    setText(folder.name)
                    setSelectAllOnFocus(true)
                    layoutParams = LinearLayout.LayoutParams(
                        LinearLayout.LayoutParams.MATCH_PARENT,
                        LinearLayout.LayoutParams.WRAP_CONTENT
                    ).apply { topMargin = 16.dpToPx() }
                }
                nameEditText
            }
        )
        dialog.showRespectingStatusBar()
    }

    private fun editFolderApps(folder: HomeFolder) {
        viewModel.getAppList(true)
        val args = bundleOf(
            Constants.Key.FLAG to Constants.FLAG_EDIT_FOLDER_APPS,
            Constants.Key.FOLDER_ID to folder.id
        )
        try {
            findNavController().navigate(R.id.action_mainFragment_to_appListFragment, args)
        } catch (e: Exception) {
            findNavController().navigate(R.id.appListFragment, args)
            e.printStackTrace()
        }
    }

    private fun deleteFolder(folder: HomeFolder) {
        val dialog = requireContext().createDialog(
            title = R.string.delete_folder,
            action = R.string.delete_folder,
            message = R.string.delete_folder_message,
            onAction = {
                val folders = prefs.getHomeFolders()
                folders.removeAll { it.id == folder.id }
                prefs.saveHomeFolders(folders)
                populateFolders()
            }
        )
        dialog.showRespectingStatusBar()
    }

    private fun hideHomeApps() {
        binding.homeApp1.visibility = View.GONE
        binding.homeApp2.visibility = View.GONE
        binding.homeApp3.visibility = View.GONE
        binding.homeApp4.visibility = View.GONE
        binding.homeApp5.visibility = View.GONE
        binding.homeApp6.visibility = View.GONE
        binding.homeApp7.visibility = View.GONE
        binding.homeApp8.visibility = View.GONE
    }

    private fun launchAppOrShortcut(
        appName: String,
        packageName: String,
        activityClassName: String?,
        shortcutId: String?,
        isShortcut: Boolean,
        userString: String,
        fallback: (() -> Unit)? = null,
    ) {
        if (appName.isEmpty()) {
            showLongPressToast()
            return
        }
        if (isShortcut && !shortcutId.isNullOrEmpty()) {
            launchShortcut(
                packageName = packageName,
                shortcutId = shortcutId,
                shortcutLabel = appName,
                userString = userString
            )
        } else if (packageName.isNotEmpty()) {
            launchApp(
                appName = appName,
                packageName = packageName,
                activityClassName = activityClassName,
                userString = userString
            )
        } else {
            fallback?.invoke()
        }
    }

    private fun launchShortcut(shortcutId: String, packageName: String, shortcutLabel: String, userString: String) {
        viewModel.selectedApp(
            AppModel.PinnedShortcut(
                shortcutId = shortcutId,
                appLabel = shortcutLabel,
                user = getUserHandleFromString(requireContext(), userString),
                key = null,
                appPackage = packageName,
                isNew = false,
            ),
            Constants.FLAG_LAUNCH_APP
        )
    }

    private fun launchApp(appName: String, packageName: String, activityClassName: String?, userString: String) {
        viewModel.selectedApp(
            AppModel.App(
                appLabel = appName,
                key = null,
                appPackage = packageName,
                activityClassName = activityClassName,
                isNew = false,
                user = getUserHandleFromString(requireContext(), userString)
            ),
            Constants.FLAG_LAUNCH_APP
        )
    }

    private fun homeAppClicked(location: Int) {
        launchAppOrShortcut(
            appName = prefs.getAppName(location),
            packageName = prefs.getAppPackage(location),
            activityClassName = prefs.getAppActivityClassName(location),
            shortcutId = prefs.getShortcutId(location),
            isShortcut = prefs.getIsShortcut(location),
            userString = prefs.getAppUser(location)
        )
    }

    private fun openSwipeRightApp() {
        if (!prefs.swipeRightEnabled) return
        launchAppOrShortcut(
            appName = prefs.appNameSwipeRight,
            packageName = prefs.appPackageSwipeRight,
            activityClassName = prefs.appActivityClassNameRight,
            shortcutId = prefs.shortcutIdSwipeRight,
            isShortcut = prefs.isShortcutSwipeRight,
            userString = prefs.appUserSwipeRight,
            fallback = { openDialerApp(requireContext()) }
        )
    }

    private fun openSwipeLeftApp() {
        if (!prefs.swipeLeftEnabled) return
        launchAppOrShortcut(
            appName = prefs.appNameSwipeLeft,
            packageName = prefs.appPackageSwipeLeft,
            activityClassName = prefs.appActivityClassNameSwipeLeft,
            shortcutId = prefs.shortcutIdSwipeLeft,
            isShortcut = prefs.isShortcutSwipeLeft,
            userString = prefs.appUserSwipeLeft,
            fallback = { openCameraApp(requireContext()) }
        )
    }

    private fun showAppList(flag: Int, rename: Boolean = false, includeHiddenApps: Boolean = false) {
        viewModel.getAppList(includeHiddenApps)
        try {
            findNavController().navigate(
                R.id.action_mainFragment_to_appListFragment,
                bundleOf(
                    Constants.Key.FLAG to flag,
                    Constants.Key.RENAME to rename
                )
            )
        } catch (e: Exception) {
            findNavController().navigate(
                R.id.appListFragment,
                bundleOf(
                    Constants.Key.FLAG to flag,
                    Constants.Key.RENAME to rename
                )
            )
            e.printStackTrace()
        }
    }

    private fun lockPhone() {
        requireActivity().runOnUiThread {
            try {
                deviceManager.lockNow()
            } catch (e: SecurityException) {
                requireContext().showToast(getString(R.string.please_turn_on_double_tap_to_unlock), Toast.LENGTH_LONG)
                findNavController().navigate(R.id.action_mainFragment_to_settingsFragment)
            } catch (e: Exception) {
                requireContext().showToast(getString(R.string.launcher_failed_to_lock_device), Toast.LENGTH_LONG)
                prefs.lockModeOn = false
            }
        }
    }

    private fun showStatusBar() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            requireActivity().window.insetsController?.show(WindowInsets.Type.statusBars())
        else
            @Suppress("DEPRECATION", "InlinedApi")
            requireActivity().window.decorView.apply {
                systemUiVisibility = View.SYSTEM_UI_FLAG_LAYOUT_STABLE or View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
            }
    }

    private fun hideStatusBar() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R)
            requireActivity().window.insetsController?.hide(WindowInsets.Type.statusBars())
        else {
            @Suppress("DEPRECATION")
            requireActivity().window.decorView.apply {
                systemUiVisibility = View.SYSTEM_UI_FLAG_IMMERSIVE or View.SYSTEM_UI_FLAG_FULLSCREEN
            }
        }
    }

    private fun changeAppTheme() {
        if (prefs.dailyWallpaper.not()) return
        val changedAppTheme = getChangedAppTheme(requireContext(), prefs.appTheme)
        prefs.appTheme = changedAppTheme
        if (prefs.dailyWallpaper) {
            setPlainWallpaperByTheme(requireContext(), changedAppTheme)
            viewModel.setWallpaperWorker()
        }
        requireActivity().recreate()
    }

    private fun openScreenTimeDigitalWellbeing() {
        if (prefs.screenTimeAppPackage.isNotBlank()) {
            launchApp(
                "Screen Time",
                prefs.screenTimeAppPackage,
                prefs.screenTimeAppClassName,
                prefs.screenTimeAppUser
            )
            return
        }
        val intent = Intent()
        try {
            intent.setClassName(
                Constants.DIGITAL_WELLBEING_PACKAGE_NAME,
                Constants.DIGITAL_WELLBEING_ACTIVITY
            )
            startActivity(intent)
        } catch (e: Exception) {
            e.printStackTrace()
            try {
                intent.setClassName(
                    Constants.DIGITAL_WELLBEING_SAMSUNG_PACKAGE_NAME,
                    Constants.DIGITAL_WELLBEING_SAMSUNG_ACTIVITY
                )
                startActivity(intent)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
    }

    private fun showLongPressToast() = requireContext().showToast(getString(R.string.long_press_to_select_app))

    private fun textOnClick(view: View) = onClick(view)

    private fun textOnLongClick(view: View) = onLongClick(view)

    private fun getSwipeGestureListener(context: Context): View.OnTouchListener {
        return object : OnSwipeTouchListener(context) {
            override fun onSwipeLeft() {
                super.onSwipeLeft()
                openSwipeLeftApp()
            }

            override fun onSwipeRight() {
                super.onSwipeRight()
                openSwipeRightApp()
            }

            override fun onSwipeUp() {
                super.onSwipeUp()
                showAppList(Constants.FLAG_LAUNCH_APP)
            }

            override fun onSwipeDown() {
                super.onSwipeDown()
                expandNotificationDrawer(requireContext())
            }

            override fun onLongClick() {
                super.onLongClick()
                try {
                    findNavController().navigate(R.id.action_mainFragment_to_settingsFragment)
                    viewModel.firstOpen(false)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            override fun onDoubleClick() {
                super.onDoubleClick()
                if (!prefs.lockModeOn) return
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                    binding.lock.performClick()
                else
                    lockPhone()
            }

            override fun onClick() {
                super.onClick()
                viewModel.checkForMessages.call()
            }
        }
    }

    private fun getViewSwipeTouchListener(context: Context, view: View): View.OnTouchListener {
        return object : ViewSwipeTouchListener(context, view) {
            override fun onSwipeLeft() {
                super.onSwipeLeft()
                openSwipeLeftApp()
            }

            override fun onSwipeRight() {
                super.onSwipeRight()
                openSwipeRightApp()
            }

            override fun onSwipeUp() {
                super.onSwipeUp()
                showAppList(Constants.FLAG_LAUNCH_APP)
            }

            override fun onSwipeDown() {
                super.onSwipeDown()
                expandNotificationDrawer(requireContext())
            }

            override fun onLongClick(view: View) {
                super.onLongClick(view)
                textOnLongClick(view)
            }

            override fun onClick(view: View) {
                super.onClick(view)
                textOnClick(view)
            }
        }
    }

    override fun onDestroyView() {
        cancelFolderDrag()
        super.onDestroyView()
        _binding = null
    }
}