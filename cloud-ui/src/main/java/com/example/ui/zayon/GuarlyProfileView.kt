package com.example.ui.zayon

import com.example.guarly.cloud.resources.R
import android.app.Dialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.text.TextUtils
import android.text.InputType
import android.text.InputFilter
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.view.Window
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import com.example.data.shizuku.ShizukuStatus
import kotlin.math.roundToInt

/** Native content rendered inside the existing Home/Profile navigation shell. */
internal class GuarlyProfileView(context: Context, private val strings: GuarlyProfileStrings) : FrameLayout(context) {
    private val density = resources.displayMetrics.density
    private val light = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_NO
    private val colors = ProfileColors(light)
    private val ease = PathInterpolator(.22f, .8f, .2f, 1f)
    private val scroll = ScrollView(context).apply {
        isFillViewport = true
        isVerticalScrollBarEnabled = false
        overScrollMode = View.OVER_SCROLL_IF_CONTENT_SCROLLS
        clipToPadding = false
    }
    private val center = FrameLayout(context)
    private val column = vertical()
    private val header = horizontal()
    private val main = vertical()
    private val card = vertical()
    private val eyebrow = horizontal()
    private val brand = GuarlyProfileVisuals.icon(context, "g", DEFAULT_ACCENT, 13)
    private val accessText = label("", 11f, colors.positive, 600, 13)
    private val accessDot = View(context)
    private val accessHalo = FrameLayout(context).apply { addView(accessDot,FrameLayout.LayoutParams(dp(6),dp(6),Gravity.CENTER)) }
    private val identityBody = horizontal()
    private val avatar = GuarlyProfileVisuals.avatar(context, GuarlyIdentityStyle(), 84)
    private val name = label("", 23f, colors.text, 760, 26).apply {
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        letterSpacing = -.028f
    }
    private val idRow = horizontal()
    private val idText = label("", 12f, colors.id, minDp = 17).apply { maxLines = 1; ellipsize = TextUtils.TruncateAt.MIDDLE }
    private val designation = horizontal()
    private val designationIcon = GuarlyProfileVisuals.icon(context, "spark", DEFAULT_ACCENT, 12)
    private val designationText = label(strings.s(R.string.profile_identity_brand), 10f, DEFAULT_ACCENT, 750, 12).apply { letterSpacing = .03f }
    private val edit = horizontal()
    private val editIcon = GuarlyProfileVisuals.icon(context, "pen", DEFAULT_ACCENT, 16)
    private val editText = label(strings.s(R.string.profile_personalize), 12f, DEFAULT_ACCENT, 750, 16)
    private val collectionButton = horizontal()
    private val collectionText = label(strings.s(R.string.profile_collection), 12f, DEFAULT_ACCENT, 650, 16)
    private val collectionArrow = GuarlyProfileVisuals.icon(context, "chev", DEFAULT_ACCENT, 13)
    private val collection = horizontal().apply { gravity = Gravity.TOP }
    private val medals = linkedMapOf<IdentityMedal, MedalViews>()
    private val detailActivation = detailRow("shield", minRowHeight=62)
    private val detailDevice = detailRow("phone")
    private val detailLicense = detailRow("shield", true, 62)
    private val detailSupport = detailRow("support", minRowHeight=62)
    private val toast = label("", 12f, Color.rgb(20,35,45), 600).apply {
        gravity = Gravity.CENTER
        background = round(0xffe0edf2.toInt(), 10f)
        setPadding(dp(15), dp(11), dp(15), dp(11))
        accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        visibility = View.GONE
    }
    private val hideToast = Runnable {
        toast.animate().alpha(0f).translationY(dp(15).toFloat()).setDuration(200).withEndAction {
            toast.visibility = View.GONE
        }.start()
    }
    private var data: GuarlyProfileData? = null
    private var progress: GuarlyIdentityProgress? = null
    private var visibleStyle = GuarlyIdentityStyle()
    private var renderedAccent: Int? = null
    private var renderedMedals: Pair<GuarlyIdentityStyle, Set<IdentityMedal>>? = null
    private var activeDialog: Dialog? = null
    private var activeDetailsDialog: Dialog? = null
    private var identityDialog: Dialog? = null
    private var onSettings: () -> Unit = {}
    private var onActivation: () -> Unit = {}
    private var activationDetails: () -> GuarlyActivationState = { GuarlyActivationState(ShizukuStatus.UNAVAILABLE, false, false, false) }
    private var onSaveIdentity: ((GuarlyIdentityStyle, GuarlyIdentityStyle, (GuarlyIdentityProgress?) -> Unit) -> Unit)? = null
    private var onSelectMedal: ((IdentityMedal, (GuarlyIdentityProgress?) -> Unit) -> Unit)? = null
    private var medalSaving = false
    private var accountUiGeneration = 0L
    private var queuedMedal: IdentityMedal? = null
    private var onSaveName: ((String, (String?) -> Unit) -> Unit)? = null
    private var availableWidth = -1
    private var compact = false

