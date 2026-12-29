package com.example.ui.zayon

import com.example.guarly.cloud.resources.R
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.animation.StateListAnimator
import android.app.Dialog
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.TextUtils
import android.util.Log
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.accessibility.AccessibilityNodeInfo
import android.view.animation.PathInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Native, transient identity editor. The caller owns the persisted style; nothing is written
 *  until Save is chosen. Back, the close button, backdrop and swipe all discard the draft. */
internal object GuarlyIdentitySheet {
    fun show(
        context: Context,
        displayName: String,
        initial: GuarlyIdentityStyle,
        strings: GuarlyProfileStrings,
        onPreview: (GuarlyIdentityStyle) -> Unit,
        onSave: (GuarlyIdentityStyle, (Boolean) -> Unit) -> Unit,
        onCancel: () -> Unit,
        onClosed: (Dialog) -> Unit = {},
    ): Dialog = Editor(context, displayName, initial, strings, onPreview, onSave, onCancel, onClosed).also { it.show() }

    private const val MATCH = ViewGroup.LayoutParams.MATCH_PARENT
    private const val WRAP = ViewGroup.LayoutParams.WRAP_CONTENT
    private fun isNight(context: Context) = (context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) != Configuration.UI_MODE_NIGHT_NO
    private val easing = PathInterpolator(.22f,.8f,.2f,1f)

