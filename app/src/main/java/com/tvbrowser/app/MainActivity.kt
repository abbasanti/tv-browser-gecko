package com.tvbrowser.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Patterns
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import org.mozilla.geckoview.GeckoResult
import org.mozilla.geckoview.GeckoRuntime
import org.mozilla.geckoview.GeckoSession
import org.mozilla.geckoview.GeckoSessionSettings
import org.mozilla.geckoview.GeckoView
import org.mozilla.geckoview.PanZoomController
import org.mozilla.geckoview.ScreenLength
import java.security.SecureRandom
import kotlin.math.max
import kotlin.math.min

class MainActivity : AppCompatActivity() {

    companion object {
        // GeckoRuntime solo puede existir una vez por proceso
        private var sRuntime: GeckoRuntime? = null

        private fun getRuntime(context: Context): GeckoRuntime {
            return sRuntime ?: GeckoRuntime.create(context.applicationContext).also { sRuntime = it }
        }
    }

    private lateinit var runtime: GeckoRuntime

    private lateinit var mainBrowserLayout: LinearLayout
    private lateinit var webViewContainer: FrameLayout
    private lateinit var geckoView: GeckoView
    private lateinit var urlInput: EditText
    private lateinit var progressBar: ProgressBar
    private lateinit var topBar: LinearLayout
    private lateinit var cursorView: ImageView
    private lateinit var btnCursorMode: Button
    private lateinit var btnDesktopMode: Button
    private lateinit var btnTabsCount: Button

    // Selector de pestañas estilo Chrome Android
    private lateinit var tabSwitcherOverlay: LinearLayout
    private lateinit var rvTabs: RecyclerView
    private lateinit var btnNewTab: Button
    private lateinit var btnCloseAllTabs: Button
    private lateinit var btnCloseSwitcher: Button
    private lateinit var tabsAdapter: TabsAdapter

    // Envío de links desde el celular (servidor local + código QR)
    private lateinit var sendOverlay: LinearLayout
    private lateinit var imgQr: ImageView
    private lateinit var txtSendHint: TextView
    private lateinit var txtSendAddress: TextView
    private lateinit var btnCloseSend: Button
    private lateinit var btnSendLink: Button
    private var linkServer: LinkServer? = null
    private var linkToken = ""

    private val handler = Handler(Looper.getMainLooper())

    private val tabs = mutableListOf<TabItem>()
    private var activeTabIndex = -1
    private var switcherOpening = false

    private var isFullscreen = false

    private var cursorModeEnabled = true
    private var desktopModeEnabled = true
    private var cursorX = 500f
    private var cursorY = 350f
    private val cursorStep = 38f

    private val defaultHomeUrl = "https://www.google.com"

    private val activeTab: TabItem?
        get() = if (activeTabIndex in tabs.indices) tabs[activeTabIndex] else null

    private val activeSession: GeckoSession?
        get() = activeTab?.session

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        runtime = getRuntime(this)

        mainBrowserLayout = findViewById(R.id.mainBrowserLayout)
        webViewContainer = findViewById(R.id.webViewContainer)
        geckoView = findViewById(R.id.geckoView)
        urlInput = findViewById(R.id.urlInput)
        progressBar = findViewById(R.id.progressBar)
        topBar = findViewById(R.id.topBar)
        cursorView = findViewById(R.id.cursorView)
        btnCursorMode = findViewById(R.id.btnCursorMode)
        btnDesktopMode = findViewById(R.id.btnDesktopMode)
        btnTabsCount = findViewById(R.id.btnTabsCount)

        tabSwitcherOverlay = findViewById(R.id.tabSwitcherOverlay)
        rvTabs = findViewById(R.id.rvTabs)
        btnNewTab = findViewById(R.id.btnNewTab)
        btnCloseAllTabs = findViewById(R.id.btnCloseAllTabs)
        btnCloseSwitcher = findViewById(R.id.btnCloseSwitcher)

        sendOverlay = findViewById(R.id.sendOverlay)
        imgQr = findViewById(R.id.imgQr)
        txtSendHint = findViewById(R.id.txtSendHint)
        txtSendAddress = findViewById(R.id.txtSendAddress)
        btnCloseSend = findViewById(R.id.btnCloseSend)
        btnSendLink = findViewById(R.id.btnSendLink)