    init {
        val liveLabels = mutableListOf<com.example.cloud.features.CloudLiveLabels.Target>()
        background = ColorDrawable(colors.bg)
        clipChildren = false
        addView(scroll, FrameLayout.LayoutParams(MATCH, MATCH))
        scroll.addView(center, FrameLayout.LayoutParams(MATCH, WRAP))
        center.addView(column, FrameLayout.LayoutParams(MATCH, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        column.addView(header, lp(MATCH, WRAP))
        header.gravity = Gravity.CENTER_VERTICAL
        val headerLeft = vertical()
        header.addView(headerLeft, weighted())
        eyebrow.gravity = Gravity.CENTER_VERTICAL
        eyebrow.addView(brand, lp(dp(13), dp(13)))
        eyebrow.addView(label("GUARLY", 10f, colors.eyebrow, 700, 13).apply { letterSpacing = .20f }, lp(WRAP, WRAP, left = 6))
        headerLeft.addView(eyebrow, lp(WRAP, WRAP))
        headerLeft.addView(label(strings.s(R.string.profile_title), 28f, colors.text, 780, 32).apply {
            letterSpacing = -.036f
            liveLabels += com.example.cloud.features.CloudLiveLabels.Target(this, "profile.title", 32)
        }, lp(MATCH, WRAP, top = 3))
        val settings = iconButton("settings", strings.s(R.string.profile_settings), 45)
        settings.setOnClickListener { onSettings() }
        header.addView(settings, lp(dp(45), dp(45), left = 8))
        column.addView(main, lp(MATCH, WRAP))
        main.addView(card, lp(MATCH, WRAP))
        card.clipChildren = false
        card.clipToPadding = false
        main.clipChildren = false
        main.clipToPadding = false
        card.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view:View,outline:Outline) {
                outline.setRoundRect(0,0,view.width,view.height,dp(23).toFloat())
            }
        }
        card.elevation=dp(6).toFloat()
        val top = horizontal().apply { gravity = Gravity.CENTER_VERTICAL }
        top.addView(label(strings.s(R.string.profile_identity_heading), 10f, colors.cardHeading, 700, 13).apply {
            letterSpacing = .18f
            liveLabels += com.example.cloud.features.CloudLiveLabels.Target(this, "profile.identity", 28)
        }, weighted())
        top.addView(accessHalo, lp(dp(12), dp(12), left = -3, right = 3))
        top.addView(accessText, lp(WRAP, WRAP))
        card.addView(top, lp(MATCH, WRAP))
        identityBody.gravity = Gravity.CENTER_VERTICAL
        identityBody.clipChildren = false
        identityBody.clipToPadding = false
        card.addView(identityBody, lp(MATCH, WRAP, top = 16))
        identityBody.addView(avatar, avatarLp(84))
        val nameBlock = vertical()
        identityBody.addView(nameBlock, weighted(left = 16))
        nameBlock.addView(name, lp(MATCH, WRAP))
        idRow.gravity = Gravity.CENTER_VERTICAL
        idRow.minimumHeight = dp(44)
        // A dynamic, wrap-width identifier must remeasure after asynchronous
        // account data arrives. A zero-width weighted TextView is treated as
        // fixed-size by TextView when its text changes, clipping the new ID.
        idRow.addView(idText, LinearLayout.LayoutParams(WRAP, WRAP, 1f))
        idRow.addView(GuarlyProfileVisuals.icon(context, "copy", colors.idIcon, 13), lp(dp(13), dp(13), left = 4))
        idRow.setOnClickListener { copyId() }
        press(idRow, 8f)
        // Fit the identifier and icon to their contents while constraining long IDs to the column.
        nameBlock.addView(idRow, lp(WRAP, WRAP, top = 4))
        designation.gravity = Gravity.CENTER_VERTICAL
        designation.minimumHeight = dp(24)
        designation.setPadding(dp(8), dp(4), dp(8), dp(4))
        designation.addView(designationIcon, lp(dp(12), dp(12)))
        designation.addView(designationText, lp(WRAP, WRAP, left = 5))
        nameBlock.addView(designation, lp(WRAP, WRAP, top = 8))
        edit.gravity = Gravity.CENTER
        edit.minimumHeight = dp(44)
        edit.setPadding(dp(9), dp(8), dp(9), dp(8))
        edit.addView(editIcon, lp(dp(16), dp(16)))
        edit.addView(editText, lp(WRAP, WRAP, left = 8))
        edit.contentDescription = strings.s(R.string.profile_personalize)
        edit.setOnClickListener { openIdentity() }
        press(edit, 11f)
        card.addView(edit, lp(MATCH, WRAP, top = 18))

        val section = horizontal().apply { gravity = Gravity.CENTER_VERTICAL; setPadding(dp(1),0,dp(1),0) }
        section.addView(label(strings.s(R.string.profile_milestones),17f,colors.text,720,20).apply {
            letterSpacing = -.015f
            liveLabels += com.example.cloud.features.CloudLiveLabels.Target(this, "profile.milestones", 28)
        }, weighted())
        collectionButton.gravity = Gravity.CENTER_VERTICAL
        collectionButton.minimumHeight = dp(44)
        collectionButton.addView(collectionText, lp(WRAP, WRAP))
        collectionButton.addView(collectionArrow, lp(dp(13), dp(13), left = 4))
        collectionButton.contentDescription = strings.s(R.string.profile_collection)
        collectionButton.setOnClickListener { openCollection() }
        press(collectionButton, 8f)
        section.addView(collectionButton, lp(WRAP, WRAP))
        main.addView(section, lp(MATCH, WRAP, top = 20, bottom = 7))
        main.addView(collection, lp(MATCH, WRAP))
        IdentityMedal.values().forEachIndexed { index, medal ->
            val touch = FrameLayout(context)
            val content = vertical().apply {
                gravity = Gravity.CENTER_HORIZONTAL
                setPadding(dp(4), dp(14), dp(4), dp(10))
            }
            val emblem = FrameLayout(context)
            content.addView(emblem, lp(dp(46), dp(46), bottom = 8))
            val title = label(strings.medalTitle(medal), 12f, colors.text, 700, 15).apply { gravity = Gravity.CENTER }
            val sub = label(strings.medalSubtitle(medal), 11f, colors.muted).apply { gravity = Gravity.CENTER }
            content.addView(title, lp(MATCH, WRAP))
            content.addView(sub, lp(MATCH, WRAP, top = 5))
            touch.addView(content, FrameLayout.LayoutParams(MATCH, WRAP))
            val pin = label("✦", 8f, DEFAULT_ACCENT, 700).apply { gravity = Gravity.CENTER; importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO }
            touch.addView(pin, FrameLayout.LayoutParams(dp(12),dp(12),Gravity.TOP or Gravity.END).apply { topMargin=dp(6); marginEnd=dp(6) })
            touch.minimumHeight = dp(118)
            touch.setOnClickListener { chooseMedal(medal) }
            press(touch, 16f)
            collection.addView(touch, LinearLayout.LayoutParams(0, MATCH, 1f).apply { if (index > 0) marginStart = dp(9) })
            medals[medal] = MedalViews(touch, emblem, title, sub, pin)
        }
        val heading = label(strings.s(R.string.profile_account_section),17f,colors.text,720,20).apply { letterSpacing = -.015f; setPadding(dp(1),0,dp(1),0) }
        main.addView(heading, lp(MATCH, WRAP, top = 22, bottom = 11))
        liveLabels += com.example.cloud.features.CloudLiveLabels.Target(heading, "profile.account_section", 36)
        val details = vertical().apply {
            background = round(colors.detailBg,17f,colors.detailBorder)
            setPadding(dp(13),dp(3),dp(13),dp(3))
        }
        details.addView(detailActivation.root, lp(MATCH, WRAP))
        details.addView(View(context).apply { setBackgroundColor(colors.divider) }, lp(MATCH, dp(1)))
        details.addView(detailDevice.root, lp(MATCH, WRAP))
        details.addView(View(context).apply { setBackgroundColor(colors.divider) }, lp(MATCH, dp(1)))
        details.addView(detailLicense.root, lp(MATCH, WRAP))
        details.addView(View(context).apply { setBackgroundColor(colors.divider) }, lp(MATCH, dp(1)))
        details.addView(detailSupport.root, lp(MATCH, WRAP))
        main.addView(details, lp(MATCH, WRAP))
        detailActivation.title.text = strings.s(R.string.profile_activation)
        detailActivation.subtitle.text = "Shizuku · ADB · Root"
        detailActivation.root.contentDescription = strings.s(R.string.profile_activation)
        detailActivation.root.setOnClickListener { openActivationCenter() }
        detailDevice.root.setOnClickListener { openDevice() }
        detailLicense.root.setOnClickListener { openLicense() }
        detailSupport.root.setOnClickListener { openSupport() }
        detailSupport.title.text = strings.s(R.string.profile_support)
        detailSupport.subtitle.text = strings.s(R.string.profile_account_info)
        liveLabels += com.example.cloud.features.CloudLiveLabels.Target(editText, "profile.personalize", 32)
        liveLabels += com.example.cloud.features.CloudLiveLabels.Target(collectionText, "profile.collection", 24)
        liveLabels += com.example.cloud.features.CloudLiveLabels.Target(detailSupport.title, "profile.support.title", 32)
        liveLabels += com.example.cloud.features.CloudLiveLabels.Target(detailSupport.subtitle, "profile.support.subtitle", 64)
        com.example.cloud.features.CloudLiveLabels.bind(this, liveLabels)
        addView(toast, FrameLayout.LayoutParams(WRAP,WRAP,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin=dp(106); marginStart=dp(16); marginEnd=dp(16) })
        applyWidth(resources.configuration.screenWidthDp.takeIf{it>0}?.let(::dp) ?: resources.displayMetrics.widthPixels)
        renderStyle(visibleStyle)
    }