    private class Editor(
        context: Context,
        private val displayName: String,
        original: GuarlyIdentityStyle,
        private val strings: GuarlyProfileStrings,
        private val previewChanged: (GuarlyIdentityStyle) -> Unit,
        private val saveChanged: (GuarlyIdentityStyle, (Boolean) -> Unit) -> Unit,
        private val cancelChanged: () -> Unit,
        private val closed: (Dialog) -> Unit,
    ) : Dialog(context, if(isNight(context)) android.R.style.Theme_Material_Dialog_NoActionBar else android.R.style.Theme_Material_Light_Dialog_NoActionBar) {
        private val dark=isNight(context)
        private fun tint(darkHex: Long,lightHex:Long): Int = (if(dark) darkHex else lightHex).toInt()
        private val PANEL = tint(0xff151f29,0xffeef3f7)
        private val BORDER = tint(0xff354451,0xffcbd5df)
        private val TEXT = tint(0xfff0f4f8,0xff15232d)
        private val DIM = tint(0xff9aaabd,0xff4c6478)
        private val OPTION_TEXT = tint(0xffb7c8d5,0xff41586a)
        private val OPTION_BORDER = tint(0xff34414c,0xffbdcad5)
        private val PREVIEW_BG = tint(0xff101922,0xffe3ebf2)
        private val PREVIEW_BORDER = tint(0xff2a3743,0xffc3d0db)
        private val SAVE_TEXT = Color.rgb(16,33,43)
        private val ICON_COLOR = tint(0xffc1cdd8,0xff41586a)
        private val ICON_BG = tint(0xff17202a,0xffe3ebf2)
        private val ICON_BORDER = tint(0xff26323e,0xffbdcad5)
        private val GRAB = tint(0xff526372,0xff91a1af)
        private fun visibleAccent(color:Int) = if(dark) color else Color.rgb(
            (Color.red(color)*.44f).roundToInt(),(Color.green(color)*.44f).roundToInt(),(Color.blue(color)*.44f).roundToInt())

        private var draft = original
        private var renderedStyle: GuarlyIdentityStyle? = null
        private var committed = false
        private var closing = false
        private var saving = false
        private var saveAttempt = 0L
        private lateinit var scrim: View
        private lateinit var sheet: LimitedScroll
        private lateinit var previewAvatar: GuarlyProfileAvatar
        private lateinit var save: TextView
        private val colorChoices = ArrayList<ColorChoice>()
        private val avatarChoices = ArrayList<AvatarChoice>()
        private val frameChoices = ArrayList<FrameChoice>()

        private fun dp(px: Int): Int = (px * context.resources.displayMetrics.density).roundToInt()
        private fun rowHeight(dp: Int): Int = (dp * max(1f,context.resources.configuration.fontScale / 1.2f)).roundToInt()
        private fun selectedFill(accent: Int): Int {
            // Chromium reference composites 8% accent into the panel, rounding channels down.
            fun blend(base: Int, tone: Int) = floor(base * .92 + tone * .08).toInt()
            return Color.rgb(blend(Color.red(PANEL),Color.red(accent)),
                blend(Color.green(PANEL),Color.green(accent)),blend(Color.blue(PANEL),Color.blue(accent)))
        }
        private fun shade(color: Int, alpha: Float) = Color.argb((255 * alpha).roundToInt(), Color.red(color), Color.green(color), Color.blue(color))
        private fun typeface(weight: Int): Typeface = if (Build.VERSION.SDK_INT >= 28) {
            Typeface.create(Typeface.DEFAULT, weight, false)
        } else Typeface.create("sans-serif", if (weight >= 700) Typeface.BOLD else Typeface.NORMAL)
        private fun text(value: String, sp: Float, color: Int = TEXT, weight: Int = 400): TextView =
            TextView(context).apply {
                text = value; textSize = sp; setTextColor(color); typeface = this@Editor.typeface(weight)
                includeFontPadding = false
            }

        private fun bg(color: Int, radius: Int, stroke: Int = Color.TRANSPARENT, topOnly: Boolean = false) =
            GradientDrawable().apply {
                setColor(color)
                val r = dp(radius).toFloat()
                if (topOnly) cornerRadii = floatArrayOf(r,r,r,r,0f,0f,0f,0f) else cornerRadius = r
                if (stroke != Color.TRANSPARENT) setStroke(dp(1), stroke)
            }
        private fun sheetBackground() = LayerDrawable(arrayOf(
            bg(PANEL,24,BORDER,topOnly = true), ColorDrawable(PANEL)
        )).apply {
            // The sheet's CSS reference has top/side borders, not a horizontal bottom line.
            setLayerGravity(1, Gravity.BOTTOM or Gravity.FILL_HORIZONTAL)
            setLayerHeight(1, dp(1))
            setLayerInset(1, dp(1), 0, dp(1), 0)
        }
        private fun touchBackground(color: Int, radius: Int, stroke: Int, tint: Int): RippleDrawable =
            RippleDrawable(ColorStateList.valueOf(shade(tint, .12f)), bg(color,radius,stroke), bg(Color.WHITE,radius))

        private fun column() = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false; clipToPadding = false
        }
        private fun row() = LinearLayout(context).apply {
            orientation = LinearLayout.HORIZONTAL
            clipChildren = false; clipToPadding = false
            gravity = Gravity.CENTER_VERTICAL
        }
        private fun label(value: String) = text(value,13f,TEXT,700).apply {
            translationY = -context.resources.displayMetrics.density
            if(Build.VERSION.SDK_INT>=28) isAccessibilityHeading=true
        }
        private fun LinearLayout.addBlock(view: View, height: Int = WRAP, gap: Int = 0) {
            addView(view, LinearLayout.LayoutParams(MATCH,if(height < 0) height else dp(height)).apply { topMargin = dp(gap) })
        }
        private fun LinearLayout.addText(value: String, topGap: Int) = addBlock(label(value), WRAP, topGap)
        private fun LinearLayout.addWeighted(view: View, height: Int, gap: Int) {
            addView(view, LinearLayout.LayoutParams(0,dp(height),1f).apply { marginStart = dp(gap) })
        }
        private fun pressAnimator(view: View, selectedScale: Float=1f): StateListAnimator {
            fun scaling(target:Float,duration:Long)=AnimatorSet().apply {
                playTogether(ObjectAnimator.ofFloat(view,View.SCALE_X,target),ObjectAnimator.ofFloat(view,View.SCALE_Y,target))
                setDuration(duration)
            }
            return StateListAnimator().apply {
                addState(intArrayOf(android.R.attr.state_selected,android.R.attr.state_pressed),scaling(selectedScale*.97f,130L))
                addState(intArrayOf(android.R.attr.state_pressed),scaling(.97f,130L))
                addState(intArrayOf(android.R.attr.state_selected),scaling(selectedScale,200L))
                addState(intArrayOf(),scaling(1f,180L))
            }
        }
        private fun View.action(description: String, selectedScale: Float=1f, block: () -> Unit) {
            isClickable = true
            isFocusable = true
            contentDescription = description
            stateListAnimator=pressAnimator(this,selectedScale)
            accessibilityDelegate=object: View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host:View,info:AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host,info)
                    info.className="android.widget.Button"
                }
            }
            setOnClickListener { if (!closing) block() }
        }
        @Suppress("DEPRECATION")
        private fun View.radio(description: String) {
            contentDescription = description
            accessibilityDelegate = object : View.AccessibilityDelegate() {
                override fun onInitializeAccessibilityNodeInfo(host: View, info: AccessibilityNodeInfo) {
                    super.onInitializeAccessibilityNodeInfo(host, info)
                    info.className = "android.widget.RadioButton"
                    info.isCheckable = true
                    info.isChecked = host.isSelected
                }
            }
        }

        private fun installKeyboardNavigation(choices:List<View>) {
            choices.forEachIndexed { index, choice ->
                choice.setOnKeyListener { _, keyCode, event ->
                    if(event.action!=KeyEvent.ACTION_DOWN) return@setOnKeyListener false
                    val next=when(keyCode) {
                        KeyEvent.KEYCODE_DPAD_LEFT -> (index+choices.size-1)%choices.size
                        KeyEvent.KEYCODE_DPAD_RIGHT -> (index+1)%choices.size
                        KeyEvent.KEYCODE_MOVE_HOME -> 0
                        KeyEvent.KEYCODE_MOVE_END -> choices.lastIndex
                        else -> return@setOnKeyListener false
                    }
                    choices[next].requestFocus()
                    choices[next].performClick()
                    true
                }
            }
        }

        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            requestWindowFeature(Window.FEATURE_NO_TITLE)
            setCancelable(true)
            setCanceledOnTouchOutside(false)
            val root = FrameLayout(context).apply {
                clipChildren = false
                clipToPadding = false
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            scrim = View(context).apply {
                setBackgroundColor(Color.BLACK)
                alpha=0f
                importantForAccessibility=View.IMPORTANT_FOR_ACCESSIBILITY_NO
                setOnClickListener { closeAnimated() }
            }
            root.addView(scrim,FrameLayout.LayoutParams(MATCH,MATCH))
            sheet = LimitedScroll(context).apply {
                background = sheetBackground()
                isFillViewport = false
                isVerticalScrollBarEnabled = false
                overScrollMode = View.OVER_SCROLL_NEVER
                clipToPadding = false
                // Prevent clicks on blank panel area from canceling the editor.
                isClickable = true
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
            }
            val content = column().apply {
                setPadding(dp(22),dp(10),dp(22),dp(25))
                if(Build.VERSION.SDK_INT>=28) accessibilityPaneTitle=strings.s(R.string.profile_your_identity)
            }
            root.addView(sheet,FrameLayout.LayoutParams(MATCH,WRAP,Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))
            sheet.addView(content,FrameLayout.LayoutParams(MATCH,WRAP))
            window?.apply {
                setBackgroundDrawableResource(android.R.color.transparent)
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                addFlags(WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED)
                setWindowAnimations(0)
            }
            setContentView(root)

            val dragHandle = FrameLayout(context).apply {
                val bar = View(context).apply { background = bg(GRAB,4) }
                addView(bar,FrameLayout.LayoutParams(dp(35),dp(4),Gravity.TOP or Gravity.CENTER_HORIZONTAL).apply {
                    topMargin = dp(7)
                })
                isClickable = true
                contentDescription = strings.s(R.string.profile_swipe_close)
                importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
                attachDrag(this)
            }
            content.addView(dragHandle,LinearLayout.LayoutParams(dp(48),dp(19)).apply { gravity = Gravity.CENTER_HORIZONTAL })

            val header = row()
            val titles = column().apply {
                gravity = Gravity.CENTER_VERTICAL
                addBlock(text(strings.s(R.string.profile_your_identity),21f,TEXT,700).apply { letterSpacing = -.5f / 21f; translationY = -context.resources.displayMetrics.density })
                addBlock(text(strings.s(R.string.profile_identity_intro),12f,DIM),gap=4)
            }
            header.addView(titles,LinearLayout.LayoutParams(0,WRAP,1f).apply { marginEnd = dp(10) })
            val close = FrameLayout(context).apply {
                background = touchBackground(ICON_BG,14,ICON_BORDER,ICON_COLOR)
                addView(GuarlyProfileVisuals.icon(context,"close",ICON_COLOR,22),FrameLayout.LayoutParams(dp(22),dp(22),Gravity.CENTER))
                action(strings.s(R.string.profile_close)) { closeAnimated() }
            }
            header.addView(close,LinearLayout.LayoutParams(dp(44),dp(44)))
            content.addBlock(header,gap=7)

            val preview = row().apply {
                background = bg(PREVIEW_BG,16,PREVIEW_BORDER)
                setPadding(dp(14),dp(14),dp(14),dp(14))
                gravity = Gravity.CENTER
            }
            val halfDp = context.resources.displayMetrics.density * .5f
            previewAvatar = GuarlyProfileVisuals.avatar(context,draft,64).apply { translationX = -halfDp }
            preview.addView(previewAvatar,LinearLayout.LayoutParams(dp(72),dp(72)).apply {
                marginStart=-dp(4); marginEnd=dp(11); topMargin=-dp(4); bottomMargin=-dp(4)
            })
            val previewText = column().apply {
                gravity = Gravity.CENTER_VERTICAL
                translationX = -halfDp
                val title = text(displayName,17f,TEXT,700).apply { maxLines=1; ellipsize=TextUtils.TruncateAt.END; translationY = -halfDp }
                val subtitle = text(draft.medal?.let(strings::medalTitle) ?: strings.s(R.string.profile_identity_brand),11f,DIM).apply { maxLines=1; ellipsize=TextUtils.TruncateAt.END; translationY = halfDp }
                addView(title,LinearLayout.LayoutParams(WRAP,WRAP))
                addView(subtitle,LinearLayout.LayoutParams(WRAP,WRAP).apply { topMargin=dp(4) })
            }
            preview.addView(previewText,LinearLayout.LayoutParams(WRAP,WRAP))
            content.addBlock(preview,height=rowHeight(94),gap=17)

            content.addText(strings.s(R.string.profile_identity_color),19)
            val colors = row().apply { gravity=Gravity.CENTER_VERTICAL or Gravity.START }
            IdentityColor.values().forEachIndexed { i, color ->
                val item = FrameLayout(context).apply {
                    clipChildren=false; clipToPadding=false
                    action(strings.colorLabel(color),1.05f) { change(draft.copy(color=color)) }
                    radio(strings.colorLabel(color))
                }
                val fill = FrameLayout(context).apply {
                    background=bg(color.argb,9)
                }
                val tick = GuarlyProfileVisuals.icon(context,"check",Color.rgb(12,24,32),16)
                fill.addView(tick,FrameLayout.LayoutParams(dp(16),dp(16),Gravity.CENTER))
                item.addView(fill,FrameLayout.LayoutParams(dp(29),dp(29),Gravity.CENTER))
                colors.addView(item,LinearLayout.LayoutParams(dp(44),dp(44)).apply { marginStart=dp(if(i==0) 0 else 8) })
                colorChoices += ColorChoice(color,item,tick)
            }
            installKeyboardNavigation(colorChoices.map { it.view })
            val colorScroll = android.widget.HorizontalScrollView(context).apply {
                isHorizontalScrollBarEnabled=false; overScrollMode=View.OVER_SCROLL_NEVER
                clipChildren=false; clipToPadding=false
                addView(colors,FrameLayout.LayoutParams(WRAP,dp(44)))
            }
            content.addBlock(colorScroll,height=44,gap=10)

            content.addText(strings.s(R.string.profile_avatar),17)
            val avatarsRow = row()
            IdentityAvatar.values().forEachIndexed { index, avatar ->
                val item = row().apply {
                    gravity=Gravity.CENTER
                    action(strings.avatarLabel(avatar)) { change(draft.copy(avatar=avatar)) }
                    radio(strings.avatarLabel(avatar))
                }
                val glyph = GuarlyProfileVisuals.icon(context,avatar.glyph,OPTION_TEXT,19)
                item.addView(glyph,LinearLayout.LayoutParams(dp(19),dp(19)).apply { marginEnd=dp(7) })
                val caption = text(strings.avatarLabel(avatar),11f,OPTION_TEXT).apply { maxLines=1; ellipsize=TextUtils.TruncateAt.END; translationY = halfDp }
                item.addView(caption,LinearLayout.LayoutParams(WRAP,WRAP))
                avatarsRow.addWeighted(item,rowHeight(44),if(index==0) 0 else 9)
                avatarChoices += AvatarChoice(avatar,item,glyph,caption)
            }
            installKeyboardNavigation(avatarChoices.map { it.view })
            content.addBlock(avatarsRow,height=rowHeight(44),gap=10)

            content.addText(strings.s(R.string.profile_frame),17)
            val framesRow = row()
            IdentityFrame.values().forEachIndexed { index, frame ->
                val item = column().apply {
                    gravity=Gravity.CENTER
                    action(strings.frameLabel(frame)) { change(draft.copy(frame=frame)) }
                    radio(strings.frameLabel(frame))
                }
                val shapeBox=FrameLayout(context)
                item.addView(shapeBox,LinearLayout.LayoutParams(dp(25),dp(25)))
                val caption=text(strings.frameLabel(frame),11f,OPTION_TEXT).apply { maxLines=1; ellipsize=TextUtils.TruncateAt.END }
                item.addView(caption,LinearLayout.LayoutParams(WRAP,WRAP).apply { topMargin=dp(8) })
                framesRow.addWeighted(item,rowHeight(72),if(index==0) 0 else 9)
                frameChoices += FrameChoice(frame,item,shapeBox,caption)
            }
            installKeyboardNavigation(frameChoices.map { it.view })
            content.addBlock(framesRow,height=rowHeight(72),gap=10)

            save=text(strings.s(R.string.profile_save_identity),14f,SAVE_TEXT,700).apply {
                gravity=Gravity.CENTER
                setPadding(0,0,0,dp(1))
                action(strings.s(R.string.profile_save_identity)) { submitDraft() }
            }
            content.addBlock(save,height=rowHeight(46),gap=21)
            updateSelections(animate=false)

            setOnDismissListener {
                sheet.animate().cancel()
                scrim.animate().cancel()
                try { if(!committed) cancelChanged() } finally { closed(this) }
            }
            setOnKeyListener { _, keyCode, event ->
                if(keyCode==KeyEvent.KEYCODE_BACK && event.action==KeyEvent.ACTION_UP) {
                    closeAnimated(); true
                } else false
            }
        }

        override fun onStart() {
            super.onStart()
            window?.setLayout(MATCH,MATCH)
            sheet.alpha=1f
            sheet.translationY=0f
            scrim.alpha=0f
            fun enter() {
                if(!isShowing || closing) return
                sheet.translationY=min(dp(24),sheet.height).toFloat()
                scrim.animate().alpha(.60f).setDuration(270L).start()
                sheet.animate().translationY(0f).setDuration(320L).setInterpolator(easing).start()
            }
            if(sheet.isLaidOut && sheet.height>=dp(48) && sheet.width>0) sheet.post { enter() }
            else sheet.addOnLayoutChangeListener(object: View.OnLayoutChangeListener {
                override fun onLayoutChange(v:View,left:Int,top:Int,right:Int,bottom:Int,oldLeft:Int,oldTop:Int,oldRight:Int,oldBottom:Int) {
                    if(bottom-top<dp(48) || right<=left) return
                    v.removeOnLayoutChangeListener(this)
                    sheet.post { enter() }
                }
            })
        }

        @Suppress("DEPRECATION","OVERRIDE_DEPRECATION")
        override fun onBackPressed() { closeAnimated() }

        private fun closeAnimated() {
            if(closing || !isShowing) return
            closing=true
            sheet.animate().cancel()
            scrim.animate().alpha(0f).setDuration(260L).start()
            sheet.animate().translationY(sheet.height.toFloat()).setDuration(260L).setInterpolator(easing)
                .withEndAction { if(isShowing) dismiss() }.start()
        }

        private fun attachDrag(handle: View) {
            var start=0f
            var startOffset=0f
            var moved=0f
            var pointer=MotionEvent.INVALID_POINTER_ID
            handle.setOnTouchListener { _, event ->
                if(closing) return@setOnTouchListener true
                when(event.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        sheet.animate().cancel()
                        start=event.rawY
                        startOffset=sheet.translationY
                        moved=0f
                        pointer=event.getPointerId(0)
                        sheet.parent?.requestDisallowInterceptTouchEvent(true)
                        true
                    }
                    MotionEvent.ACTION_MOVE -> {
                        if(pointer==MotionEvent.INVALID_POINTER_ID) return@setOnTouchListener true
                        // Preserve the partially-entered position if the user grabs mid-transition.
                        moved=max(0f,event.rawY-start)
                        sheet.translationY=max(0f,startOffset+event.rawY-start)
                        true
                    }
                    MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> {
                        pointer=MotionEvent.INVALID_POINTER_ID
                        moved=0f
                        sheet.animate().translationY(0f).setDuration(240L).setInterpolator(easing).start()
                        true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        sheet.parent?.requestDisallowInterceptTouchEvent(false)
                        val shouldClose=pointer!=MotionEvent.INVALID_POINTER_ID &&
                            event.actionMasked==MotionEvent.ACTION_UP && moved>dp(80)
                        pointer=MotionEvent.INVALID_POINTER_ID
                        if(shouldClose) closeAnimated()
                        else sheet.animate().translationY(0f).setDuration(240L).setInterpolator(easing).start()
                        true
                    }
                    else -> true
                }
            }
        }

        /** The disk commit runs off the UI thread. Closing the editor after Save never
         *  cancels the authorized write; the caller reconciles its canonical state. */
        private fun submitDraft() {
            if (closing || saving || !isShowing) return
            val attempt = ++saveAttempt
            saving = true
            setSavePending(true)
            val submitted = draft
            try {
                saveChanged(submitted) { success ->
                    if (Looper.myLooper() == Looper.getMainLooper()) finishSave(attempt, success)
                    else Handler(Looper.getMainLooper()).post { finishSave(attempt, success) }
                }
            } catch (error: RuntimeException) {
                // An exception while dispatching the local save is a failed submission, not a
                // persisted identity. Do not include account or credential details in the log.
                Log.e("GuarlyIdentity", "Identity save dispatch failed: ${error.javaClass.simpleName}")
                finishSave(attempt, false)
            }
        }

        private fun finishSave(attempt: Long, success: Boolean) {
            if (!saving || saveAttempt != attempt) return
            saving = false
            if (success) {
                committed = true
                if (isShowing && !closing) closeAnimated()
            } else if (isShowing && !closing) {
                setSavePending(false)
                Toast.makeText(context, strings.s(R.string.profile_identity_error), Toast.LENGTH_SHORT).show()
            }
        }

        private fun setSavePending(pending: Boolean) {
            save.isEnabled = !pending
            save.text = if (pending) strings.s(R.string.profile_saving_identity) else strings.s(R.string.profile_save_identity)
            save.contentDescription = save.text
            save.alpha = if (pending) .78f else 1f
            colorChoices.forEach { it.view.isEnabled = !pending }
            avatarChoices.forEach { it.view.isEnabled = !pending }
            frameChoices.forEach { it.view.isEnabled = !pending }
        }

        private fun change(value: GuarlyIdentityStyle) {
            if(closing || saving || value==draft) return
            draft=value
            updateSelections(animate=true)
            previewChanged(draft)
        }

        private fun updateSelections(animate: Boolean) {
            val previous = renderedStyle
            val accentChanged = previous?.color != draft.color
            previewAvatar.update(draft)
            val accent = draft.accent
            val visible = visibleAccent(accent)

            // Keep the live native views; update only changed state or accent.
            if (accentChanged) colorChoices.forEach { (color, view, tick) ->
                val selected = draft.color == color
                view.isSelected = selected
                view.background = touchBackground(Color.TRANSPARENT, 13,
                    if (selected) visible else Color.TRANSPARENT, visible)
                tick.visibility = if (selected) View.VISIBLE else View.INVISIBLE
                if (!animate) view.jumpDrawablesToCurrentState()
            }
            avatarChoices.forEach { (avatar, view, icon, caption) ->
                val chosen = draft.avatar == avatar
                if (!accentChanged && (previous?.avatar == avatar) == chosen) return@forEach
                val color = if (chosen) visible else OPTION_TEXT
                view.isSelected = chosen
                view.background = touchBackground(if (chosen) selectedFill(accent) else Color.TRANSPARENT, 12,
                    if (chosen) visible else OPTION_BORDER, visible)
                icon.setImageDrawable(GuarlyProfileVisuals.iconDrawable(avatar.glyph, color))
                caption.setTextColor(color)
                if (!animate) view.jumpDrawablesToCurrentState()
            }
            frameChoices.forEach { (frame, view, shape, caption) ->
                val chosen = draft.frame == frame
                if (!accentChanged && (previous?.frame == frame) == chosen) return@forEach
                val color = if (chosen) visible else OPTION_TEXT
                view.isSelected = chosen
                view.background = touchBackground(if (chosen) selectedFill(accent) else Color.TRANSPARENT, 12,
                    if (chosen) visible else OPTION_BORDER, visible)
                shape.removeAllViews()
                shape.addView(GuarlyProfileVisuals.frameSymbol(context, frame.glyph, color),
                    FrameLayout.LayoutParams(dp(25), dp(25)))
                caption.setTextColor(color)
                if (!animate) view.jumpDrawablesToCurrentState()
            }
            if (accentChanged) save.background = touchBackground(accent, 11, Color.TRANSPARENT, SAVE_TEXT)
            renderedStyle = draft
        }

        private data class ColorChoice(val color: IdentityColor,val view: FrameLayout,val tick: ImageView)
        private data class AvatarChoice(val avatar: IdentityAvatar,val view: LinearLayout,val icon: ImageView,val caption: TextView)
        private data class FrameChoice(val frame: IdentityFrame,val view: LinearLayout,val shape: FrameLayout,val caption: TextView)
    }

    /** Keeps the real editor scrollable on short displays, landscape and split-screen. */
    private class LimitedScroll(context: Context): ScrollView(context) {
        override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
            val density=resources.displayMetrics.density
            val availableWidth=MeasureSpec.getSize(widthMeasureSpec).takeIf { it>0 } ?: resources.displayMetrics.widthPixels
            val width=min((480*density).roundToInt(),availableWidth)
            val height=MeasureSpec.getSize(heightMeasureSpec)
            val capped=if(MeasureSpec.getMode(heightMeasureSpec)==MeasureSpec.UNSPECIFIED) heightMeasureSpec
            else MeasureSpec.makeMeasureSpec((height*.92f).roundToInt(),MeasureSpec.AT_MOST)
            super.onMeasure(MeasureSpec.makeMeasureSpec(width,MeasureSpec.EXACTLY),capped)
        }
    }
}