        val btnBack: Button = findViewById(R.id.btnBack)
        val btnForward: Button = findViewById(R.id.btnForward)
        val btnReload: Button = findViewById(R.id.btnReload)
        val btnHome: Button = findViewById(R.id.btnHome)
        val btnGo: Button = findViewById(R.id.btnGo)

        setupTabSwitcher()
        setupLinkReceiver()

        btnBack.setOnClickListener {
            activeTab?.let { if (it.canGoBack) it.session.goBack() }
        }

        btnForward.setOnClickListener {
            activeTab?.let { if (it.canGoForward) it.session.goForward() }
        }

        btnReload.setOnClickListener {
            activeSession?.reload()
        }

        btnHome.setOnClickListener {
            loadUrlOrSearch(defaultHomeUrl)
        }

        btnGo.setOnClickListener {
            loadUrlOrSearch(urlInput.text.toString())
            hideKeyboard()
        }

        btnTabsCount.setOnClickListener {
            openTabSwitcher()
        }

        btnNewTab.setOnClickListener {
            createNewTab(defaultHomeUrl, switchTo = true)
            closeTabSwitcher()
        }

        btnCloseAllTabs.setOnClickListener {
            closeAllTabsAndOpenNew()
        }

        btnCloseSwitcher.setOnClickListener {
            closeTabSwitcher()
        }

        btnCursorMode.setOnClickListener {
            cursorModeEnabled = !cursorModeEnabled
            updateCursorVisibility()
            val status = if (cursorModeEnabled) {
                "Puntero virtual ACTIVADO (cruceta + OK)"
            } else {
                "Puntero virtual DESACTIVADO (scroll directo)"
            }
            Toast.makeText(this, status, Toast.LENGTH_SHORT).show()
        }

        btnDesktopMode.setOnClickListener {
            desktopModeEnabled = !desktopModeEnabled
            tabs.forEach { applyDesktopMode(it.session) }
            activeSession?.reload()
            btnDesktopMode.text = if (desktopModeEnabled) "PC: ON" else "PC: OFF"
        }