    fun updateActivationDetails(details: () -> GuarlyActivationState) { activationDetails = details }

    fun bind(
        data: GuarlyProfileData,
        progress: GuarlyIdentityProgress,
        onSettings: () -> Unit,
        onActivation: () -> Unit,
        onSaveIdentity: (GuarlyIdentityStyle, GuarlyIdentityStyle, (GuarlyIdentityProgress?) -> Unit) -> Unit,
        onSelectMedal: (IdentityMedal, (GuarlyIdentityProgress?) -> Unit) -> Unit,
        onSaveName: ((String, (String?) -> Unit) -> Unit)? = null
    ) {
        this.onSettings = onSettings
        this.onActivation = onActivation
        this.onSaveIdentity = onSaveIdentity
        this.onSelectMedal = onSelectMedal
        this.onSaveName = onSaveName
        val changedAccount = this.data?.accountId != data.accountId
        val changedData = this.data != data
        val changedAccess = this.data?.accessActive != data.accessActive
        val changedProgress = this.progress != progress
        if (changedAccount || changedAccess) {
            accountUiGeneration++
            activeDialog?.dismiss()
            activeDialog = null
            activeDetailsDialog = null
            identityDialog = null
            medalSaving=false
            queuedMedal=null
            removeCallbacks(hideToast)
            toast.animate().cancel()
            toast.visibility=View.GONE
        } else if (changedData) {
            // Detail rows are immutable snapshots. Do not leave an older ID or balance visible.
            activeDetailsDialog?.let { stale ->
                stale.dismiss()
                if (activeDialog === stale) activeDialog = null
                activeDetailsDialog = null
            }
        }
        this.data = data
        if (changedData) {
            name.text = if(data.canSetName) strings.s(R.string.profile_add_name) else data.name
            name.setTextColor(if(data.canSetName) visibleAccent(visibleStyle.accent) else colors.text)
            name.minimumHeight=dp(if(data.canSetName)44 else if(compact)23 else 26)
            if(data.canSetName){
                name.contentDescription=strings.s(R.string.profile_add_name)
                name.setOnClickListener{openNameEditor()}
                press(name,8f)
            } else {
                name.contentDescription=null
                name.setOnClickListener(null)
                name.setOnTouchListener(null)
                name.isClickable=false
                name.isFocusable=false
                name.background=null
            }
            idText.text = data.visibleId
            idRow.contentDescription = strings.s(R.string.profile_copy_id_desc, data.idLabel, data.visibleId)
            idRow.isEnabled = data.copyId.isNotBlank()
            accessText.text = data.accessStatus
            accessText.setTextColor(if (data.accessActive) colors.positive else colors.muted)
            accessDot.background = round(if (data.accessActive) colors.positiveDot else colors.muted, 3f)
            accessHalo.background=round(alpha(if(data.accessActive) colors.positiveDot else colors.muted,.09f),6f)
            detailDevice.title.text = data.deviceTitle
            detailDevice.subtitle.text = data.deviceSubtitle
            detailDevice.root.contentDescription = "${data.deviceTitle}, ${data.deviceSubtitle}"
            detailLicense.title.text = strings.s(R.string.profile_license)
            detailLicense.subtitle.text = data.licenseSubtitle
            detailLicense.pill?.text = data.planLabel
            detailLicense.pill?.visibility = if (data.planLabel.isBlank()) View.GONE else View.VISIBLE
            detailLicense.root.contentDescription = "${strings.s(R.string.profile_license)}, ${data.licenseSubtitle}, ${data.planLabel}"
            detailSupport.root.contentDescription = "${strings.s(R.string.profile_support)}, ${strings.s(R.string.profile_account_info)}"
        }
        if (changedProgress || changedAccount || changedAccess) {
            this.progress = progress
            // A live color preview while editing is temporary; do not replace it on an unrelated
            // recomposition. A change of account has already closed the previous account's sheet.
            if (changedAccount || changedAccess || identityDialog?.isShowing != true) renderStyle(progress.style)
            else renderMedals(visibleStyle)
        }
        edit.isEnabled = data.accountId != null
        edit.alpha = if (edit.isEnabled) 1f else .55f
    }

