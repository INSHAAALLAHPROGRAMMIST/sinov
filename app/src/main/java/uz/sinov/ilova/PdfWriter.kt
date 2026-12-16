package uz.sinov.ilova

import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.StaticLayout
import android.text.TextPaint
import uz.sinov.ilova.data.Line
import uz.sinov.ilova.data.Printout
import java.io.OutputStream

/** Test varaqasini A4 PDF qiladi. Android'ning öz vositasi işlatiladi, qöşimça kutubxona yöq. */
object PdfWriter {
    private const val WIDTH = 595
    private const val HEIGHT = 842
    private const val MARGIN = 48

    fun write(printout: Printout, out: OutputStream) {
        val pdf = PdfDocument()
        try {
            var number = 0
            for (part in listOf(printout.questions, printout.key)) {
                var page = pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, ++number).create())
                var y = MARGIN.toFloat()
                for (line in part) {
                    val layout = layout(line)
                    var top = y + if (line.gap) 10 else 0
                    // Sahifaga siğmagan abzas keyingi sahifadan boşlanadi
                    var first = 0
                    while (first < layout.lineCount) {
                        var end = first
                        while (end < layout.lineCount &&
                            top + layout.getLineBottom(end) - layout.getLineTop(first) <= HEIGHT - MARGIN
                        ) {
                            end++
                        }
                        val wholeFits = end == layout.lineCount
                        if (end == first || (!wholeFits && first == 0 && top > MARGIN)) {
                            pdf.finishPage(page)
                            page = pdf.startPage(PdfDocument.PageInfo.Builder(WIDTH, HEIGHT, ++number).create())
                            top = MARGIN.toFloat()
                            continue
                        }
                        val from = layout.getLineTop(first)
                        val to = layout.getLineBottom(end - 1)
                        page.canvas.save()
                        page.canvas.translate(MARGIN.toFloat(), top - from)
                        page.canvas.clipRect(0, from, WIDTH - 2 * MARGIN, to)
                        layout.draw(page.canvas)
                        page.canvas.restore()
                        top += to - from
                        first = end
                    }
                    y = top + 3
                }
                pdf.finishPage(page)
            }
            pdf.writeTo(out)
        } finally {
            pdf.close()
        }
    }

    private fun layout(line: Line): StaticLayout {
        val paint = TextPaint().apply {
            isAntiAlias = true
            textSize = if (line.heading) 15f else 11.5f
            typeface = if (line.heading) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
        return StaticLayout.Builder.obtain(line.text, 0, line.text.length, paint, WIDTH - 2 * MARGIN).build()
    }
}
