package com.telaview.capture

import android.Manifest
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Dialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.hardware.usb.UsbConstants
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.HapticFeedbackConstants
import android.view.Surface
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.widget.Button
import android.widget.ImageButton
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.herohan.uvcapp.CameraHelper
import com.herohan.uvcapp.ICameraHelper
import com.herohan.uvcapp.VideoCapture
import com.serenegiant.usb.Size
import com.serenegiant.usb.UVCCamera
import com.serenegiant.widget.CameraViewInterface
import com.telaview.capture.adapter.DeviceAdapter
import com.telaview.capture.adapter.ResolutionAdapter
import com.telaview.capture.databinding.ActivityMainBinding
import com.telaview.capture.model.AspectRatioMode
import com.telaview.capture.model.CaptureDeviceInfo
import com.telaview.capture.model.ResolutionItem
import com.telaview.capture.utils.FileSaveUtils
import java.io.File
import java.util.Locale
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var cameraHelper: ICameraHelper

    private var currentSurface: Surface? = null
    private var isSurfaceAttached = false
    private var isFullscreen = false
    private var isMirrored = false
    private var didMuteSystemMusic = false

    // Enabled by default to capture/route HDMI audio
    private var isAudioCaptureEnabled = true

    private var connectedDevice: UsbDevice? = null
    private var isConnectingDevice = false

    private var currentAspectMode = AspectRatioMode.RATIO_16_9
    private var selectedResolution: ResolutionItem? = null
    private val supportedResolutions: MutableList<ResolutionItem> = mutableListOf()

    private var recordingStartTime = 0L
    private var currentRecordingFile: File? = null
    private var pulseAnimation: ObjectAnimator? = null
    private var activeDialog: Dialog? = null

    private val mainHandler = Handler(Looper.getMainLooper())
    private val ioExecutor = Executors.newSingleThreadExecutor()

    private val recordingTimerRunnable = object : Runnable {
        override fun run() {
            if (cameraHelper.isRecording) {
                val elapsed = SystemClock.elapsedRealtime() - recordingStartTime
                val seconds = (elapsed / 1000) % 60
                val minutes = (elapsed / (1000 * 60)) % 60
                val hours = elapsed / (1000 * 60 * 60)
                binding.tvRecordTimer.text = if (hours > 0) {
                    String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
                } else {
                    String.format(Locale.US, "%02d:%02d", minutes, seconds)
                }
                mainHandler.postDelayed(this, 1000)
            }
        }
    }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { permissions ->
        val cameraGranted = permissions[Manifest.permission.CAMERA] ?: hasCameraPermission()
        if (cameraGranted) {
            checkAndConnectUsbDevice()
        } else {
            Toast.makeText(this, R.string.permission_required, Toast.LENGTH_LONG).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        // Bind hardware volume keys to media stream for HDMI audio control
        volumeControlStream = AudioManager.STREAM_MUSIC

        // Edge-to-edge pure black OLED window
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.statusBarColor = Color.BLACK
        window.navigationBarColor = Color.BLACK

        savedInstanceState?.let { state ->
            isMirrored = state.getBoolean(STATE_MIRRORED, false)
            isAudioCaptureEnabled = state.getBoolean(STATE_AUDIO_ENABLED, true)
            val aspectOrdinal = state.getInt(STATE_ASPECT_ORDINAL, AspectRatioMode.RATIO_16_9.ordinal)
            currentAspectMode = AspectRatioMode.entries.getOrElse(aspectOrdinal) { AspectRatioMode.RATIO_16_9 }
        }

        setupWindowInsets()
        initCameraHelper()
        initViews()
        setupListeners()
        syncMirrorUi()
        syncAudioUiAndStream(showToast = false)

        // Clean up any leftover internal temp files in background
        ioExecutor.execute { FileSaveUtils.cleanupTempVideos(applicationContext) }

        requestRequiredPermissionsIfNeeded()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == UsbManager.ACTION_USB_DEVICE_ATTACHED && hasCameraPermission()) {
            checkAndConnectUsbDevice()
        }
    }

    private fun setupWindowInsets() {
        ViewCompat.setOnApplyWindowInsetsListener(binding.rootContainer) { _, insets ->
            // Use getInsetsIgnoringVisibility so hiding/showing system bars in fullscreen
            // never causes layout jumps or margin recalculations mid-animation
            val safeInsets = insets.getInsetsIgnoringVisibility(
                WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout()
            )

            val safeTopMargin = maxOf(safeInsets.top + 10.dpToPx(), 20.dpToPx())
            val safeBottomMargin = maxOf(safeInsets.bottom + 10.dpToPx(), 20.dpToPx())
            val safeSideMargin = maxOf(maxOf(safeInsets.left, safeInsets.right) + 12.dpToPx(), 16.dpToPx())

            (binding.llTopBar.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                if (lp.topMargin != safeTopMargin || lp.leftMargin != safeSideMargin || lp.rightMargin != safeSideMargin) {
                    lp.topMargin = safeTopMargin
                    lp.leftMargin = safeSideMargin
                    lp.rightMargin = safeSideMargin
                    binding.llTopBar.layoutParams = lp
                }
            }

            (binding.llBottomDock.layoutParams as? ViewGroup.MarginLayoutParams)?.let { lp ->
                if (lp.bottomMargin != safeBottomMargin || lp.leftMargin != safeSideMargin || lp.rightMargin != safeSideMargin) {
                    lp.bottomMargin = safeBottomMargin
                    lp.leftMargin = safeSideMargin
                    lp.rightMargin = safeSideMargin
                    binding.llBottomDock.layoutParams = lp
                }
            }

            insets
        }
    }

    private fun initCameraHelper() {
        cameraHelper = CameraHelper()

        val videoConfig = cameraHelper.videoCaptureConfig
            .setVideoFrameRate(60)
            .setBitRate(14 * 1024 * 1024)
            .setIFrameInterval(1)
            .setAudioCaptureEnable(isAudioCaptureEnabled)
        cameraHelper.videoCaptureConfig = videoConfig

        cameraHelper.setStateCallback(object : ICameraHelper.StateCallback {
            override fun onAttach(device: UsbDevice) {
                runOnUiThread {
                    if (!cameraHelper.isCameraOpened && !isConnectingDevice && hasCameraPermission()) {
                        connectToUsbDevice(device)
                    }
                }
            }

            override fun onDeviceOpen(device: UsbDevice, isFirstOpen: Boolean) {
                runOnUiThread {
                    if (!cameraHelper.isCameraOpened) {
                        try {
                            cameraHelper.openCamera()
                        } catch (_: Exception) {
                            isConnectingDevice = false
                            updateHeaderStatus(getString(R.string.status_no_signal), isConnected = false)
                        }
                    }
                }
            }

            override fun onCameraOpen(device: UsbDevice) {
                runOnUiThread {
                    isConnectingDevice = false
                    connectedDevice = device
                    onCameraStarted(device)
                }
            }

            override fun onCameraClose(device: UsbDevice) {
                runOnUiThread {
                    isConnectingDevice = false
                    onCameraStopped()
                }
            }

            override fun onDeviceClose(device: UsbDevice) {
                runOnUiThread {
                    isConnectingDevice = false
                    connectedDevice = null
                    onCameraStopped()
                }
            }

            override fun onDetach(device: UsbDevice) {
                runOnUiThread {
                    if (connectedDevice?.deviceId == device.deviceId || !cameraHelper.isCameraOpened) {
                        isConnectingDevice = false
                        connectedDevice = null
                        onCameraStopped()
                    }
                }
            }

            override fun onCancel(device: UsbDevice) {
                runOnUiThread {
                    isConnectingDevice = false
                    updateHeaderStatus(getString(R.string.status_no_signal), isConnected = false)
                }
            }
        })
    }

    private fun initViews() {
        binding.cameraTextureView.setCallback(object : CameraViewInterface.Callback {
            override fun onSurfaceCreated(view: CameraViewInterface, surface: Surface) {
                currentSurface = surface
                if (cameraHelper.isCameraOpened && !isSurfaceAttached && surface.isValid) {
                    cameraHelper.addSurface(surface, false)
                    isSurfaceAttached = true
                }
            }

            override fun onSurfaceChanged(view: CameraViewInterface, surface: Surface, width: Int, height: Int) {
            }

            override fun onSurfaceDestroy(view: CameraViewInterface, surface: Surface) {
                if (isSurfaceAttached) {
                    cameraHelper.removeSurface(surface)
                    isSurfaceAttached = false
                }
                currentSurface = null
            }
        })

        applyAspectRatio(currentAspectMode)
    }

    private fun setupListeners() {
        binding.flVideoContainer.setOnClickListener {
            if (cameraHelper.isCameraOpened || isFullscreen) {
                toggleFullscreen()
            }
        }

        binding.btnFullscreenToggle.setOnClickListener {
            toggleFullscreen()
        }

        // Developer website (edvan.org) -> Opens localized mini-modal before navigating
        binding.btnDeveloperSite.setOnClickListener {
            showDeveloperSiteModal()
        }

        binding.btnScanDevices.setOnClickListener {
            if (hasCameraPermission()) {
                checkAndConnectUsbDevice()
            } else {
                requestRequiredPermissionsIfNeeded()
            }
        }

        binding.btnResolution.setOnClickListener {
            showResolutionDialog()
        }

        binding.btnAspectRatio.setOnClickListener {
            currentAspectMode = currentAspectMode.next()
            applyAspectRatio(currentAspectMode)
        }

        binding.btnMirror.setOnClickListener {
            isMirrored = !isMirrored
            syncMirrorUi()
        }

        binding.btnSnapshot.setOnClickListener {
            takePhotoSnapshot()
        }

        binding.btnRecordVideo.setOnClickListener {
            toggleVideoRecording()
        }

        binding.btnAudioToggle.setOnClickListener {
            isAudioCaptureEnabled = !isAudioCaptureEnabled
            syncAudioUiAndStream(showToast = true)
        }

        binding.btnDevicePicker.setOnClickListener {
            showDeviceDialog()
        }
    }

    private fun syncMirrorUi() {
        binding.cameraTextureView.scaleX = if (isMirrored) -1f else 1f
        binding.btnMirror.setBackgroundResource(
            if (isMirrored) R.drawable.bg_pill_button_active else R.drawable.bg_pill_button
        )
    }

    private fun setSystemMusicMuted(muted: Boolean) {
        try {
            val audioManager = getSystemService(Context.AUDIO_SERVICE) as? AudioManager ?: return
            if (muted) {
                if (!didMuteSystemMusic) {
                    audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_MUTE, 0)
                    didMuteSystemMusic = true
                }
            } else if (didMuteSystemMusic) {
                audioManager.adjustStreamVolume(AudioManager.STREAM_MUSIC, AudioManager.ADJUST_UNMUTE, 0)
                didMuteSystemMusic = false
            }
        } catch (_: Exception) {
            didMuteSystemMusic = false
        }
    }

    private fun syncAudioUiAndStream(showToast: Boolean) {
        binding.btnAudioToggle.setImageResource(
            if (isAudioCaptureEnabled) R.drawable.ic_audio_on else R.drawable.ic_audio_off
        )
        binding.btnAudioToggle.setBackgroundResource(
            if (isAudioCaptureEnabled) R.drawable.bg_pill_button_active else R.drawable.bg_pill_button
        )

        val config = cameraHelper.videoCaptureConfig.setAudioCaptureEnable(isAudioCaptureEnabled)
        cameraHelper.videoCaptureConfig = config

        if (cameraHelper.isCameraOpened || !isAudioCaptureEnabled) {
            setSystemMusicMuted(!isAudioCaptureEnabled)
        }

        if (showToast) {
            Toast.makeText(
                this,
                if (isAudioCaptureEnabled) R.string.audio_enabled else R.string.audio_disabled,
                Toast.LENGTH_SHORT
            ).show()
        }
    }

    private fun updateHeaderStatus(text: String, isConnected: Boolean) {
        binding.tvDeviceStatus.text = text
        binding.tvDeviceStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (isConnected) R.color.brand_emerald_accent_bright else R.color.text_muted
            )
        )
    }

    private fun onCameraStarted(device: UsbDevice) {
        binding.llEmptyState.visibility = View.GONE
        val devName = device.productName?.takeIf { it.isNotBlank() && it != "null" } ?: "HDMI USB"
        updateHeaderStatus("● $devName", isConnected = true)

        discoverResolutions()

        currentSurface?.let { surf ->
            if (surf.isValid && !isSurfaceAttached) {
                cameraHelper.addSurface(surf, false)
                isSurfaceAttached = true
            }
        }

        cameraHelper.startPreview()
    }

    private fun onCameraStopped() {
        binding.llEmptyState.visibility = View.VISIBLE
        updateHeaderStatus(getString(R.string.status_no_signal), isConnected = false)
        mainHandler.removeCallbacks(recordingTimerRunnable)
        resetRecordingUi()
        isSurfaceAttached = false
    }

    private fun discoverResolutions() {
        val sizeList = cameraHelper.supportedSizeList
        supportedResolutions.clear()

        if (!sizeList.isNullOrEmpty()) {
            // Prioritize MJPEG format (type 1) over YUYV (type 0) to eliminate USB bandwidth bottlenecks
            val sizeMap = HashMap<String, Size>(sizeList.size)

            for (size in sizeList) {
                val key = "${size.width}x${size.height}"
                val existing = sizeMap[key]

                if (existing == null) {
                    sizeMap[key] = size
                } else {
                    val sizeIsMjpeg = (size.type == UVCCamera.FRAME_FORMAT_MJPEG)
                    val existingIsMjpeg = (existing.type == UVCCamera.FRAME_FORMAT_MJPEG)

                    if (sizeIsMjpeg && !existingIsMjpeg) {
                        sizeMap[key] = size
                    } else if (sizeIsMjpeg == existingIsMjpeg) {
                        val sizeFps = size.fpsList?.maxOrNull() ?: size.fps
                        val existingFps = existing.fpsList?.maxOrNull() ?: existing.fps
                        if (sizeFps > existingFps) {
                            sizeMap[key] = size
                        }
                    }
                }
            }

            val sortedSizes = sizeMap.values.sortedWith(
                compareByDescending<Size> { it.width == 1920 && it.height == 1080 }
                    .thenByDescending { it.type == UVCCamera.FRAME_FORMAT_MJPEG }
                    .thenByDescending { it.width * it.height }
                    .thenByDescending { it.fpsList?.maxOrNull() ?: it.fps }
            )

            for (size in sortedSizes) {
                val bestFps = if (!size.fpsList.isNullOrEmpty()) {
                    if (size.fpsList.contains(60)) 60 else (size.fpsList.maxOrNull() ?: size.fps)
                } else {
                    if (size.fps >= 60) 60 else size.fps
                }

                supportedResolutions.add(
                    ResolutionItem(
                        width = size.width,
                        height = size.height,
                        fps = bestFps,
                        isSelected = false,
                        rawSize = size
                    )
                )
            }

            val targetRes = supportedResolutions.firstOrNull { it.width == 1920 && it.height == 1080 }
                ?: supportedResolutions.firstOrNull()

            targetRes?.let { res ->
                for (i in supportedResolutions.indices) {
                    val item = supportedResolutions[i]
                    supportedResolutions[i] = item.copy(
                        isSelected = item.width == res.width && item.height == res.height
                    )
                }

                selectedResolution = res
                binding.tvCurrentResolution.text = res.dockTitle

                res.rawSize?.let { raw ->
                    cameraHelper.previewSize = raw
                }
            }
        } else {
            val fallback = ResolutionItem(1920, 1080, 60, true)
            supportedResolutions.add(fallback)
            supportedResolutions.add(ResolutionItem(1280, 720, 60, false))
            selectedResolution = fallback
            binding.tvCurrentResolution.text = fallback.dockTitle
        }
    }

    private fun selectResolution(item: ResolutionItem) {
        if (selectedResolution?.width == item.width && selectedResolution?.height == item.height) {
            return
        }

        for (i in supportedResolutions.indices) {
            val current = supportedResolutions[i]
            supportedResolutions[i] = current.copy(
                isSelected = current.width == item.width && current.height == item.height
            )
        }

        selectedResolution = item
        binding.tvCurrentResolution.text = item.dockTitle

        if (cameraHelper.isCameraOpened) {
            cameraHelper.stopPreview()
            val targetSize = item.rawSize
                ?: cameraHelper.supportedSizeList?.firstOrNull {
                    it.width == item.width && it.height == item.height && it.type == UVCCamera.FRAME_FORMAT_MJPEG
                }
                ?: cameraHelper.supportedSizeList?.firstOrNull { it.width == item.width && it.height == item.height }

            cameraHelper.previewSize = targetSize
                ?: Size(UVCCamera.FRAME_FORMAT_MJPEG, item.width, item.height, item.fps, listOf(item.fps))

            cameraHelper.startPreview()
            applyAspectRatio(currentAspectMode)
        }
    }

    private fun showDeveloperSiteModal() {
        activeDialog?.dismiss()

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_developer_site)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)

        val modalWidth = 248.dpToPx()
        dialog.window?.let { win ->
            win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            win.setDimAmount(0.35f)

            val iconLoc = IntArray(2)
            val barLoc = IntArray(2)
            binding.btnDeveloperSite.getLocationOnScreen(iconLoc)
            binding.llTopBar.getLocationOnScreen(barLoc)

            val screenWidth = resources.displayMetrics.widthPixels
            val sideMargin = 16.dpToPx()
            val desiredX = iconLoc[0] + (binding.btnDeveloperSite.width / 2) - (modalWidth / 2)
            val maxAllowedX = (screenWidth - modalWidth - sideMargin).coerceAtLeast(sideMargin)

            val params = win.attributes
            params.gravity = Gravity.TOP or Gravity.START
            params.width = modalWidth
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
            params.x = desiredX.coerceIn(sideMargin, maxAllowedX)
            params.y = barLoc[1] + binding.llTopBar.height + 8.dpToPx()
            win.attributes = params
        }

        val btnVisit = dialog.findViewById<Button>(R.id.btnConfirmVisitSite)
        btnVisit.setOnClickListener {
            dialog.dismiss()
            try {
                startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://edvan.org")))
            } catch (_: Exception) {
                Toast.makeText(this, "https://edvan.org", Toast.LENGTH_SHORT).show()
            }
        }

        activeDialog = dialog
        dialog.show()
    }

    private fun showResolutionDialog() {
        activeDialog?.dismiss()

        if (supportedResolutions.isEmpty()) {
            discoverResolutions()
        }

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_resolutions)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(0.75f)
            setLayout(
                (resources.displayMetrics.widthPixels * 0.86).toInt().coerceAtMost(400.dpToPx()),
                WindowManager.LayoutParams.WRAP_CONTENT
            )
        }

        val rv = dialog.findViewById<RecyclerView>(R.id.rvResolutions)
        val btnClose = dialog.findViewById<ImageButton>(R.id.btnDialogClose)

        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = ResolutionAdapter(supportedResolutions.toList()) { selected ->
            selectResolution(selected)
            dialog.dismiss()
        }

        btnClose.setOnClickListener {
            dialog.dismiss()
        }

        activeDialog = dialog
        dialog.show()
    }

    private fun showDeviceDialog() {
        activeDialog?.dismiss()

        val dialog = Dialog(this)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        dialog.setContentView(R.layout.dialog_devices)
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.window?.apply {
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setDimAmount(0.75f)
            setLayout(
                (resources.displayMetrics.widthPixels * 0.86).toInt().coerceAtMost(400.dpToPx()),
                WindowManager.LayoutParams.WRAP_CONTENT
            )
        }

        val rv = dialog.findViewById<RecyclerView>(R.id.rvDevices)
        val tvNoDevices = dialog.findViewById<TextView>(R.id.tvNoDevices)
        val btnClose = dialog.findViewById<ImageButton>(R.id.btnDeviceDialogClose)

        val usbManager = getSystemService(Context.USB_SERVICE) as UsbManager
        val deviceList = cameraHelper.deviceList?.takeIf { it.isNotEmpty() }
            ?: usbManager.deviceList.values.toList()

        if (deviceList.isEmpty()) {
            tvNoDevices.visibility = View.VISIBLE
            rv.visibility = View.GONE
        } else {
            tvNoDevices.visibility = View.GONE
            rv.visibility = View.VISIBLE

            val activeId = if (cameraHelper.isCameraOpened) connectedDevice?.deviceId else null
            val infoList = deviceList.map { dev ->
                CaptureDeviceInfo(
                    device = dev,
                    name = dev.productName ?: "Placa de Captura",
                    manufacturer = dev.manufacturerName ?: "USB Video",
                    vendorId = dev.vendorId,
                    productId = dev.productId,
                    isSelected = activeId != null && dev.deviceId == activeId
                )
            }

            rv.layoutManager = LinearLayoutManager(this)
            rv.adapter = DeviceAdapter(infoList) { selected ->
                if (!cameraHelper.isCameraOpened || connectedDevice?.deviceId != selected.device.deviceId) {
                    connectToUsbDevice(selected.device)
                }
                dialog.dismiss()
            }
        }

        btnClose.setOnClickListener {
            dialog.dismiss()
        }

        activeDialog = dialog
        dialog.show()
    }

    private fun applyAspectRatio(mode: AspectRatioMode) {
        binding.tvCurrentAspect.text = mode.label
        when (mode) {
            AspectRatioMode.RATIO_16_9 -> binding.cameraTextureView.setAspectRatio(16.0 / 9.0)
            AspectRatioMode.RATIO_4_3 -> binding.cameraTextureView.setAspectRatio(4.0 / 3.0)
            AspectRatioMode.RATIO_FIT -> {
                val res = selectedResolution
                if (res != null && res.height > 0) {
                    binding.cameraTextureView.setAspectRatio(res.width.toDouble() / res.height.toDouble())
                } else {
                    binding.cameraTextureView.setAspectRatio(16.0 / 9.0)
                }
            }
            AspectRatioMode.RATIO_STRETCH -> binding.cameraTextureView.setAspectRatio(0.0)
        }
    }

    private fun toggleFullscreen() {
        isFullscreen = !isFullscreen
        val windowInsetsController = WindowCompat.getInsetsController(window, window.decorView)

        binding.llTopBar.animate().cancel()
        binding.llBottomDock.animate().cancel()

        if (isFullscreen) {
            val topHideOffset = -(binding.llTopBar.bottom.toFloat() + 24.dpToPx())
            val bottomHideOffset = (binding.rootContainer.height - binding.llBottomDock.top + 24.dpToPx()).toFloat()

            binding.llTopBar.animate()
                .translationY(topHideOffset)
                .alpha(0f)
                .setDuration(200)
                .withLayer()
                .withEndAction {
                    if (isFullscreen) binding.llTopBar.visibility = View.INVISIBLE
                }
                .start()

            binding.llBottomDock.animate()
                .translationY(bottomHideOffset)
                .alpha(0f)
                .setDuration(200)
                .withLayer()
                .withEndAction {
                    if (isFullscreen) binding.llBottomDock.visibility = View.INVISIBLE
                }
                .start()

            windowInsetsController.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            windowInsetsController.hide(WindowInsetsCompat.Type.systemBars())

            binding.btnFullscreenToggle.setImageResource(R.drawable.ic_fullscreen_exit)
            binding.btnFullscreenToggle.contentDescription = getString(R.string.exit_fullscreen)
        } else {
            binding.llTopBar.visibility = View.VISIBLE
            binding.llBottomDock.visibility = View.VISIBLE

            binding.llTopBar.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(200)
                .withLayer()
                .start()

            binding.llBottomDock.animate()
                .translationY(0f)
                .alpha(1f)
                .setDuration(200)
                .withLayer()
                .start()

            windowInsetsController.show(WindowInsetsCompat.Type.systemBars())
            binding.btnFullscreenToggle.setImageResource(R.drawable.ic_fullscreen)
            binding.btnFullscreenToggle.contentDescription = getString(R.string.fullscreen)
        }
    }

    private fun takePhotoSnapshot() {
        if (!cameraHelper.isCameraOpened) {
            Toast.makeText(this, R.string.plug_capture_card, Toast.LENGTH_SHORT).show()
            return
        }

        binding.root.performHapticFeedback(HapticFeedbackConstants.KEYBOARD_TAP)
        binding.vShutterFlash.animate().cancel()
        binding.vShutterFlash.alpha = 0.8f
        binding.vShutterFlash.animate()
            .alpha(0f)
            .setDuration(160)
            .withLayer()
            .start()

        val targetWidth = selectedResolution?.width ?: 1920
        val targetHeight = selectedResolution?.height ?: 1080
        val bitmap = binding.cameraTextureView.getBitmap(targetWidth, targetHeight)
            ?: binding.cameraTextureView.bitmap

        if (bitmap != null) {
            val appCtx = applicationContext
            ioExecutor.execute {
                val uri = FileSaveUtils.saveBitmapToGallery(appCtx, bitmap)
                bitmap.recycle()
                runOnUiThread {
                    if (!isDestroyed) {
                        Toast.makeText(
                            this@MainActivity,
                            if (uri != null) R.string.snapshot_success else R.string.snapshot_error,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        } else {
            Toast.makeText(this, R.string.snapshot_error, Toast.LENGTH_SHORT).show()
        }
    }

    private fun toggleVideoRecording() {
        if (!cameraHelper.isCameraOpened) {
            Toast.makeText(this, R.string.plug_capture_card, Toast.LENGTH_SHORT).show()
            return
        }

        if (cameraHelper.isRecording) {
            cameraHelper.stopRecording()
            resetRecordingUi()
            mainHandler.removeCallbacks(recordingTimerRunnable)
        } else {
            val videoFile = FileSaveUtils.createVideoOutputFile(this)
            currentRecordingFile = videoFile
            startVideoRecordingInternal(videoFile, retryWithoutAudio = false)
        }
    }

    private fun startVideoRecordingInternal(videoFile: File, retryWithoutAudio: Boolean) {
        val useAudio = isAudioCaptureEnabled && !retryWithoutAudio
        cameraHelper.videoCaptureConfig = cameraHelper.videoCaptureConfig.setAudioCaptureEnable(useAudio)

        val options = VideoCapture.OutputFileOptions.Builder(videoFile).build()

        try {
            cameraHelper.startRecording(options, object : VideoCapture.OnVideoCaptureCallback {
            override fun onStart() {
                runOnUiThread {
                    recordingStartTime = SystemClock.elapsedRealtime()
                    showRecordingUi()
                    mainHandler.post(recordingTimerRunnable)
                    Toast.makeText(this@MainActivity, R.string.recording_started, Toast.LENGTH_SHORT).show()
                }
            }

            override fun onVideoSaved(outputFileResults: VideoCapture.OutputFileResults) {
                val savedFile = currentRecordingFile ?: videoFile
                val appCtx = applicationContext
                ioExecutor.execute {
                    val uri = FileSaveUtils.exportVideoToGallery(appCtx, savedFile)
                    runOnUiThread {
                        resetRecordingUi()
                        mainHandler.removeCallbacks(recordingTimerRunnable)
                        if (!isDestroyed && uri != null) {
                            Toast.makeText(this@MainActivity, R.string.recording_stopped, Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }

            override fun onError(error: Int, message: String, cause: Throwable?) {
                runOnUiThread {
                    resetRecordingUi()
                    mainHandler.removeCallbacks(recordingTimerRunnable)

                    if (!retryWithoutAudio && isAudioCaptureEnabled) {
                        startVideoRecordingInternal(videoFile, retryWithoutAudio = true)
                    } else {
                        videoFile.delete()
                        Toast.makeText(
                            this@MainActivity,
                            "${getString(R.string.recording_error)}: $message",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
            }
        })
        } catch (e: SecurityException) {
            if (!retryWithoutAudio && isAudioCaptureEnabled) {
                startVideoRecordingInternal(videoFile, retryWithoutAudio = true)
            } else {
                videoFile.delete()
                resetRecordingUi()
                Toast.makeText(this, R.string.recording_error, Toast.LENGTH_SHORT).show()
            }
        } catch (e: Exception) {
            videoFile.delete()
            resetRecordingUi()
            Toast.makeText(this, "${getString(R.string.recording_error)}: ${e.localizedMessage ?: ""}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun showRecordingUi() {
        binding.ivRecordIcon.setImageResource(R.drawable.ic_record_stop)
        binding.tvRecordTimer.text = "00:00"
        binding.tvRecordTimer.visibility = View.VISIBLE
        binding.btnRecordVideo.setBackgroundResource(R.drawable.bg_pill_recording_active)

        binding.vGreenPulsingDot.visibility = View.VISIBLE
        pulseAnimation?.cancel()
        pulseAnimation = ObjectAnimator.ofFloat(binding.vGreenPulsingDot, View.ALPHA, 1f, 0.25f, 1f).apply {
            duration = 1200
            repeatCount = ValueAnimator.INFINITE
            repeatMode = ValueAnimator.RESTART
            start()
        }
    }

    private fun resetRecordingUi() {
        binding.ivRecordIcon.setImageResource(R.drawable.ic_record)
        binding.tvRecordTimer.visibility = View.GONE
        binding.btnRecordVideo.setBackgroundResource(R.drawable.bg_pill_button)

        pulseAnimation?.cancel()
        pulseAnimation = null
        binding.vGreenPulsingDot.visibility = View.GONE
    }

    private fun connectToUsbDevice(device: UsbDevice) {
        isConnectingDevice = true
        updateHeaderStatus(getString(R.string.searching_devices), isConnected = false)
        cameraHelper.selectDevice(device)
    }

    private fun checkAndConnectUsbDevice() {
        if (cameraHelper.isCameraOpened || isConnectingDevice) return

        val usbManager = getSystemService(Context.USB_SERVICE) as UsbManager
        val deviceList = usbManager.deviceList

        if (deviceList.isEmpty()) {
            binding.llEmptyState.visibility = View.VISIBLE
            updateHeaderStatus(getString(R.string.status_no_signal), isConnected = false)
            return
        }

        // Prioritize USB Video Class (UVC = 14) or Miscellaneous IAD (239) capture devices
        val targetDevice = deviceList.values.firstOrNull { dev ->
            dev.deviceClass == UsbConstants.USB_CLASS_VIDEO ||
                dev.deviceClass == UsbConstants.USB_CLASS_MISC ||
                (0 until dev.interfaceCount).any { idx ->
                    dev.getInterface(idx).interfaceClass == UsbConstants.USB_CLASS_VIDEO
                }
        } ?: deviceList.values.firstOrNull()

        targetDevice?.let { dev ->
            connectToUsbDevice(dev)
        }
    }

    private fun hasCameraPermission(): Boolean {
        return ContextCompat.checkSelfPermission(this, Manifest.permission.CAMERA) ==
            PackageManager.PERMISSION_GRANTED
    }

    private fun requestRequiredPermissionsIfNeeded() {
        // Microphone (RECORD_AUDIO) is intentionally excluded; only CAMERA is required by Android 9+ for USB UVC
        val permissionsToRequest = mutableListOf(Manifest.permission.CAMERA)

        if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.P) {
            permissionsToRequest.add(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        }

        val missing = permissionsToRequest.filter {
            ContextCompat.checkSelfPermission(this, it) != PackageManager.PERMISSION_GRANTED
        }

        if (missing.isNotEmpty()) {
            permissionLauncher.launch(missing.toTypedArray())
        }
    }

    override fun onStart() {
        super.onStart()
        if (!isAudioCaptureEnabled) {
            setSystemMusicMuted(true)
        }
        if (hasCameraPermission() && !cameraHelper.isCameraOpened && !isConnectingDevice) {
            checkAndConnectUsbDevice()
        }
    }

    override fun onStop() {
        super.onStop()
        // Never leave the host device media stream muted when backgrounding the app
        setSystemMusicMuted(false)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(STATE_MIRRORED, isMirrored)
        outState.putBoolean(STATE_AUDIO_ENABLED, isAudioCaptureEnabled)
        outState.putInt(STATE_ASPECT_ORDINAL, currentAspectMode.ordinal)
    }

    override fun onDestroy() {
        activeDialog?.dismiss()
        activeDialog = null
        mainHandler.removeCallbacks(recordingTimerRunnable)
        pulseAnimation?.cancel()
        setSystemMusicMuted(false)

        try {
            cameraHelper.release()
        } catch (_: Exception) {
        }
        ioExecutor.shutdown()
        super.onDestroy()
    }

    private fun Int.dpToPx(): Int = (this * resources.displayMetrics.density).toInt()

    companion object {
        private const val STATE_MIRRORED = "state_mirrored"
        private const val STATE_AUDIO_ENABLED = "state_audio_enabled"
        private const val STATE_ASPECT_ORDINAL = "state_aspect_ordinal"
    }
}