    private fun openIdentity() {
        val snapshot = data ?: return
        val starting = progress ?: return
        val account = snapshot.accountId ?: return
        if (activeDialog?.isShowing == true) return
        val shown = GuarlyIdentitySheet.show(context, snapshot.name, starting.style, strings,
            onPreview = { draft -> if (data?.accountId == account) renderStyle(draft.copy(medal = progress?.style?.medal)) },
            onCancel = { if (data?.accountId == account) progress?.style?.let(::renderStyle) },
            onSave = { draft, complete ->
                val save = onSaveIdentity
                if (data?.accountId != account || save == null) complete(false)
                else save(starting.style, draft) { saved ->
                    // Only changes made in this editor are required to match: another device may
                    // have changed an untouched field while the sheet was open.
                    val valid = data?.accountId == account && saved != null
                    if (valid && isAttachedToWindow) {
                        progress = saved
                        renderStyle(saved.style)
                        showToast(strings.s(R.string.profile_identity_updated))
                    }
                    complete(valid)
                }
            },
            onClosed = { closed ->
                if (identityDialog === closed) identityDialog = null
                if (activeDialog === closed) activeDialog = null
            })
        identityDialog = shown
        activeDialog = shown
    }

    private fun openNameEditor() {
        val profile = data ?: return
        val account = profile.accountId ?: return
        val submitName = onSaveName ?: return
        if (!profile.canSetName || activeDialog?.isShowing == true) return
        val dialog = Dialog(context, if (light) android.R.style.Theme_Material_Light_Dialog_NoActionBar else android.R.style.Theme_Material_Dialog_NoActionBar)
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val win = dialog.window ?: return
        val accent=visibleStyle.accent
        val content=vertical().apply {
            background=GradientDrawable().apply {
                setColor(this@GuarlyProfileView.colors.sheetBg)
                val radius=dp(24).toFloat()
                cornerRadii=floatArrayOf(radius,radius,radius,radius,0f,0f,0f,0f)
                setStroke(dp(1),this@GuarlyProfileView.colors.sheetBorder)
            }
            setPadding(dp(22),dp(13),dp(22),dp(25))
        }
        content.addView(View(context).apply{background=round(colors.handle,2f)},lp(dp(35),dp(4),bottom=12).apply{gravity=Gravity.CENTER_HORIZONTAL})
        val titleRow=horizontal().apply{gravity=Gravity.CENTER_VERTICAL}
        titleRow.addView(label(strings.s(R.string.profile_add_name),21f,colors.text,700).apply{letterSpacing=-.024f},weighted())
        titleRow.addView(iconButton("close",strings.s(R.string.profile_close),44).apply{setOnClickListener{dialog.dismiss()}},lp(dp(44),dp(44),left=8))
        content.addView(titleRow,lp(MATCH,WRAP,bottom=12))
        content.addView(label(strings.s(R.string.profile_name_intro),13f,colors.muted),lp(MATCH,WRAP,bottom=16))
        val field=EditText(context).apply {
            hint=strings.s(R.string.profile_your_name)
            contentDescription=strings.s(R.string.profile_your_name)
            textSize=16f
            setTextColor(colors.text)
            setHintTextColor(colors.muted)
            setSingleLine(true)
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_CAP_WORDS or InputType.TYPE_TEXT_FLAG_AUTO_CORRECT
            imeOptions=EditorInfo.IME_ACTION_DONE
            // The server counts Unicode code points, not UTF-16 units; a pasted emoji
            // must never be split by the input limit.
            filters=arrayOf(InputFilter { source,start,end,dest,dstart,dend ->
                val remaining=32-Character.codePointCount(dest,0,dstart)-Character.codePointCount(dest,dend,dest.length)
                val part=source.subSequence(start,end)
                when {
                    part.isEmpty() -> null
                    remaining<=0 -> ""
                    Character.codePointCount(part,0,part.length)<=remaining -> null
                    else -> part.subSequence(0,Character.offsetByCodePoints(part,0,remaining))
                }
            })
            background=round(colors.detailBg,11f,visibleAccent(accent))
            minHeight=dp(52)
            setPadding(dp(14),dp(10),dp(14),dp(10))
        }
        content.addView(field,lp(MATCH,WRAP))
        content.addView(label(strings.s(R.string.profile_name_length),11f,colors.muted),lp(MATCH,WRAP,top=6))
        val error=label("",12f,if(light)0xffa63031.toInt() else 0xffffb4ac.toInt()).apply{
            visibility=View.GONE;accessibilityLiveRegion=View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        content.addView(error,lp(MATCH,WRAP,top=8))
        var busy=false
        val save=label(strings.s(R.string.profile_save_name),13f,0xff10212b.toInt(),800,46).apply{
            gravity=Gravity.CENTER;background=ripple(round(accent,11f),11f);press(this,11f)
        }
        fun showError(message:String){error.text=message;error.visibility=View.VISIBLE}
        fun submit(){
            if(busy || data?.accountId!=account)return
            val entered=field.text.toString().trim()
            if(!GuarlyDisplayNamePolicy.validDisplayName(entered)){
                showError(strings.s(R.string.profile_invalid_name))
                return
            }
            busy=true;save.isEnabled=false;field.isEnabled=false;save.text=strings.s(R.string.profile_saving);error.visibility=View.GONE
            submitName(entered){canonical ->
                if(dialog.isShowing && data?.accountId==account){
                    busy=false;save.isEnabled=true;field.isEnabled=true;save.text=strings.s(R.string.profile_save_name)
                    if(canonical!=null){
                        dialog.dismiss()
                        showToast(if(canonical==entered)strings.s(R.string.profile_name_added) else strings.s(R.string.profile_name_defined))
                    } else showError(strings.s(R.string.profile_name_pending))
                }
            }
        }
        save.setOnClickListener{submit()}
        field.setOnEditorActionListener{_,actionId,_-> if(actionId==EditorInfo.IME_ACTION_DONE){submit();true}else false}
        content.addView(save,lp(MATCH,WRAP,top=16))
        dialog.setContentView(ScrollView(context).apply{isVerticalScrollBarEnabled=false;addView(content,FrameLayout.LayoutParams(MATCH,WRAP))})
        dialog.setCancelable(true)
        dialog.setCanceledOnTouchOutside(true)
        dialog.setOnDismissListener { if(activeDialog===dialog) activeDialog=null }
        win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        win.setGravity(Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
        win.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
        win.setDimAmount(.60f)
        win.setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE)
        win.setLayout(minOf(dp(480),width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels),WRAP)
        dialog.show()
        win.setLayout(minOf(dp(480),width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels),WRAP)
        field.requestFocus()
        activeDialog=dialog
    }

    private fun chooseMedal(medal: IdentityMedal) {
        val current = progress ?: return
        val account = data?.accountId ?: return
        val select = onSelectMedal ?: return
        if (medal !in current.unlocked) {
            showToast(strings.s(R.string.profile_milestone_locked))
            return
        }
        if (medalSaving) { queuedMedal=medal;return }
        if (current.style.medal == medal) { showToast(strings.s(R.string.profile_emblem_shown));return }
        medalSaving=true
        val generation = accountUiGeneration
        select(medal) selection@{ saved ->
            if (generation != accountUiGeneration || data?.accountId != account || !isAttachedToWindow) return@selection
            medalSaving=false
            if (saved != null) {
                progress = saved
                renderStyle(saved.style)
                showToast(if(saved.style.medal==medal) strings.s(R.string.profile_emblem_shown) else strings.s(R.string.profile_emblem_updated))
            } else showToast(strings.s(R.string.profile_emblem_error))
            val next=queuedMedal
            queuedMedal=null
            if (next!=null) chooseMedal(next)
        }
    }

    private fun renderStyle(style: GuarlyIdentityStyle) {
        visibleStyle = style
        val accent = visibleAccent(style.accent)
        if(data?.canSetName==true) name.setTextColor(accent)
        val accentChanged = renderedAccent != style.accent
        if (accentChanged) {
            brand.setImageDrawable(GuarlyProfileVisuals.iconDrawable("g", accent))
            card.background = GuarlyProfileVisuals.identityBackground(style.accent, density, light)
            designationText.setTextColor(accent)
            designation.background = round(alpha(style.accent,.085f),6f,alpha(style.accent,.18f))
            editText.setTextColor(accent)
            editIcon.setImageDrawable(GuarlyProfileVisuals.iconDrawable("pen",accent))
            edit.background = ripple(round(alpha(style.accent,.10f),11f,alpha(style.accent,.32f)),11f)
            collectionText.setTextColor(accent)
            collectionArrow.setImageDrawable(GuarlyProfileVisuals.iconDrawable("chev",accent))
        }
        renderedAccent = style.accent
        avatar.update(style)
        val medal = style.medal
        designationIcon.visibility = if (medal == null) View.GONE else View.VISIBLE
        if (medal != null) designationIcon.setImageDrawable(GuarlyProfileVisuals.iconDrawable(medal.glyph, accent))
        designationText.text = medal?.let(strings::medalTitle) ?: strings.s(R.string.profile_identity_brand)
        val margin = if (medal == null) 0 else dp(5)
        val designationParams = designationText.layoutParams as LinearLayout.LayoutParams
        if (designationParams.marginStart != margin) {
            designationParams.marginStart = margin
            designationText.layoutParams = designationParams
        }
        renderMedals(style)
    }

    private fun renderMedals(style: GuarlyIdentityStyle) {
        val accent = if (light) accessibleAccent(style.accent) else style.accent
        val unlockedMedals = progress?.unlocked ?: emptySet()
        val previous = renderedMedals
        if (previous != null && previous.first.accent == style.accent && previous.first.medal == style.medal && previous.second == unlockedMedals) return
        val paletteChanged = previous?.first?.accent != style.accent
        renderedMedals = style to unlockedMedals
        medals.forEach { (medal, views) ->
            val unlocked = medal in unlockedMedals
            val selected = unlocked && medal == style.medal
            views.root.background = if (selected) ripple(gradient(over(colors.bg,style.accent,.075f),colors.medalSelectedBg,16f,alpha(style.accent,.45f)),16f)
                else ripple(round(colors.medalBg,16f,colors.medalBorder),16f)
            views.root.isSelected = selected
            views.root.contentDescription = "${strings.medalTitle(medal)}. ${strings.medalSubtitle(medal)}. ${if(selected) strings.s(R.string.profile_emblem_shown) else if(unlocked) strings.s(R.string.profile_earned) else strings.s(R.string.profile_not_earned)}"
            views.pin.visibility = if(selected) View.VISIBLE else View.GONE
            views.pin.setTextColor(accent)
            if (paletteChanged || views.emblem.childCount == 0) {
                views.emblem.removeAllViews()
                views.emblem.addView(GuarlyProfileVisuals.emblem(context, medal, style.accent), FrameLayout.LayoutParams(MATCH,MATCH))
            }
            views.emblem.alpha = if(unlocked) 1f else .43f
            views.title.setTextColor(if (unlocked) colors.text else colors.muted)
            views.subtitle.setTextColor(colors.muted)
        }
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val width = MeasureSpec.getSize(widthMeasureSpec)
        if (width > 0 && width != availableWidth) applyWidth(width)
        super.onMeasure(widthMeasureSpec,heightMeasureSpec)
    }

    private fun applyWidth(width: Int) {
        availableWidth = width
        val actual = minOf(width,dp(480))
        compact = actual <= dp(365)
        column.layoutParams = FrameLayout.LayoutParams(actual, WRAP, Gravity.TOP or Gravity.CENTER_HORIZONTAL)
        header.setPadding(dp(if(compact)17 else 22),dp(13),dp(if(compact)17 else 22),dp(19))
        main.setPadding(dp(if(compact)15 else 20),0,dp(if(compact)15 else 20),dp(100))
        val cardPad=dp(if(compact)15 else 18)
        card.setPadding(cardPad,cardPad,cardPad,cardPad)
        avatar.layoutParams=avatarLp(if(compact)70 else 84)
        identityBody.getChildAt(1).layoutParams=weighted(left=if(compact)11 else 16)
        name.textSize=if(compact)20f else 23f
        name.minimumHeight=dp(if(data?.canSetName == true)44 else if(compact)23 else 26)
        idText.textSize=if(compact)11f else 12f
        medals.values.forEachIndexed { index, v ->
            v.root.minimumHeight=dp(if(compact)128 else 118)
            v.title.textSize=if(compact)11f else 12f
            v.root.layoutParams=LinearLayout.LayoutParams(0,MATCH,1f).apply{if(index>0)marginStart=dp(if(compact)7 else 9)}
        }
    }

    private fun copyId() {
        val profile=data ?: return
        if(profile.copyId.isBlank()) return
        val cb=context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        cb.setPrimaryClip(ClipData.newPlainText(profile.idLabel,profile.copyId))
        // Android 13+ also shows its clipboard confirmation; the in-app toast matches this UI.
        showToast(strings.s(R.string.profile_copied, profile.idLabel))
    }

    private fun openCollection() {
        val unlocked=progress?.unlocked ?: emptySet()
        details(strings.s(R.string.profile_milestone_collection), strings.s(R.string.profile_milestone_intro),
            IdentityMedal.values().map { strings.medalTitle(it) to if(it in unlocked) strings.s(R.string.profile_earned) else strings.medalDescription(it) })
    }

    private fun openActivationCenter() {
        val state = activationDetails()
        details(strings.s(R.string.profile_activation), strings.s(R.string.profile_activation_intro),
            state.rows(strings), state.actionLabel(strings)?.let { it to { onActivation() } })
    }

    private fun openDevice() {
        val p=data ?: return
        details(strings.s(R.string.profile_your_device), strings.s(R.string.profile_device_intro),
            listOf(strings.s(R.string.profile_model) to p.deviceTitle,strings.s(R.string.profile_code) to p.deviceModel,strings.s(R.string.profile_system) to p.androidVersion),
            strings.s(R.string.profile_activation) to { openActivationCenter() })
    }

    private fun openLicense() {
        val p=data ?: return
        details(strings.s(R.string.profile_your_license), strings.s(R.string.profile_license_intro),
            listOf(strings.s(R.string.profile_plan) to p.planLabel,strings.s(R.string.profile_status) to p.accessStatus,strings.s(R.string.profile_validity) to p.licenseSubtitle,
                strings.s(R.string.profile_balance) to p.balanceDisplay,"Game Space" to p.gameSpacePrice))
    }

    private fun openSupport() {
        val p=data ?: return
        details(strings.s(R.string.profile_support), strings.s(R.string.profile_support_intro),
            listOf(p.idLabel to p.visibleId,strings.s(R.string.profile_product) to "Guarly",strings.s(R.string.profile_version) to p.appVersion),
            strings.s(R.string.profile_copy_id) to { copyId() })
    }

    private fun details(title:String, description:String, rows:List<Pair<String,String>>, action:Pair<String,()->Unit>?=null) {
        if(activeDialog?.isShowing == true) return
        val panel = object : ScrollView(context) {
            override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
                val available = MeasureSpec.getSize(heightMeasureSpec)
                val capped = if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED || available <= 0) heightMeasureSpec
                    else MeasureSpec.makeMeasureSpec((available*.92f).roundToInt().coerceAtLeast(1), MeasureSpec.AT_MOST)
                super.onMeasure(widthMeasureSpec, capped)
            }
        }.apply {
            isVerticalScrollBarEnabled=false
            overScrollMode=View.OVER_SCROLL_NEVER
            isClickable=true
            background=GradientDrawable().apply{
                setColor(this@GuarlyProfileView.colors.sheetBg)
                val radius=dp(24).toFloat()
                cornerRadii=floatArrayOf(radius,radius,radius,radius,0f,0f,0f,0f)
                setStroke(dp(1),this@GuarlyProfileView.colors.sheetBorder)
            }
        }
        val scrim = View(context).apply { setBackgroundColor(Color.BLACK);alpha=0f;importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO }
        val overlay=FrameLayout(context).apply{
            addView(scrim,FrameLayout.LayoutParams(MATCH,MATCH))
            addView(panel,FrameLayout.LayoutParams(minOf(dp(480),width.takeIf { it > 0 } ?: resources.displayMetrics.widthPixels),WRAP,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
        }
        var closing=false
        lateinit var close: ((() -> Unit)?) -> Unit
        val dialog = object: Dialog(context,if(light)android.R.style.Theme_Material_Light_Dialog_NoActionBar else android.R.style.Theme_Material_Dialog_NoActionBar) {
            @Suppress("DEPRECATION", "OVERRIDE_DEPRECATION")
            override fun onBackPressed() { close(null) }
        }
        close = { callback ->
            if (!closing && dialog.isShowing) {
                closing=true
                scrim.animate().alpha(0f).setDuration(230).start()
                panel.animate().translationY(panel.height.toFloat()).setDuration(230).setInterpolator(ease).withEndAction {
                    if (dialog.isShowing) { dialog.dismiss();callback?.invoke() }
                }.start()
            }
        }
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE)
        val win=dialog.window ?: return
        val content = vertical().apply { setPadding(dp(22),dp(10),dp(22),dp(25)) }
        val handle=FrameLayout(context).apply {
            addView(View(context).apply{background=round(colors.handle,2f)},FrameLayout.LayoutParams(dp(35),dp(4),Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply{topMargin=dp(7)})
            importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
            isClickable=true
            var startY=0f
            setOnTouchListener { v,event ->
                when(event.actionMasked){
                    MotionEvent.ACTION_DOWN -> {startY=event.rawY;panel.animate().cancel();v.parent.requestDisallowInterceptTouchEvent(true)}
                    MotionEvent.ACTION_MOVE -> panel.translationY=(event.rawY-startY).coerceAtLeast(0f)
                    MotionEvent.ACTION_UP -> {v.parent.requestDisallowInterceptTouchEvent(false);if(panel.translationY>dp(80))close(null) else panel.animate().translationY(0f).setDuration(200).setInterpolator(ease).start()}
                    MotionEvent.ACTION_CANCEL -> {v.parent.requestDisallowInterceptTouchEvent(false);panel.animate().translationY(0f).setDuration(200).setInterpolator(ease).start()}
                }
                true
            }
        }
        content.addView(handle,lp(dp(48),dp(19),bottom=7).apply{gravity=Gravity.CENTER_HORIZONTAL})
        val titleRow=horizontal().apply{gravity=Gravity.CENTER_VERTICAL}
        titleRow.addView(label(title,21f,colors.text,700).apply{letterSpacing=-.024f},weighted())
        titleRow.addView(iconButton("close",strings.s(R.string.profile_close),44).apply{setOnClickListener{close(null)}},lp(dp(44),dp(44),left=8))
        content.addView(titleRow,lp(MATCH,WRAP,bottom=17))
        content.addView(label(description,13f,colors.muted).apply{setLineSpacing(dp(4).toFloat(),1f)},lp(MATCH,WRAP,bottom=16))
        rows.filter{it.second.isNotBlank()}.forEach{(key,value)->
            content.addView(View(context).apply{setBackgroundColor(colors.divider)},lp(MATCH,dp(1)))
            val row=horizontal().apply{gravity=Gravity.CENTER_VERTICAL;setPadding(0,dp(11),0,dp(11))}
            row.addView(label(key,13f,colors.muted),weighted())
            row.addView(label(value,13f,colors.text,600).apply{gravity=Gravity.END},LinearLayout.LayoutParams(0,WRAP,1.4f).apply{marginStart=dp(12)})
            content.addView(row,lp(MATCH,WRAP))
        }
        val accent=visibleStyle.accent
        fun sheetButton(text:String, primary:Boolean, onClick:()->Unit)=label(text,13f,if(primary)0xff10212b.toInt() else if(light)accessibleAccent(accent) else accent,800,46).apply{
            gravity=Gravity.CENTER
            background=ripple(if(primary)round(accent,11f) else round(colors.sheetBg,11f,if(light)accessibleAccent(accent) else accent),11f)
            setOnClickListener{onClick()};press(this,11f)
        }
        action?.let{(label,callback)->content.addView(sheetButton(label,false){close(callback)},lp(MATCH,WRAP,top=21))}
        content.addView(sheetButton(strings.s(R.string.profile_done),true){close(null)},lp(MATCH,WRAP,top=if(action==null)21 else 10))
        panel.addView(content,FrameLayout.LayoutParams(MATCH,WRAP))
        scrim.setOnClickListener { close(null) }
        dialog.setContentView(overlay)
        dialog.setCanceledOnTouchOutside(false)
        dialog.setOnDismissListener {
            if(activeDialog===dialog) activeDialog=null
            if(activeDetailsDialog===dialog) activeDetailsDialog=null
        }
        win.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        win.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
        win.addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
        win.setWindowAnimations(0)
        panel.alpha=1f
        panel.addOnLayoutChangeListener(object:View.OnLayoutChangeListener{
            override fun onLayoutChange(v:View,left:Int,top:Int,right:Int,bottom:Int,oldLeft:Int,oldTop:Int,oldRight:Int,oldBottom:Int){
                if(bottom<=top || right<=left || bottom-top<dp(48))return
                v.removeOnLayoutChangeListener(this)
                panel.translationY=minOf(dp(24),bottom-top).toFloat()
                panel.alpha=1f
                scrim.animate().alpha(.6f).setDuration(270).start()
                panel.animate().translationY(0f).setDuration(320).setInterpolator(ease).start()
            }
        })
        win.setLayout(MATCH,MATCH)
        dialog.show()
        win.setLayout(MATCH,MATCH)
        activeDialog=dialog
        activeDetailsDialog=dialog
    }

    private fun showToast(text:String) {
        removeCallbacks(hideToast)
        toast.animate().cancel()
        toast.text=text
        toast.visibility=View.VISIBLE
        toast.alpha=0f
        toast.translationY=dp(15).toFloat()
        toast.animate().alpha(1f).translationY(0f).setDuration(200).setInterpolator(ease).start()
        postDelayed(hideToast,1800)
    }

    override fun onDetachedFromWindow() {
        accountUiGeneration++
        removeCallbacks(hideToast)
        toast.animate().cancel()
        activeDialog?.dismiss()
        activeDialog=null
        activeDetailsDialog=null
        identityDialog=null
        medalSaving=false
        queuedMedal=null
        super.onDetachedFromWindow()
    }

    private fun detailRow(symbol:String, withPill:Boolean=false,minRowHeight:Int=63): DetailViews {
        val row=horizontal().apply{gravity=Gravity.CENTER_VERTICAL;minimumHeight=dp(minRowHeight);setPadding(dp(1),dp(9),dp(1),dp(9));press(this,10f)}
        val icon=FrameLayout(context).apply{background=round(colors.smallIconBg,11f)}
        icon.addView(GuarlyProfileVisuals.icon(context,symbol,colors.smallIcon,19),FrameLayout.LayoutParams(dp(19),dp(19),Gravity.CENTER))
        row.addView(icon,lp(dp(37),dp(37),right=11))
        val text=vertical()
        val title=label("",13f,colors.text,700,16)
        val subtitle=label("",11f,colors.muted,minDp=14)
        text.addView(title,lp(MATCH,WRAP));text.addView(subtitle,lp(MATCH,WRAP,top=3))
        row.addView(text,weighted())
        val pill=if(withPill) label("",10f,colors.planText,700,minDp=12).apply{
            gravity=Gravity.CENTER;background=round(colors.planBg,6f,colors.planBorder);setPadding(dp(7),dp(5),dp(7),dp(5))
            row.addView(this,lp(WRAP,WRAP,left=11))
        } else null
        row.addView(GuarlyProfileVisuals.icon(context,"chev",colors.end,15),lp(dp(15),dp(15),left=11))
        return DetailViews(row,title,subtitle,pill)
    }

    private fun iconButton(symbol:String,description:String,size:Int)=FrameLayout(context).apply{
        background=ripple(round(colors.iconBg,14f,colors.medalBorder),14f)
        minimumWidth=dp(size);minimumHeight=dp(size);contentDescription=description
        addView(GuarlyProfileVisuals.icon(context,symbol,colors.icon,22),FrameLayout.LayoutParams(dp(22),dp(22),Gravity.CENTER))
        press(this,14f)
    }

    @Suppress("ClickableViewAccessibility")
    private fun press(view:View,radius:Float) {
        view.isFocusable=true
        view.isClickable=true
        if(view.background==null) view.background=ripple(round(Color.TRANSPARENT,radius),radius)
        view.setOnTouchListener { target,event ->
            when(event.actionMasked){
                MotionEvent.ACTION_DOWN -> target.animate().scaleX(.97f).scaleY(.97f).setDuration(140).setInterpolator(ease).start()
                MotionEvent.ACTION_UP,MotionEvent.ACTION_CANCEL -> target.animate().scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(ease).start()
            }
            false
        }
    }

    private fun label(text:String,size:Float,color:Int,weight:Int=400,minDp:Int=0)=TextView(context).apply{
        this.text=text; textSize=size; setTextColor(color); includeFontPadding=false; gravity=Gravity.CENTER_VERTICAL
        typeface=if(Build.VERSION.SDK_INT>=28)Typeface.create(Typeface.create("sans-serif",Typeface.NORMAL),weight,false)
            else Typeface.create("sans-serif",if(weight>=600)Typeface.BOLD else Typeface.NORMAL)
        minimumHeight=dp(minDp)
    }
    private fun vertical()=LinearLayout(context).apply{orientation=LinearLayout.VERTICAL;isBaselineAligned=false}
    private fun horizontal()=LinearLayout(context).apply{orientation=LinearLayout.HORIZONTAL;isBaselineAligned=false}
    private fun dp(value:Int):Int=(value*density).roundToInt()
    private fun lp(w:Int,h:Int,left:Int=0,right:Int=0,top:Int=0,bottom:Int=0)=LinearLayout.LayoutParams(w,h).apply{marginStart=dp(left);marginEnd=dp(right);topMargin=dp(top);bottomMargin=dp(bottom)}
    private fun avatarLp(size:Int)=lp(dp(size+8),dp(size+8),left=-4,right=-4,top=-4,bottom=-4)
    private fun weighted(left:Int=0)=LinearLayout.LayoutParams(0,WRAP,1f).apply{marginStart=dp(left)}
    private fun round(fill:Int,radius:Float,stroke:Int?=null)=GradientDrawable().apply{setColor(fill);cornerRadius=radius*density;stroke?.let{setStroke(maxOf(1,dp(1)),it)}}
    private fun gradient(from:Int,to:Int,radius:Float,stroke:Int)=GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,intArrayOf(from,to)).apply{cornerRadius=radius*density;setStroke(dp(1),stroke)}
    private fun ripple(base:Drawable,radius:Float)=RippleDrawable(ColorStateList.valueOf(if(light)0x17000000 else 0x15ffffff),base,round(Color.WHITE,radius))
    private fun alpha(color:Int,opacity:Float)=Color.argb((Color.alpha(color)*opacity).roundToInt(),Color.red(color),Color.green(color),Color.blue(color))
    private fun over(base:Int,overlay:Int,alpha:Float)=Color.rgb((Color.red(base)*(1-alpha)+Color.red(overlay)*alpha).roundToInt(),(Color.green(base)*(1-alpha)+Color.green(overlay)*alpha).roundToInt(),(Color.blue(base)*(1-alpha)+Color.blue(overlay)*alpha).roundToInt())
    private fun visibleAccent(accent:Int)=if(light)accessibleAccent(accent) else accent
    private fun accessibleAccent(accent:Int)=over(0xff12313b.toInt(),accent,.30f)

