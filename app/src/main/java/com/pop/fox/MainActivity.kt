package com.pop.fox

import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Bundle
import android.text.Editable
import android.text.InputType
import android.text.TextWatcher
import android.util.Base64
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Spinner
import android.widget.ArrayAdapter
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.nio.charset.StandardCharsets
import java.text.DateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Suppress("DEPRECATION")
class MainActivity : Activity() {

    companion object {
        private const val IMAGE_PICKER_REQUEST = 4102
        private const val PAGES_BASE_URL =
            "https://ailrhame.github.io/klencod-kotlin-N5CR4_PopUp_NativeAlerts_NoCounter_v4/"
        private const val PREFS_NAME = "n5cr4_popup_ui"
        private const val PREF_THEME = "theme"
        private const val THEME_COMMAND = "command"
        private const val THEME_OBSIDIAN = "obsidian"
        private const val MAX_MESSAGE_LENGTH = 500
        private const val MAX_NAME_LENGTH = 60
        private const val MAX_COUNT = 1_000_000 // 0 = بلا نهاية
    }

    private data class Palette(
        val background: Int,
        val surface: Int,
        val surfaceRaised: Int,
        val text: Int,
        val muted: Int,
        val accent: Int,
        val border: Int,
        val danger: Int
    )

    private val commandPalette = Palette(
        background = Color.rgb(8, 9, 11),
        surface = Color.rgb(19, 20, 22),
        surfaceRaised = Color.rgb(29, 29, 30),
        text = Color.rgb(245, 242, 234),
        muted = Color.rgb(160, 158, 151),
        accent = Color.rgb(218, 184, 103),
        border = Color.rgb(70, 59, 34),
        danger = Color.rgb(235, 102, 102)
    )

    private val obsidianPalette = Palette(
        background = Color.rgb(12, 14, 18),
        surface = Color.rgb(24, 27, 33),
        surfaceRaised = Color.rgb(34, 38, 46),
        text = Color.rgb(236, 239, 244),
        muted = Color.rgb(151, 159, 171),
        accent = Color.rgb(210, 219, 232),
        border = Color.rgb(65, 73, 85),
        danger = Color.rgb(240, 112, 112)
    )

