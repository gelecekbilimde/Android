package org.gelecekbilimde.ui.activitys.settings

import android.os.Bundle
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.Chip
import com.google.android.material.chip.ChipGroup
import org.gelecekbilimde.R
import org.gelecekbilimde.data.rss.ArxivFields
import org.gelecekbilimde.notification.NewPapersWorker

/**
 * Ayarlar > arXiv alanları: ana başlıklara göre katlanır gruplar, her alanın yanında arXiv kodu
 * ("Gök adaları · astro-ph.GA"), ad/kod/grup araması ve başlıkta "N seçili".
 * Seçim Akış'taki arXiv içeriğini ve "Günün yayınları" bildirimlerini belirler.
 */
class ArxivFieldsActivity : AppCompatActivity() {

    private lateinit var list: LinearLayout
    private lateinit var search: EditText
    private var selected = mutableSetOf<String>()
    private val expanded = mutableSetOf<String>()
    private var changed = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        selected = ArxivFields.selected(this).toMutableSet()
        list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), 0, dp(20), dp(32))
        }
        search = EditText(this).apply {
            id = R.id.arxiv_search
            hint = "Konu ya da kod ara (ör. kuantum, astro-ph)"
            setSingleLine()
            setCompoundDrawablesRelativeWithIntrinsicBounds(R.drawable.baseline_search_white_24dp, 0, 0, 0)
            compoundDrawablePadding = dp(8)
            compoundDrawableTintList = android.content.res.ColorStateList.valueOf(color(com.google.android.material.R.attr.colorOnSurface))
            addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
                override fun afterTextChanged(s: Editable?) = render()
            })
        }
        val back = MaterialButton(this, null, androidx.appcompat.R.attr.borderlessButtonStyle).apply {
            text = getString(R.string.settings_back)
            textSize = 16f
            setOnClickListener { finish() }
        }
        setContentView(LinearLayout(this).apply {
            id = R.id.arxiv_fields_screen
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(back, LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(4); topMargin = dp(4)
            })
            addView(TextView(context).apply {
                text = "arXiv alanları"
                textSize = 24f
                setTextColor(color(com.google.android.material.R.attr.colorOnSurface))
                setPadding(dp(20), dp(4), dp(20), dp(4))
            })
            addView(TextView(context).apply {
                text = "Akış'taki arXiv yayınları ve \"Günün yayınları\" bildirimleri bu alanlardan gelir. " +
                    "Hiçbiri seçili değilse uzay, kuantum, biyoloji, yapay zekâ ve matematik gösterilir; " +
                    "tepkilerin zamanla sıralamayı belirler."
                textSize = 14f
                alpha = 0.8f
                setTextColor(color(com.google.android.material.R.attr.colorOnSurface))
                setPadding(dp(20), 0, dp(20), dp(8))
            })
            addView(search, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply {
                marginStart = dp(16); marginEnd = dp(16)
            })
            addView(ScrollView(context).apply { addView(list) }, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        })
        render()
    }

    override fun onPause() {
        super.onPause()
        if (changed) {
            ArxivFields.setSelected(this, selected)
            NewPapersWorker.sync(this)
            changed = false
        }
    }

    private fun render() {
        list.removeAllViews()
        val query = search.text?.toString().orEmpty()
        val groups = ArxivFields.search(query)
        if (groups.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "\"$query\" ile eşleşen alan yok."
                setPadding(0, dp(24), 0, 0)
                setTextColor(color(com.google.android.material.R.attr.colorOnSurface))
            })
            return
        }
        val searching = query.isNotBlank()
        for (group in groups) {
            val fullGroup = ArxivFields.groups().first { it.name == group.name }
            val open = searching || group.name in expanded
            val count = TextView(this).apply {
                text = fullGroup.summary(selected)
                textSize = 14f
                val any = fullGroup.fields.any { it.code in selected }
                setTextColor(if (any) color(androidx.appcompat.R.attr.colorPrimary) else color(com.google.android.material.R.attr.colorOnSurface))
                alpha = if (any) 1f else 0.7f
            }
            list.addView(LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = android.view.Gravity.CENTER_VERTICAL
                minimumHeight = dp(56)
                isClickable = true
                isFocusable = true
                foreground = ContextCompat.getDrawable(context, selectableBackground())
                setOnClickListener {
                    if (!expanded.add(group.name)) expanded.remove(group.name)
                    render()
                }
                addView(TextView(context).apply {
                    text = group.name
                    textSize = 17f
                    setTypeface(typeface, android.graphics.Typeface.BOLD)
                    setTextColor(color(com.google.android.material.R.attr.colorOnSurface))
                }, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
                addView(count)
                addView(ImageView(context).apply {
                    setImageResource(if (open) R.drawable.ic_expand_less_24 else R.drawable.ic_expand_more_24)
                    imageTintList = android.content.res.ColorStateList.valueOf(color(com.google.android.material.R.attr.colorOnSurface))
                    setPadding(dp(8), 0, 0, 0)
                })
            })
            if (open) {
                val chips = ChipGroup(this).apply { setPadding(0, 0, 0, dp(12)) }
                for (field in group.fields) {
                    chips.addView(Chip(this).apply {
                        text = field.display
                        isCheckable = true
                        isChecked = field.code in selected
                        setOnCheckedChangeListener { _, checked ->
                            if (checked) selected.add(field.code) else selected.remove(field.code)
                            changed = true
                            count.text = fullGroup.summary(selected)
                            val any = fullGroup.fields.any { it.code in selected }
                            count.setTextColor(if (any) color(androidx.appcompat.R.attr.colorPrimary) else color(com.google.android.material.R.attr.colorOnSurface))
                            count.alpha = if (any) 1f else 0.7f
                        }
                    })
                }
                list.addView(chips)
            }
            list.addView(View(this).apply {
                setBackgroundColor(color(com.google.android.material.R.attr.colorOutlineVariant))
                layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, dp(1).coerceAtLeast(1))
            })
        }
    }

    private fun selectableBackground(): Int {
        val value = android.util.TypedValue()
        theme.resolveAttribute(android.R.attr.selectableItemBackground, value, true)
        return value.resourceId
    }

    private fun color(attr: Int): Int {
        val value = android.util.TypedValue()
        theme.resolveAttribute(attr, value, true)
        return if (value.resourceId != 0) ContextCompat.getColor(this, value.resourceId) else value.data
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
