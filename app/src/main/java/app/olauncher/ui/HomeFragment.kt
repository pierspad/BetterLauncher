package app.olauncher.ui


import android.animation.ObjectAnimator
import android.app.admin.DevicePolicyManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.WindowInsets
import android.view.animation.AccelerateDecelerateInterpolator
import androidx.activity.OnBackPressedCallback
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import android.util.TypedValue
import androidx.annotation.RequiresApi
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.view.setPadding
import androidx.fragment.app.Fragment
import androidx.lifecycle.Observer
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.fragment.findNavController
import app.olauncher.helper.FontHelper
import app.olauncher.helper.ResizableWidgetHostView
import app.olauncher.helper.bindWidgetHostView
import kotlin.math.roundToInt
import app.olauncher.MainViewModel
import app.olauncher.R
import app.olauncher.data.AppModel
import app.olauncher.data.Constants
import app.olauncher.data.Prefs
import app.olauncher.data.ShortcutIcons
import app.olauncher.databinding.FragmentHomeBinding
import app.olauncher.helper.appUsagePermissionGranted
import app.olauncher.helper.dpToPx
import app.olauncher.helper.getColorFromAttr
import app.olauncher.helper.scrimColor
import app.olauncher.helper.IconManager
import app.olauncher.helper.expandNotificationDrawer
import app.olauncher.helper.getUserHandleFromString
import app.olauncher.helper.isPackageInstalled
import app.olauncher.helper.openAlarmApp
import app.olauncher.helper.openBrowserApp
import app.olauncher.helper.openCalendar
import app.olauncher.helper.openCameraApp
import app.olauncher.helper.openDialerApp
import app.olauncher.helper.openGalleryApp
import app.olauncher.helper.openMessagingApp
import app.olauncher.helper.openSearch
import app.olauncher.helper.showToast
import app.olauncher.listener.OnSwipeTouchListener
import app.olauncher.listener.ViewSwipeTouchListener

class HomeFragment : Fragment(), View.OnClickListener, View.OnLongClickListener {

    private lateinit var prefs: Prefs
    private lateinit var viewModel: MainViewModel
    private lateinit var deviceManager: DevicePolicyManager

    private val widgetPickerState by lazy { ViewModelProvider(requireActivity())[WidgetPickerState::class.java] }
    private val widgetLayoutListener = ViewTreeObserver.OnGlobalLayoutListener(::positionWidget)
    private var widgetResizeDialog: AlertDialog? = null

    private var appWidgetManager: AppWidgetManager? = null
    private var appWidgetHost: AppWidgetHost? = null

    private var _binding: FragmentHomeBinding? = null
    private val binding get() = _binding!!

    // ---- Reorder mode ----
    private var reorderMode = false
    private var reorderHasChanges = false
    private var appsReorder: ReorderController? = null
    private var iconsReorder: ReorderController? = null
    private val wiggleAnimators = HashMap<View, ObjectAnimator>()
    private var reorderBackCallback: OnBackPressedCallback? = null

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentHomeBinding.inflate(FontHelper.surfaceInflater(inflater, home = true), container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        prefs = Prefs(requireContext())
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            ScreenInsets.apply(root, insets)
            insets
        }
        androidx.core.view.ViewCompat.requestApplyInsets(binding.root)
        viewModel = activity?.run {
            ViewModelProvider(this)[MainViewModel::class.java]
        } ?: throw Exception("Invalid Activity")

        deviceManager = context?.getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager

        appWidgetManager = AppWidgetManager.getInstance(requireContext().applicationContext)
        appWidgetHost = object : AppWidgetHost(requireContext().applicationContext, Constants.WIDGET_HOST_ID) {
            override fun onCreateView(context: Context, appWidgetId: Int, info: AppWidgetProviderInfo) =
                ResizableWidgetHostView(context)
        }
        binding.mainLayout.viewTreeObserver.addOnGlobalLayoutListener(widgetLayoutListener)