    private lateinit var store: ScenarioStore
    private lateinit var root: LinearLayout
    private lateinit var content: LinearLayout
    private lateinit var currentPalette: Palette
    private var themeMode: String = THEME_COMMAND
    private var currentTab: String = "home"
    private var draft = PopScenario()
    private var draftIsSaved = false
    private var generatedLink = ""
    private var generatedLinkPanel: LinearLayout? = null
    private var livePreviewText: TextView? = null
    private var imagePreviewView: ImageView? = null
    private var imageStatusView: TextView? = null
    private var nameInput: EditText? = null
    private var targetInput: EditText? = null
    private var countInput: EditText? = null
    private var messagesInput: EditText? = null
    private var repeatInput: EditText? = null
    private var modeSpinner: Spinner? = null
    private var pauseSpinner: Spinner? = null
    private var previewBitmap: Bitmap? = null
    private var showOnlyFavorites = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = ScenarioStore(this)
        themeMode = getSharedPreferences(PREFS_NAME, MODE_PRIVATE)
            .getString(PREF_THEME, THEME_COMMAND) ?: THEME_COMMAND
        currentPalette = palette()
        configureSystemBars()
        buildShell()
        handleIncomingIntent(intent)
    }

    private fun palette(): Palette = if (themeMode == THEME_OBSIDIAN) obsidianPalette else commandPalette

    private fun configureSystemBars() {
        window.statusBarColor = palette().background
        window.navigationBarColor = palette().background
        window.clearFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS)
        window.decorView.systemUiVisibility = 0
    }

    private fun buildShell() {
        currentPalette = palette()
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundColor(currentPalette.background)
            setPadding(dp(18), dp(12), dp(18), dp(10))
        }
        setContentView(root)

        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(4), dp(8), dp(4), dp(14))
        }
        val heading = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        heading.addView(text("N5CR4", 25f, currentPalette.accent, true))
        heading.addView(text("POP-UP COMMAND CENTER", 10f, currentPalette.muted, true))
        header.addView(heading, LinearLayout.LayoutParams(0, -2, 1f))
        header.addView(pillButton(if (themeMode == THEME_COMMAND) "OBSIDIAN" else "GOLD", false) {
            toggleTheme()
        })
        root.addView(header)

        val navScroll = HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false
        }
        val nav = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(
            "home" to "الرئيسية",
            "create" to "المنشئ",
            "library" to "المكتبة",
            "history" to "السجل",
            "settings" to "الإعدادات"
        ).forEach { (key, title) ->
            nav.addView(
                pillButton(title, currentTab == key) { navigate(key) },
                LinearLayout.LayoutParams(-2, dp(42)).apply { marginEnd = dp(7) }
            )
        }
        navScroll.addView(nav)
        root.addView(navScroll)

        val divider = View(this).apply { setBackgroundColor(currentPalette.border) }
        root.addView(divider, LinearLayout.LayoutParams(-1, dp(1)).apply {
            topMargin = dp(10)
            bottomMargin = dp(10)
        })

        val scroll = ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
        }
        content = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(4), 0, dp(24))
        }
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        renderCurrentTab()
    }

    private fun navigate(tab: String) {
        if (tab == "create" && currentTab != "create") {
            generatedLink = ""
        }
        currentTab = tab
        buildShell()
    }

    private fun renderCurrentTab() {
        content.removeAllViews()
        when (currentTab) {
            "create" -> renderCreate()
            "library" -> renderLibrary()
            "history" -> renderHistory()
            "settings" -> renderSettings()
            else -> renderHome()
        }
    }

    private fun renderHome() {
        addSectionTitle("مركز التحكم", "مساحة N5CR4 لإدارة السيناريوهات والروابط")
        addCard {
            addView(text("CORE STATUS", 10f, currentPalette.accent, true))
            addView(text("منشئ التنبيهات جاهز", 20f, currentPalette.text, true))
            addView(text("احفظ السيناريوهات محلياً، راجعها، ثم أنشئ رابط مشاركة قابل للتحرير.", 13f, currentPalette.muted))
            addView(pillButton("+ إنشاء سيناريو جديد", true) {
                draft = PopScenario()
                draftIsSaved = false
                generatedLink = ""
                navigate("create")
            }, LinearLayout.LayoutParams(-1, dp(48)).apply { topMargin = dp(10) })
        }

        val scenarios = store.loadScenarios()
        val history = store.loadHistory()
        val favorites = history.count { it.favorite } + scenarios.count { it.favorite }
        val metrics = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        metrics.addView(metricCard("${scenarios.size}", "سيناريو محفوظ"), LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(7) })
        metrics.addView(metricCard("${history.size}", "رابط في السجل"), LinearLayout.LayoutParams(0, -2, 1f).apply { marginEnd = dp(7) })
        metrics.addView(metricCard("$favorites", "عنصر مفضل"), LinearLayout.LayoutParams(0, -2, 1f))
        content.addView(metrics)

        addSectionTitle("اختصارات", "الوصول السريع إلى أدواتك")
        addShortcut("مكتبة السيناريوهات", "استعرض، عدّل، أو استنسخ سيناريو محفوظاً") { navigate("library") }
        addShortcut("سجل الروابط", "افتح الروابط السابقة أو أعد تحريرها") { navigate("history") }
        addShortcut("معرض الصور", "إدارة الصور المضغوطة المحفوظة داخل التطبيق") { showImageGallery() }
        addShortcut("المظهر", "التبديل بين DARK COMMAND وOBSIDIAN MINIMAL") { navigate("settings") }

        addSectionTitle("آخر نشاط", "أحدث الروابط المنشأة")
        val recent = history.take(3)
        if (recent.isEmpty()) {
            addCard { addView(text("لا توجد روابط بعد. أنشئ أول سيناريو لتظهر هنا.", 13f, currentPalette.muted)) }
        } else {
            recent.forEach { entry ->
                addCard {
                    addView(text(entry.name, 15f, currentPalette.text, true))
                    addView(text(formatDate(entry.createdAt), 11f, currentPalette.muted))
                    addView(rowOf(
                        pillButton("فتح السجل", false) { openHistoryEntry(entry) },
                        pillButton("مشاركة", true) { shareLink(entry.url, entry.name) }
                    ))
                }
            }
        }
    }

    private fun renderCreate() {
        addSectionTitle("محرر السيناريو", "أنشئ الرسائل، راجع المعاينة، ثم احفظ أو أنشئ الرابط")
        val name = createField("اسم السيناريو", draft.name, false, InputType.TYPE_CLASS_TEXT)
        nameInput = name
        name.addTextChangedListener(simpleWatcher { draft.name = it.take(MAX_NAME_LENGTH); updateLivePreview() })
        addLabeledField("اسم السيناريو", name)

        val target = createField("https://example.com", draft.targetUrl, false, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_URI)
        targetInput = target
        target.addTextChangedListener(simpleWatcher { draft.targetUrl = it; updateLivePreview() })
        addLabeledField("وجهة اختيارية بعد انتهاء التنبيهات", target)

        addSectionTitle("الصورة", "معرض داخلي مع قص مركزي وضغط تلقائي")
        val imageCard = vertical()
        val preview = ImageView(this).apply {
            adjustViewBounds = true
            scaleType = ImageView.ScaleType.CENTER_CROP
            visibility = View.GONE
            maxHeight = dp(190)
            background = rounded(currentPalette.surfaceRaised, currentPalette.border, 12)
        }
        imagePreviewView = preview
        imageCard.addView(preview, LinearLayout.LayoutParams(-1, dp(176)))
        val imageStatus = text(if (draft.imageFileName.isBlank()) "لم يتم اختيار صورة" else "صورة محفوظة: ${draft.imageFileName}", 12f, currentPalette.muted)
        imageStatusView = imageStatus
        imageCard.addView(imageStatus)
        val imageButtons = rowOf(
            pillButton("اختيار صورة", true) { openImagePicker() },
            pillButton("المعرض الداخلي", false) { showImageGallery() },
            pillButton("معاينة", false) { showSelectedImagePreview() }
        )
        imageCard.addView(imageButtons)
        imageCard.addView(pillButton("إزالة الصورة المحددة", false, true) {
            if (draft.imageFileName.isBlank()) {
                toast("لا توجد صورة محددة")
            } else {
                draft.imageFileName = ""
                updateImagePreview()
                updateLivePreview()
            }
        })
        if (draft.imageFileName.isNotBlank()) updateImagePreview()
        addCard { addView(imageCard) }

        addSectionTitle("إعدادات التنبيهات", "حد أقصى 30 تنبيهاً لكل رابط، من دون عداد داخل النافذة")
        val count = createField("1 - ∞  (0 = بلا نهاية)", draft.count.toString(), false, InputType.TYPE_CLASS_NUMBER)
        countInput = count
        count.addTextChangedListener(simpleWatcher { value ->
            draft.count = value.toIntOrNull()?.coerceIn(0, MAX_COUNT) ?: 1
            updateLivePreview()
        })
        addLabeledField("عدد التنبيهات", count)

        val mode = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("رسائل مختلفة ثم تكرار الرسالة المحددة", "تكرار رسالة واحدة فقط"))
            setSelection(draft.messageMode.coerceIn(0, 1))
            onItemSelectedListener = simpleItemSelected { position ->
                draft.messageMode = position
                updateLivePreview()
            }
        }
        addLabeledField("طريقة عرض الرسائل", mode)

        val messagesValue = draft.messages.joinToString("\n")
        val messages = createField("كل رسالة في سطر مستقل", messagesValue, true,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        messages.minLines = 4
        messagesInput = messages
        messages.addTextChangedListener(simpleWatcher { value ->
            draft.messages = value.lines().map { it.trim() }.filter { it.isNotEmpty() }.take(30)
            updateLivePreview()
        })
        addLabeledField("الرسائل المختلفة", messages)

        val repeated = createField("الرسالة التي تتكرر", draft.repeatMessage, true,
            InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        repeated.minLines = 2
        repeatInput = repeated
        repeated.addTextChangedListener(simpleWatcher { draft.repeatMessage = it; updateLivePreview() })
        addLabeledField("الرسالة المتكررة", repeated)

        val pause = Spinner(this).apply {
            adapter = ArrayAdapter(this@MainActivity, android.R.layout.simple_spinner_dropdown_item,
                listOf("0 ثانية", "1 ثانية", "2 ثانية", "3 ثوانٍ", "4 ثوانٍ", "5 ثوانٍ"))
            setSelection(draft.pauseSeconds.coerceIn(0, 5))
            onItemSelectedListener = simpleItemSelected { draft.pauseSeconds = it; updateLivePreview() }
        }
        pauseSpinner = pause
        addLabeledField("الفاصل بين الرسائل", pause)

        addSectionTitle("المعاينة المباشرة", "تتحدث المعاينة أثناء تعديل النصوص")
        val liveCard = vertical()
        livePreviewText = text("", 13f, currentPalette.text)
        liveCard.addView(text("LIVE PREVIEW", 10f, currentPalette.accent, true))
        liveCard.addView(livePreviewText)
        addCard { addView(liveCard) }
        updateLivePreview()

        val actions = vertical()
        actions.addView(pillButton("معاينة السيناريو بالكامل", true) { showScenarioPreview(draft.deepCopy()) }, fullWidthButton())
        actions.addView(pillButton("حفظ في مكتبة السيناريوهات", false) { saveCurrentScenario(showMessage = true) }, fullWidthButton())
        actions.addView(pillButton("إنشاء رابط المشاركة", true) { createShareLink() }, fullWidthButton())
        if (generatedLink.isNotBlank()) renderGeneratedLinkPanel(actions)
        addCard { addView(actions) }
    }

    private fun renderGeneratedLinkPanel(parent: LinearLayout) {
        val panel = vertical()
        panel.addView(text("الرابط جاهز", 16f, currentPalette.accent, true))
        val link = text(generatedLink, 11f, currentPalette.text)
        link.setTextIsSelectable(true)
        panel.addView(link)
        panel.addView(rowOf(
            pillButton("نسخ", true) { copyText(generatedLink); toast("تم نسخ الرابط") },
            pillButton("مشاركة", false) { shareLink(generatedLink, draft.name) }
        ))
        panel.addView(rowOf(
            pillButton("QR Code", false) { showQrDialog(generatedLink) },
            pillButton("معاينة السيناريو", false) { showScenarioPreview(draft.deepCopy()) }
        ))
        panel.addView(text("الطول: ${generatedLink.toByteArray(StandardCharsets.UTF_8).size} بايت. الروابط الطويلة قد لا تناسب QR أو بعض التطبيقات.", 10f, currentPalette.muted))
        parent.addView(panel)
        generatedLinkPanel = panel
    }

    private fun renderLibrary() {
        addSectionTitle("مكتبة السيناريوهات", "حفظ محلي، تعديل، استنساخ، ومعاينة")
        val filterRow = rowOf(
            pillButton(if (showOnlyFavorites) "عرض الكل" else "المفضلة فقط", true) {
                showOnlyFavorites = !showOnlyFavorites
                renderCurrentTab()
            },
            pillButton("سيناريو جديد", false) {
                draft = PopScenario()
                draftIsSaved = false
                generatedLink = ""
                navigate("create")
            }
        )
        content.addView(filterRow)
        val scenarios = store.loadScenarios().filter { !showOnlyFavorites || it.favorite }
        if (scenarios.isEmpty()) {
            addCard { addView(text(if (showOnlyFavorites) "لا توجد سيناريوهات مفضلة." else "مكتبتك فارغة. احفظ سيناريو من صفحة المنشئ.", 13f, currentPalette.muted)) }
            return
        }
        scenarios.forEach { scenario ->
            addCard {
                addView(rowOf(
                    text(scenario.name, 16f, currentPalette.text, true).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) },
                    pillButton(if (scenario.favorite) "★" else "☆", false) {
                        scenario.favorite = !scenario.favorite
                        store.saveScenario(scenario)
                        renderCurrentTab()
                    }
                ))
                addView(text("${scenario.count} تنبيه • ${scenario.messages.size} رسالة • ${formatDate(scenario.updatedAt)}", 11f, currentPalette.muted))
                addView(rowOf(
                    pillButton("تعديل", true) { loadScenarioForEditing(scenario) },
                    pillButton("معاينة", false) { showScenarioPreview(scenario) },
                    pillButton("استنساخ", false) { cloneScenario(scenario) }
                ))
                addView(rowOf(
                    pillButton("سجل التعديلات", false) { showVersions(scenario) },
                    pillButton("حذف", false, true) { confirmDeleteScenario(scenario) }
                ))
            }
        }
    }

    private fun renderHistory() {
        addSectionTitle("سجل الروابط", "الروابط المنشأة محفوظة على هذا الجهاز")
        addCard {
            addView(text("أدوات السجل", 15f, currentPalette.text, true))
            addView(text("يمكن إعادة تحرير الروابط المنشأة أو استيراد رابط يحتوي على payload مدعوم.", 12f, currentPalette.muted))
            addView(rowOf(
                pillButton("استيراد رابط للتعديل", true) { showImportLinkDialog() },
                pillButton("المفضلة", false) { showOnlyFavorites = !showOnlyFavorites; renderCurrentTab() }
            ))
        }
        val history = store.loadHistory().filter { !showOnlyFavorites || it.favorite }
        if (history.isEmpty()) {
            addCard { addView(text(if (showOnlyFavorites) "لا توجد روابط مفضلة." else "لا يوجد سجل روابط حتى الآن.", 13f, currentPalette.muted)) }
            return
        }
        history.forEach { entry ->
            addCard {
                addView(rowOf(
                    text(entry.name, 15f, currentPalette.text, true).apply { layoutParams = LinearLayout.LayoutParams(0, -2, 1f) },
                    pillButton(if (entry.favorite) "★" else "☆", false) {
                        store.toggleHistoryFavorite(entry.id)
                        renderCurrentTab()
                    }
                ))
                addView(text(formatDate(entry.createdAt), 10f, currentPalette.muted))
                val shortUrl = if (entry.url.length > 130) entry.url.take(127) + "…" else entry.url
                addView(text(shortUrl, 10f, currentPalette.muted))
                addView(rowOf(
                    pillButton("تحرير", true) { editHistoryEntry(entry) },
                    pillButton("مشاركة", false) { shareLink(entry.url, entry.name) },
                    pillButton("QR", false) { showQrDialog(entry.url) }
                ))
                addView(rowOf(
                    pillButton("استنساخ", false) { cloneHistoryEntry(entry) },
                    pillButton("فتح", false) { openUrl(entry.url) },
                    pillButton("نسخ", false) { copyText(entry.url); toast("تم نسخ الرابط") }
                ))
                addView(pillButton("حذف من السجل", false, true) {
                    store.deleteHistory(entry.id)
                    renderCurrentTab()
                })
            }
        }
    }

    private fun renderSettings() {
        addSectionTitle("الإعدادات", "الهوية، التخزين، وسياسات التحقق")
        addCard {
            addView(text("المظهر الحالي", 16f, currentPalette.text, true))
            addView(text(if (themeMode == THEME_COMMAND) "N5CR4 DARK COMMAND — أسود وذهبي" else "OBSIDIAN MINIMAL — فحمي ورمادي بارد", 12f, currentPalette.muted))
            addView(rowOf(
                pillButton("DARK COMMAND", themeMode == THEME_COMMAND) { setTheme(THEME_COMMAND) },
                pillButton("OBSIDIAN MINIMAL", themeMode == THEME_OBSIDIAN) { setTheme(THEME_OBSIDIAN) }
            ))
        }
        addCard {
            addView(text("التحقق وحدود المحتوى", 16f, currentPalette.text, true))
            addView(text("• عدد التنبيهات: 1 إلى 30.\n• طول الرسالة: حتى 500 حرف.\n• الوجهات: HTTP أو HTTPS فقط.\n• ضغط الصور: JPEG بحد مستهدف 28 KB.\n• لا يتم رفع السيناريوهات أو الصور إلى خادم التطبيق.", 12f, currentPalette.muted))
        }
        addCard {
            addView(text("إدارة البيانات المحلية", 16f, currentPalette.text, true))
            addView(text("السيناريوهات والسجل محفوظان في مساحة التطبيق الخاصة. الصور الموجودة في المعرض الداخلي لا تظهر خارج التطبيق.", 12f, currentPalette.muted))
            addView(rowOf(
                pillButton("فتح معرض الصور", true) { showImageGallery() },
                pillButton("معلومات التخزين", false) { showStorageInfo() }
            ))
        }
        addCard {
            addView(text("حول N5CR4 Pop-up", 15f, currentPalette.text, true))
            addView(text("N5CR4 • Native Alerts Link Builder\nPackage: com.pop.fox\nDeveloper identity: N5CR4", 11f, currentPalette.muted))
        }
    }

    private fun addSectionTitle(title: String, subtitle: String) {
        val block = vertical()
        block.addView(text(title, 20f, currentPalette.text, true))
        block.addView(text(subtitle, 11f, currentPalette.muted))
        content.addView(block, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(10)
            bottomMargin = dp(12)
        })
    }

    private fun addCard(builder: LinearLayout.() -> Unit) {
        val card = vertical().apply {
            setPadding(dp(14), dp(13), dp(14), dp(13))
            background = rounded(currentPalette.surface, currentPalette.border, 16)
            builder()
        }
        content.addView(card, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(11)
        })
    }

    private fun addShortcut(title: String, subtitle: String, action: () -> Unit) {
        addCard {
            addView(text(title, 15f, currentPalette.text, true))
            addView(text(subtitle, 11f, currentPalette.muted))
            addView(pillButton("فتح", false) { action() })
        }
    }

    private fun metricCard(value: String, label: String): View = vertical().apply {
        setPadding(dp(10), dp(12), dp(10), dp(12))
        background = rounded(currentPalette.surface, currentPalette.border, 14)
        addView(text(value, 22f, currentPalette.accent, true))
        addView(text(label, 10f, currentPalette.muted))
    }

    private fun vertical(): LinearLayout = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }

    private fun rowOf(vararg views: View): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        views.forEachIndexed { index, view ->
            addView(view, LinearLayout.LayoutParams(0, dp(42), 1f).apply {
                if (index < views.size - 1) marginEnd = dp(6)
            })
        }
    }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            setTextColor(color)
            setTextSize(TypedValue.COMPLEX_UNIT_SP, size)
            if (bold) setTypeface(typeface, Typeface.BOLD)
            setPadding(0, dp(3), 0, dp(3))
            textDirection = View.TEXT_DIRECTION_FIRST_STRONG
        }

    private fun pillButton(label: String, primary: Boolean, danger: Boolean = false, action: () -> Unit): Button =
        Button(this).apply {
            text = label
            isAllCaps = false
            textSize = 12f
            setTextColor(if (primary) currentPalette.background else if (danger) currentPalette.danger else currentPalette.text)
            background = rounded(
                if (primary) currentPalette.accent else currentPalette.surfaceRaised,
                if (danger) currentPalette.danger else currentPalette.border,
                12
            )
            minHeight = 0
            minimumHeight = dp(40)
            minWidth = 0
            minimumWidth = dp(60)
            setPadding(dp(10), dp(4), dp(10), dp(4))
            setOnClickListener { action() }
        }

    private fun rounded(color: Int, stroke: Int, radius: Int): GradientDrawable = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
        setStroke(dp(1), stroke)
    }

    private fun createField(hint: String, value: String, multiline: Boolean, inputType: Int): EditText = EditText(this).apply {
        this.hint = hint
        setText(value)
        this.inputType = inputType
        setTextColor(currentPalette.text)
        setHintTextColor(currentPalette.muted)
        textSize = 14f
        setPadding(dp(12), dp(9), dp(12), dp(9))
        background = rounded(currentPalette.surfaceRaised, currentPalette.border, 12)
        if (multiline) {
            minLines = 2
            gravity = Gravity.TOP or Gravity.START
        }
    }

    private fun addLabeledField(label: String, field: View) {
        val wrap = vertical()
        wrap.addView(text(label, 12f, currentPalette.muted, true))
        wrap.addView(field, LinearLayout.LayoutParams(-1, if (field is EditText && field.minLines > 1) -2 else dp(48)))
        content.addView(wrap, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(10) })
    }

    private fun fullWidthButton() = LinearLayout.LayoutParams(-1, dp(46)).apply { topMargin = dp(6) }

    private fun simpleWatcher(onChanged: (String) -> Unit) = object : TextWatcher {
        override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
        override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = onChanged(s?.toString().orEmpty())
        override fun afterTextChanged(s: Editable?) = Unit
    }

    private fun simpleItemSelected(onSelected: (Int) -> Unit) = object : android.widget.AdapterView.OnItemSelectedListener {
        override fun onNothingSelected(parent: android.widget.AdapterView<*>?) = Unit
        override fun onItemSelected(parent: android.widget.AdapterView<*>?, view: View?, position: Int, id: Long) = onSelected(position)
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()

    private fun updateLivePreview() {
        val preview = livePreviewText ?: return
        val name = draft.name.ifBlank { "N5CR4" }
        val sequence = if (draft.messageMode == 1) listOf(draft.repeatMessage) else draft.messages
        val firstMessages = buildList {
            for (index in 0 until (if (draft.count == 0) 4 else minOf(draft.count, 4))) {
                add(sequence.getOrNull(index) ?: draft.repeatMessage.ifBlank { "تنبيه!" })
            }
        }
        preview.text = buildString {
            append(name)
            append("\nعدد التنبيهات: ${if (draft.count == 0) "∞ (بلا نهاية)" else draft.count.toString()}")
            append("\nالفاصل: ${draft.pauseSeconds.coerceIn(0, 5)} ثانية")
            append("\n\n")
            firstMessages.forEachIndexed { index, message ->
                append("${index + 1}. ${message.take(100)}")
                if (index < firstMessages.lastIndex) append("\n")
            }
            if (draft.count == 0 || draft.count > 4) append("\n…")
        }
    }

    private fun updateImagePreview() {
        val imageView = imagePreviewView ?: return
        val status = imageStatusView
        val file = draft.imageFileName.takeIf { it.isNotBlank() }?.let(store::imageFile)
        if (file == null || !file.exists()) {
            imageView.setImageDrawable(null)
            imageView.visibility = View.GONE
            previewBitmap?.let { if (!it.isRecycled) it.recycle() }
            previewBitmap = null
            status?.text = "لم يتم اختيار صورة"
            return
        }
        runCatching { ImageProcessor.decodePreview(file.readBytes(), 700) }
            .onSuccess { bitmap ->
                val previous = previewBitmap
                imageView.setImageBitmap(bitmap)
                previewBitmap = bitmap
                if (previous != null && previous !== bitmap && !previous.isRecycled) previous.recycle()
                imageView.visibility = View.VISIBLE
                status?.text = "${file.name} • ${formatBytes(file.length())} • مضغوطة"
            }
            .onFailure {
                imageView.visibility = View.GONE
                status?.text = "تعذر تحميل الصورة المحفوظة"
            }
    }

    private fun openImagePicker() {
        try {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                addCategory(Intent.CATEGORY_OPENABLE)
                type = "image/*"
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
            }
            startActivityForResult(intent, IMAGE_PICKER_REQUEST)
        } catch (error: Exception) {
            toast("تعذر فتح معرض الصور: ${error.localizedMessage ?: "خطأ غير معروف"}")
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != IMAGE_PICKER_REQUEST || resultCode != RESULT_OK) return
        val resultIntent = data ?: run { toast("لم يتم اختيار صورة"); return }
        val uri = resultIntent.data ?: run { toast("لم يتم اختيار صورة"); return }
        try {
            val readPermission = resultIntent.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION
            if (readPermission != 0) contentResolver.takePersistableUriPermission(uri, readPermission)
        } catch (_: Exception) {
            // The selected image is copied immediately, so persistable access is optional.
        }
        showCropOptions(uri)
    }

    private fun showCropOptions(uri: Uri) {
        val choices = arrayOf("بدون قص — الاحتفاظ بنسبة الصورة", "مربع 1:1", "عريض 16:9", "عمودي 4:5")
        AlertDialog.Builder(this)
            .setTitle("قص الصورة قبل الضغط")
            .setItems(choices) { _, which ->
                val ratio = when (which) {
                    1 -> 1f
                    2 -> 16f / 9f
                    3 -> 4f / 5f
                    else -> null
                }
                processPickedImage(uri, ratio)
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun processPickedImage(uri: Uri, cropRatio: Float?) {
        imageStatusView?.text = "جارٍ قص الصورة وضغطها…"
        Thread {
            val result = runCatching {
                val bytes = ImageProcessor.process(this, uri, cropRatio)
                val fileName = store.saveImage(bytes)
                fileName to bytes.size
            }
            runOnUiThread {
                result.onSuccess { (fileName, size) ->
                    draft.imageFileName = fileName
                    updateImagePreview()
                    imageStatusView?.text = "تمت المعالجة • ${formatBytes(size.toLong())} • JPEG"
                    updateLivePreview()
                    toast("تم حفظ الصورة في المعرض الداخلي")
                }.onFailure { error ->
                    imageStatusView?.text = "تعذرت معالجة الصورة"
                    toast(error.message ?: "تعذرت قراءة الصورة")
                }
            }
        }.start()
    }

    private fun showImageGallery() {
        val files = store.listImages()
        if (files.isEmpty()) {
            AlertDialog.Builder(this)
                .setTitle("المعرض الداخلي")
                .setMessage("لا توجد صور محفوظة. اختر صورة من صفحة المنشئ لإضافتها إلى المعرض.")
                .setPositiveButton("حسناً", null)
                .show()
            return
        }
        val container = vertical().apply { setPadding(dp(12), dp(8), dp(12), dp(8)) }
        val scroll = ScrollView(this)
        val list = vertical()
        var galleryDialog: AlertDialog? = null
        files.forEach { file ->
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(8), dp(7), dp(8), dp(7))
                background = rounded(currentPalette.surface, currentPalette.border, 10)
            }
            val thumb = ImageView(this).apply {
                layoutParams = LinearLayout.LayoutParams(dp(64), dp(64))
                scaleType = ImageView.ScaleType.CENTER_CROP
                runCatching { setImageBitmap(ImageProcessor.decodePreview(file.readBytes(), 200)) }
            }
            row.addView(thumb)
            val details = vertical().apply {
                addView(text(file.name.take(26), 11f, currentPalette.text, true))
                addView(text(formatBytes(file.length()), 10f, currentPalette.muted))
            }
            row.addView(details, LinearLayout.LayoutParams(0, -2, 1f).apply { marginStart = dp(8) })
            row.addView(pillButton("اختيار", true) {
                draft.imageFileName = file.name
                updateImagePreview()
                updateLivePreview()
                galleryDialog?.dismiss()
                toast("تم اختيار الصورة")
            })
            row.setOnClickListener { showImageFilePreview(file) }
            list.addView(row, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(6) })
        }
        scroll.addView(list)
        container.addView(scroll, LinearLayout.LayoutParams(-1, dp(390)))
        galleryDialog = AlertDialog.Builder(this)
            .setTitle("المعرض الداخلي • ${files.size}")
            .setView(container)
            .setPositiveButton("إغلاق", null)
            .create()
        galleryDialog?.show()
    }

    private fun showImageFilePreview(file: File) {
        runCatching { ImageProcessor.decodePreview(file.readBytes(), 1000) }
            .onSuccess { bitmap ->
                val image = ImageView(this).apply {
                    setImageBitmap(bitmap)
                    adjustViewBounds = true
                    scaleType = ImageView.ScaleType.FIT_CENTER
                }
                val dialog = AlertDialog.Builder(this)
                    .setTitle(file.name)
                    .setView(image)
                    .setNeutralButton("اختيار") { _, _ ->
                        draft.imageFileName = file.name
                        updateImagePreview()
                        updateLivePreview()
                    }
                    .setNegativeButton("حذف") { _, _ ->
                        store.deleteImage(file.name)
                        if (draft.imageFileName == file.name) {
                            draft.imageFileName = ""
                            updateImagePreview()
                            updateLivePreview()
                        }
                        toast("تم حذف الصورة من المعرض")
                    }
                    .setPositiveButton("إغلاق", null)
                    .create()
                dialog.setOnDismissListener { if (!bitmap.isRecycled) bitmap.recycle() }
                dialog.show()
            }
            .onFailure { toast("تعذر فتح الصورة") }
    }

    private fun showSelectedImagePreview() {
        val file = draft.imageFileName.takeIf { it.isNotBlank() }?.let(store::imageFile)
        if (file == null || !file.exists()) {
            toast("اختر صورة أولاً")
            return
        }
        showImageFilePreview(file)
    }

    private fun saveCurrentScenario(showMessage: Boolean): Boolean {
        val validation = validateDraft()
        if (validation != null) {
            toast(validation)
            return false
        }
        val existing = store.loadScenarios().firstOrNull { it.id == draft.id }
        if (existing != null && !sameContent(existing, draft)) {
            store.saveVersion(existing)
        }
        store.saveScenario(draft)
        draftIsSaved = true
        if (showMessage) toast(if (existing == null) "تم حفظ السيناريو في المكتبة" else "تم تحديث السيناريو وحفظ نسخته السابقة")
        return true
    }

    private fun sameContent(first: PopScenario, second: PopScenario): Boolean {
        val a = first.toJson().put("updatedAt", 0).put("createdAt", 0).put("favorite", false)
        val b = second.toJson().put("updatedAt", 0).put("createdAt", 0).put("favorite", false)
        return a.toString() == b.toString()
    }

    private fun validateDraft(): String? {
        val name = draft.name.trim()
        if (name.isEmpty()) return "أدخل اسم السيناريو"
        if (name.length > MAX_NAME_LENGTH) return "اسم السيناريو طويل جداً"
        if (draft.count !in 0..MAX_COUNT) return "عدد التنبيهات: 0 (بلا نهاية) أو من 1 إلى $MAX_COUNT"
        if (draft.pauseSeconds !in 0..5) return "الفاصل الزمني غير صالح"
        val messages = draft.messages.map { it.trim() }.filter { it.isNotEmpty() }
        if (messages.any { it.length > MAX_MESSAGE_LENGTH }) return "لا يمكن أن تتجاوز الرسالة 500 حرف"
        if (messages.size > 30) return "الحد الأقصى 30 رسالة مختلفة"
        if (draft.repeatMessage.length > MAX_MESSAGE_LENGTH) return "الرسالة المتكررة طويلة جداً"
        if (draft.messageMode == 0 && messages.isEmpty() && draft.repeatMessage.isBlank()) return "أدخل رسالة واحدة على الأقل"
        if (draft.messageMode == 1 && draft.repeatMessage.isBlank()) return "أدخل الرسالة التي تريد تكرارها"
        if (draft.targetUrl.isNotBlank() && normalizeUrl(draft.targetUrl).isEmpty()) return "الوجهة غير صحيحة. استخدم رابط HTTP أو HTTPS"
        if (draft.imageFileName.isNotBlank() && !store.imageFile(draft.imageFileName).exists()) return "الصورة المحددة غير موجودة في المعرض الداخلي"
        return null
    }

    private fun createShareLink() {
        if (!saveCurrentScenario(showMessage = false)) return
        val imageData = if (draft.imageFileName.isNotBlank()) {
            val bytes = store.imageFile(draft.imageFileName).readBytes()
            "data:image/jpeg;base64," + Base64.encodeToString(bytes, Base64.NO_WRAP)
        } else ""

        val messages = if (draft.messageMode == 1) JSONArray() else JSONArray(draft.messages)
        val payload = JSONObject()
            .put("version", 2)
            .put("name", draft.name.trim())
            .put("messages", messages)
            .put("repeat", draft.repeatMessage.trim().ifEmpty { draft.messages.lastOrNull().orEmpty() })
            .put("count", draft.count.coerceIn(0, MAX_COUNT))
            .put("pause", draft.pauseSeconds.coerceIn(0, 5))
            .put("url", normalizeUrl(draft.targetUrl))
            .put("image", imageData)

        val encoded = Base64.encodeToString(
            payload.toString().toByteArray(StandardCharsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
        // Store the scenario in the URL fragment, not the query string.
        // Browsers do not send fragments to the web server, preventing HTTP 414
        // (URI Too Long) responses caused by large scenario payloads.
        // encodedFragment is essential: fragment() encodes the '=' delimiter,
        // causing URLSearchParams to miss the payload key in the browser.
        generatedLink = Uri.parse(PAGES_BASE_URL).buildUpon()
            .encodedFragment("payload=$encoded")
            .build().toString()
        store.addHistory(
            LinkHistoryEntry(
                scenarioId = draft.id,
                name = draft.name.trim(),
                url = generatedLink
            )
        )
        renderCurrentTab()
        toast("تم إنشاء الرابط وحفظه في السجل")
    }

    private fun cloneScenario(source: PopScenario) {
        val copy = source.deepCopy().apply {
            id = UUID.randomUUID().toString()
            name = "${source.name} - نسخة"
            favorite = false
            createdAt = System.currentTimeMillis()
            updatedAt = createdAt
        }
        store.saveScenario(copy)
        toast("تم استنساخ السيناريو")
        renderCurrentTab()
    }

    private fun loadScenarioForEditing(scenario: PopScenario) {
        draft = scenario.deepCopy()
        draftIsSaved = true
        generatedLink = ""
        navigate("create")
    }

    private fun editHistoryEntry(entry: LinkHistoryEntry) {
        importLink(entry.url)
    }

    private fun cloneHistoryEntry(entry: LinkHistoryEntry) {
        val source = parseLinkScenario(entry.url) ?: return
        val cloned = source.deepCopy().apply {
            id = UUID.randomUUID().toString()
            name = "${source.name} - نسخة رابط"
            favorite = false
            createdAt = System.currentTimeMillis()
            updatedAt = createdAt
        }
        store.saveScenario(cloned)
        draft = cloned
        draftIsSaved = true
        generatedLink = ""
        navigate("create")
    }

    private fun openHistoryEntry(entry: LinkHistoryEntry) {
        editHistoryEntry(entry)
    }

    private fun confirmDeleteScenario(scenario: PopScenario) {
        AlertDialog.Builder(this)
            .setTitle("حذف السيناريو")
            .setMessage("سيتم حذف «${scenario.name}» من المكتبة فقط. تبقى روابطه المنشأة في السجل.")
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("حذف") { _, _ ->
                store.deleteScenario(scenario.id)
                renderCurrentTab()
                toast("تم حذف السيناريو")
            }
            .show()
    }

    private fun showScenarioPreview(scenario: PopScenario) {
        val body = vertical().apply { setPadding(dp(16), dp(8), dp(16), dp(8)) }
        var scenarioPreviewBitmap: Bitmap? = null
        body.addView(text(scenario.name, 18f, currentPalette.accent, true))
        body.addView(text("${scenario.count} تنبيه • فاصل ${scenario.pauseSeconds} ثانية", 11f, currentPalette.muted))
        if (scenario.imageFileName.isNotBlank()) {
            val file = store.imageFile(scenario.imageFileName)
            if (file.exists()) {
                val bitmap = runCatching { ImageProcessor.decodePreview(file.readBytes(), 700) }.getOrNull()
                if (bitmap != null) {
                    scenarioPreviewBitmap = bitmap
                    body.addView(ImageView(this).apply {
                        setImageBitmap(bitmap)
                        adjustViewBounds = true
                        maxHeight = dp(150)
                        scaleType = ImageView.ScaleType.CENTER_CROP
                    }, LinearLayout.LayoutParams(-1, dp(140)))
                }
            }
        }
        val messages = if (scenario.messageMode == 1) listOf(scenario.repeatMessage) else scenario.messages
        val rendered = buildList {
            for (i in 0 until (if (scenario.count == 0) 30 else scenario.count.coerceIn(1, 30))) {
                add(messages.getOrNull(i) ?: scenario.repeatMessage.ifBlank { "تنبيه!" })
            }
        }
        val scroll = ScrollView(this)
        val list = vertical()
        rendered.forEachIndexed { index, message ->
            val messageCard = text(message, 13f, currentPalette.text)
            messageCard.setPadding(dp(10), dp(9), dp(10), dp(9))
            messageCard.background = rounded(currentPalette.surfaceRaised, currentPalette.border, 9)
            list.addView(messageCard, LinearLayout.LayoutParams(-1, -2).apply { bottomMargin = dp(5) })
        }
        scroll.addView(list)
        body.addView(scroll, LinearLayout.LayoutParams(-1, dp(260)))
        val dialog = AlertDialog.Builder(this)
            .setTitle("معاينة السيناريو")
            .setView(body)
            .setPositiveButton("إغلاق", null)
            .create()
        dialog.setOnDismissListener {
            scenarioPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
        }
        dialog.show()
    }

    private fun showVersions(scenario: PopScenario) {
        val versions = store.loadVersions(scenario.id)
        if (versions.isEmpty()) {
            AlertDialog.Builder(this).setTitle("سجل التعديلات")
                .setMessage("لا توجد نسخ سابقة لهذا السيناريو. يتم إنشاء نسخة عند حفظ تعديل لاحق.")
                .setPositiveButton("حسناً", null).show()
            return
        }
        val labels = versions.mapIndexed { index, version ->
            "${index + 1}. ${formatDate(version.createdAt)}"
        }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle("سجل التعديلات • ${scenario.name}")
            .setItems(labels) { _, which ->
                val version = versions[which]
                val restored = runCatching { PopScenario.fromJson(JSONObject(version.snapshot)) }.getOrNull()
                if (restored == null) {
                    toast("تعذر قراءة النسخة السابقة")
                } else {
                    AlertDialog.Builder(this)
                        .setMessage("استعادة النسخة المحددة؟ سيتم حفظ النسخة الحالية أولاً.")
                        .setNegativeButton("إلغاء", null)
                        .setPositiveButton("استعادة") { _, _ ->
                            store.saveVersion(scenario)
                            store.saveScenario(restored)
                            draft = restored
                            draftIsSaved = true
                            navigate("create")
                        }.show()
                }
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun showImportLinkDialog() {
        val input = createField("الصق الرابط الذي يحتوي على payload", "", true, InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE)
        input.minLines = 3
        AlertDialog.Builder(this)
            .setTitle("استيراد رابط للتعديل")
            .setView(input)
            .setNegativeButton("إلغاء", null)
            .setPositiveButton("فحص الرابط") { _, _ -> importLink(input.text.toString()) }
            .show()
    }

    private fun parseLinkScenario(raw: String): PopScenario? {
        if (raw.trim().length > 350_000) {
            toast("الرابط يتجاوز الحد المدعوم للاستيراد")
            return null
        }
        val parsedUri = runCatching { Uri.parse(raw.trim()) }.getOrNull()
        val payload = parsedUri?.getQueryParameter("payload")
            ?: parsedUri?.encodedFragment?.let { fragment ->
                runCatching { Uri.parse("https://import.invalid/?$fragment").getQueryParameter("payload") }.getOrNull()
            }
        if (payload.isNullOrBlank()) {
            toast("الرابط لا يحتوي على payload مدعوم")
            return null
        }
        val decoded = runCatching {
            val bytes = Base64.decode(payload, Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING)
            JSONObject(String(bytes, StandardCharsets.UTF_8))
        }.getOrNull()
        if (decoded == null) {
            toast("تعذر فك بيانات الرابط")
            return null
        }
        val messagesArray = decoded.optJSONArray("messages") ?: JSONArray()
        val messages = buildList {
            for (index in 0 until messagesArray.length()) {
                val value = messagesArray.optString(index).trim()
                if (value.isNotEmpty()) add(value.take(MAX_MESSAGE_LENGTH))
            }
        }.take(30)
        var imageFileName = ""
        val imageData = decoded.optString("image", "")
        if (imageData.matches(Regex("^data:image/(jpeg|jpg|png|webp);base64,[A-Za-z0-9+/=\\s]+$", RegexOption.IGNORE_CASE))) {
            val comma = imageData.indexOf(',')
            if (comma > 0) {
                runCatching {
                    val sourceBytes = Base64.decode(imageData.substring(comma + 1), Base64.DEFAULT)
                    val normalizedBytes = ImageProcessor.normalizeEncodedImage(sourceBytes)
                    imageFileName = store.saveImage(normalizedBytes)
                }.onFailure { toast(it.message ?: "تعذر استيراد الصورة المضمنة") }
            }
        }
        return PopScenario(
            name = decoded.optString("name", "N5CR4").take(MAX_NAME_LENGTH),
            targetUrl = decoded.optString("url", ""),
            count = decoded.optInt("count", 1).coerceIn(0, MAX_COUNT),
            messageMode = if (messages.isEmpty()) 1 else 0,
            messages = messages,
            repeatMessage = decoded.optString("repeat", messages.lastOrNull() ?: "تنبيه!").take(MAX_MESSAGE_LENGTH),
            pauseSeconds = decoded.optInt("pause", 0).coerceIn(0, 5),
            imageFileName = imageFileName
        )
    }

    private fun importLink(raw: String) {
        val imported = parseLinkScenario(raw) ?: return
        draft = imported
        draftIsSaved = false
        generatedLink = ""
        navigate("create")
        toast("تم استيراد الرابط. راجع البيانات ثم احفظ نسخة قابلة للتحرير.")
    }

    private fun showQrDialog(url: String) {
        val bitmap = try {
            QrCodeGenerator.create(url)
        } catch (error: Exception) {
            toast(error.message ?: "تعذر إنشاء QR")
            return
        }
        val image = ImageView(this).apply {
            setImageBitmap(bitmap)
            adjustViewBounds = true
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = rounded(Color.WHITE, Color.LTGRAY, 8)
        }
        val dialog = AlertDialog.Builder(this)
            .setTitle("رمز QR")
            .setView(image)
            .setNeutralButton("مشاركة الرابط") { _, _ -> shareLink(url, "N5CR4 Pop-up") }
            .setPositiveButton("إغلاق", null)
            .create()
        dialog.setOnDismissListener { if (!bitmap.isRecycled) bitmap.recycle() }
        dialog.show()
    }

    private fun shareLink(url: String, title: String) {
        if (url.isBlank()) {
            toast("لا يوجد رابط لمشاركته")
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title)
            putExtra(Intent.EXTRA_TITLE, title)
            putExtra(Intent.EXTRA_TEXT, "$title\n$url")
        }
        startActivity(Intent.createChooser(intent, "مشاركة رابط N5CR4"))
    }

    private fun copyText(value: String) {
        val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText("N5CR4 Pop-up", value))
    }

    private fun openUrl(url: String) {
        runCatching { startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            .onFailure { toast("تعذر فتح الرابط") }
    }

    private fun normalizeUrl(raw: String): String {
        val value = raw.trim()
        if (value.isEmpty()) return ""
        val candidate = if (value.startsWith("http://", true) || value.startsWith("https://", true)) value else "https://$value"
        return runCatching {
            val uri = Uri.parse(candidate)
            if ((uri.scheme.equals("http", true) || uri.scheme.equals("https", true)) && !uri.host.isNullOrBlank()) uri.toString() else ""
        }.getOrDefault("")
    }

    private fun toggleTheme() {
        setTheme(if (themeMode == THEME_COMMAND) THEME_OBSIDIAN else THEME_COMMAND)
    }

    private fun setTheme(theme: String) {
        themeMode = theme
        getSharedPreferences(PREFS_NAME, MODE_PRIVATE).edit().putString(PREF_THEME, theme).apply()
        configureSystemBars()
        buildShell()
    }

    private fun showStorageInfo() {
        val images = store.listImages()
        val totalBytes = images.sumOf { it.length() }
        val scenarioCount = store.loadScenarios().size
        val historyCount = store.loadHistory().size
        AlertDialog.Builder(this)
            .setTitle("إحصائيات التخزين")
            .setMessage("السيناريوهات: $scenarioCount\nالروابط: $historyCount\nالصور: ${images.size}\nحجم الصور: ${formatBytes(totalBytes)}")
            .setPositiveButton("حسناً", null)
            .show()
    }

    private fun handleIncomingIntent(incoming: Intent?) {
        val uri = incoming?.data ?: return
        if (uri.scheme == "popgen" && uri.host == "open") {
            val payload = uri.getQueryParameter("payload")
                ?: uri.encodedFragment?.let { fragment ->
                    runCatching { Uri.parse("https://import.invalid/?$fragment").getQueryParameter("payload") }.getOrNull()
                }
                ?: return
            val encodedUrl = "https://import.invalid/?payload=${Uri.encode(payload)}"
            importLink(encodedUrl)
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun formatDate(timestamp: Long): String =
        DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT, Locale.getDefault()).format(Date(timestamp))

    private fun formatBytes(bytes: Long): String = when {
        bytes < 1024 -> "$bytes B"
        bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
        else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()

    override fun onDestroy() {
        previewBitmap?.let { if (!it.isRecycled) it.recycle() }
        previewBitmap = null
        super.onDestroy()
    }
}
