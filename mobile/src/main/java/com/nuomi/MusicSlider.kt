package com.nuomi

import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.util.AttributeSet
import android.view.LayoutInflater
import android.view.View
import android.widget.FrameLayout
import android.widget.SeekBar
import com.google.android.material.slider.Slider

class MusicSlider @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : FrameLayout(context, attrs, defStyleAttr) {

    interface Listener {
        fun onProgressChanged(slider: MusicSlider, progress: Int, fromUser: Boolean)
        fun onStartTrackingTouch(slider: MusicSlider)
        fun onStopTrackingTouch(slider: MusicSlider)
    }

    private var internalView: View? = null
    var isTrackingTouch: Boolean = false
        private set

    var listener: Listener? = null
    private var useSquiggly: Boolean = false

    init {
        val a = context.obtainStyledAttributes(attrs, R.styleable.MusicSlider, 0, 0)
        useSquiggly = a.getBoolean(R.styleable.MusicSlider_squigglyStyle, false)
        inflateSliderView(useSquiggly, ProgressViewState.from(a))
        a.recycle()
    }

    val progressView: View?
        get() = internalView

    private val seekBar: SeekBar?
        get() = internalView as? SeekBar

    private val slider: Slider?
        get() = internalView as? Slider

    var currentColor: Int
        get() {
            seekBar?.progressTintList?.let { return it.defaultColor }
            slider?.trackActiveTintList?.let { return it.defaultColor }
            return Color.TRANSPARENT
        }
        set(value) {
            seekBar?.progressTintList = ColorStateList.valueOf(value)
            slider?.trackActiveTintList = ColorStateList.valueOf(value)
            slider?.thumbTintList = ColorStateList.valueOf(value)
        }

    var animateSquigglyProgress: Boolean
        get() = (seekBar?.progressDrawable as? SquigglyProgress)?.animate ?: false
        set(value) {
            (seekBar?.progressDrawable as? SquigglyProgress)?.animate = value
        }

    var valueFrom: Int
        get() {
            seekBar?.let { return it.min }
            slider?.let { return it.valueFrom.toInt() }
            return 0
        }
        set(value) {
            seekBar?.min = value
            slider?.valueFrom = value.toFloat()
        }

    var valueTo: Int
        get() {
            seekBar?.let { return it.max }
            slider?.let { return it.valueTo.toInt() }
            return 0
        }
        set(value) {
            seekBar?.max = value
            slider?.valueTo = value.coerceAtLeast(1).toFloat()
        }

    var value: Int
        get() {
            seekBar?.let { return it.progress }
            slider?.let { return it.value.toInt() }
            return 0
        }
        set(value) {
            seekBar?.progress = value
            slider?.let {
                val safeVal = value.toFloat().coerceIn(it.valueFrom, it.valueTo)
                it.value = safeVal
            }
        }

    override fun onDetachedFromWindow() {
        super.onDetachedFromWindow()
        detachInternalView()
    }

    fun setUseSquiggly(useSquiggly: Boolean) {
        if (useSquiggly != this.useSquiggly) {
            inflateSliderView(useSquiggly, detachInternalView())
        }
        this.useSquiggly = useSquiggly
    }

    private fun detachInternalView(): ProgressViewState {
        val state = ProgressViewState.from(this)
        removeAllViews()
        slider?.clearOnChangeListeners()
        slider?.clearOnSliderTouchListeners()
        seekBar?.setOnSeekBarChangeListener(null)
        internalView = null
        return state
    }

    private fun inflateSliderView(useSquiggly: Boolean, previousState: ProgressViewState?) {
        internalView = if (useSquiggly) {
            LayoutInflater.from(context).inflate(R.layout.music_squiggly_slider, this, false)
        } else {
            LayoutInflater.from(context).inflate(R.layout.music_progress_slider, this, false)
        }
        if (previousState != null) {
            this.valueFrom = previousState.min
            this.valueTo = previousState.max
            this.value = previousState.progress
            if (previousState.currentColor != Color.TRANSPARENT) {
                this.currentColor = previousState.currentColor
            }
        }
        addView(internalView)
        setupInternalListener()
    }

    private fun setupInternalListener() {
        seekBar?.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(sb: SeekBar?, progress: Int, fromUser: Boolean) {
                listener?.onProgressChanged(this@MusicSlider, progress, fromUser)
            }

            override fun onStartTrackingTouch(sb: SeekBar?) {
                isTrackingTouch = true
                listener?.onStartTrackingTouch(this@MusicSlider)
            }

            override fun onStopTrackingTouch(sb: SeekBar?) {
                isTrackingTouch = false
                listener?.onStopTrackingTouch(this@MusicSlider)
            }
        })

        slider?.addOnChangeListener { _, value, fromUser ->
            listener?.onProgressChanged(this@MusicSlider, value.toInt(), fromUser)
        }

        slider?.addOnSliderTouchListener(object : Slider.OnSliderTouchListener {
            override fun onStartTrackingTouch(s: Slider) {
                isTrackingTouch = true
                listener?.onStartTrackingTouch(this@MusicSlider)
            }

            override fun onStopTrackingTouch(s: Slider) {
                isTrackingTouch = false
                listener?.onStopTrackingTouch(this@MusicSlider)
            }
        })
    }

    private data class ProgressViewState(
        val max: Int,
        val min: Int,
        val progress: Int,
        val currentColor: Int = Color.TRANSPARENT
    ) {
        companion object {
            fun from(slider: MusicSlider): ProgressViewState {
                return ProgressViewState(
                    slider.valueTo,
                    slider.valueFrom,
                    slider.value,
                    slider.currentColor
                )
            }

            fun from(a: android.content.res.TypedArray): ProgressViewState {
                return ProgressViewState(
                    a.getInt(R.styleable.MusicSlider_android_max, 100),
                    a.getInt(R.styleable.MusicSlider_android_min, 0),
                    a.getInt(R.styleable.MusicSlider_android_progress, 0)
                )
            }
        }
    }
}
