package app.olauncher.ui

import android.Manifest
import android.app.Activity
import android.app.Dialog
import android.app.TimePickerDialog
import android.app.admin.DevicePolicyManager
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.drawable.InsetDrawable
import android.os.Build
import android.os.Bundle
import android.os.Process
import android.provider.DocumentsContract
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowInsets
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import app.olauncher.helper.IconPackDialogs
import app.olauncher.helper.IconPackInstaller
import app.olauncher.helper.InstalledIconPacks
import androidx.appcompat.app.AlertDialog
import androidx.core.graphics.drawable.toDrawable
import androidx.core.net.toUri
import androidx.core.os.LocaleListCompat
import androidx.core.os.bundleOf
import androidx.core.view.isVisible
import androidx.core.widget.doAfterTextChanged
import app.olauncher.helper.DeviceSettings
import androidx.fragment.app.Fragment
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.fragment.findNavController
import app.olauncher.BuildConfig
import app.olauncher.MainViewModel
import app.olauncher.R
import app.olauncher.data.Constants
import app.olauncher.data.Prefs
import app.olauncher.databinding.DialogWallpaperRotationBinding
import app.olauncher.databinding.FragmentSettingsBinding
import app.olauncher.helper.IconManager
import app.olauncher.helper.ContactsHelper
import app.olauncher.helper.FontHelper
import app.olauncher.helper.animateAlpha
import app.olauncher.helper.appUsagePermissionGranted
import app.olauncher.helper.dpToPx
import app.olauncher.helper.getAppLabel
import app.olauncher.helper.getColorFromAttr
import app.olauncher.helper.isAccessServiceEnabled
import app.olauncher.helper.isCountryIn
import app.olauncher.helper.isOlauncherDefault
import app.olauncher.helper.openAppInfo
import app.olauncher.helper.openUrl
import app.olauncher.helper.rateApp
import app.olauncher.helper.scrimColor
import app.olauncher.helper.themedSurfaceOpacity
import app.olauncher.helper.shareApp
import app.olauncher.helper.showToast
import app.olauncher.listener.DeviceAdmin
import java.util.Calendar

class SettingsFragment : Fragment(), View.OnClickListener, View.OnLongClickListener {

    private lateinit var prefs: Prefs
    private lateinit var viewModel: MainViewModel
    private lateinit var deviceManager: DevicePolicyManager
    private lateinit var componentName: ComponentName

    private var _binding: FragmentSettingsBinding? = null
    private val binding get() = _binding!!
    private var settingsSearch: SettingsSearch? = null
    private var fontEditor: Dialog? = null



    private var wallpaperDialog: Dialog? = null
    private var wallpaperPanel: DialogWallpaperRotationBinding? = null
    private var enableWallpaperAfterPicker = false

    private val wallpaperFolderPicker = registerWallpaperFolderPicker(evening = false)
    private val wallpaperEveningFolderPicker = registerWallpaperFolderPicker(evening = true)

    private fun registerWallpaperFolderPicker(evening: Boolean) =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val enableOnSelection = !evening && enableWallpaperAfterPicker
            if (!evening) enableWallpaperAfterPicker = false
            if (result.resultCode != Activity.RESULT_OK) return@registerForActivityResult
            val uri = result.data?.data ?: return@registerForActivityResult
            try {
                requireContext().contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (e: SecurityException) {
                requireContext().showToast(getString(R.string.wallpaper_folder_access_failed))
                return@registerForActivityResult
            }
            if (enableOnSelection) prefs.dailyWallpaper = true
            setWallpaperFolder(uri.toString(), evening)
            if (wallpaperPanel == null && _binding != null) showWallpaperOptions()
        }

