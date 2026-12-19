class MotdStep : Fragment() {
    private val viewModel: CreateServerWizardViewModel by viewModels()

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.motd_step, container, false)
        val motdLine1 = viewModel.motdLine1
        val motdLine2 = viewModel.motdLine2
        val motdColor = viewModel.motdColor

        // Parse the MOTD string to extract color code, line1, line2
        val (colorCode, line1, line2) = parseMotd(motdLine1 + "\n" + motdLine2)

        // Apply color code to the text
        val spannable = SpannableString(line1 + "\n" + line2)
        val color = Color.parseColor(getColorFromCode(colorCode))
        spannable.applyStyle(0, spannable.length, Style.SPAN_MARK_MASK or Style.FOREGROUND, color)

        // Set the text view
        val textView = view.findViewById<TextView>(R.id.motd_text_view)
        textView.text = spannable

        // Update the color picker UI
        updateColorPicker(colorCode)

        return view
    }

    private fun parseMotd(motd: String): Triple<String, String, String> {
        // Find the first § character and extract the color code
        val regex = Regex("§([a-f0-9])(.*)")
        val match = regex.find(motd)
        if (match == null) {
            return Triple("", motd, "")
        }
        val colorCode = match.groupValues[1]
        val rest = match.groupValues[2]
        val lines = rest.split("\n", limit = 2)
        val line1 = lines[0]
        val line2 = if (lines.size > 1) lines[1] else ""
        return Triple(colorCode, line1, line2)
    }

    private fun getColorFromCode(code: String): Int {
        // Map color codes to colors
        return when (code) {
            "a" -> Color.GREEN
            "b" -> Color.BLUE
            "c" -> Color.RED
            "d" -> Color.MAGENTA
            "e" -> Color.YELLOW
            "f" -> Color.WHITE
            "g" -> Color.GRAY
            "h" -> Color.DARK_GRAY
            "i" -> Color.CYAN
            "j" -> Color.LTGRAY
            "k" -> Color.GRAY
            "l" -> Color.BLACK
            "m" -> Color.argb(80, 0, 0, 0) // background color
            "n" -> Color.TRANSPARENT
            "o" -> Color.BLACK
            "p" -> Color.argb(80, 255, 255, 255) // pixel color
            "q" -> Color.argb(80, 255, 0, 0) // quick color
            "r" -> Color.TRANSPARENT
            "s" -> Color.argb(80, 0, 255, 0) // snake color
            "t" -> Color.TRANSPARENT
            "u" -> Color.argb(80, 0, 0, 255) // underline color
            "v" -> Color.argb(80, 255, 0, 0) // vampire color
            "x" -> Color.argb(80, 0, 255, 255) // x-ray color
            "y" -> Color.YELLOW
            "z" -> Color.argb(80, 0, 0, 0) // zoom color
            else -> Color.GRAY
        }
    }

    private fun updateColorPicker(colorCode: String) {
        // Update the color picker UI to show the selected color code
        val colorPicker = view.findViewById<ColorPickerView>(R.id.color_picker)
        colorPicker.setColor(getColorFromCode(colorCode))
        // Also update the text to show the color code
        val colorCodeText = view.findViewById<TextView>(R.id.color_code_text)
        colorCodeText.text = colorCode
    }
}