        urlInput.setOnEditorActionListener { _, actionId, event ->
            if (actionId == EditorInfo.IME_ACTION_GO ||
                actionId == EditorInfo.IME_ACTION_SEARCH ||
                (event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action == KeyEvent.ACTION_DOWN)
            ) {
                loadUrlOrSearch(urlInput.text.toString())
                hideKeyboard()
                geckoView.requestFocus()
                true
            } else {
                false
            }
        }

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                when {
                    isFullscreen -> activeSession?.exitFullScreen()
                    sendOverlay.visibility == View.VISIBLE -> closeSendOverlay()
                    tabSwitcherOverlay.visibility == View.VISIBLE -> closeTabSwitcher()
                    activeTab?.canGoBack == true -> activeSession?.goBack()
                    else -> {
                        isEnabled = false
                        onBackPressedDispatcher.onBackPressed()
                    }
                }
            }
        })

        webViewContainer.post {
            cursorX = webViewContainer.width / 2f
            cursorY = webViewContainer.height / 2f
            updateCursorVisibility()
        }

        // Abrir la primera pestaña al iniciar
        createNewTab(defaultHomeUrl, switchTo = true)
    }

    override fun onStart() {
        super.onStart()
        if (geckoView.session != null) activeSession?.setActive(true)
    }

    override fun onStop() {
        activeSession?.setActive(false)
        super.onStop()
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        linkServer?.stop()
        geckoView.releaseSession()
        tabs.forEach { if (it.session.isOpen) it.session.close() }
        tabs.clear()
        super.onDestroy()
    }

    private fun setupTabSwitcher() {
        tabsAdapter = TabsAdapter(
            tabs = tabs,
            getActiveIndex = { activeTabIndex },
            onTabSelected = { index ->
                switchToTab(index)
                closeTabSwitcher()
            },
            onTabMenu = { index ->
                showTabMenu(index)
            }
        )
        rvTabs.layoutManager = GridLayoutManager(this, 3)
        rvTabs.adapter = tabsAdapter
        // Sin animaciones para que el foco del D-Pad no se pierda al refrescar miniaturas
        rvTabs.itemAnimator = null
    }

    private fun openTabSwitcher() {
        if (switcherOpening || tabSwitcherOverlay.visibility == View.VISIBLE) return
        switcherOpening = true

        // Primero se captura la miniatura (con el navegador todavía visible) y después se abre
        // el selector. Si la captura tarda o falla, se abre igual a los 600 ms.
        var shown = false
        val showRunnable = Runnable {
            if (!shown) {
                shown = true
                switcherOpening = false
                showTabSwitcher()
            }
        }
        captureCurrentTabPreview { showRunnable.run() }
        handler.postDelayed(showRunnable, 600L)
    }

    private fun showTabSwitcher() {
        tabsAdapter.notifyDataSetChanged()
        cursorView.visibility = View.GONE

        // Bloquear foco en el navegador de fondo para que el D-Pad NO se escape detrás del modal
        mainBrowserLayout.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        mainBrowserLayout.visibility = View.INVISIBLE

        tabSwitcherOverlay.visibility = View.VISIBLE
        tabSwitcherOverlay.bringToFront()

        // Enfocar directamente la cuadrícula o el botón "+ Nueva pestaña"
        rvTabs.post {
            val targetHolder = rvTabs.findViewHolderForAdapterPosition(activeTabIndex)
            if (targetHolder != null) {
                targetHolder.itemView.requestFocus()
            } else {
                btnNewTab.requestFocus()
            }
        }
    }

    private fun closeTabSwitcher() {
        tabSwitcherOverlay.visibility = View.GONE

        // Restaurar foco y visibilidad del navegador principal
        mainBrowserLayout.visibility = View.VISIBLE
        mainBrowserLayout.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS

        geckoView.requestFocus()
        updateCursorVisibility()
    }

    /** Captura una miniatura de la pestaña activa. [onDone] se llama siempre (con o sin éxito). */
    private fun captureCurrentTabPreview(onDone: () -> Unit) {
        val tab = activeTab
        if (tab == null || geckoView.session !== tab.session || geckoView.width <= 0 || geckoView.height <= 0) {
            onDone()
            return
        }
        try {
            geckoView.capturePixels().accept({ bmp ->
                try {
                    if (bmp != null) {
                        val scale = 0.25f
                        val w = max(1, (bmp.width * scale).toInt())
                        val h = max(1, (bmp.height * scale).toInt())
                        val scaled = Bitmap.createScaledBitmap(bmp, w, h, true)
                        tab.preview = scaled
                        if (tabSwitcherOverlay.visibility == View.VISIBLE) {
                            val idx = tabs.indexOf(tab)
                            if (idx >= 0) tabsAdapter.notifyItemChanged(idx)
                        }
                    }
                } catch (_: Exception) {
                }
                onDone()
            }, {
                onDone()
            })
        } catch (_: Exception) {
            onDone()
        }
    }

    private fun buildSessionSettings(): GeckoSessionSettings {
        return GeckoSessionSettings.Builder()
            .userAgentMode(
                if (desktopModeEnabled) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
                else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
            )
            .viewportMode(
                if (desktopModeEnabled) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
                else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
            )
            .build()
    }

    /**
     * Crea una pestaña. Si [preparedSession] no es nulo (ventanas que abre una página con
     * window.open o target="_blank"), esa sesión todavía está cerrada y la abre GeckoView.
     */
    private fun createNewTab(
        initialUrl: String?,
        switchTo: Boolean = true,
        preparedSession: GeckoSession? = null
    ): TabItem {
        val session = preparedSession ?: GeckoSession(buildSessionSettings())

        val tabItem = TabItem(
            session = session,
            title = "Nueva pestaña",
            url = initialUrl ?: defaultHomeUrl
        )

        attachDelegates(tabItem)
        if (preparedSession == null) {
            session.open(runtime)
        }
        tabs.add(tabItem)
        updateTabCounterBadge()

        val newIndex = tabs.size - 1
        if (switchTo) {
            switchToTab(newIndex)
        }

        if (preparedSession == null && !initialUrl.isNullOrBlank()) {
            loadUrlOrSearchInTab(tabItem, initialUrl)
        }
        return tabItem
    }

    private fun switchToTab(index: Int) {
        if (index !in tabs.indices) return

        val selectedTab = tabs[index]

        if (activeTabIndex in tabs.indices && activeTabIndex != index) {
            val previous = tabs[activeTabIndex].session
            if (previous.isOpen) previous.setActive(false)
        }

        activeTabIndex = index

        attachSession(selectedTab.session, 0)

        urlInput.setText(selectedTab.url)
        progressBar.visibility = View.GONE
        updateTabCounterBadge()
        updateCursorVisibility()
    }

    /** Muestra la sesión en el GeckoView. Si todavía no abrió (popups), reintenta unos instantes. */
    private fun attachSession(session: GeckoSession, attempt: Int) {
        // Si mientras tanto se cambió de pestaña, no hacer nada
        if (activeSession !== session) return

        if (!session.isOpen) {
            if (attempt < 40) {
                handler.postDelayed({ attachSession(session, attempt + 1) }, 50L)
            }
            return
        }

        if (geckoView.session !== session) {
            geckoView.releaseSession()
            geckoView.setSession(session)
        }
        session.setActive(true)

        if (tabSwitcherOverlay.visibility != View.VISIBLE) {
            geckoView.requestFocus()
        }
        updateCursorVisibility()
    }

    private fun closeTab(index: Int) {
        if (index !in tabs.indices) return

        val removedTab = tabs.removeAt(index)
        if (geckoView.session === removedTab.session) {
            geckoView.releaseSession()
        }
        if (removedTab.session.isOpen) removedTab.session.close()

        if (tabs.isEmpty()) {
            activeTabIndex = -1
            createNewTab(defaultHomeUrl, switchTo = true)
            closeTabSwitcher()
            return
        }

        if (index == activeTabIndex) {
            val nextIndex = min(index, tabs.size - 1)
            activeTabIndex = -1
            switchToTab(nextIndex)
        } else if (index < activeTabIndex) {
            activeTabIndex -= 1
        }

        updateTabCounterBadge()
        tabsAdapter.notifyDataSetChanged()

        // Mantener el foco dentro del selector tras cerrar una pestaña
        rvTabs.post {
            val focusIdx = min(index, tabs.size - 1)
            val holder = rvTabs.findViewHolderForAdapterPosition(focusIdx)
            if (holder != null) {
                holder.itemView.requestFocus()
            } else {
                btnNewTab.requestFocus()
            }
        }
    }

    private fun closeAllTabsAndOpenNew() {
        geckoView.releaseSession()
        tabs.forEach { tab ->
            if (tab.session.isOpen) tab.session.close()
        }
        tabs.clear()
        activeTabIndex = -1
        createNewTab(defaultHomeUrl, switchTo = true)
        closeTabSwitcher()
    }

    /** Menú de una pestaña (se abre manteniendo OK sobre la tarjeta). */
    private fun showTabMenu(index: Int) {
        if (index !in tabs.indices) return
        val tab = tabs[index]

        val labels = mutableListOf("Abrir", "Cerrar pestaña")
        val actions = mutableListOf<() -> Unit>(
            { switchToTab(index); closeTabSwitcher() },
            { closeTab(index) }
        )
        if (tabs.size > 1) {
            labels.add("Cerrar las demás")
            actions.add { closeOtherTabs(index) }
        }
        labels.add("Cancelar")
        actions.add { }

        AlertDialog.Builder(this)
            .setTitle(tab.title.ifBlank { "Nueva pestaña" })
            .setItems(labels.toTypedArray()) { _, which ->
                // Se ejecuta cuando el menú ya se cerró, para no perder el foco del D-Pad
                rvTabs.post { actions[which]() }
            }
            .show()
    }

    private fun closeOtherTabs(keepIndex: Int) {
        if (keepIndex !in tabs.indices) return
        val keep = tabs[keepIndex]
        val attached = geckoView.session
        if (attached != null && attached !== keep.session) {
            geckoView.releaseSession()
        }
        tabs.filter { it !== keep }.forEach { tab ->
            if (tab.session.isOpen) tab.session.close()
        }
        tabs.clear()
        tabs.add(keep)
        activeTabIndex = -1
        switchToTab(0)
        updateTabCounterBadge()
        tabsAdapter.notifyDataSetChanged()
        rvTabs.post {
            rvTabs.findViewHolderForAdapterPosition(0)?.itemView?.requestFocus()
                ?: btnNewTab.requestFocus()
        }
    }

    private fun updateTabCounterBadge() {
        btnTabsCount.text = "[ ${tabs.size} ]"
    }

    private fun attachDelegates(tabItem: TabItem) {
        val session = tabItem.session

        session.navigationDelegate = object : GeckoSession.NavigationDelegate {
            override fun onLocationChange(
                session: GeckoSession,
                url: String?,
                perms: List<GeckoSession.PermissionDelegate.ContentPermission>,
                hasUserGesture: Boolean
            ) {
                if (url != null) tabItem.url = url
                if (activeSession === session && !urlInput.hasFocus() && url != null) {
                    urlInput.setText(url)
                }
            }

            override fun onCanGoBack(session: GeckoSession, canGoBack: Boolean) {
                tabItem.canGoBack = canGoBack
            }

            override fun onCanGoForward(session: GeckoSession, canGoForward: Boolean) {
                tabItem.canGoForward = canGoForward
            }

            // Páginas que abren ventanas nuevas (window.open, target="_blank") -> nueva pestaña
            override fun onNewSession(session: GeckoSession, uri: String): GeckoResult<GeckoSession>? {
                val newSession = GeckoSession(buildSessionSettings())
                createNewTab(initialUrl = uri, switchTo = true, preparedSession = newSession)
                Toast.makeText(this@MainActivity, "Nueva pestaña abierta", Toast.LENGTH_SHORT).show()
                return GeckoResult.fromValue(newSession)
            }
        }

        session.progressDelegate = object : GeckoSession.ProgressDelegate {
            override fun onPageStart(session: GeckoSession, url: String) {
                tabItem.url = url
                if (activeSession === session) {
                    progressBar.visibility = View.VISIBLE
                    if (!urlInput.hasFocus()) {
                        urlInput.setText(url)
                    }
                }
            }

            override fun onPageStop(session: GeckoSession, success: Boolean) {
                if (activeSession === session) {
                    progressBar.visibility = View.GONE
                    if (!urlInput.hasFocus()) {
                        urlInput.setText(tabItem.url)
                    }
                }
            }

            override fun onProgressChange(session: GeckoSession, progress: Int) {
                if (activeSession === session && !isFullscreen) {
                    progressBar.progress = progress
                    progressBar.visibility = if (progress < 100) View.VISIBLE else View.GONE
                }
            }
        }

        session.contentDelegate = object : GeckoSession.ContentDelegate {
            override fun onTitleChange(session: GeckoSession, title: String?) {
                if (!title.isNullOrBlank()) {
                    tabItem.title = title
                }
            }

            // Video en pantalla completa: GeckoView lo dibuja en la misma vista, solo ocultamos la barra
            override fun onFullScreen(session: GeckoSession, fullScreen: Boolean) {
                if (activeSession === session) {
                    setFullscreenUi(fullScreen)
                }
            }

            override fun onCloseRequest(session: GeckoSession) {
                val idx = tabs.indexOfFirst { it.session === session }
                if (idx >= 0) closeTab(idx)
            }

            override fun onCrash(session: GeckoSession) {
                recoverSession(tabItem)
            }

            override fun onKill(session: GeckoSession) {
                recoverSession(tabItem)
            }
        }
    }

    /** Reabre la sesión de una pestaña cuyo proceso de contenido se cayó o fue cerrado por el sistema. */
    private fun recoverSession(tabItem: TabItem) {
        val session = tabItem.session
        val wasActive = activeSession === session
        if (geckoView.session === session) {
            geckoView.releaseSession()
        }
        if (session.isOpen) session.close()
        session.open(runtime)
        session.loadUri(tabItem.url)
        if (wasActive) {
            attachSession(session, 0)
        }
    }

    private fun setFullscreenUi(enabled: Boolean) {
        isFullscreen = enabled
        topBar.visibility = if (enabled) View.GONE else View.VISIBLE
        if (enabled) progressBar.visibility = View.GONE

        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (enabled) {
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
        updateCursorVisibility()
    }

    private fun applyDesktopMode(session: GeckoSession) {
        session.settings.setUserAgentMode(
            if (desktopModeEnabled) GeckoSessionSettings.USER_AGENT_MODE_DESKTOP
            else GeckoSessionSettings.USER_AGENT_MODE_MOBILE
        )
        session.settings.setViewportMode(
            if (desktopModeEnabled) GeckoSessionSettings.VIEWPORT_MODE_DESKTOP
            else GeckoSessionSettings.VIEWPORT_MODE_MOBILE
        )
    }

    private fun loadUrlOrSearch(rawInput: String) {
        val currentTab = activeTab ?: return
        loadUrlOrSearchInTab(currentTab, rawInput)
    }

    private fun loadUrlOrSearchInTab(tabItem: TabItem, rawInput: String) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return

        val finalUrl = when {
            trimmed.startsWith("http://") || trimmed.startsWith("https://") -> trimmed
            Patterns.WEB_URL.matcher(trimmed).matches() && !trimmed.contains(" ") -> "https://$trimmed"
            else -> "https://www.google.com/search?q=${trimmed.replace(" ", "+")}"
        }
        tabItem.url = finalUrl
        tabItem.session.loadUri(finalUrl)
    }

    private fun updateCursorVisibility() {
        if (cursorModeEnabled &&
            activeSession != null &&
            geckoView.hasFocus() &&
            !isFullscreen &&
            tabSwitcherOverlay.visibility != View.VISIBLE &&
            sendOverlay.visibility != View.VISIBLE
        ) {
            cursorView.visibility = View.VISIBLE
            cursorView.x = cursorX
            cursorView.y = cursorY + topBar.height
            btnCursorMode.text = "Puntero: ON"
        } else {
            cursorView.visibility = View.GONE
            btnCursorMode.text = if (cursorModeEnabled) "Puntero: ON" else "Puntero: OFF"
        }
    }

    private fun scrollPage(dy: Int) {
        activeSession?.panZoomController?.scrollBy(
            ScreenLength.fromPixels(0.0),
            ScreenLength.fromPixels(dy.toDouble()),
            PanZoomController.SCROLL_BEHAVIOR_AUTO
        )
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        // Pantalla del QR abierta: el D-Pad solo se mueve dentro de ella
        if (sendOverlay.visibility == View.VISIBLE) {
            cursorView.visibility = View.GONE
            if (currentFocus == null || !isViewInside(currentFocus, sendOverlay)) {
                btnCloseSend.requestFocus()
            }
            return super.dispatchKeyEvent(event)
        }

        // Si el selector de pestañas está abierto, dejar que el D-Pad navegue libremente solo dentro del selector
        if (tabSwitcherOverlay.visibility == View.VISIBLE) {
            cursorView.visibility = View.GONE
            if (currentFocus == null || !isViewInside(currentFocus, tabSwitcherOverlay)) {
                btnNewTab.requestFocus()
            }
            return super.dispatchKeyEvent(event)
        }

        if (cursorModeEnabled &&
            activeSession != null &&
            geckoView.hasFocus() &&
            !isFullscreen
        ) {
            if (event.action == KeyEvent.ACTION_DOWN) {
                when (event.keyCode) {
                    KeyEvent.KEYCODE_DPAD_UP -> {
                        if (cursorY <= 15f) {
                            cursorView.visibility = View.GONE
                            urlInput.requestFocus()
                            return true
                        }
                        cursorY = max(0f, cursorY - cursorStep)
                        if (cursorY < 60f) scrollPage(-120)
                        updateCursorVisibility()
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_DOWN -> {
                        val maxY = max(0f, (webViewContainer.height - cursorView.height).toFloat())
                        cursorY = min(maxY, cursorY + cursorStep)
                        if (cursorY > maxY - 60f) scrollPage(120)
                        updateCursorVisibility()
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_LEFT -> {
                        cursorX = max(0f, cursorX - cursorStep)
                        updateCursorVisibility()
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_RIGHT -> {
                        val maxX = max(0f, (webViewContainer.width - cursorView.width).toFloat())
                        cursorX = min(maxX, cursorX + cursorStep)
                        updateCursorVisibility()
                        return true
                    }
                    KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER -> {
                        simulateClick(cursorX + 8f, cursorY + 8f)
                        return true
                    }
                }
            }
        }
        val handled = super.dispatchKeyEvent(event)
        updateCursorVisibility()
        return handled
    }

    private fun isViewInside(child: View?, parent: ViewGroup): Boolean {
        var current = child?.parent
        while (current != null) {
            if (current === parent) return true
            current = current.parent
        }
        return false
    }

    /** Simula un toque en la posición del puntero virtual (coordenadas del GeckoView). */
    private fun simulateClick(x: Float, y: Float) {
        val downTime = SystemClock.uptimeMillis()
        val eventTime = SystemClock.uptimeMillis() + 40
        val downEvent = MotionEvent.obtain(downTime, eventTime, MotionEvent.ACTION_DOWN, x, y, 0)
        val upEvent = MotionEvent.obtain(downTime, eventTime + 40, MotionEvent.ACTION_UP, x, y, 0)
        downEvent.source = InputDevice.SOURCE_TOUCHSCREEN
        upEvent.source = InputDevice.SOURCE_TOUCHSCREEN
        geckoView.dispatchTouchEvent(downEvent)
        geckoView.dispatchTouchEvent(upEvent)
        downEvent.recycle()
        upEvent.recycle()
    }

    // ---------- Envío de links desde el celular ----------

    private fun setupLinkReceiver() {
        linkToken = getOrCreateLinkToken()
        linkServer = LinkServer(linkToken) { url ->
            runOnUiThread { receiveLink(url) }
        }.also { it.start() }

        btnSendLink.setOnClickListener { openSendOverlay() }
        btnCloseSend.setOnClickListener { closeSendOverlay() }
    }

    /** Código de acceso fijo (se guarda) para que el acceso directo del celular siga sirviendo. */
    private fun getOrCreateLinkToken(): String {
        val prefs = getSharedPreferences("tvbrowser", MODE_PRIVATE)
        val saved = prefs.getString("link_token", null)
        if (!saved.isNullOrEmpty()) return saved
        val bytes = ByteArray(4)
        SecureRandom().nextBytes(bytes)
        val token = bytes.joinToString("") { "%02x".format(it) }
        prefs.edit().putString("link_token", token).apply()
        return token
    }

    private fun openSendOverlay() {
        val ip = LinkServer.findLocalIp()
        val port = linkServer?.port ?: -1

        if (ip == null || port < 0) {
            imgQr.setImageDrawable(null)
            txtSendAddress.text = if (ip == null) "La TV no está conectada a una red" else "No se pudo iniciar el servidor"
        } else {
            val address = "http://$ip:$port/?k=$linkToken"
            imgQr.setImageBitmap(buildQrBitmap(address, 480))
            txtSendAddress.text = "http://$ip:$port"
        }

        cursorView.visibility = View.GONE
        mainBrowserLayout.descendantFocusability = ViewGroup.FOCUS_BLOCK_DESCENDANTS
        mainBrowserLayout.visibility = View.INVISIBLE

        sendOverlay.visibility = View.VISIBLE
        sendOverlay.bringToFront()
        btnCloseSend.requestFocus()
    }

    private fun closeSendOverlay() {
        sendOverlay.visibility = View.GONE
        mainBrowserLayout.visibility = View.VISIBLE
        mainBrowserLayout.descendantFocusability = ViewGroup.FOCUS_AFTER_DESCENDANTS
        geckoView.requestFocus()
        updateCursorVisibility()
    }

    /** Llega un link (o una búsqueda) desde el celular: se abre en una pestaña nueva. */
    private fun receiveLink(raw: String) {
        if (sendOverlay.visibility == View.VISIBLE) closeSendOverlay()
        if (tabSwitcherOverlay.visibility == View.VISIBLE) closeTabSwitcher()
        if (isFullscreen) activeSession?.exitFullScreen()
        createNewTab(raw, switchTo = true)
        Toast.makeText(this, "Link recibido desde el celular", Toast.LENGTH_LONG).show()
    }

    private fun buildQrBitmap(text: String, size: Int): Bitmap {
        val hints = mapOf<EncodeHintType, Any>(
            EncodeHintType.MARGIN to 1,
            EncodeHintType.CHARACTER_SET to "UTF-8"
        )
        val matrix = QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, size, size, hints)
        val pixels = IntArray(size * size)
        for (y in 0 until size) {
            for (x in 0 until size) {
                pixels[y * size + x] = if (matrix.get(x, y)) Color.BLACK else Color.WHITE
            }
        }
        return Bitmap.createBitmap(pixels, size, size, Bitmap.Config.ARGB_8888)
    }

    private fun hideKeyboard() {
        val imm = getSystemService(INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(urlInput.windowToken, 0)
    }
}