    private val enableAdminLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                prefs.lockModeOn = true
                if (_binding != null) populateLockSettings()
            }
        }


    private lateinit var appWidgetManager: AppWidgetManager
    private lateinit var appWidgetHost: AppWidgetHost
    private var pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID

    private fun resultWidgetId(result: androidx.activity.result.ActivityResult): Int {
        val fromData = result.data?.getIntExtra(
            AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID
        ) ?: AppWidgetManager.INVALID_APPWIDGET_ID
        return if (fromData != AppWidgetManager.INVALID_APPWIDGET_ID) fromData else pendingWidgetId
    }

    private val configureWidgetLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val id = resultWidgetId(result)
            Log.d(WIDGET_TAG, "configure result: code=${result.resultCode} id=$id")
            if (result.resultCode == Activity.RESULT_OK && id != AppWidgetManager.INVALID_APPWIDGET_ID)
                setWidget(id)
            else {
                discardPendingWidget(id)
            }
        }

    private val bindWidgetLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val id = resultWidgetId(result)
            Log.d(WIDGET_TAG, "bind-permission result: code=${result.resultCode} id=$id")
            if (result.resultCode == Activity.RESULT_OK && id != AppWidgetManager.INVALID_APPWIDGET_ID)
                afterWidgetBound(id)
            else {
                discardPendingWidget(id)
            }
        }

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = FragmentSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        iconPackInstaller.restore(savedInstanceState)
        // onDestroy can run for a restored fragment before it ever creates a view.
        // Initialize this activity-scoped dependency before any lifecycle callback
        // that may use it, rather than waiting for onViewCreated.
        viewModel = ViewModelProvider(requireActivity())[MainViewModel::class.java]
    }

    override fun onResume() {
        super.onResume()
        settingsSearch?.filter("")
        val wasScreenTimeOn = binding.screenTimeAlignmentRow.isVisible
        populateScreenTimeOnOff()
        val isScreenTimeOn = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && requireContext().appUsagePermissionGranted()
        if (!wasScreenTimeOn && isScreenTimeOn) {
            val clockOn = prefs.dateTimeVisibility != Constants.DateTime.OFF
            if (clockOn && prefs.screenTimeAlignment == prefs.clockAlignment) {
                prefs.screenTimeAlignment = firstFreeAlignment(prefs.clockAlignment)
            }
        }
        populateAlignment()
        populateClockCalendarApps()
        populateIconsSettings()
        if (reopenFontEditor) {
            reopenFontEditor = false
            // Resume the staged draft after the importer updates the shared custom file.
            editFontAppearance()
        }
        refreshGestureStatus()
        binding.root.postDelayed({
            if (_binding != null) {
                val currentQuery = binding.settingsSearch.text.toString()
                settingsSearch?.filter("")
                refreshGestureStatus()
                if (currentQuery.isNotBlank()) settingsSearch?.filter(currentQuery)
            }
        }, 500)
        if (reopenIconPackChooser) {
            reopenIconPackChooser = false
            chooseIconPack()
        }
        val query = binding.settingsSearch.text.toString()
        if (query.isNotBlank()) binding.settingsNoResults.isVisible = settingsSearch?.filter(query) == 0
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        super.onViewCreated(view, savedInstanceState)
        val appContext = requireContext().applicationContext
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) { InstalledIconPacks.available(appContext) }
        enableWallpaperAfterPicker = savedInstanceState?.getBoolean("enableWallpaperAfterPicker") == true
        reopenIconPackChooser = savedInstanceState?.getBoolean("reopenIconPackChooser") == true
        savedInstanceState?.getBundle("pendingFontDraft")?.let {
            pendingFontDraft = FontAppearance(it.getString("settingsFamily").orEmpty(),
                it.getString("homeFamily").orEmpty(), it.getString("drawerFamily").orEmpty(),
                it.getBoolean("linked"), it.getFloat("settingsScale"), it.getFloat("homeScale"), it.getFloat("drawerScale"))
            reopenFontEditor = true
        }
        savedInstanceState?.let {
            pendingWidgetId = it.getInt(KEY_PENDING_WIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        }
        prefs = Prefs(requireContext())
        binding.settingsClose.setOnClickListener {
            val keyboard = requireContext().getSystemService(Context.INPUT_METHOD_SERVICE) as android.view.inputmethod.InputMethodManager
            keyboard.hideSoftInputFromWindow(binding.settingsSearch.windowToken, 0)
            findNavController().popBackStack(R.id.mainFragment, false)
        }
        androidx.core.view.ViewCompat.setOnApplyWindowInsetsListener(binding.root) { root, insets ->
            SettingsInsets.apply(root, insets)
            insets
        }
        androidx.core.view.ViewCompat.requestApplyInsets(binding.root)
        viewModel.isOlauncherDefault()

        deviceManager = requireContext().getSystemService(Context.DEVICE_POLICY_SERVICE) as DevicePolicyManager
        componentName = ComponentName(requireContext(), DeviceAdmin::class.java)
        checkAdminPermission()

        appWidgetManager = AppWidgetManager.getInstance(requireContext())
        appWidgetHost = AppWidgetHost(requireContext().applicationContext, Constants.WIDGET_HOST_ID)

        binding.homeAppsNum.text = prefs.homeAppsNum.toString()
        populateKeyboardText()
        populateWallpaperSource()
        populateScreenTimeOnOff()
        populateLockSettings()
        // Home button for recents feature disabled
        // populateHomeButtonRecents()
        populateAlignment()
        populateStatusBar()
        populateSwipeApps()
        populateSwipeDownAction()
        populateWidget()
        populateIconsSettings()
        populateClockCalendarApps()
        initClickListeners()
        initObservers()
        binding.reliabilitySummary.setOnClickListener {
            showMessageDialog(R.string.background_access_short, R.string.background_access_message, R.string.close)
        }
        binding.accessibilityShortcut.setOnClickListener { app.olauncher.helper.AccessibilityConsent.openSettings(requireContext()) }
        binding.restrictedSettingsShortcut.setOnClickListener {
            showMessageDialog(R.string.restricted_settings, R.string.restricted_settings_message,
                R.string.app_info_settings, R.string.close) { DeviceSettings.appInfo(requireContext()) }
        }
        binding.batteryShortcut.setOnClickListener {
            DeviceSettings.battery(requireContext())
        }
        binding.autostartShortcut.isVisible = DeviceSettings.isXiaomi()
        binding.autostartShortcut.setOnClickListener {
            DeviceSettings.autostart(requireContext())
        }
        binding.appInfoShortcut.setOnClickListener { DeviceSettings.appInfo(requireContext()) }
        binding.xiaomiNavigationCard.isVisible = DeviceSettings.isXiaomi() && Build.VERSION.SDK_INT >= 29
        binding.navigationShortcut.isVisible = true
        binding.xiaomiGestures.isVisible = DeviceSettings.isXiaomi() && Build.VERSION.SDK_INT >= 29
        binding.gestureStatus.isVisible = binding.xiaomiGestures.isVisible
        binding.xiaomiGestures.isChecked = prefs.xiaomiGestures
        binding.gestureStatus.setOnClickListener {
            showMessageDialog(R.string.xiaomi_gesture_help, R.string.xiaomi_gestures_message, R.string.close)
        }
        binding.xiaomiGestures.setOnClickListener {
            if (binding.xiaomiGestures.isChecked) {
                if (app.olauncher.helper.AccessibilityConsent.needsSetup(requireContext())) {
                    binding.xiaomiGestures.isChecked = false
                    com.google.android.material.snackbar.Snackbar.make(binding.root,
                        R.string.navigation_accessibility_required, 2000).show()
                    return@setOnClickListener
                }
                prefs.xiaomiGestures = true
                refreshGestureStatus()
            } else {
                if (gestureNavigationSelected()) {
                    binding.xiaomiGestures.isChecked = true
                    showMessageDialog(R.string.xiaomi_gestures, R.string.restore_buttons_before_disable,
                        R.string.navigation_settings, R.string.close) { DeviceSettings.navigation(requireContext()) }
                    return@setOnClickListener
                }
                prefs.xiaomiGestures = false
                refreshGestureStatus()
            }
        }
        binding.navigationShortcut.setOnClickListener {
            if (DeviceSettings.isXiaomi() && Build.VERSION.SDK_INT >= 29 &&
                app.olauncher.helper.AccessibilityConsent.needsSetup(requireContext())) {
                com.google.android.material.snackbar.Snackbar.make(binding.root,
                    R.string.navigation_accessibility_required, 2000).show()
                return@setOnClickListener
            }
            if (DeviceSettings.isXiaomi() && Build.VERSION.SDK_INT >= 29) {
                prefs.xiaomiGestures = true
                refreshGestureStatus()
            }
            DeviceSettings.navigation(requireContext())
        }
        binding.settingsBuildVersion.text = getString(
            R.string.settings_build_version,
            getString(R.string.app_name),
            BuildConfig.VERSION_NAME,
            BuildConfig.VERSION_CODE,
            BuildConfig.BUILD_TYPE,
        )
        binding.fontAppearanceRow.contentDescription = getString(R.string.font_appearance) + ": " + getString(R.string.font) + ", " + getString(R.string.text_size)
        settingsSearch = SettingsSearch(requireContext(), binding.scrollLayout)
        binding.settingsSearch.doAfterTextChanged { query ->
            val count = settingsSearch?.filter(query.toString()) ?: 0
            binding.settingsNoResults.isVisible = query?.isNotBlank() == true && count == 0
            binding.scrollView.scrollTo(0, 0)
        }

        if (arguments?.getBoolean("openWidgetPicker") == true) {
            arguments?.remove("openWidgetPicker")
            binding.root.post { if (_binding != null) startWidgetPick() }
        }

        val savedScrollY = prefs.settingsScrollY
        if (savedScrollY > 0) {
            prefs.settingsScrollY = 0
            binding.scrollView.post {
                binding.scrollView.scrollTo(0, savedScrollY)
            }
        }
    }

    private fun gestureNavigationSelected(): Boolean {
        return app.olauncher.helper.GestureNavigationMode.isGestural(requireContext())
    }

    private fun refreshGestureStatus() {
        if (_binding == null) return
        val query = binding.settingsSearch.text.toString()
        // Update conditional rows in the unfiltered layout, then reapply the
        // query so a status refresh cannot reveal unrelated setup controls.
        if (query.isNotBlank()) settingsSearch?.filter("")
        binding.xiaomiGestures.isChecked = prefs.xiaomiGestures
        binding.gestureStatus.setText(R.string.xiaomi_gesture_help)
        val batteryUnrestricted = DeviceSettings.batteryUnrestricted(requireContext())
        fun step(view: TextView, number: Int, title: Int, completed: Boolean?) {
            view.setDetectedStatus(getString(R.string.setup_step_label, number, getString(title)), completed)
        }
        step(binding.accessibilityShortcut, 1, R.string.accessibility_features, null)
        step(binding.restrictedSettingsShortcut, 2, R.string.restricted_settings, null)
        step(binding.batteryShortcut, 3, R.string.battery_settings, batteryUnrestricted)
        step(binding.autostartShortcut, 4, R.string.autostart_settings, DeviceSettings.autostartAllowed(requireContext()))
        binding.navigationShortcut.setText(R.string.navigation_mode_action)
        binding.navigationShortcut.alpha = if (DeviceSettings.isXiaomi() && Build.VERSION.SDK_INT >= 29 &&
            app.olauncher.helper.AccessibilityConsent.needsSetup(requireContext())) 0.5f else 1f
        if (query.isNotBlank()) settingsSearch?.filter(query)
    }

    override fun onClick(view: View) {
        val searchQuery = binding.settingsSearch.text.toString()
        if (searchQuery.isNotBlank()) settingsSearch?.filter("")
        binding.swipeDownSelectLayout.visibility = View.GONE

        when (view.id) {
            R.id.olauncherHiddenApps -> showHiddenApps()
            R.id.lockApps -> showLockApps()
            R.id.limitApps -> showLimitApps()
            R.id.backupRestoreSettings -> findNavController().navigate(R.id.action_settingsFragment_to_backupRestoreFragment)
            R.id.resetSettings -> resetSettingsToDefault()
            R.id.screenTimeSwitch -> {
                viewModel.showDialog.postValue(Constants.Dialog.DIGITAL_WELLBEING)
                populateScreenTimeOnOff()
            }
            R.id.setLauncher -> viewModel.resetLauncherLiveData.call()
            R.id.toggleLock -> toggleLockMode()
            // Home button for recents feature disabled
            // R.id.homeButtonRecents -> toggleHomeButtonRecents()
            R.id.autoShowKeyboard -> toggleKeyboardText()
            R.id.dailyWallpaper -> showWallpaperOptions()
            R.id.alignHomeLeft -> updateHomeHorizontalAlignment(Gravity.START)
            R.id.alignHomeCenter -> updateHomeHorizontalAlignment(Gravity.CENTER)
            R.id.alignHomeRight -> updateHomeHorizontalAlignment(Gravity.END)

            R.id.alignScreenTimeLeft -> updateScreenTimeAlignment(Gravity.START)
            R.id.alignScreenTimeCenter -> updateScreenTimeAlignment(Gravity.CENTER)
            R.id.alignScreenTimeRight -> updateScreenTimeAlignment(Gravity.END)
            R.id.alignIconsLeft -> updateIconsAlignment(Gravity.START)
            R.id.alignIconsCenter -> updateIconsAlignment(Gravity.CENTER)
            R.id.alignIconsRight -> updateIconsAlignment(Gravity.END)
            R.id.reorderItems -> startReorderMode()
            R.id.statusBar -> toggleStatusBar()
            R.id.switchDrawerIcons -> toggleDrawerIcons()
            R.id.switchHomeIcons -> toggleHomeIcons()
            R.id.switchHomeOnlyIcons -> toggleHomeOnlyIcons()
            R.id.switchColorfulIcons -> toggleColorfulIcons()
            R.id.iconPack -> chooseIconPack()
            R.id.clockAppearanceRow -> editClockAppearance()
            R.id.clockAppRow -> showAppListIfEnabled(Constants.FLAG_SET_CLOCK_APP)
            R.id.calendarAppRow -> showAppListIfEnabled(Constants.FLAG_SET_CALENDAR_APP)
            R.id.fontAppearanceRow -> editFontAppearance()
            R.id.actionAccessibility -> openAccessibilityService()
            R.id.closeAccessibility -> toggleAccessibilityVisibility(false)
            R.id.notWorking -> {
                toggleAccessibilityVisibility(false)
                showMessageDialog(
                    R.string.gesture_help_title, R.string.gesture_help_message,
                    R.string.open_accessibility_settings, R.string.close
                ) { app.olauncher.helper.AccessibilityConsent.openSettings(requireContext()) }
            }
            R.id.widgetEnabled -> toggleWidget()
            R.id.widgetChooseRow -> startWidgetPick()

            R.id.tvGestures -> binding.flSwipeDown.visibility = View.VISIBLE

            R.id.swipeLeftApp -> showAppListIfEnabled(Constants.FLAG_SET_SWIPE_LEFT_APP)
            R.id.swipeRightApp -> showAppListIfEnabled(Constants.FLAG_SET_SWIPE_RIGHT_APP)
            R.id.swipeDownAction -> binding.swipeDownSelectLayout.visibility = View.VISIBLE
            R.id.notifications -> updateSwipeDownAction(Constants.SwipeDownAction.NOTIFICATIONS)
            R.id.search -> updateSwipeDownAction(Constants.SwipeDownAction.SEARCH)

            R.id.changeLanguage -> findNavController().navigate(R.id.action_settingsFragment_to_languagePickerFragment)

            R.id.share -> requireActivity().shareApp()
            R.id.rate -> {
                prefs.rateClicked = true
                requireActivity().rateApp()
            }

            R.id.website -> requireContext().openUrl(Constants.URL_PIERSPAD)
            R.id.github -> requireContext().openUrl(Constants.URL_OLAUNCHER_GITHUB)
            R.id.privacy -> requireContext().openUrl(Constants.URL_OLAUNCHER_PRIVACY)
        }
        if (_binding != null && searchQuery.isNotBlank()) settingsSearch?.filter(searchQuery)
    }

    override fun onLongClick(view: View): Boolean {
        when (view.id) {
            R.id.swipeLeftApp -> toggleSwipeLeft()
            R.id.swipeRightApp -> toggleSwipeRight()
            R.id.toggleLock -> app.olauncher.helper.AccessibilityConsent.openSettings(requireContext())
            R.id.widgetChooseRow -> removeWidget()
        }
        return true
    }

    private fun initClickListeners() {
        binding.olauncherHiddenApps.setOnClickListener(this)
        binding.lockApps.setOnClickListener(this)
        binding.limitApps.setOnClickListener(this)
        binding.changeLanguage.setOnClickListener(this)
        binding.backupRestoreSettings.setOnClickListener(this)
        binding.resetSettings.setOnClickListener(this)
        binding.scrollLayout.setOnClickListener(this)
        binding.setLauncher.setOnClickListener(this)
        binding.autoShowKeyboard.setOnClickListener(this)
        binding.dailyWallpaper.setOnClickListener(this)
        binding.toggleLock.setOnClickListener(this)
        // Home button for recents feature disabled
        // binding.homeButtonRecents.setOnClickListener(this)
        binding.screenTimeSwitch.setOnClickListener(this)
        binding.alignHomeLeft.setOnClickListener(this)
        binding.alignHomeCenter.setOnClickListener(this)
        binding.alignHomeRight.setOnClickListener(this)

        binding.alignScreenTimeLeft.setOnClickListener(this)
        binding.alignScreenTimeCenter.setOnClickListener(this)
        binding.alignScreenTimeRight.setOnClickListener(this)
        binding.alignIconsLeft.setOnClickListener(this)
        binding.alignIconsCenter.setOnClickListener(this)
        binding.alignIconsRight.setOnClickListener(this)
        binding.reorderItems.setOnClickListener(this)
        binding.statusBar.setOnClickListener(this)
        binding.switchDrawerIcons.setOnClickListener(this)
        binding.switchHomeIcons.setOnClickListener(this)
        binding.switchHomeOnlyIcons.setOnClickListener(this)
        binding.switchColorfulIcons.setOnClickListener(this)
        binding.iconPack.setOnClickListener(this)
        binding.clockAppearanceRow.setOnClickListener(this)
        binding.swipeLeftApp.setOnClickListener(this)
        binding.swipeRightApp.setOnClickListener(this)
        binding.swipeDownAction.setOnClickListener(this)
        binding.search.setOnClickListener(this)
        binding.notifications.setOnClickListener(this)
        binding.fontAppearanceRow.setOnClickListener(this)
        binding.actionAccessibility.setOnClickListener(this)
        binding.closeAccessibility.setOnClickListener(this)
        binding.notWorking.setOnClickListener(this)
        binding.widgetEnabled.setOnClickListener(this)
        binding.widgetChooseRow.setOnClickListener(this)
        binding.widgetChooseRow.setOnLongClickListener(this)

        binding.clockAppRow?.setOnClickListener(this)
        binding.calendarAppRow?.setOnClickListener(this)
        binding.clockAppRow?.setOnLongClickListener {
            prefs.clockAppPackage = ""
            prefs.clockAppClassName = ""
            prefs.clockAppUser = ""
            populateClockCalendarApps()
            requireContext().showToast(getString(R.string.default_app_restored))
            true
        }
        binding.calendarAppRow?.setOnLongClickListener {
            prefs.calendarAppPackage = ""
            prefs.calendarAppClassName = ""
            prefs.calendarAppUser = ""
            populateClockCalendarApps()
            requireContext().showToast(getString(R.string.default_app_restored))
            true
        }

        binding.share.setOnClickListener(this)
        binding.rate.setOnClickListener(this)
        binding.website.setOnClickListener(this)
        binding.github.setOnClickListener(this)
        binding.privacy.setOnClickListener(this)

        setupSliders()

        binding.swipeLeftApp.setOnLongClickListener(this)
        binding.swipeRightApp.setOnLongClickListener(this)
        binding.toggleLock.setOnLongClickListener(this)
    }

    private fun populateClockCalendarApps() {
        val clockLabel = requireContext().getAppLabel(prefs.clockAppPackage)
            .ifEmpty { getString(R.string.default_app_setting) }
        binding.clockAppValue?.text = clockLabel

        val calendarLabel = requireContext().getAppLabel(prefs.calendarAppPackage)
            .ifEmpty { getString(R.string.default_app_setting) }
        binding.calendarAppValue?.text = calendarLabel
    }

    private fun initObservers() {
        if (prefs.firstSettingsOpen) {
            prefs.firstSettingsOpen = false
        }
        viewModel.isOlauncherDefault.observe(viewLifecycleOwner) {
            if (it) {
                binding.setLauncher.text = getString(R.string.change_default_launcher)
                prefs.toShowHintCounter += 1
            }
        }
        viewModel.homeAppAlignment.observe(viewLifecycleOwner) {
            populateAlignment()
        }
        viewModel.updateSwipeApps.observe(viewLifecycleOwner) {
            populateSwipeApps()
        }
    }

    private fun toggleSwipeLeft() {
        prefs.swipeLeftEnabled = !prefs.swipeLeftEnabled
        if (prefs.swipeLeftEnabled) {
            binding.swipeLeftApp.setTextColor(requireContext().getColorFromAttr(R.attr.primaryColor))
            requireContext().showToast(getString(R.string.swipe_left_app_enabled))
        } else {
            binding.swipeLeftApp.setTextColor(requireContext().getColorFromAttr(R.attr.primaryColorTrans50))
            requireContext().showToast(getString(R.string.swipe_left_app_disabled))
        }
    }

    private fun toggleSwipeRight() {
        prefs.swipeRightEnabled = !prefs.swipeRightEnabled
        if (prefs.swipeRightEnabled) {
            binding.swipeRightApp.setTextColor(requireContext().getColorFromAttr(R.attr.primaryColor))
            requireContext().showToast(getString(R.string.swipe_right_app_enabled))
        } else {
            binding.swipeRightApp.setTextColor(requireContext().getColorFromAttr(R.attr.primaryColorTrans50))
            requireContext().showToast(getString(R.string.swipe_right_app_disabled))
        }
    }

    private fun toggleStatusBar() {
        prefs.showStatusBar = !prefs.showStatusBar
        populateStatusBar()
    }

    private fun populateStatusBar() {
        if (prefs.showStatusBar) showStatusBar() else hideStatusBar()
        binding.statusBar.isChecked = prefs.showStatusBar
    }

    private fun toggleDrawerIcons() {
        prefs.showDrawerIcons = !prefs.showDrawerIcons
        populateIconsSettings()
    }

    private fun toggleHomeIcons() {
        prefs.showHomeIcons = !prefs.showHomeIcons
        if (!prefs.showHomeIcons) {
            prefs.showHomeOnlyIcons = false
        }
        populateIconsSettings()
    }

    private fun toggleHomeOnlyIcons() {
        prefs.showHomeOnlyIcons = !prefs.showHomeOnlyIcons
        if (prefs.showHomeOnlyIcons) {
            prefs.showHomeIcons = true
        }
        populateIconsSettings()
    }

    private fun toggleColorfulIcons() {
        prefs.useColorfulIcons = !prefs.useColorfulIcons
        IconManager.clearCache()
        populateIconsSettings()
    }

    private var iconPackDialog: android.app.Dialog? = null
    private var reopenIconPackChooser = false
    private val iconPackInstaller = IconPackInstaller(this,
        onFinished = {
            InstalledIconPacks.clearCache()
            reopenIconPackChooser = true
            if (_binding != null && lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED)) {
                reopenIconPackChooser = false
                chooseIconPack()
            }
        },
        onError = { context?.showToast(getString(R.string.icon_pack_install_failed)) })

    private fun openIconPackCreator() {
        reopenIconPackChooser = true
        requireContext().openUrl("https://github.com/renkindevbugs/Renkin#readme")
    }

    private fun showIconPackHelp() {
        iconPackDialog = IconPackDialogs.help(requireContext(), ::openIconPackCreator).also { it.show() }
    }

    private fun chooseIconPack() {
        if (iconPackDialog?.isShowing == true) return
        binding.iconPack.isEnabled = false
        val context = requireContext()
        val onSelected: (String) -> Unit = { selected ->
            prefs.iconPackPackage = selected
            IconManager.clearCache()
            IconManager.ready.value = true
            viewModel.refreshHome(false)
            populateIconsSettings()
        }
        viewLifecycleOwner.lifecycleScope.launch {
            val initialPacks = try {
                withContext(Dispatchers.IO) { InstalledIconPacks.fastAvailable(context) }
            } finally {
                _binding?.iconPack?.isEnabled = true
            }
            if (_binding == null) return@launch
            val dialog = IconPackDialogs.chooser(context, initialPacks, prefs.iconPackPackage,
                onSelected = onSelected,
                onCreate = ::openIconPackCreator,
                onInstall = { iconPackInstaller.chooseApk() },
                onHelp = ::showIconPackHelp).also { it.show() }
            iconPackDialog = dialog
            if (!InstalledIconPacks.hasCachedAvailable()) {
                val appContext = context.applicationContext
                val fullPacks = withContext(Dispatchers.IO) { InstalledIconPacks.available(appContext) }
                if (_binding != null && dialog.isShowing && fullPacks != initialPacks) {
                    IconPackDialogs.updatePacks(dialog, fullPacks, prefs.iconPackPackage, onSelected)
                }
            }
        }
    }

    private fun populateIconsSettings() {
        val packLabel = runCatching {
            val pm = requireContext().packageManager
            @Suppress("DEPRECATION")
            pm.getApplicationLabel(pm.getApplicationInfo(prefs.iconPackPackage, 0)).toString()
        }.getOrNull() ?: getString(R.string.icon_pack_default)
        binding.iconPack.text = getString(R.string.icon_pack) + ": " + packLabel
        binding.switchDrawerIcons.isChecked = prefs.showDrawerIcons
        binding.switchHomeIcons.isChecked = prefs.showHomeIcons
        binding.switchHomeOnlyIcons.isChecked = prefs.showHomeOnlyIcons
        binding.switchColorfulIcons.isChecked = prefs.useColorfulIcons

        val homeIconsOn = prefs.showHomeIcons
        binding.layoutHomeOnlyIcons.alpha = if (homeIconsOn) 1.0f else 0.4f
        binding.switchHomeOnlyIcons.isEnabled = homeIconsOn
    }

    private fun setDateTimeVisibility(selected: Int) {
        val screenTimeOn = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && requireContext().appUsagePermissionGranted()
        if (selected != Constants.DateTime.OFF && screenTimeOn && prefs.clockAlignment == prefs.screenTimeAlignment) {
            prefs.clockAlignment = firstFreeAlignment(prefs.screenTimeAlignment)
        }
        prefs.dateTimeVisibility = selected
        viewModel.toggleDateTime()
    }

    private var clockEditor: android.app.Dialog? = null

    private var pendingFontDraft: FontAppearance? = null
    private var reopenFontEditor = false

    private fun editFontAppearance() {
        if (fontEditor?.isShowing == true) return
        val initial = pendingFontDraft ?: FontAppearance(
            prefs.fontFamily, prefs.homeFontFamily, prefs.drawerFontFamily, prefs.fontsLinked,
            prefs.textSizeScale, prefs.homeTextSizeScale, prefs.drawerTextSizeScale)
        // Consume the resumed draft so cancelling the dialog also discards imported-session edits.
        pendingFontDraft = null
        fontEditor = showFontAppearanceEditor(layoutInflater, prefs,
            initial = initial,
            onManageCustomFont = { draft ->
                pendingFontDraft = draft
                reopenFontEditor = true
                findNavController().navigate(R.id.action_settingsFragment_to_fontPickerFragment, Bundle().apply { putBoolean("manageCustomFontOnly", true) })
            },
            onApply = { appearance ->
                pendingFontDraft = null
                prefs.fontFamily = appearance.settingsFamily
                prefs.homeFontFamily = appearance.homeFamily
                prefs.drawerFontFamily = appearance.drawerFamily
                prefs.fontsLinked = appearance.linked
                prefs.textSizeScale = appearance.settingsScale
                prefs.homeTextSizeScale = appearance.homeScale
                prefs.drawerTextSizeScale = appearance.drawerScale
                FontHelper.reload(requireContext())
                recreateSettingsWithScroll()
            })
    }

    private fun editClockAppearance() {
        if (clockEditor?.isShowing == true) return
        clockEditor = showClockAppearanceEditor(layoutInflater, prefs) { appearance ->
            appearance.save(prefs)
            setDateTimeVisibility(appearance.mode)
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

    private fun showMessageDialog(
        titleRes: Int,
        messageRes: Int,
        positiveBtnRes: Int,
        negativeBtnRes: Int? = null,
        onPositiveClick: (() -> Unit)? = null
    ) {
        val dialogBinding = app.olauncher.databinding.DialogMessageBinding.inflate(layoutInflater)
        dialogBinding.dialogTitle.setText(titleRes)
        if (titleRes in setOf(R.string.background_access, R.string.background_access_short, R.string.xiaomi_gestures, R.string.restricted_settings)) {
            dialogBinding.dialogTitle.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_shield, 0, 0, 0)
            dialogBinding.dialogTitle.compoundDrawablePadding = 12.dpToPx()
        }
        dialogBinding.dialogMessage.text = if (messageRes == R.string.xiaomi_gestures_message)
            getString(messageRes) + "\n\n" + getString(R.string.xiaomi_game_gesture_help)
        else getString(messageRes)
        dialogBinding.dialogPositiveButton.setText(positiveBtnRes)
        if (messageRes == R.string.xiaomi_gestures_message) {
            val closeButton = dialogBinding.dialogPositiveButton
            closeButton.setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.ic_close, 0, 0, 0)
            androidx.core.widget.TextViewCompat.setCompoundDrawableTintList(
                closeButton,
                android.content.res.ColorStateList.valueOf(android.graphics.Color.WHITE)
            )
            closeButton.compoundDrawablePadding = 8.dpToPx()
            closeButton.layoutParams = (closeButton.layoutParams as LinearLayout.LayoutParams).apply {
                width = ViewGroup.LayoutParams.WRAP_CONTENT
                gravity = Gravity.CENTER_HORIZONTAL
            }
        }

        val dialog = AlertDialog.Builder(requireContext()).setView(dialogBinding.root).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)

        dialogBinding.dialogPositiveButton.setOnClickListener {
            onPositiveClick?.invoke()
            dialog.dismiss()
        }

        if (negativeBtnRes != null) {
            dialogBinding.dialogNegativeButton.visibility = View.VISIBLE
            dialogBinding.dialogNegativeButton.setText(negativeBtnRes)
            dialogBinding.dialogNegativeButton.setOnClickListener { dialog.dismiss() }
        } else {
            dialogBinding.dialogNegativeButton.visibility = View.GONE
        }

        dialog.show()
    }

    private fun showHiddenApps() {
        if (prefs.hiddenApps.isEmpty()) {
            showMessageDialog(
                titleRes = R.string.hidden_apps,
                messageRes = R.string.hidden_apps_instructions,
                positiveBtnRes = android.R.string.ok
            )
            return
        }
        viewModel.getHiddenApps()
        findNavController().navigate(
            R.id.action_settingsFragment_to_appListFragment,
            bundleOf(Constants.Key.FLAG to Constants.FLAG_HIDDEN_APPS)
        )
    }

    private fun resetSettingsToDefault() {
        showMessageDialog(
            titleRes = R.string.reset_settings_title,
            messageRes = R.string.reset_settings_confirm,
            positiveBtnRes = R.string.reset,
            negativeBtnRes = android.R.string.cancel,
            onPositiveClick = {
                prefs.resetToDefaults()
                requireContext().showToast(getString(R.string.reset_done))
                restartLauncher()
            }
        )
    }

    private fun showLockApps() {
        viewModel.getAppList()
        findNavController().navigate(
            R.id.action_settingsFragment_to_appListFragment,
            bundleOf(Constants.Key.FLAG to Constants.FLAG_LOCKED_APPS)
        )
    }

    private fun showLimitApps() {
        viewModel.getAppList()
        findNavController().navigate(
            R.id.action_settingsFragment_to_appListFragment,
            bundleOf(Constants.Key.FLAG to Constants.FLAG_LIMITED_APPS)
        )
    }

    // Re-apply theme and rebuild the UI after a settings restore.
    private fun restartLauncher() {
        requireActivity().recreate()
    }

    private fun checkAdminPermission() {
        val isAdmin: Boolean = deviceManager.isAdminActive(componentName)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P)
            prefs.lockModeOn = isAdmin
    }

    private fun toggleAccessibilityVisibility(show: Boolean) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            binding.notWorking.visibility = View.VISIBLE
        binding.actionAccessibility.setText(R.string.open_accessibility_settings)
        binding.accessibilityLayout.isVisible = show
        binding.scrollView.animateAlpha(if (show) 0.5f else 1f)
    }

    private fun openAccessibilityService() {
        toggleAccessibilityVisibility(false)
        prefs.lockModeOn = true // Explicit gesture request; service reconnection must not change this.
        populateLockSettings()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            app.olauncher.helper.AccessibilityConsent.openSettings(requireContext())
    }

    private fun toggleLockMode() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            if (!isAccessServiceEnabled(requireContext())) {
                toggleAccessibilityVisibility(true)
                populateLockSettings()
                return
            }
            prefs.lockModeOn = !prefs.lockModeOn
        } else {
            val isAdmin: Boolean = deviceManager.isAdminActive(componentName)
            if (isAdmin) {
                removeActiveAdmin("Admin permission removed.")
                prefs.lockModeOn = false
            } else {
                val intent = Intent(DevicePolicyManager.ACTION_ADD_DEVICE_ADMIN)
                intent.putExtra(DevicePolicyManager.EXTRA_DEVICE_ADMIN, componentName)
                intent.putExtra(
                    DevicePolicyManager.EXTRA_ADD_EXPLANATION,
                    getString(R.string.admin_permission_message)
                )
                enableAdminLauncher.launch(intent)
            }
        }
        populateLockSettings()
    }

    private fun removeActiveAdmin(toastMessage: String? = null) {
        try {
            deviceManager.removeActiveAdmin(componentName) // for backward compatibility
            requireContext().showToast(toastMessage)
        } catch (e: Exception) {
            e.printStackTrace()
        }
    }

    private fun updateHomeAppsNum(num: Int) {
        val wasEnabled = prefs.homeAppsNum > 0
        val oldNum = prefs.homeAppsNum
        if (num < oldNum) {
            prefs.reduceHomeApps(oldNum, num)
        }
        prefs.homeAppsNum = num
        binding.homeAppsNum.text = num.toString()

        // Re-enabling the apps column while it would collide with the icons column:
        // move the apps to the first free horizontal slot so the two never overlap.
        if (!wasEnabled && num > 0 && prefs.shortcutIconsEnabled &&
            prefs.homeAlignment == prefs.shortcutIconsAlignment
        ) {
            prefs.homeAlignment = firstFreeAlignment(prefs.shortcutIconsAlignment)
        }

        populateAlignment()
        viewModel.updateHomeAlignment(prefs.homeAlignment)
        viewModel.refreshHome(true)
    }

    private fun updateHomeIconsNum(num: Int) {
        val wasEnabled = prefs.shortcutIconsEnabled
        prefs.homeShortcutIconsNum = num
        binding.homeIconsNum.text = num.toString()

        // Re-enabling the icons column while it would collide with the apps column:
        // park the icons in the first free horizontal slot.
        if (!wasEnabled && num > 0 && prefs.homeAppsNum > 0 &&
            prefs.shortcutIconsAlignment == prefs.homeAlignment
        ) {
            prefs.shortcutIconsAlignment = firstFreeAlignment(prefs.homeAlignment)
        }

        populateAlignment()
        viewModel.updateHomeAlignment(prefs.homeAlignment)
        viewModel.refreshHome(false)

        if (!wasEnabled && num > 0)
            requireContext().showToast(getString(R.string.long_press_shortcut_icon_hint), Toast.LENGTH_LONG)
    }

    // First horizontal slot (start → center → end) that is not the one already taken.
    private fun firstFreeAlignment(taken: Int): Int =
        listOf(Gravity.START, Gravity.CENTER, Gravity.END).first { it != taken }

    // ---- Sliders: apps-on-home (1..6) and text size (0.8..1.5) ----

    // Single adapter for the five sliders below: SeekBar's three-method listener
    // collapses to the two or three lambdas each slider actually needs.
    private fun SeekBar.onChange(
        onStart: (progress: Int) -> Unit = {},
        onProgress: (progress: Int, fromUser: Boolean) -> Unit,
        onStop: (progress: Int) -> Unit,
    ) = setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
        override fun onProgressChanged(seekBar: SeekBar, progress: Int, fromUser: Boolean) =
            onProgress(progress, fromUser)

        override fun onStartTrackingTouch(seekBar: SeekBar) = onStart(seekBar.progress)
        override fun onStopTrackingTouch(seekBar: SeekBar) = onStop(seekBar.progress)
    })

    private fun setupSliders() {
        // Mutate drawables to prevent shared state highlights
        val seekBars = listOf(
            binding.appsNumSeekBar,
            binding.iconsNumSeekBar,
            binding.homeOpacitySeekBar,
            binding.drawerOpacitySeekBar
        )
        seekBars.forEach { seekBar ->
            seekBar.thumb?.mutate()
            seekBar.progressDrawable?.mutate()
        }

        // Apps on home: progress 0..(MAX-MIN) maps to MIN..MAX apps.
        val appsNum = prefs.homeAppsNum.coerceIn(APPS_NUM_MIN, APPS_NUM_MAX)
        if (appsNum != prefs.homeAppsNum) prefs.homeAppsNum = appsNum
        binding.appsNumSeekBar.max = APPS_NUM_MAX - APPS_NUM_MIN
        binding.appsNumSeekBar.progress = appsNum - APPS_NUM_MIN
        binding.homeAppsNum.text = appsNum.toString()
        binding.appsNumSeekBar.onChange(
            onProgress = { progress, _ -> binding.homeAppsNum.text = (progress + APPS_NUM_MIN).toString() },
            onStop = { progress -> updateHomeAppsNum(progress + APPS_NUM_MIN) },
        )

        // Favorite icons count: progress 0..(MAX-MIN) maps to MIN..MAX shortcut icons.
        val iconsNum = prefs.homeShortcutIconsNum.coerceIn(ICONS_NUM_MIN, ICONS_NUM_MAX)
        if (iconsNum != prefs.homeShortcutIconsNum) prefs.homeShortcutIconsNum = iconsNum
        binding.iconsNumSeekBar.max = ICONS_NUM_MAX - ICONS_NUM_MIN
        binding.iconsNumSeekBar.progress = iconsNum - ICONS_NUM_MIN
        binding.homeIconsNum.text = iconsNum.toString()
        binding.iconsNumSeekBar.onChange(
            onProgress = { progress, _ -> binding.homeIconsNum.text = (progress + ICONS_NUM_MIN).toString() },
            onStop = { progress -> updateHomeIconsNum(progress + ICONS_NUM_MIN) },
        )

        setupOpacitySliders()
    }

    // Opacity sliders: progress runs 0..OPACITY_STEPS (20) in steps of 5%, so each
    // tick is 5% (progress*5 = percentage, progress/steps = 0f..1f scrim alpha).
    private fun setupOpacitySliders() {
        // The preview is a real hole onto the live wallpaper, tracking the placeholder box.
        binding.wallpaperHole.attachTo(binding.opacityPreview, 16.dpToPx().toFloat(), binding.scrollView)

        val context = requireContext()
        fun updatePreview(progress: Int, label: Int) {
            val isHome = label == R.string.opacity_home
            val opacity = progress.toFloat() / OPACITY_STEPS
            val effectiveOpacity = if (isHome) opacity else context.themedSurfaceOpacity(opacity)
            val scrim = context.scrimColor((effectiveOpacity * 255).toInt())
            val foreground = context.getColorFromAttr(R.attr.primaryColor)
            binding.wallpaperHole.setPreviewColors(scrim, foreground, isHome && prefs.homeContrastProtection)
            val percent = java.text.NumberFormat.getPercentInstance().format(effectiveOpacity.toDouble())
            binding.opacityPreviewCaption.text = getString(R.string.opacity_preview_caption, getString(label), percent)
        }

        binding.homeOpacitySeekBar.max = OPACITY_STEPS
        binding.homeOpacitySeekBar.progress = opacityToProgress(prefs.opacityHome)
        binding.homeOpacityValue.text = "${binding.homeOpacitySeekBar.progress * OPACITY_STEP_PERCENT}%"
        binding.homeOpacitySeekBar.onChange(
            onStart = { progress -> updatePreview(progress, R.string.opacity_home) },
            onProgress = { progress, fromUser ->
                binding.homeOpacityValue.text = java.text.NumberFormat.getPercentInstance().format(progress.toDouble() / OPACITY_STEPS)
                updatePreview(progress, R.string.opacity_home)
                if (fromUser) applyHomeOpacity(progress)
            },
            onStop = { progress -> applyHomeOpacity(progress) },
        )

        binding.drawerOpacitySeekBar.max = OPACITY_STEPS
        binding.drawerOpacitySeekBar.progress = opacityToProgress(prefs.opacityDrawer)
        binding.drawerOpacityValue.text = java.text.NumberFormat.getPercentInstance().format(binding.drawerOpacitySeekBar.progress.toDouble() / OPACITY_STEPS)
        binding.drawerOpacitySeekBar.onChange(
            onStart = { progress -> updatePreview(progress, R.string.opacity_drawer) },
            onProgress = { progress, _ ->
                binding.drawerOpacityValue.text = java.text.NumberFormat.getPercentInstance().format(progress.toDouble() / OPACITY_STEPS)
                updatePreview(progress, R.string.opacity_drawer)
            },
            onStop = { progress -> prefs.opacityDrawer = progress.toFloat() / OPACITY_STEPS },
        )

        binding.switchHomeContrastProtection.isChecked = prefs.homeContrastProtection
        binding.switchHomeContrastProtection.setOnCheckedChangeListener { _, enabled ->
            prefs.homeContrastProtection = enabled
            updatePreview(binding.homeOpacitySeekBar.progress, R.string.opacity_home)
        }

        // Initial preview reflects the home slider.
        updatePreview(binding.homeOpacitySeekBar.progress, R.string.opacity_home)
    }

    private fun applyHomeOpacity(progress: Int) {
        prefs.opacityHome = progress.toFloat() / OPACITY_STEPS
        (activity as? app.olauncher.MainActivity)?.updateGlobalOpacityScrim(animate = false)
    }

    private fun opacityToProgress(value: Float): Int =
        Math.round(value.coerceIn(0f, 1f) * OPACITY_STEPS)

    private fun recreateSettingsWithScroll() {
        prefs.settingsScrollY = binding.scrollView.scrollY
        prefs.reopenSettingsAfterRestart = true
        requireActivity().recreate()
    }

    private fun toggleKeyboardText() {
        if (prefs.autoShowKeyboard && prefs.keyboardMessageShown.not()) {
            viewModel.showDialog.postValue(Constants.Dialog.KEYBOARD)
            prefs.keyboardMessageShown = true
            populateKeyboardText()
        } else {
            prefs.autoShowKeyboard = !prefs.autoShowKeyboard
            populateKeyboardText()
        }
    }

    private fun populateScreenTimeOnOff() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            binding.screenTimeSwitch.isChecked = requireContext().appUsagePermissionGranted()
        } else binding.screenTimeLayout.visibility = View.GONE
    }

    private fun populateKeyboardText() {
        binding.autoShowKeyboard.isChecked = prefs.autoShowKeyboard
    }

    private fun populateWallpaperSource() {
        val enabled = prefs.dailyWallpaper && prefs.dailyWallpaperFolder.isNotEmpty()
        _binding?.dailyWallpaper?.setText(R.string.daily_wallpaper_update)

        wallpaperPanel?.let { panel ->
            panel.wallpaperEnabled.isChecked = enabled
            panel.wallpaperImageLayout.check(if (prefs.wallpaperFitImage) R.id.wallpaperFit else R.id.wallpaperFill)
            panel.wallpaperFrequency.check(if (prefs.wallpaperTwiceDaily) R.id.wallpaperTwice else R.id.wallpaperOnce)
            panel.wallpaperMorningStart.isVisible = prefs.wallpaperTwiceDaily
            panel.wallpaperEveningOptions.isVisible = prefs.wallpaperTwiceDaily
            panel.wallpaperScheduleDescription.isVisible = prefs.wallpaperTwiceDaily
            panel.wallpaperMorningStart.text = wallpaperTimeLabel(R.string.wallpaper_morning_start, prefs.wallpaperMorningStart)
            panel.wallpaperEveningStart.text = wallpaperTimeLabel(R.string.wallpaper_evening_start, prefs.wallpaperEveningStart)
            panel.wallpaperFolder.text = wallpaperFolderLabel(
                if (prefs.wallpaperTwiceDaily) R.string.wallpaper_morning_folder else R.string.wallpaper_main_folder,
                prefs.dailyWallpaperFolder
            )
            panel.wallpaperEveningFolder.text = wallpaperFolderLabel(
                R.string.wallpaper_evening_folder, prefs.wallpaperEveningFolder, R.string.wallpaper_use_main_folder
            )
        }
    }

    private fun wallpaperFolderLabel(label: Int, tree: String, fallback: Int? = null): String {
        val name = if (tree.isBlank()) "" else runCatching {
            DocumentsContract.getTreeDocumentId(tree.toUri()).substringAfterLast('/').substringAfterLast(':')
        }.getOrDefault("")
        val detail = name.ifEmpty { fallback?.let(::getString).orEmpty() }
        return if (detail.isBlank()) getString(label)
        else getString(R.string.wallpaper_setting_summary, getString(label), detail)
    }

    private fun showWallpaperOptions() {
        val panel = DialogWallpaperRotationBinding.inflate(layoutInflater)
        val dialog = Dialog(requireContext())
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(panel.root)
        dialog.window?.setBackgroundDrawable(InsetDrawable(Color.TRANSPARENT.toDrawable(), 10.dpToPx()))
        wallpaperDialog = dialog
        wallpaperPanel = panel
        populateWallpaperSource()

        panel.wallpaperMorningStart.setOnClickListener { pickWallpaperTime(evening = false) }
        panel.wallpaperEveningStart.setOnClickListener { pickWallpaperTime(evening = true) }
        panel.wallpaperEnabled.setOnClickListener {
            if (!panel.wallpaperEnabled.isChecked) {
                viewModel.cancelWallpaperWorker()
                populateWallpaperSource()
            } else if (prefs.dailyWallpaperFolder.isEmpty()) {
                panel.wallpaperEnabled.isChecked = false
                enableWallpaperAfterPicker = true
                chooseWallpaperFolder(evening = false)
            } else {
                prefs.dailyWallpaper = true
                rescheduleWallpaper()
            }
        }
        panel.wallpaperFrequency.setOnCheckedChangeListener { _, checkedId ->
            val twiceDaily = checkedId == R.id.wallpaperTwice
            if (prefs.wallpaperTwiceDaily != twiceDaily) {
                prefs.wallpaperTwiceDaily = twiceDaily
                rescheduleWallpaper()
            }
        }
        panel.wallpaperImageLayout.setOnCheckedChangeListener { _, checkedId ->
            val fit = checkedId == R.id.wallpaperFit
            if (prefs.wallpaperFitImage != fit) {
                prefs.wallpaperFitImage = fit
                rescheduleWallpaper()
            }
        }
        panel.wallpaperFolder.setOnClickListener { chooseWallpaperFolder(evening = false) }
        panel.wallpaperEveningFolder.setOnClickListener { showEveningFolderOptions() }
        panel.wallpaperDone.setOnClickListener { dialog.dismiss() }
        dialog.setOnDismissListener {
            wallpaperDialog = null
            wallpaperPanel = null
        }
        dialog.show()
        dialog.window?.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
    }

    private fun wallpaperTimeLabel(label: Int, minutes: Int): String {
        val time = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, minutes / 60)
            set(Calendar.MINUTE, minutes % 60)
        }.time
        val userTime = android.text.format.DateFormat.getTimeFormat(requireContext()).format(time)
        return getString(R.string.wallpaper_setting_summary, getString(label), userTime)
    }

    private fun pickWallpaperTime(evening: Boolean) {
        val context = requireContext()
        val oldStart = if (evening) prefs.wallpaperEveningStart else prefs.wallpaperMorningStart
        val otherStart = if (evening) prefs.wallpaperMorningStart else prefs.wallpaperEveningStart
        TimePickerDialog(
            context,
            { _, hour, minute ->
                val start = hour * 60 + minute
                if (start == otherStart) {
                    context.showToast(getString(R.string.wallpaper_distinct_times))
                } else if (start != oldStart) {
                    if (evening) prefs.wallpaperEveningStart = start else prefs.wallpaperMorningStart = start
                    rescheduleWallpaper()
                }
            },
            oldStart / 60,
            oldStart % 60,
            android.text.format.DateFormat.is24HourFormat(context),
        ).apply {
            setTitle(if (evening) R.string.wallpaper_evening_start else R.string.wallpaper_morning_start)
            show()
        }
    }

    private fun showEveningFolderOptions() {
        if (prefs.wallpaperEveningFolder.isEmpty()) {
            chooseWallpaperFolder(evening = true)
            return
        }

        val content = app.olauncher.databinding.DialogMessageBinding.inflate(layoutInflater)
        val dialog = AlertDialog.Builder(requireContext()).setView(content.root).create()
        dialog.window?.setBackgroundDrawableResource(android.R.color.transparent)
        content.dialogTitle.text = wallpaperFolderLabel(R.string.wallpaper_evening_folder, prefs.wallpaperEveningFolder)
        content.dialogMessage.isVisible = false
        content.dialogPositiveButton.setText(R.string.wallpaper_choose_folder)
        content.dialogPositiveButton.setOnClickListener {
            dialog.dismiss()
            chooseWallpaperFolder(evening = true)
        }
        content.dialogNegativeButton.isVisible = true
        content.dialogNegativeButton.setText(R.string.wallpaper_use_main_folder)
        content.dialogNegativeButton.setOnClickListener {
            dialog.dismiss()
            setWallpaperFolder("", evening = true)
        }
        dialog.show()
    }

    private fun chooseWallpaperFolder(evening: Boolean) {
        val folder = if (evening) prefs.wallpaperEveningFolder else prefs.dailyWallpaperFolder
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT_TREE)
            .putExtra(Intent.EXTRA_LOCAL_ONLY, true)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && folder.isNotEmpty()) {
            intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, folder.toUri())
        }
        try {
            (if (evening) wallpaperEveningFolderPicker else wallpaperFolderPicker).launch(intent)
        } catch (e: android.content.ActivityNotFoundException) {
            if (!evening) enableWallpaperAfterPicker = false
            requireContext().showToast(getString(R.string.wallpaper_folder_access_failed))
        }
    }

    private fun setWallpaperFolder(folder: String, evening: Boolean) {
        val previous = if (evening) prefs.wallpaperEveningFolder else prefs.dailyWallpaperFolder
        if (previous != folder) {
            if (evening) {
                prefs.wallpaperEveningFolder = folder
                prefs.wallpaperEveningLastPhoto = ""
            } else {
                prefs.dailyWallpaperFolder = folder
                prefs.dailyWallpaperLastPhoto = ""
            }
            if (previous.isNotEmpty()) {
                app.olauncher.widget.PhotoWidgetStore.releaseUnusedFolder(requireContext(), previous)
            }
        }
        rescheduleWallpaper()
    }

    private fun rescheduleWallpaper() {
        if (prefs.dailyWallpaper) {
            viewModel.scheduleWallpaperFromNextPeriod()
        }
        populateWallpaperSource()
    }

    private fun populateAlignment() {
        // Each horizontal-alignment control only makes sense when its block is on screen,
        // so we hide a whole row (and its divider) when the matching slider is at 0.
        val appsOn = prefs.homeAppsNum > 0
        val iconsOn = prefs.shortcutIconsEnabled // == homeShortcutIconsNum > 0
        val screenTimeOn = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && requireContext().appUsagePermissionGranted()
        binding.appAlignmentRow.isVisible = appsOn
        binding.appAlignmentDivider.isVisible = appsOn
        binding.iconsAlignmentRow.isVisible = iconsOn
        binding.iconsAlignmentDivider.isVisible = iconsOn
        binding.screenTimeAlignmentRow.isVisible = screenTimeOn
        binding.screenTimeAlignmentDivider.isVisible = screenTimeOn

        highlightHorizontal(prefs.homeAlignment, binding.alignHomeLeft, binding.alignHomeCenter, binding.alignHomeRight)
        highlightHorizontal(prefs.shortcutIconsAlignment, binding.alignIconsLeft, binding.alignIconsCenter, binding.alignIconsRight)
        highlightHorizontal(prefs.screenTimeAlignment, binding.alignScreenTimeLeft, binding.alignScreenTimeCenter, binding.alignScreenTimeRight)

        applyAlignmentExclusion()
    }

    // Apps and shortcut icons must not share the same horizontal position: in each
    // segmented control we disable the button that matches the other control's
    // current position (but never the control's own current selection). The mutual
    // exclusion only applies while BOTH blocks are visible — when only one is on
    // screen it is free to use any of the three slots.
    // Pairwise mutual exclusion is also applied between Clock and Screen Time.
    private fun applyAlignmentExclusion() {
        val bothAppsIcons = prefs.homeAppsNum > 0 && prefs.shortcutIconsEnabled
        if (bothAppsIcons) {
            applyExclusion(prefs.homeAlignment, prefs.shortcutIconsAlignment, binding.alignHomeLeft, binding.alignHomeCenter, binding.alignHomeRight)
            applyExclusion(prefs.shortcutIconsAlignment, prefs.homeAlignment, binding.alignIconsLeft, binding.alignIconsCenter, binding.alignIconsRight)
        } else {
            setAllSegmentsEnabled(binding.alignHomeLeft, binding.alignHomeCenter, binding.alignHomeRight)
            setAllSegmentsEnabled(binding.alignIconsLeft, binding.alignIconsCenter, binding.alignIconsRight)
        }

        val screenTimeOn = Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && requireContext().appUsagePermissionGranted()
        val clockOn = prefs.dateTimeVisibility != Constants.DateTime.OFF
        val bothClockScreenTime = screenTimeOn && clockOn
        if (bothClockScreenTime) {
            applyExclusion(prefs.screenTimeAlignment, prefs.clockAlignment, binding.alignScreenTimeLeft, binding.alignScreenTimeCenter, binding.alignScreenTimeRight)
        } else {
            setAllSegmentsEnabled(binding.alignScreenTimeLeft, binding.alignScreenTimeCenter, binding.alignScreenTimeRight)
        }
    }

    private fun setAllSegmentsEnabled(vararg views: ImageView) {
        for (v in views) setSegmentEnabled(v, true)
    }

    private fun applyExclusion(own: Int, other: Int, left: ImageView, center: ImageView, right: ImageView) {
        setSegmentEnabled(left, !(other == Gravity.START && own != Gravity.START))
        setSegmentEnabled(center, !(other == Gravity.CENTER && own != Gravity.CENTER))
        setSegmentEnabled(right, !(other == Gravity.END && own != Gravity.END))
    }

    private fun setSegmentEnabled(view: ImageView, enabled: Boolean) {
        view.isEnabled = enabled
        view.isClickable = enabled
        view.alpha = if (enabled) 1f else 0.25f
    }

    private fun highlightHorizontal(gravity: Int, left: ImageView, center: ImageView, right: ImageView) {
        val selected = when (gravity) {
            Gravity.CENTER -> center
            Gravity.END -> right
            else -> left
        }
        highlightSegment(selected, left, center, right)
    }

    private fun highlightSegment(selected: ImageView, vararg all: ImageView) {
        val active = requireContext().getColorFromAttr(R.attr.primaryColor)
        val inactive = requireContext().getColorFromAttr(R.attr.primaryColorTrans50)
        for (segment in all) {
            val isSelected = segment === selected
            segment.setColorFilter(if (isSelected) active else inactive)
            segment.setBackgroundResource(if (isSelected) R.drawable.segmented_thumb else 0)
        }
    }

    private fun updateScreenTimeAlignment(gravity: Int) {
        val clockOn = prefs.dateTimeVisibility != Constants.DateTime.OFF
        if (clockOn && gravity == prefs.clockAlignment) return
        prefs.screenTimeAlignment = gravity
        viewModel.updateHomeAlignment(prefs.homeAlignment)
        populateAlignment()
    }

    private fun updateHomeHorizontalAlignment(gravity: Int) {
        // Apps can't occupy the same horizontal position as the shortcut icons,
        // but only while the icons column is actually on screen.
        if (prefs.shortcutIconsEnabled && gravity == prefs.shortcutIconsAlignment) return
        viewModel.updateHomeAlignment(gravity)
    }

    // Asks the Home screen to enter reorder mode, then returns there. The event is
    // buffered by SingleLiveEvent and delivered once HomeFragment is active again.
    private fun startReorderMode() {
        viewModel.enterReorderMode.call()
        findNavController().popBackStack(R.id.mainFragment, false)
    }

    private fun updateIconsAlignment(gravity: Int) {
        // Shortcut icons can't occupy the same horizontal position as the apps,
        // but only while the apps column is actually on screen.
        if (prefs.homeAppsNum > 0 && gravity == prefs.homeAlignment) return
        prefs.shortcutIconsAlignment = gravity
        viewModel.updateHomeAlignment(prefs.homeAlignment)
    }

    // Home button for recents feature disabled
    // private fun toggleHomeButtonRecents() {
    //     if (!prefs.homeButtonShowRecents && !isAccessServiceEnabled(requireContext())) {
    //         toggleAccessibilityVisibility(true)
    //         return
    //     }
    //     prefs.homeButtonShowRecents = !prefs.homeButtonShowRecents
    //     populateHomeButtonRecents()
    // }

    // private fun populateHomeButtonRecents() {
    //     binding.homeButtonRecents.text = getString(
    //         if (prefs.homeButtonShowRecents && isAccessServiceEnabled(requireContext())) R.string.on
    //         else R.string.off
    //     )
    // }

    private fun populateLockSettings() {
        binding.toggleLock.isChecked = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P)
            prefs.lockModeOn && isAccessServiceEnabled(requireContext())
        else
            prefs.lockModeOn
    }

    private fun populateSwipeDownAction() {
        binding.swipeDownAction.text = when (prefs.swipeDownAction) {
            Constants.SwipeDownAction.NOTIFICATIONS -> getString(R.string.notifications)
            else -> getString(R.string.search)
        }
    }

    private fun updateSwipeDownAction(swipeDownFor: Int) {
        if (prefs.swipeDownAction == swipeDownFor) return
        prefs.swipeDownAction = swipeDownFor
        populateSwipeDownAction()
    }

    private fun populateSwipeApps() {
        binding.swipeLeftApp.text = prefs.appNameSwipeLeft
        binding.swipeRightApp.text = prefs.appNameSwipeRight
        if (!prefs.swipeLeftEnabled)
            binding.swipeLeftApp.setTextColor(requireContext().getColorFromAttr(R.attr.primaryColorTrans50))
        if (!prefs.swipeRightEnabled)
            binding.swipeRightApp.setTextColor(requireContext().getColorFromAttr(R.attr.primaryColorTrans50))
    }