        initObservers()
        setHomeAlignment(prefs.homeAlignment)
        initSwipeTouchListener()
        initClickListeners()
        initShortcutIcons()
        initReorder()


    }

    private val folderIconHandler = android.os.Handler(android.os.Looper.getMainLooper())
    private var folderIconStates = emptyList<Triple<Int, String, Boolean>>()
    private val refreshFolderIcons = object : Runnable {
        override fun run() {
            if (_binding == null) return
            val states = (1..prefs.homeAppsNum.coerceIn(1, 8)).mapNotNull { slot ->
                if (!prefs.getIsFolder(slot)) return@mapNotNull null
                val folder = prefs.getFolder(prefs.getFolderIdAt(slot)) ?: return@mapNotNull null
                if (!folder.locked) return@mapNotNull null
                Triple(slot, folder.id, app.olauncher.helper.FolderLock.isUnlocked(folder))
            }
            if (states != folderIconStates) {
                folderIconStates = states
                homeAppViews().forEachIndexed { index, view ->
                    if (prefs.getIsFolder(index + 1)) bindHomeSlot(view, index + 1)
                }
            }
            folderIconHandler.postDelayed(this, 1000)
        }
    }

    override fun onResume() {
        super.onResume()
        swipeFeedback?.let { binding.mainLayout.removeView(it) }
        swipeFeedback = null
        swipeLaunchPending = false
        try {
            appWidgetHost?.startListening()
        } catch (e: Exception) {
            e.printStackTrace()
        }
        populateHomeScreen(false)
        folderIconHandler.post(refreshFolderIcons)
        finalizePendingWidget()
        renderWidget()
        viewModel.isOlauncherDefault()
        if (prefs.showStatusBar) showStatusBar()
        else hideStatusBar()
        applyOpacityScrim()
    }

    // Darkens the wallpaper behind the UI. The alpha is baked into the background
    // color (not View.alpha) and the scrim stays VISIBLE so the parent's
    // LayoutTransition never animates it to full opacity (which caused a black flash).
    private fun applyOpacityScrim() {
        binding.homeOpacityScrim.setBackgroundColor(android.graphics.Color.TRANSPARENT)
    }

    override fun onPause() {
        folderIconHandler.removeCallbacks(refreshFolderIcons)
        super.onPause()
        if (reorderMode) exitReorderMode(announce = false)
        try {
            appWidgetHost?.stopListening()
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    override fun onClick(view: View) {
        if (reorderMode) return
        when (view.id) {
            R.id.lock -> {}
            // Home button for recents feature disabled
            // R.id.recents -> {}
            R.id.clock -> openClockApp()
            R.id.date -> openCalendarApp()
            R.id.setDefaultLauncher -> viewModel.resetLauncherLiveData.call()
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
        if (reorderMode) return true
        when (view.id) {
            R.id.homeApp1, R.id.homeApp2, R.id.homeApp3, R.id.homeApp4,
            R.id.homeApp5, R.id.homeApp6, R.id.homeApp7, R.id.homeApp8,
            -> {
                // FLAG_SET_HOME_APP_n == n: the slot index doubles as the flag.
                val location = homeAppViews().indexOfFirst { it.id == view.id } + 1
                showAppList(location, prefs.getAppName(location).isNotEmpty(), true)
            }
            R.id.clock -> {
                showAppList(Constants.FLAG_SET_CLOCK_APP)
            }

            R.id.date -> {
                showAppList(Constants.FLAG_SET_CALENDAR_APP)
            }

            R.id.tvScreenTime -> {
                showAppList(Constants.FLAG_SET_SCREEN_TIME_APP)
                prefs.screenTimeAppPackage = ""
                prefs.screenTimeAppClassName = ""
                prefs.screenTimeAppUser = ""
            }

            R.id.setDefaultLauncher -> {
                prefs.hideSetDefaultLauncher = true
                binding.setDefaultLauncher.visibility = View.GONE
                if (viewModel.isOlauncherDefault.value != true) {
                    requireContext().showToast(R.string.set_as_default_launcher)
                    findNavController().navigate(R.id.action_mainFragment_to_settingsFragment)
                }
            }
        }
        return true
    }

    private fun initObservers() {
        IconManager.ready.observe(viewLifecycleOwner) { ready ->
            if (ready) viewModel.refreshHome(false)
        }

        if (prefs.firstSettingsOpen) {
            binding.firstRunTips.visibility = View.VISIBLE
            binding.setDefaultLauncher.visibility = View.GONE
        } else binding.firstRunTips.visibility = View.GONE

        viewModel.refreshHome.observe(viewLifecycleOwner) {
            populateHomeScreen(it)
        }
        viewModel.isOlauncherDefault.observe(viewLifecycleOwner, Observer {
            if (it != true) {
                setHomeAlignment()
            }
            if (binding.firstRunTips.isVisible) return@Observer
            binding.setDefaultLauncher.isVisible = it.not() && prefs.hideSetDefaultLauncher.not()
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
        viewModel.enterReorderMode.observe(viewLifecycleOwner) {
            enterReorderMode()
        }
        // Home button for recents feature disabled
        // viewModel.showRecentApps.observe(viewLifecycleOwner) {
        //     binding.recents.performClick()
        // }
    }

    private fun initSwipeTouchListener() {
        val context = requireContext()
        binding.mainLayout.setOnTouchListener(getSwipeGestureListener(context))
        homeAppViews().forEach { it.setOnTouchListener(getViewSwipeTouchListener(context, it)) }
    }

    private fun initClickListeners() {
        binding.lock.setOnClickListener(this)
        // Home button for recents feature disabled
        // binding.recents.setOnClickListener(this)
        binding.clock.setOnClickListener(this)
        binding.date.setOnClickListener(this)
        binding.clock.setOnLongClickListener(this)
        binding.date.setOnLongClickListener(this)
        binding.setDefaultLauncher.setOnClickListener(this)
        binding.setDefaultLauncher.setOnLongClickListener(this)
        binding.tvScreenTime.setOnClickListener(this)
        binding.tvScreenTime.setOnLongClickListener(this)
    }

    private fun setHomeAlignment(horizontalGravity: Int = prefs.homeAlignment) {
        val appsH = horizontalGravity
        val vertical = prefs.homeVerticalAlignment

        // Clock/date — independent horizontal alignment
        binding.dateTimeLayout.gravity = prefs.clockAlignment

        // Screen time — independent horizontal alignment
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && requireContext().appUsagePermissionGranted()) {
            (binding.tvScreenTime.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
                lp.gravity = prefs.screenTimeAlignment
                binding.tvScreenTime.layoutParams = lp
            }
        }

        // Home apps — independent horizontal + shared vertical alignment
        binding.homeAppsLayout.gravity = appsH or vertical
        homeAppViews().forEach { it.gravity = appsH }

        // Shortcut icons column — independent horizontal + shared vertical alignment
        binding.shortcutIconsLayout.gravity = prefs.shortcutIconsAlignment or vertical
        (binding.shortcutIconsLayout.layoutParams as? FrameLayout.LayoutParams)?.let { lp ->
            lp.gravity = prefs.shortcutIconsAlignment or vertical
            binding.shortcutIconsLayout.layoutParams = lp
        }

        applyAppsPaddingForIcons()
    }

    // Keep the home apps text clear of the icons column when they are on the same side
    private fun applyAppsPaddingForIcons() {
        val base = 24.dpToPx()
        val textSizeScale = prefs.surfaceTextSizeScale(home = true)
        val iconScale = 1.0f + (textSizeScale - 1.0f) / 2.0f
        val reserve = (68 * iconScale).toInt().dpToPx()
        var left = base
        var right = base
        if (prefs.shortcutIconsEnabled) {
            when (prefs.shortcutIconsAlignment) {
                Gravity.START -> left = base + reserve
                Gravity.END -> right = base + reserve
            }
        }
        binding.homeAppsLayout.setPadding(
            left,
            binding.homeAppsLayout.paddingTop,
            right,
            binding.homeAppsLayout.paddingBottom
        )
    }

    private fun populateDateTime() {
        ClockAppearance(prefs).applyTo(binding.dateTimeLayout, binding.clock, binding.date, prefs)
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
            gravity = prefs.screenTimeAlignment
        }
        binding.tvScreenTime.layoutParams = params
        binding.tvScreenTime.setPadding(10.dpToPx())
    }

    private fun homeAppViews(): List<TextView> = listOf(
        binding.homeApp1, binding.homeApp2, binding.homeApp3, binding.homeApp4,
        binding.homeApp5, binding.homeApp6, binding.homeApp7, binding.homeApp8
    )

    private fun calculateRowHeight(context: Context): Int {
        val paddingVertical = context.resources.getDimensionPixelSize(R.dimen.home_app_padding_vertical)
        val textSize = binding.homeApp1.textSize
        val iconSize = (textSize * 1.2).toInt()
        return iconSize + 2 * paddingVertical
    }

    private fun populateHomeScreen(appCountUpdated: Boolean) {
        val context = requireContext()
        val scrim = context.scrimColor((prefs.opacityHome * 255).toInt())
        val foreground = context.getColorFromAttr(R.attr.primaryColor)
        if (appCountUpdated) hideHomeApps()
        populateDateTime()
        populateShortcutIcons()
        HomeWallpaperContrast.apply(binding.root, foreground, scrim, prefs.homeContrastProtection)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
            populateScreenTime()

        val count = if (prefs.shortcutIconsEnabled) prefs.homeShortcutIconsNum.coerceIn(1, Constants.SHORTCUT_COUNT) else 0
        val appCount = prefs.homeAppsNum
        val maxCount = maxOf(count, appCount)
        val rowHeight = calculateRowHeight(requireContext())

        val views = homeAppViews()
        for (location in 1..views.size) {
            val textView = views[location - 1]
            
            val lp = textView.layoutParams
            if (lp.height != rowHeight) {
                lp.height = rowHeight
                textView.layoutParams = lp
            }

            if (location <= maxCount) {
                if (location <= appCount) {
                    textView.visibility = View.VISIBLE
                    if (!bindHomeSlot(textView, location)) {
                        textView.text = ""
                    }
                } else {
                    textView.visibility = View.INVISIBLE
                }
            } else {
                textView.visibility = View.GONE
            }
        }
    }

    // Binds a single home slot, which may be a folder, a pinned shortcut or a plain app.
    // Returns false when the slot's target no longer exists (caller clears the slot).
    private fun bindHomeSlot(textView: TextView, location: Int): Boolean {
        val showIcons = prefs.showHomeIcons
        val onlyIcons = prefs.showHomeOnlyIcons
        androidx.core.view.ViewCompat.setStateDescription(textView, null)

        if (prefs.getIsFolder(location)) {
            val folder = prefs.getFolder(prefs.getFolderIdAt(location))
            if (folder != null) {
                androidx.core.view.ViewCompat.setStateDescription(textView, if (folder.locked) getString(
                    if (app.olauncher.helper.FolderLock.isUnlocked(folder)) R.string.folder_state_unlocked
                    else R.string.folder_state_locked) else null)
                if (showIcons) {
                    val icon = ContextCompat.getDrawable(requireContext(), app.olauncher.helper.FolderProtectionUi.icon(
                        folder.locked, app.olauncher.helper.FolderLock.isUnlocked(folder)))
                    icon?.let {
                        val iconSize = (textView.textSize * 1.2).toInt()
                        it.setBounds(0, 0, iconSize, iconSize)
                        it.mutate().setTint(textView.currentTextColor)
                        textView.setCompoundDrawables(it, null, null, null)
                        textView.compoundDrawablePadding = (8 * requireContext().resources.displayMetrics.density).toInt()
                    }
                } else {
                    textView.setCompoundDrawables(null, null, null, null)
                }

                if (onlyIcons && showIcons) {
                    textView.hint = null
                    textView.text = ""
                } else {
                    textView.hint = textView.context.getString(R.string.app)
                    textView.text = folder.name
                }
                return true
            }
            // The folder was deleted elsewhere: free the slot.
            prefs.clearHomeSlot(location)
            textView.hint = textView.context.getString(R.string.app)
            textView.text = ""
            textView.setCompoundDrawables(null, null, null, null)
            return false
        }
        return setHomeAppText(
            textView,
            prefs.getHomeAppDisplayName(location),
            prefs.getAppPackage(location),
            prefs.getAppUser(location),
            prefs.getIsShortcut(location),
            prefs.getShortcutId(location)
        )
    }

    // Opens a folder placed on a home slot as a simple picker of its (installed) apps.
    private fun openHomeFolder(location: Int) {
        val folder = prefs.getFolder(prefs.getFolderIdAt(location)) ?: return
        if (folder.locked && !app.olauncher.helper.FolderLock.isUnlocked(folder)) {
            app.olauncher.helper.FolderLock.authenticate(requireActivity(), folder) {
                if (isAdded && view != null) openHomeFolder(location)
            }
            return
        }
        val ctx = requireContext()
        val launcherApps = ctx.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps

        data class Member(val label: String, val pkg: String, val userString: String)

        val members = folder.apps.mapNotNull { key ->
            val sep = key.lastIndexOf('|')
            if (sep <= 0) return@mapNotNull null
            val pkg = key.substring(0, sep)
            val userString = key.substring(sep + 1)
            if (!isPackageInstalled(ctx, pkg, userString)) return@mapNotNull null
            val user = getUserHandleFromString(ctx, userString)
            val resolved = try {
                launcherApps.getActivityList(pkg, user).firstOrNull()?.label?.toString()
            } catch (e: Exception) {
                null
            }
            var label = prefs.getAppRenameLabel(pkg).ifEmpty { resolved ?: pkg }
            val appKey = "$pkg|$userString"
            if (prefs.isAppLimited(appKey) && prefs.limitUntil(appKey) > System.currentTimeMillis()) {
                label = "$label ⏳︎"
            }
            Member(label, pkg, userString)
        }

        if (members.isEmpty()) {
            ctx.showToast(getString(R.string.folder_is_empty))
            return
        }
        val view = layoutInflater.inflate(R.layout.dialog_list_picker, null)
        val titleView = view.findViewById<TextView>(R.id.pickerTitle)
        val list = view.findViewById<LinearLayout>(R.id.pickerList)
        titleView.text = folder.name
        titleView.visibility = View.VISIBLE

        val dialog = AlertDialog.Builder(ctx)
            .setView(view)
            .create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val padV = 14.dpToPx()
        val padH = 10.dpToPx()
        val rippleBg = TypedValue().also {
            ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
        }.resourceId

        members.forEach { member ->
            val itemView = TextView(ctx).apply {
                text = member.label
                textSize = 18f
                FontHelper.applyTo(this)
                setTextColor(ctx.getColorFromAttr(R.attr.primaryColor))
                gravity = Gravity.CENTER_VERTICAL
                setPadding(padH, padV, padH, padV)
                setBackgroundResource(rippleBg)
                setOnClickListener {
                    dialog.dismiss()
                    launchApp(member.label, member.pkg, null, member.userString)
                }
            }
            list.addView(itemView)
        }
        dialog.show()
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

        val showIcons = prefs.showHomeIcons
        val onlyIcons = prefs.showHomeOnlyIcons
        androidx.core.view.ViewCompat.setStateDescription(textView, null)

        val key = "$packageName|$userHandle"
        val until = prefs.limitUntil(key)
        val remainingMs = until - System.currentTimeMillis()
        val isBanned = prefs.isAppLimited(key) && remainingMs > 0

        // Helper to bind the icon to the TextView
        fun bindIcon() {
            if (showIcons) {
                var icon: android.graphics.drawable.Drawable? = null
                if (isShortcut && shortcutId != null) {
                    icon = IconManager.getShortcutIcon(requireContext(), packageName, shortcutId, userHandle)
                }
                if (icon == null) {
                    icon = IconManager.getAppIcon(requireContext(), packageName, userHandle, textView.currentTextColor)
                }
                if (icon != null) {
                    val iconSize = (textView.textSize * 1.2).toInt()
                    icon.setBounds(0, 0, iconSize, iconSize)
                    textView.setCompoundDrawables(icon, null, null, null)
                    textView.compoundDrawablePadding = (8 * requireContext().resources.displayMetrics.density).toInt()
                } else {
                    textView.setCompoundDrawables(null, null, null, null)
                }
            } else {
                textView.setCompoundDrawables(null, null, null, null)
            }
        }

        // Helper to bind the text/label to the TextView
        fun bindText() {
            if (onlyIcons && showIcons) {
                textView.hint = null
                textView.text = if (isBanned) "⏳︎" else ""
            } else {
                textView.hint = textView.context.getString(R.string.app)
                if (isBanned) {
                    val minutes = (remainingMs / 60_000L).coerceAtLeast(1)
                    val timeStr = if (minutes >= 60) {
                        val hours = minutes / 60
                        val mins = minutes % 60
                        "${hours}h\u00A0${mins}m"
                    } else {
                        "${minutes}m"
                    }
                    textView.text = "$appName  ⏳︎\u00A0$timeStr"
                } else {
                    textView.text = appName
                }
            }
        }

        // If it's a shortcut, verify it still exists
        if (isShortcut) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
                textView.text = ""
                textView.setCompoundDrawables(null, null, null, null)
                return false
            }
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
                    bindIcon()
                    bindText()
                    return true
                }
                textView.hint = textView.context.getString(R.string.app)
                textView.text = ""
                textView.setCompoundDrawables(null, null, null, null)
                return false
            } catch (e: Exception) {
                e.printStackTrace()
                textView.hint = textView.context.getString(R.string.app)
                textView.text = ""
                textView.setCompoundDrawables(null, null, null, null)
                return false
            }
        }

        // Regular app check
        if (isPackageInstalled(requireContext(), packageName, userString)) {
            bindIcon()
            bindText()
            return true
        }
        textView.hint = textView.context.getString(R.string.app)
        textView.text = ""
        textView.setCompoundDrawables(null, null, null, null)
        return false
    }

    private fun hideHomeApps() = homeAppViews().forEach { it.visibility = View.GONE }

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
        if (prefs.getIsFolder(location)) {
            openHomeFolder(location)
            return
        }
        launchAppOrShortcut(
            appName = prefs.getAppName(location),
            packageName = prefs.getAppPackage(location),
            activityClassName = prefs.getAppActivityClassName(location),
            shortcutId = prefs.getShortcutId(location),
            isShortcut = prefs.getIsShortcut(location),
            userString = prefs.getAppUser(location)
        )
    }

    private var swipeFeedback: TextView? = null
    private var swipeLaunchPending = false

    private fun showSwipeLaunchFeedback(left: Boolean, appName: String, launch: () -> Unit) {
        if (swipeLaunchPending) return
        swipeLaunchPending = true
        val root = binding.mainLayout
        val feedback = TextView(requireContext()).apply {
            text = getString(R.string.swipe_opening, if (left) "←" else "→", appName)
            setTextColor(requireContext().getColorFromAttr(R.attr.primaryColor))
            setBackgroundResource(R.drawable.rounded_dialog_surface)
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(20.dpToPx(), 14.dpToPx(), 20.dpToPx(), 14.dpToPx())
            maxWidth = resources.displayMetrics.widthPixels - 48.dpToPx()
            importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_YES
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
            FontHelper.applyTo(this)
        }
        swipeFeedback?.let(root::removeView)
        swipeFeedback = feedback
        root.addView(feedback, FrameLayout.LayoutParams(-2, -2, Gravity.CENTER))
        feedback.translationX = (if (left) 18 else -18).dpToPx().toFloat()
        feedback.animate().translationX(0f).setDuration(180).start()
        // Give the confirmation a frame to draw before dispatching the launch.
        feedback.postOnAnimation {
            feedback.postOnAnimation {
                if (isResumed && swipeFeedback === feedback) launch()
            }
        }
        feedback.postDelayed({
            if (swipeFeedback === feedback) {
                root.removeView(feedback)
                swipeFeedback = null
                swipeLaunchPending = false
            }
        }, 1800)
    }

    private fun openSwipeRightApp() {
        if (!prefs.swipeRightEnabled) return
        showSwipeLaunchFeedback(left = false, appName = prefs.appNameSwipeRight) {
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
    }

    private fun openSwipeLeftApp() {
        if (!prefs.swipeLeftEnabled) return
        showSwipeLaunchFeedback(left = true, appName = prefs.appNameSwipeLeft) {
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

    private fun swipeDownAction() {
        when (prefs.swipeDownAction) {
            Constants.SwipeDownAction.SEARCH -> openSearch(requireContext())
            else -> expandNotificationDrawer(requireContext())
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
        WindowCompat.getInsetsController(requireActivity().window, requireActivity().window.decorView)
            .show(WindowInsetsCompat.Type.statusBars())
    }

    private fun hideStatusBar() {
        WindowCompat.getInsetsController(requireActivity().window, requireActivity().window.decorView)
            .hide(WindowInsetsCompat.Type.statusBars())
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
                if (reorderMode) return
                super.onSwipeLeft()
                openSwipeLeftApp()
            }

            override fun onSwipeRight() {
                if (reorderMode) return
                super.onSwipeRight()
                openSwipeRightApp()
            }

            override fun onSwipeUp() {
                if (reorderMode) return
                super.onSwipeUp()
                showAppList(Constants.FLAG_LAUNCH_APP)
            }

            override fun onSwipeDown() {
                if (reorderMode) return
                super.onSwipeDown()
                swipeDownAction()
            }

            override fun onLongClick() {
                if (reorderMode) return
                super.onLongClick()
                try {
                    findNavController().navigate(R.id.action_mainFragment_to_settingsFragment)
                    viewModel.firstOpen(false)
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            override fun onDoubleClick() {
                if (reorderMode) return
                super.onDoubleClick()
                if (!prefs.lockModeOn) return
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
                    binding.lock.performClick()
                else
                    lockPhone()
            }

            override fun onClick() {
                // A tap on empty space is the easy way out of reorder mode.
                if (reorderMode) {
                    exitReorderMode()
                    return
                }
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
                swipeDownAction()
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

    private fun shortcutIconViews(): List<ImageView> = listOf(
        binding.ivShortcut1, binding.ivShortcut2, binding.ivShortcut3,
        binding.ivShortcut4, binding.ivShortcut5, binding.ivShortcut6,
        binding.ivShortcut7, binding.ivShortcut8
    )

    private fun initShortcutIcons() {
        // Click listeners are dynamically bound to the bottom-aligned icon slots in populateShortcutIcons()
    }

    // ---------------------------------------------------------------------------------------------
    // Reorder mode: drag home apps and shortcut icons up/down to reorder them, with a subtle wiggle
    // that signals the home screen is in an editing state (à la classic launcher "jiggle" mode).
    // ---------------------------------------------------------------------------------------------

    private fun initReorder() {
        appsReorder = ReorderController(
            rows = homeAppViews(),
            onCommit = ::commitAppsOrder,
            onLift = ::liftRow,
            onDrop = ::dropRow,
        )
        iconsReorder = ReorderController(
            rows = shortcutIconViews(),
            onCommit = ::commitIconsOrder,
            onLift = ::liftRow,
            onDrop = ::dropRow,
        )
        binding.reorderDone.setOnClickListener { exitReorderMode() }

        reorderBackCallback = object : OnBackPressedCallback(false) {
            override fun handleOnBackPressed() = exitReorderMode()
        }.also { requireActivity().onBackPressedDispatcher.addCallback(viewLifecycleOwner, it) }
    }

    private fun enterReorderMode() {
        if (reorderMode || _binding == null) return
        reorderMode = true
        reorderHasChanges = false
        binding.firstRunTips.visibility = View.GONE
        binding.setDefaultLauncher.visibility = View.GONE
        binding.reorderDone.text = getString(R.string.reorder_done)
        binding.reorderDone.visibility = View.VISIBLE
        reorderBackCallback?.isEnabled = true
        requireContext().showToast(getString(R.string.reorder_mode_hint), Toast.LENGTH_LONG)
        binding.mainLayout.post { startReorderInteractions() }
    }

    private fun exitReorderMode(announce: Boolean = true) {
        if (!reorderMode) return
        reorderMode = false
        reorderBackCallback?.isEnabled = false
        appsReorder?.disable()
        iconsReorder?.disable()
        clearWiggle()
        (homeAppViews() + shortcutIconViews()).forEach(::resetTransforms)
        _binding?.reorderDone?.visibility = View.GONE
        // The controllers replaced the row touch listeners; restore the normal interactions.
        initSwipeTouchListener()
        initShortcutIcons()
        if (announce && reorderHasChanges) requireContext().showToast(getString(R.string.reorder_completed))
        reorderHasChanges = false
    }

    // (Re)arms wiggle + drag handling. Posted after layout so row tops/heights are valid.
    private fun startReorderInteractions() {
        if (!reorderMode || _binding == null) return
        applyWiggle()
        appsReorder?.enable()
        iconsReorder?.enable()
    }

    private fun refreshAndKeepReorder() {
        populateHomeScreen(false)
        if (reorderMode) binding.mainLayout.post { startReorderInteractions() }
    }

    // newOrder[destination] = source visible index. Slot N maps to home location N+1.
    private fun commitAppsOrder(newOrder: List<Int>) {
        val snapshot = newOrder.indices.map { prefs.readHomeSlot(it + 1) }
        newOrder.forEachIndexed { dest, src -> prefs.writeHomeSlot(dest + 1, snapshot[src]) }
        reorderHasChanges = true
        _binding?.reorderDone?.text = getString(R.string.reorder_save)
        refreshAndKeepReorder()
    }

    // newOrder[destination] = source visible index. Visible index maps 1:1 to icon slot.
    private fun commitIconsOrder(newOrder: List<Int>) {
        prefs.reorderIconSlots(newOrder)
        reorderHasChanges = true
        _binding?.reorderDone?.text = getString(R.string.reorder_save)
        refreshAndKeepReorder()
    }

    private fun liftRow(view: View) {
        stopWiggle(view)
        val isIcon = shortcutIconViews().contains(view)
        if (!isIcon) {
            val align = prefs.homeAlignment
            view.pivotX = when (align) {
                Gravity.START -> 0f
                Gravity.END -> view.width.toFloat()
                else -> view.width / 2f
            }
            view.pivotY = view.height / 2f
        }
        view.animate().scaleX(1.04f).scaleY(1.04f).alpha(0.95f).setDuration(120).start()
    }

    private fun dropRow(view: View) {
        view.animate().scaleX(1f).scaleY(1f).alpha(1f).setDuration(120).start()
        if (reorderMode) startWiggleFor(view)
    }

    private fun resetTransforms(view: View) {
        view.animate().cancel()
        view.rotation = 0f
        view.translationY = 0f
        view.translationZ = 0f
        view.scaleX = 1f
        view.scaleY = 1f
        view.alpha = 1f
    }

    private fun applyWiggle() {
        clearWiggle()
        // Text labels are wide, so a tiny angle already reads as a wiggle. Icons are small,
        // so the same angle would be invisible — they need a much wider, faster rotation to
        // clearly signal "you're editing, a tap won't open the app".
        homeAppViews().filter { it.isVisible }.forEach { startWiggle(it, WIGGLE_DEGREES_TEXT, WIGGLE_DURATION_TEXT) }
        shortcutIconViews().filter { it.isVisible }.forEach { startWiggle(it, WIGGLE_DEGREES_ICON, WIGGLE_DURATION_ICON) }
    }

    // Restarts the wiggle for a single view with the amplitude/speed proper to its type.
    private fun startWiggleFor(view: View) {
        val isIcon = shortcutIconViews().contains(view)
        if (isIcon) startWiggle(view, WIGGLE_DEGREES_ICON, WIGGLE_DURATION_ICON)
        else startWiggle(view, WIGGLE_DEGREES_TEXT, WIGGLE_DURATION_TEXT)
    }

    private fun startWiggle(view: View, degrees: Float, duration: Long) {
        if (wiggleAnimators.containsKey(view)) return
        val anim = ObjectAnimator.ofFloat(view, View.ROTATION, -degrees, degrees).apply {
            this.duration = duration
            repeatMode = ObjectAnimator.REVERSE
            repeatCount = ObjectAnimator.INFINITE
            startDelay = (0..120).random().toLong() // desync rows so the wiggle looks organic
            interpolator = AccelerateDecelerateInterpolator()
        }
        wiggleAnimators[view] = anim
        anim.start()
    }

    private fun stopWiggle(view: View) {
        wiggleAnimators.remove(view)?.cancel()
        view.rotation = 0f
    }

    private fun clearWiggle() {
        wiggleAnimators.values.forEach { it.cancel() }
        wiggleAnimators.clear()
        (homeAppViews() + shortcutIconViews()).forEach { it.rotation = 0f }
    }

    private fun populateShortcutIcons() {
        val enabled = prefs.shortcutIconsEnabled
        binding.shortcutIconsLayout.isVisible = enabled
        applyAppsPaddingForIcons()
        if (!enabled) return
        val count = prefs.homeShortcutIconsNum.coerceIn(1, Constants.SHORTCUT_COUNT)
        val appCount = prefs.homeAppsNum
        val maxCount = maxOf(count, appCount)
        val topGap = maxCount - count
        val textSizeScale = prefs.surfaceTextSizeScale(home = true)
        val iconScale = 1.0f + (textSizeScale - 1.0f) / 2.0f
        val targetWidth = (48 * iconScale).toInt().dpToPx()
        val targetPadding = (12 * iconScale).toInt().dpToPx()
        val rowHeight = calculateRowHeight(requireContext())
        
        shortcutIconViews().forEachIndexed { slot, imageView ->
            val location = slot + 1
            if (location <= maxCount) {
                val lp = imageView.layoutParams
                if (lp.width != targetWidth) {
                    lp.width = targetWidth
                }
                if (lp.height != rowHeight) {
                    lp.height = rowHeight
                }
                imageView.layoutParams = lp

                if (location <= topGap) {
                    imageView.visibility = View.INVISIBLE
                } else {
                    imageView.visibility = View.VISIBLE
                    val iconSlot = location - topGap - 1
                    val iconIndex = prefs.getShortcutIconIndex(iconSlot)
                        .coerceIn(ShortcutIcons.entries.indices)
                    imageView.setImageResource(ShortcutIcons.entries[iconIndex].drawable)
                    imageView.setPadding(targetPadding, targetPadding, targetPadding, targetPadding)
                    imageView.setOnClickListener { launchShortcutSlot(iconSlot) }
                    imageView.setOnLongClickListener {
                        showShortcutOptionsDialog(iconSlot)
                        true
                    }
                }
            } else {
                imageView.visibility = View.GONE
            }
        }
    }

    private fun widgetSpace(): WidgetSpace {
        val root = binding.mainLayout
        val containerParams = binding.widgetContainer.layoutParams as FrameLayout.LayoutParams
        val width = root.width - root.paddingLeft - root.paddingRight -
            containerParams.leftMargin - containerParams.rightMargin
        val parentBottom = root.height - root.paddingBottom
        val apps = binding.homeAppsLayout
        val icons = binding.shortcutIconsLayout
        val appsTop = homeAppViews().firstOrNull { it.isVisible }?.let { apps.top + it.top }
        val iconsTop = shortcutIconViews().firstOrNull { it.isVisible }
            ?.takeIf { icons.isVisible }?.let { icons.top + it.top }
        val gap = 12.dpToPx()
        val bottom = minOf(appsTop ?: parentBottom, iconsTop ?: parentBottom, parentBottom) - gap
        val top = maxOf(root.paddingTop, listOf(binding.dateTimeLayout, binding.tvScreenTime, binding.reorderDone)
            .filter { it.isVisible }.maxOfOrNull { it.bottom + gap } ?: 0)
        fun column(view: View) = WidgetHomeColumn(view.top, view.height, view.paddingTop, view.paddingBottom)
        val previous = widgetPickerState.home
        val shortcuts = if (icons.isVisible) column(icons) else previous?.shortcuts?.takeIf {
            previous.bottom == parentBottom
        } ?: column(apps)
        widgetPickerState.home = WidgetHomeSpace(width.coerceAtLeast(0), parentBottom, top, gap,
            calculateRowHeight(requireContext()), column(apps), shortcuts)
        return WidgetSpace(width.coerceAtLeast(0), (bottom - top).coerceAtLeast(0), parentBottom - bottom)
    }

    private data class WidgetSpace(val width: Int, val height: Int, val bottomMargin: Int)

    private fun positionWidget() {
        val b = _binding ?: return
        val container = b.widgetContainer
        if (b.mainLayout.width == 0 || b.mainLayout.height == 0) return
        val space = widgetSpace()
        if (!container.isVisible) {
            widgetPickerState.placed = null
            return
        }
        val hostView = container.getChildAt(0) as? AppWidgetHostView ?: return
        val info = hostView.appWidgetInfo ?: return
        val params = container.layoutParams as FrameLayout.LayoutParams
        prefs.adoptRestoredWidgetSize(hostView.appWidgetId)
        val saved = prefs.widgetSize.split(':')
        val hasSavedSize = saved.size == 3 && saved[0].toIntOrNull() == hostView.appWidgetId
        val (widthRange, heightRange) = widgetSizeRanges(hostView, info, space)
        val fixed = info.resizeMode == AppWidgetProviderInfo.RESIZE_NONE && info.minWidth > 0 && info.minHeight > 0
        val width: Int
        val height: Int
        if (fixed) {
            width = info.minWidth + hostView.paddingLeft + hostView.paddingRight
            height = info.minHeight + hostView.paddingTop + hostView.paddingBottom
        } else {
            width = widgetDimension(widthRange, space.width, space.width, saved.getOrNull(1), hasSavedSize)
            height = widgetDimension(heightRange, info.minHeight.coerceAtLeast(MIN_WIDGET_HEIGHT_DP.dpToPx()),
                space.height, saved.getOrNull(2), hasSavedSize)
        }

        // Fixed widgets render at their declared size. Scale the resulting view uniformly
        // if the user has already placed one and the available space is now smaller.
        val scale = if (fixed) minOf(1f, space.width.toFloat() / width, space.height.toFloat() / height) else 1f
        val displayedHeight = (height * scale).toInt()
        val containerHeight = if (fixed) displayedHeight else FrameLayout.LayoutParams.WRAP_CONTENT
        if (params.bottomMargin != space.bottomMargin || params.height != containerHeight) {
            params.bottomMargin = space.bottomMargin
            params.height = containerHeight
            container.layoutParams = params
        }
        hostView.pivotX = width / 2f
        hostView.pivotY = height.toFloat()
        hostView.scaleX = scale
        hostView.scaleY = scale
        widgetPickerState.placed = PlacedWidgetSize(hostView.appWidgetId, (width * scale).toInt(), displayedHeight)
        val current = hostView.layoutParams as? FrameLayout.LayoutParams
        val gravity = Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL
        if (current?.width == width && current.height == height && current.gravity == gravity) return

        hostView.layoutParams = FrameLayout.LayoutParams(width, height, gravity)
        if (width > 0 && height > 0) {
            val widthDp = widgetPxToDp(width)
            val heightDp = widgetPxToDp(height)
            try {
                hostView.updateAppWidgetSize(Bundle(), widthDp, heightDp, widthDp, heightDp)
            } catch (e: RuntimeException) {
                Log.w(WIDGET_TAG, "Could not update widget size for id=${hostView.appWidgetId}", e)
            }
        }
    }

    private fun widgetDimension(range: IntRange, default: Int, available: Int, saved: String?, useSaved: Boolean): Int {
        if (range.isEmpty()) return default.coerceAtMost(available)
        val stored = saved?.toIntOrNull()?.takeIf { useSaved }
        val preferred = when {
            stored == WIDGET_FILL_AVAILABLE -> range.last
            stored != null && stored > 0 -> stored.dpToPx()
            else -> default
        }
        return preferred.coerceIn(range)
    }

    private fun widgetSizeRanges(
        hostView: AppWidgetHostView,
        info: AppWidgetProviderInfo,
        space: WidgetSpace,
    ): Pair<IntRange, IntRange> {
        val horizontalPadding = hostView.paddingLeft + hostView.paddingRight
        val verticalPadding = hostView.paddingTop + hostView.paddingBottom
        val maxWidth = if (Build.VERSION.SDK_INT >= 31) info.maxResizeWidth else 0
        val maxHeight = if (Build.VERSION.SDK_INT >= 31) info.maxResizeHeight else 0
        fun range(axis: Int, min: Int, default: Int, max: Int, padding: Int, available: Int): IntRange {
            if (info.resizeMode and axis == 0) return IntRange.EMPTY
            val minimum = minimumWidgetDimension(info, axis, default, min)
            val limit = if (max > 0 && max >= default) minOf(available, max + padding) else available
            return (minimum + padding).coerceAtLeast(1)..limit
        }
        return range(AppWidgetProviderInfo.RESIZE_HORIZONTAL, info.minResizeWidth, info.minWidth,
            maxWidth, horizontalPadding, space.width) to
            range(AppWidgetProviderInfo.RESIZE_VERTICAL, info.minResizeHeight, info.minHeight,
                maxHeight, verticalPadding, space.height)
    }

    private fun widgetPxToDp(px: Int) = (px / resources.displayMetrics.density).roundToInt()

    private fun showWidgetResize(hostView: AppWidgetHostView): Boolean {
        if (reorderMode || widgetResizeDialog?.isShowing == true) return false
        val info = hostView.appWidgetInfo ?: return false
        val (widthRange, heightRange) = widgetSizeRanges(hostView, info, widgetSpace())
        val canResizeWidth = !widthRange.isEmpty() && widthRange.first < widthRange.last
        val canResizeHeight = !heightRange.isEmpty() && heightRange.first < heightRange.last
        val context = requireContext()
        val content = app.olauncher.databinding.DialogWidgetResizeBinding.inflate(layoutInflater)
        val controls = content.widgetResizeControls
        fun addSlider(title: Int, range: IntRange, current: Int): SeekBar {
            val label = TextView(context).apply {
                setTextAppearance(R.style.TextSmall)
                typeface = content.widgetResizeCancel.typeface
            }
            controls.addView(label)
            return androidx.appcompat.widget.AppCompatSeekBar(context).apply {
                minimumHeight = 48.dpToPx()
                max = range.last - range.first
                progress = current.coerceIn(range) - range.first
                fun updateLabel(value: Int) {
                    label.text = getString(title, range.first + value)
                    contentDescription = label.text
                }
                updateLabel(progress)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(bar: SeekBar, value: Int, fromUser: Boolean) = updateLabel(value)
                    override fun onStartTrackingTouch(bar: SeekBar) = Unit
                    override fun onStopTrackingTouch(bar: SeekBar) = Unit
                })
                controls.addView(this)
            }
        }
        val width = if (canResizeWidth) addSlider(R.string.widget_resize_width, widthRange, hostView.width) else null
        val height = if (canResizeHeight) addSlider(R.string.widget_resize_height, heightRange, hostView.height) else null
        prefs.adoptRestoredWidgetSize(hostView.appWidgetId)
        val saved = prefs.widgetSize.split(':')
        val previousSize = saved.takeIf { it.size == 3 && it[0].toIntOrNull() == hostView.appWidgetId }
        fun saveSize() {
            if (hostView.appWidgetId != prefs.widgetId) return
            val newWidth = width?.let { widgetPxToDp(widthRange.first + it.progress) }
                ?: previousSize?.get(1)?.toIntOrNull() ?: 0
            val newHeight = if (height != null && height.progress == height.max) WIDGET_FILL_AVAILABLE else {
                height?.let { widgetPxToDp(heightRange.first + it.progress) }
                    ?: previousSize?.get(2)?.toIntOrNull() ?: 0
            }
            prefs.widgetSize = "${hostView.appWidgetId}:$newWidth:$newHeight"
            positionWidget()
        }
        val dialog = AlertDialog.Builder(context).setView(content.root).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        content.widgetResizeApply.setOnClickListener {
            saveSize()
            dialog.dismiss()
        }
        content.widgetResizeChange.setOnClickListener {
            dialog.dismiss()
            findNavController().navigate(R.id.action_mainFragment_to_settingsFragment,
                bundleOf("openWidgetPicker" to true, "widgetPickerFromHome" to true))
        }
        content.widgetResizeCancel.setOnClickListener { dialog.dismiss() }
        widgetResizeDialog = dialog
        dialog.show()
        return true
    }

    private fun launchShortcutSlot(slot: Int) {
        if (reorderMode) return
        val packageName = prefs.getShortcutTargetPackage(slot)
        if (packageName.isNotEmpty()) {
            launchApp(
                appName = prefs.getShortcutTargetLabel(slot).ifEmpty { getString(R.string.app) },
                packageName = packageName,
                activityClassName = prefs.getShortcutTargetClassName(slot),
                userString = prefs.getShortcutTargetUser(slot)
            )
            return
        }
        when (prefs.getShortcutDefaultAction(slot)) {
            Constants.SHORTCUT_ACTION_BROWSER -> openBrowserApp(requireContext())
            Constants.SHORTCUT_ACTION_GALLERY -> openGalleryApp(requireContext())
            Constants.SHORTCUT_ACTION_CAMERA -> openCameraApp(requireContext())
            Constants.SHORTCUT_ACTION_MESSAGING -> openMessagingApp(requireContext())
            Constants.SHORTCUT_ACTION_DIALER -> openDialerApp(requireContext())
            Constants.SHORTCUT_ACTION_SETTINGS -> openOlauncherSettings()
        }
    }

    private fun openOlauncherSettings() {
        try {
            findNavController().navigate(R.id.action_mainFragment_to_settingsFragment)
            viewModel.firstOpen(false)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun showShortcutOptionsDialog(slot: Int) {
        if (reorderMode) return
        val ctx = requireContext()
        val view = layoutInflater.inflate(R.layout.dialog_list_picker, null)
        val list = view.findViewById<LinearLayout>(R.id.pickerList)
        val dialog = AlertDialog.Builder(ctx).setView(view).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        val padV = 14.dpToPx()
        val padH = 10.dpToPx()
        val rippleBg = TypedValue().also {
            ctx.theme.resolveAttribute(android.R.attr.selectableItemBackground, it, true)
        }.resourceId

        val items = arrayOf(
            getString(R.string.change_app),
            getString(R.string.change_icon),
            getString(R.string.reset_to_default)
        )

        for (i in items.indices) {
            val row = TextView(ctx).apply {
                text = items[i]
                textSize = 18f
                FontHelper.applyTo(this)
                setTextColor(ctx.getColorFromAttr(R.attr.primaryColor))
                gravity = Gravity.CENTER_VERTICAL
                setPadding(padH, padV, padH, padV)
                setBackgroundResource(rippleBg)

                val iconRes = when (i) {
                    0 -> R.drawable.ic_sc_grid
                    1 -> R.drawable.ic_sc_image
                    else -> R.drawable.ic_delete
                }
                val iconDrawable = ContextCompat.getDrawable(ctx, iconRes)?.mutate()?.apply {
                    setTint(ctx.getColorFromAttr(R.attr.primaryColor))
                }
                setCompoundDrawablesWithIntrinsicBounds(iconDrawable, null, null, null)
                compoundDrawablePadding = 12.dpToPx()

                setOnClickListener {
                    dialog.dismiss()
                    when (i) {
                        0 -> showAppList(Constants.FLAG_SET_SHORTCUT_ICON_1 + slot)
                        1 -> showIconPickerDialog(slot)
                        2 -> {
                            prefs.resetShortcutIcon(slot)
                            populateShortcutIcons()
                        }
                    }
                }
            }
            list.addView(
                row,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                ).apply { topMargin = 2.dpToPx() }
            )
        }
        dialog.show()
    }

    private fun showIconPickerDialog(slot: Int) {
        showShortcutIconPicker(layoutInflater, prefs.getShortcutIconIndex(slot)) { iconIndex ->
            prefs.setShortcutIconIndex(slot, iconIndex)
            populateShortcutIcons()
        }
    }

    private fun finalizePendingWidget() {
        val pending = prefs.pendingWidgetId
        if (pending == -1) return
        val mgr = appWidgetManager ?: return
        if (mgr.getAppWidgetInfo(pending) != null) {
            val old = prefs.widgetId
            if (old != -1 && old != pending) try { appWidgetHost?.deleteAppWidgetId(old) } catch (_: Exception) {}
            prefs.widgetId = pending
            Log.d(WIDGET_TAG, "finalizePendingWidget: adopted bound id=$pending (dropped Settings result)")
        } else {
            try { appWidgetHost?.deleteAppWidgetId(pending) } catch (_: Exception) {}
            Log.d(WIDGET_TAG, "finalizePendingWidget: id=$pending never bound, discarded")
        }
        prefs.pendingWidgetId = -1
    }

    private fun renderWidget() {
        val binding = _binding ?: return
        val container = binding.widgetContainer
        val manager = appWidgetManager
        val host = appWidgetHost
        var id = prefs.widgetId

        if (manager == null || host == null || !prefs.widgetEnabled) {
            container.removeAllViews()
            container.isVisible = false
            return
        }

        val pkg = prefs.widgetProviderPackage
        val cls = prefs.widgetProviderClass

        if (id != -1 && manager.getAppWidgetInfo(id) == null) {
            Log.w(WIDGET_TAG, "renderWidget: id=$id has no provider info -> clearing invalid id")
            try { host.deleteAppWidgetId(id) } catch (_: Exception) {}
            id = -1
            prefs.widgetId = -1
        }

        if (id == -1 && pkg.isNotEmpty() && cls.isNotEmpty()) {
            try {
                val newId = host.allocateAppWidgetId()
                val component = android.content.ComponentName(pkg, cls)
                val success = manager.bindAppWidgetIdIfAllowed(newId, component)
                if (success) {
                    prefs.widgetId = newId
                    id = newId
                    Log.d(WIDGET_TAG, "renderWidget: automatically re-bound widget provider $component to id=$newId")
                } else {
                    host.deleteAppWidgetId(newId)
                    Log.w(WIDGET_TAG, "renderWidget: failed to automatically bind widget provider $component (permission not granted)")
                }
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }

        if (id == -1) {
            container.removeAllViews()
            container.isVisible = false
            return
        }

        val info = manager.getAppWidgetInfo(id)
        if (info == null) {
            container.removeAllViews()
            container.isVisible = false
            return
        }
        try {
            val appContext = requireContext().applicationContext
            val hostView = container.bindWidgetHostView(id, info) {
                host.createView(appContext, id, info)
            }

            hostView.setOnLongClickListener(
                View.OnLongClickListener { showWidgetResize(hostView) }
            )
            hostView.outlineProvider = object : android.view.ViewOutlineProvider() {
                override fun getOutline(view: View, outline: android.graphics.Outline) {
                    outline.setRoundRect(view.paddingLeft, view.paddingTop,
                        view.width - view.paddingRight, view.height - view.paddingBottom, 6.dpToPx().toFloat())
                }
            }
            hostView.clipToOutline = true
            hostView.isLongClickable = true
            container.isVisible = true
            container.post { positionWidget() }
        } catch (e: Exception) {
            Log.e(WIDGET_TAG, "renderWidget: createView failed for id=$id", e)
            container.removeAllViews()
            container.isVisible = false
        }
    }

    override fun onDestroyView() {
        swipeFeedback?.animate()?.cancel()
        swipeFeedback?.let { binding.mainLayout.removeView(it) }
        swipeFeedback = null
        swipeLaunchPending = false
        widgetResizeDialog?.dismiss()
        widgetResizeDialog = null
        binding.mainLayout.viewTreeObserver.removeOnGlobalLayoutListener(widgetLayoutListener)
        super.onDestroyView()
        clearWiggle()
        reorderMode = false
        appsReorder = null
        iconsReorder = null
        _binding = null
    }

    companion object {
        private const val WIDGET_TAG = "BLWidget"
        private const val WIDGET_FILL_AVAILABLE = -1
        private const val MIN_WIDGET_HEIGHT_DP = 72

        // Wiggle amplitude/speed: subtle for wide text labels, pronounced for small icons.
        private const val WIGGLE_DEGREES_TEXT = 1.4f
        private const val WIGGLE_DURATION_TEXT = 130L
        private const val WIGGLE_DEGREES_ICON = 7f
        private const val WIGGLE_DURATION_ICON = 110L
    }
}
