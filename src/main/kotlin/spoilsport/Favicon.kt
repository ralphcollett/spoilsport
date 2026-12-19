package spoilsport

import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/** The site's icon: a warning sign in the Shield's pale yellow with its darker yellow edge, inlined so every page (at any depth) can use it without another file. */
object Favicon {
    private const val SVG = """<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 64 64">""" +
        """<path d="M32 6 L59 56 H5 Z" fill="#fff6d6" stroke="#e0b000" stroke-width="7" stroke-linejoin="round"/>""" +
        """<rect x="28.5" y="23" width="7" height="18" rx="3" fill="#1d1d1d"/>""" +
        """<circle cx="32" cy="47.5" r="4" fill="#1d1d1d"/></svg>"""

    val link: String = """<link rel="icon" type="image/svg+xml" href="data:image/svg+xml,""" +
        URLEncoder.encode(SVG, StandardCharsets.UTF_8).replace("+", "%20") + """">"""
}
