package com.example.cloud.features

import android.util.TypedValue
import android.view.View
import android.widget.TextView
import com.example.guarly.cloud.resources.R
import org.json.JSONObject

/**
 * Visual data carried in the verified executable Home module, not the base APK.
 * Null labels retain the module localized strings. The real layout and widgets
 * are part of the verified cloud generation.
 */
object HomeVisualSpec {
    private data class Visuals(val titleSp: Float, val addLabelSp: Float,
        val titleOverride: String?, val addLabelOverride: String?)

    private val visuals by lazy {
        val input = requireNotNull(HomeVisualSpec::class.java.classLoader
            ?.getResourceAsStream("guarly-cloud/home-visuals.json")) {
            "Cloud Home visual resource missing"
        }
        val json = JSONObject(input.bufferedReader().use { it.readText() })
        require(json.getInt("schema") == 1)
        fun size(key: String) = json.getDouble(key).toFloat().also {
            require(it.isFinite() && it > 0f)
        }
        fun label(key: String) = if (json.isNull(key)) null else json.getString(key)
        Visuals(size("titleSp"), size("addLabelSp"), label("titleOverride"), label("addLabelOverride"))
    }

    fun validate() { visuals }

    fun apply(root: View) {
        val v = visuals
        fun text(id: Int, sp: Float, newText: String?) {
            val target = requireNotNull(root.findViewById<TextView>(id))
            target.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            if (newText != null) target.text = newText
        }
        text(R.id.home_title, v.titleSp, v.titleOverride)
        text(R.id.home_add_label, v.addLabelSp, v.addLabelOverride)
    }
}
