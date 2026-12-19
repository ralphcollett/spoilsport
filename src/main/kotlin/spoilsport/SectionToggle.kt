package spoilsport

/**
 * The single toggle between the men's and women's Sections, on the list page only. The choice is kept in the
 * viewer's local storage; a first visit shows the men's Section. The list page holds both Sections' lists and shows
 * the chosen one.
 */
object SectionToggle {
    const val STORAGE_KEY = "spoilsport.section"
    val ORDER = listOf(Sections.MEN, Sections.WOMEN)

    /** "men" or "women": used in ids, attributes and local storage. */
    fun slug(section: String): String = if (section == Sections.WOMEN) "women" else "men"

    /** Runs in the head, before anything is drawn, so the remembered Section shows without a flash. */
    val rememberedSectionScript = """
        |<script>
        |(function () {
        |  var section = 'men';
        |  try { section = localStorage.getItem('$STORAGE_KEY') || 'men'; } catch (e) {}
        |  document.documentElement.dataset.section = section === 'women' ? 'women' : 'men';
        |})();
        |</script>
    """.trimMargin()

    val css = """
        |.section-toggle { display: inline-flex; border: 1px solid #333; border-radius: 999px; overflow: hidden; margin: 0.5rem 0; }
        |.section-toggle button { font: inherit; border: 0; padding: 0.35rem 1rem; background: #fff; color: #333; cursor: pointer; }
        |html[data-section="men"] .section-toggle button[data-section="men"],
        |html[data-section="women"] .section-toggle button[data-section="women"] { background: #333; color: #fff; }
    """.trimMargin()

    /** The toggle itself. */
    fun nav(): String {
        val buttons = ORDER.joinToString("") { section ->
            """<button type="button" data-section="${slug(section)}">${section.escaped()}</button>"""
        }
        return """<nav class="section-toggle" aria-label="Section">$buttons</nav>"""
    }

    /** Wires up the toggle: remembers the choice and shows that Section's list. */
    val script = """
        |<script>
        |(function () {
        |  var nav = document.querySelector('.section-toggle');
        |  var buttons = nav.querySelectorAll('button');
        |  function show(section) {
        |    document.documentElement.dataset.section = section;
        |    buttons.forEach(function (b) { b.setAttribute('aria-pressed', String(b.dataset.section === section)); });
        |  }
        |  show(document.documentElement.dataset.section);
        |  buttons.forEach(function (button) {
        |    button.addEventListener('click', function () {
        |      try { localStorage.setItem('$STORAGE_KEY', button.dataset.section); } catch (e) {}
        |      show(button.dataset.section);
        |    });
        |  });
        |})();
        |</script>
    """.trimMargin()
}
