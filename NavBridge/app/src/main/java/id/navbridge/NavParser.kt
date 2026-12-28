package id.navbridge

enum class Dir(val label: String, val arrow: String) {
    UTURN("PUTAR BALIK", "↶"), ROUNDABOUT("BUNDARAN", "↻"),
    SLIGHT_RIGHT("SERONG KANAN", "↗"), SLIGHT_LEFT("SERONG KIRI", "↖"),
    RIGHT("KANAN", "→"), LEFT("KIRI", "←"), STRAIGHT("LURUS", "↑"),
    ARRIVE("SAMPAI", "◎"), UNKNOWN("NAVIGASI", "•")
}

data class Nav(val dir: Dir, val meters: Int?, val distance: String, val road: String, val eta: String)

object NavParser {
    private fun rx(p: String) = Regex(p, RegexOption.IGNORE_CASE)
    val distanceRx = rx("""(\d+(?:[.,]\d+)?)\s*(km|m|ft|mi)\b""")
    private val etaRx = rx("""(?:\d+\s*(?:jam|hr|h)\s*)?\d+\s*(?:mnt|menit|min)\b|\d+\s*(?:jam|hr)\b""")
    // Urutan penting: pola yang lebih spesifik harus dicek lebih dulu
    private val rules = listOf(
        Dir.UTURN to rx("""putar balik|u-turn"""),
        Dir.ROUNDABOUT to rx("""bundaran|roundabout"""),
        Dir.SLIGHT_RIGHT to rx("""(serong|agak|tetap di|ambil lajur) (ke )?kanan|slight right|keep right"""),
        Dir.SLIGHT_LEFT to rx("""(serong|agak|tetap di|ambil lajur) (ke )?kiri|slight left|keep left"""),
        Dir.RIGHT to rx("""\b(kanan|turn right|sharp right)\b"""),
        Dir.LEFT to rx("""\b(kiri|turn left|sharp left)\b"""),
        Dir.STRAIGHT to rx("""\b(lurus|terus|lanjutkan|straight|continue|head)\b"""),
        Dir.ARRIVE to rx("""(telah|sudah) (sampai|tiba)|tiba di tujuan|sampai di tujuan|arrived|your destination""")
    )
    private val afterWordRx = rx("""(?:\bke (?!kanan|kiri|arah)|\bmenuju |\bonto |\btoward )(.+)""")
    private val streetRx = rx("""\b(?:jl\.?|jalan|gg\.|gang) .+""")

    fun parse(title: String, text: String, sub: String, big: String): Nav {
        val main = listOf(title, text, big).filter { it.isNotBlank() }
        val joined = main.joinToString(" | ")
        val dir = rules.firstOrNull { it.second.containsMatchIn(joined) }?.first ?: Dir.UNKNOWN
        val d = distanceRx.find(joined)
        val meters = d?.let {
            val n = it.groupValues[1].replace(',', '.').toDouble()
            val factor = when (it.groupValues[2].lowercase()) { "km" -> 1000.0; "mi" -> 1609.0; "ft" -> 0.3048; else -> 1.0 }
            (n * factor).toInt()
        } ?: if (rx("""\b(sekarang|now)\b""").containsMatchIn(joined)) 0 else null
        val parts = main.flatMap { it.split(" · ", " - ", "\n") }.map { it.trim() }
        val road = parts.firstNotNullOfOrNull { afterWordRx.find(it)?.groupValues?.get(1) }
            ?: parts.firstNotNullOfOrNull { streetRx.find(it)?.value }
            ?: text.replace(distanceRx, "").trim(' ', '·', '-')
        val distance = d?.value ?: if (meters == 0) "SEKARANG" else ""
        return Nav(dir, meters, distance, road.take(40), etaRx.find(sub)?.value ?: "")
    }
}
