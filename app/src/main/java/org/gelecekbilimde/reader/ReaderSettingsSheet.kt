package org.gelecekbilimde.reader

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import com.google.android.material.chip.Chip
import org.gelecekbilimde.R
import org.gelecekbilimde.databinding.SheetReaderSettingsBinding

/** "Aa" — e-kitap okuyucularındaki gibi okuma ayarları; değişiklikler makaleye anında uygulanır. */
class ReaderSettingsSheet : BottomSheetDialogFragment() {

    /** Makale ekranı ayarlar değişince haberdar olur. */
    fun interface Listener {
        fun onReaderSettingsChanged(settings: ReaderPreferences.Settings)
    }

    private var _binding: SheetReaderSettingsBinding? = null
    private val binding get() = _binding!!
    private lateinit var settings: ReaderPreferences.Settings
    private var binding_in_progress = false

    private val fontButtons by lazy {
        mapOf(
            R.id.font_sans to ReaderPreferences.Font.SANS,
            R.id.font_serif to ReaderPreferences.Font.SERIF,
            R.id.font_brand to ReaderPreferences.Font.POPPINS,
            R.id.font_mono to ReaderPreferences.Font.MONO,
        )
    }
    private val lineButtons = listOf(R.id.line_1, R.id.line_2, R.id.line_3, R.id.line_4)
    private val marginButtons = listOf(R.id.margin_1, R.id.margin_2, R.id.margin_3)

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View {
        _binding = SheetReaderSettingsBinding.inflate(inflater, container, false)
        return binding.root
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        settings = ReaderPreferences.load(requireContext())

        ReaderPreferences.Theme.entries.forEach { theme ->
            binding.themeGroup.addView(Chip(requireContext(), null, com.google.android.material.R.attr.chipStyle).apply {
                id = View.generateViewId()
                tag = theme
                text = getString(theme.label)
                isCheckable = true
                isCheckedIconVisible = true
                val c = ReaderPreferences.colors(requireContext(), theme)
                chipBackgroundColor = android.content.res.ColorStateList.valueOf(c.background)
                setTextColor(c.text)
                chipStrokeWidth = resources.displayMetrics.density
            })
        }

        bindViews()

        binding.sizeSlider.addOnChangeListener { _, value, fromUser ->
            if (fromUser) update(settings.copy(textScale = value.toInt()))
        }
        binding.smaller.setOnClickListener { stepSize(-10) }
        binding.larger.setOnClickListener { stepSize(10) }
        binding.fontGroup.addOnButtonCheckedListener { _, id, checked ->
            if (checked && !binding_in_progress) fontButtons[id]?.let { update(settings.copy(font = it)) }
        }
        binding.lineGroup.addOnButtonCheckedListener { _, id, checked ->
            if (checked && !binding_in_progress) update(settings.copy(lineHeight = ReaderPreferences.LINE_HEIGHTS[lineButtons.indexOf(id)]))
        }
        binding.marginGroup.addOnButtonCheckedListener { _, id, checked ->
            if (checked && !binding_in_progress) update(settings.copy(margin = ReaderPreferences.MARGINS[marginButtons.indexOf(id)]))
        }
        binding.justifySwitch.setOnCheckedChangeListener { _, checked ->
            if (!binding_in_progress) update(settings.copy(justify = checked))
        }
        binding.themeGroup.setOnCheckedStateChangeListener { group, ids ->
            if (binding_in_progress) return@setOnCheckedStateChangeListener
            val theme = ids.firstOrNull()?.let { group.findViewById<Chip>(it).tag as ReaderPreferences.Theme }
            if (theme != null) update(settings.copy(theme = theme))
        }
        binding.reset.setOnClickListener {
            update(ReaderPreferences.Settings())
            bindViews()
        }
    }

    private fun stepSize(delta: Int) {
        val next = (settings.textScale + delta).coerceIn(ReaderPreferences.MIN_SCALE, ReaderPreferences.MAX_SCALE)
        update(settings.copy(textScale = next))
        binding.sizeSlider.value = next.toFloat()
    }

    private fun bindViews() {
        binding_in_progress = true
        binding.sizeSlider.value = settings.textScale.toFloat()
        fontButtons.entries.firstOrNull { it.value == settings.font }?.let { binding.fontGroup.check(it.key) }
        val li = ReaderPreferences.LINE_HEIGHTS.indexOfFirst { it >= settings.lineHeight }.coerceAtLeast(0)
        binding.lineGroup.check(lineButtons[li])
        val mi = ReaderPreferences.MARGINS.indexOfFirst { it >= settings.margin }.coerceAtLeast(0)
        binding.marginGroup.check(marginButtons[mi])
        binding.justifySwitch.isChecked = settings.justify
        for (i in 0 until binding.themeGroup.childCount) {
            val chip = binding.themeGroup.getChildAt(i) as Chip
            chip.isChecked = chip.tag == settings.theme
        }
        binding_in_progress = false
    }

    private fun update(new: ReaderPreferences.Settings) {
        settings = new
        ReaderPreferences.save(requireContext(), new)
        (parentFragment as? Listener ?: activity as? Listener)?.onReaderSettingsChanged(new)
    }

    override fun onDestroyView() {
        _binding = null
        super.onDestroyView()
    }

    companion object {
        const val TAG = "reader_settings"
    }
}