    private data class MedalViews(val root:FrameLayout,val emblem:FrameLayout,val title:TextView,val subtitle:TextView,val pin:TextView)
    private data class DetailViews(val root:LinearLayout,val title:TextView,val subtitle:TextView,val pill:TextView?)
    private class ProfileColors(light:Boolean) {
        private fun c(dark:Long,day:Long)=if(light)day.toInt() else dark.toInt()
        private val light=light
        val bg=c(0xff0b1016,0xfff2f5f7); val text=c(0xfff0f4f8,0xff14232d);val muted=c(0xff9aaabd,0xff526575)
        val positive=c(0xffa1e2b0,0xff287440);val positiveDot=c(0xff8bd9a4,0xff398b55);val eyebrow=c(0xff8aa5b7,0xff496c7d)
        val cardHeading=c(0xffb3c4d0,0xff456273);val id=c(0xff9bafbd,0xff526c7b);val idIcon=c(0xff9bb4c2,0xff526c7b)
        val iconBg=c(0xff17202a,0xffe5edf2);val icon=c(0xffc1cdd8,0xff496575);val medalBg=c(0xff121b24,0xfffdfefe);val medalSelectedBg=c(0xff131d27,0xffeef6f8);val medalBorder=c(0xff25323c,0xffc9d7df)
        val detailBg=c(0xff121a23,0xfffdfefe);val detailBorder=c(0xff24313b,0xffc9d7df);val divider=c(0xff25303a,0xffd8e1e6)
        val smallIconBg=c(0xff1f2c37,0xffe3edf2);val smallIcon=c(0xff92bdcc,0xff406b7d);val end=c(0xff738b9c,0xff597887)
        val planBg=c(0xff1c3730,0xffdeefe4);val planBorder=c(0xff315344,0xffa9c9b3);val planText=c(0xffb4e1b3,0xff306a47)
        val sheetBg=c(0xff151f29,0xfff7fafc);val sheetBorder=c(0xff354451,0xffc8d7e0);val handle=c(0xff526372,0xff8da0ac)
    }
    private companion object {
        const val DEFAULT_ACCENT=0xff80daef.toInt()
        const val MATCH=ViewGroup.LayoutParams.MATCH_PARENT
        const val WRAP=ViewGroup.LayoutParams.WRAP_CONTENT
    }
}
