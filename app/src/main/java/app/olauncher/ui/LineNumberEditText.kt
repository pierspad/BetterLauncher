package app.olauncher.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatEditText

class LineNumberEditText @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : AppCompatEditText(context, attrs) {

    private val rect = Rect()
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)

    private var lineIndexReady = false
    private val physicalLineStarts = ArrayList<Int>()
    private val lineNumbers = ArrayList<String>()

    init {
        lineIndexReady = true
        indexLines(text)
        // Enable text wrapping and disable horizontal scrolling natively
        setHorizontallyScrolling(false)
        
        // Add left padding to make space for the line numbers gutter
        val density = context.resources.displayMetrics.density
        val paddingLeft = (36 * density).toInt()
        setPadding(paddingLeft, paddingTop, paddingRight, paddingBottom)
    }

    override fun onTextChanged(text: CharSequence?, start: Int, lengthBefore: Int, lengthAfter: Int) {
        super.onTextChanged(text, start, lengthBefore, lengthAfter)
        // TextView can call this from its constructor, before our fields exist.
        if (lineIndexReady) indexLines(text)
    }

    private fun indexLines(text: CharSequence?) {
        physicalLineStarts.clear()
        lineNumbers.clear()
        physicalLineStarts.add(0)
        lineNumbers.add("1")
        text?.forEachIndexed { index, char ->
            if (char == '\n') {
                physicalLineStarts.add(index + 1)
                lineNumbers.add(physicalLineStarts.size.toString())
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        val layout = layout ?: return
        val r = rect
        val p = paint
        
        val density = context.resources.displayMetrics.density
        val separatorX = 28 * density
        
        // Draw vertical separator line between gutter and text editor area
        p.color = currentTextColor
        p.alpha = 40 // Subtle opacity
        p.strokeWidth = 1f * density
        canvas.drawLine(separatorX, scrollY.toFloat(), separatorX, (scrollY + height).toFloat(), p)
        
        // Set styling for drawing line numbers
        p.textSize = textSize * 0.85f
        p.color = currentTextColor
        p.alpha = 110 // Subtle line number coloring
        
        // Index only when text changes; draw only line numbers inside the viewport.
        // Scrolling a large backup must not copy and scan its entire JSON each frame.
        val firstVisualLine = layout.getLineForVertical((scrollY - totalPaddingTop).coerceAtLeast(0))
        val lastVisualLine = layout.getLineForVertical((scrollY + height - totalPaddingTop).coerceAtLeast(0))
        val firstOffset = layout.getLineStart(firstVisualLine)
        val lastOffset = layout.getLineEnd(lastVisualLine)
        val found = physicalLineStarts.binarySearch(firstOffset)
        val firstPhysicalLine = if (found >= 0) found else -found - 1
        for (i in firstPhysicalLine until physicalLineStarts.size) {
            val startOffset = physicalLineStarts[i]
            if (startOffset > lastOffset) break
            val layoutLine = layout.getLineForOffset(startOffset)

            val baseline = getLineBounds(layoutLine, r)
            val lineNum = lineNumbers[i]
            val textWidth = p.measureText(lineNum)
            // Align numbers to the right, just left of the separator
            val drawX = separatorX - 6 * density - textWidth
            canvas.drawText(lineNum, drawX, baseline.toFloat(), p)
        }
        
        super.onDraw(canvas)
    }
}