//    private fun populateDigitalWellbeing() {
//        binding.digitalWellbeing.isVisible = requireContext().isPackageInstalled(Constants.DIGITAL_WELLBEING_PACKAGE_NAME).not()
//                && requireContext().isPackageInstalled(Constants.DIGITAL_WELLBEING_SAMSUNG_PACKAGE_NAME).not()
//                && prefs.hideDigitalWellbeing.not()
//    }

    private fun showAppListIfEnabled(flag: Int) {
        if ((flag == Constants.FLAG_SET_SWIPE_LEFT_APP) and !prefs.swipeLeftEnabled) {
            requireContext().showToast(getString(R.string.long_press_to_enable))
            return
        }
        if ((flag == Constants.FLAG_SET_SWIPE_RIGHT_APP) and !prefs.swipeRightEnabled) {
            requireContext().showToast(getString(R.string.long_press_to_enable))
            return
        }
        viewModel.getAppList(true)
        findNavController().navigate(
            R.id.action_settingsFragment_to_appListFragment,
            bundleOf(Constants.Key.FLAG to flag)
        )
    }

    private fun populateWidget() {
        val enabled = prefs.widgetEnabled
        binding.widgetEnabled.isChecked = enabled
        binding.widgetChooseRow.visibility = if (enabled) View.VISIBLE else View.GONE
        val info = prefs.widgetId.takeIf { it != AppWidgetManager.INVALID_APPWIDGET_ID }
            ?.let(appWidgetManager::getAppWidgetInfo)
        val label = info?.loadLabel(requireContext().packageManager)?.takeIf { it.isNotBlank() }
        binding.widget.text = label ?: info?.provider?.packageName ?: getString(R.string.none)
    }

    private fun toggleWidget() {
        prefs.widgetEnabled = !prefs.widgetEnabled
        // Turning the feature off clears any widget currently on the home screen.
        if (!prefs.widgetEnabled && prefs.widgetId != -1) removeWidget()
        populateWidget()
    }

    private fun startWidgetPick() {
        if (!isOlauncherDefault(requireContext())) {
            requireContext().showToast(getString(R.string.widget_requires_default_launcher), Toast.LENGTH_LONG)
            viewModel.resetLauncherLiveData.call()
            return
        }
        showWidgetProviderPicker()
    }

    private fun allocatePendingWidget(): Int? {
        val appWidgetId = try {
            appWidgetHost.allocateAppWidgetId()
        } catch (e: RuntimeException) {
            Log.w(WIDGET_TAG, "Could not allocate widget ID", e)
            requireContext().showToast(getString(R.string.widget_bind_failed))
            return null
        }
        pendingWidgetId = appWidgetId
        prefs.pendingWidgetId = appWidgetId
        Log.d(WIDGET_TAG, "startWidgetPick: allocated id=$appWidgetId")
        return appWidgetId
    }

    private var widgetPicker: AlertDialog? = null

    private fun showWidgetProviderPicker() {
        if (widgetPicker?.isShowing == true) return
        val state = ViewModelProvider(requireActivity())[WidgetPickerState::class.java]
        widgetPicker = showWidgetPicker(layoutInflater, appWidgetManager, state, prefs, onDismiss = {
            if (widgetPicker?.isShowing == false) widgetPicker = null
        }, onCancel = {
            if (arguments?.getBoolean("widgetPickerFromHome") == true) {
                findNavController().popBackStack(R.id.mainFragment, false)
            }
        }) { info ->
            val appWidgetId = allocatePendingWidget() ?: return@showWidgetPicker
            bindWidget(appWidgetId, info.provider)
        }
    }

    private fun bindWidget(appWidgetId: Int, provider: ComponentName) {
        val allowed = try {
            appWidgetManager.bindAppWidgetIdIfAllowed(appWidgetId, provider)
        } catch (e: Exception) {
            false
        }
        Log.d(WIDGET_TAG, "bindWidget: provider=$provider allowed=$allowed")
        if (allowed) {
            afterWidgetBound(appWidgetId)
        } else {
            // Not allowed yet: ask the system for the bind permission through the
            // official dialog. This is the flow OEMs expect and it won't crash Settings.
            try {
                val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).apply {
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, provider)
                }
                bindWidgetLauncher.launch(intent)
            } catch (e: Exception) {
                discardPendingWidget(appWidgetId)
                requireContext().showToast(getString(R.string.widget_bind_failed))
            }
        }
    }

    private fun afterWidgetBound(appWidgetId: Int) {
        val info = appWidgetManager.getAppWidgetInfo(appWidgetId)
        Log.d(WIDGET_TAG, "afterWidgetBound: id=$appWidgetId bound=${info != null} configure=${info?.configure}")
        if (info?.configure != null) {
            try {
                val intent = Intent(AppWidgetManager.ACTION_APPWIDGET_CONFIGURE).apply {
                    component = info.configure
                    putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
                }
                configureWidgetLauncher.launch(intent)
            } catch (e: Exception) {
                setWidget(appWidgetId)
            }
        } else {
            setWidget(appWidgetId)
        }
    }

    private fun setWidget(appWidgetId: Int) {
        val info = appWidgetManager.getAppWidgetInfo(appWidgetId)
        if (info == null) {
            Log.w(WIDGET_TAG, "setWidget: id=$appWidgetId is NOT bound -> aborting, not persisting")
            discardPendingWidget(appWidgetId)
            requireContext().showToast(getString(R.string.widget_bind_failed))
            return
        }
        Log.d(WIDGET_TAG, "setWidget: persisting bound id=$appWidgetId")
        val old = prefs.widgetId
        if (old != -1 && old != appWidgetId) {
            try {
                appWidgetHost.deleteAppWidgetId(old)
            } catch (e: Exception) {
                e.printStackTrace()
            }
        }
        prefs.widgetId = appWidgetId
        prefs.adoptRestoredWidgetSize(appWidgetId)
        prefs.widgetProviderPackage = info.provider.packageName
        prefs.widgetProviderClass = info.provider.className
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        prefs.pendingWidgetId = -1
        populateWidget()
        viewModel.refreshHome(false)
        requireContext().showToast(getString(R.string.widget_added))
        if (arguments?.getBoolean("widgetPickerFromHome") == true) {
            findNavController().popBackStack(R.id.mainFragment, false)
        }
    }

    private fun discardPendingWidget(id: Int) {
        if (id != AppWidgetManager.INVALID_APPWIDGET_ID && id != prefs.widgetId) {
            try {
                appWidgetHost.deleteAppWidgetId(id)
            } catch (e: RuntimeException) {
                Log.w(WIDGET_TAG, "Could not delete pending widget ID $id", e)
            }
        }
        pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
        prefs.pendingWidgetId = AppWidgetManager.INVALID_APPWIDGET_ID
    }

    private fun removeWidget() {
        val id = prefs.widgetId
        if (id == -1) {
            requireContext().showToast(getString(R.string.long_press_to_remove_widget))
            return
        }
        try {
            appWidgetHost.deleteAppWidgetId(id)
        } catch (e: Exception) {
            e.printStackTrace()
        }
        prefs.widgetId = -1
        prefs.widgetProviderPackage = ""
        prefs.widgetProviderClass = ""
        populateWidget()
        viewModel.refreshHome(false)
        requireContext().showToast(getString(R.string.widget_removed))
    }

    override fun onDestroyView() {
        iconPackDialog?.dismiss()
        iconPackDialog = null
        fontEditor?.dismiss()
        fontEditor = null
        wallpaperDialog?.dismiss()
        clockEditor?.dismiss()
        clockEditor = null
        widgetPicker?.dismiss()
        widgetPicker = null
        super.onDestroyView()
        settingsSearch = null
        _binding = null
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        iconPackInstaller.save(outState)
        outState.putBoolean("reopenIconPackChooser", reopenIconPackChooser)
        outState.putInt(KEY_PENDING_WIDGET_ID, pendingWidgetId)
        outState.putBoolean("enableWallpaperAfterPicker", enableWallpaperAfterPicker)
        pendingFontDraft?.let { draft ->
            outState.putBundle("pendingFontDraft", Bundle().apply {
                putString("settingsFamily", draft.settingsFamily)
                putString("homeFamily", draft.homeFamily)
                putString("drawerFamily", draft.drawerFamily)
                putBoolean("linked", draft.linked)
                putFloat("settingsScale", draft.settingsScale)
                putFloat("homeScale", draft.homeScale)
                putFloat("drawerScale", draft.drawerScale)
            })
        }
    }

    override fun onDestroy() {
        viewModel.checkForMessages.call()
        super.onDestroy()
    }

    companion object {
        private const val WIDGET_TAG = "BLWidget"
        private const val KEY_PENDING_WIDGET_ID = "pending_widget_id"

        // Apps-on-home slider bounds. 0 lets the user hide the apps column entirely.
        private const val APPS_NUM_MIN = 0
        private const val APPS_NUM_MAX = 8

        // Icons slider bounds. 0 hides the favorite-icons column entirely.
        private const val ICONS_NUM_MIN = 0
        private const val ICONS_NUM_MAX = Constants.SHORTCUT_COUNT

        // Text-size slider: 0.5..1.5 in steps of 0.1 (10 stops => max progress 10).

        // Opacity sliders: 20 steps of 5% each (0%..100%).
        private const val OPACITY_STEPS = 20
        private const val OPACITY_STEP_PERCENT = 5
    }
}
