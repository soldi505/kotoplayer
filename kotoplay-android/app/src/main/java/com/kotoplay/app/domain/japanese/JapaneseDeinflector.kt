package com.kotoplay.app.domain.japanese

/**
 * Representa uma forma candidata retornada pelo desconjugador japonês.
 * Ex: "忘れちゃった" -> DeinflectionCandidate("忘れる", ["← -ちゃう (passado)"], setOf("v1"))
 */
data class DeinflectionCandidate(
    val term: String,
    val reasons: List<String>,
    val expectedRules: Set<String> = emptySet()
)

private data class Rule(
    val kanaIn: String,
    val kanaOut: String,
    val reason: String,
    val ruleTag: String = "",
    val rulesIn: Set<String> = emptySet() // vazio = aceita qualquer entrada na cadeia
)

object JapaneseDeinflector {

    private val V5 = setOf("v5u", "v5k", "v5k-s", "v5g", "v5s", "v5t", "v5n", "v5b", "v5m", "v5r")

    private val rules: List<Rule> = listOf(
        // === Irregulares diretos ===
        Rule("よかった", "いい", "passado", "adj-i"),
        Rule("よかった", "良い", "passado", "adj-i"),
        Rule("よくない", "いい", "negativo", "adj-i"),
        Rule("よくなかった", "いい", "passado neg.", "adj-i"),
        Rule("よくて", "いい", "forma -te", "adj-i"),
        Rule("行って", "行く", "forma -te", "v5k-s"),
        Rule("行った", "行く", "passado", "v5k-s"),
        Rule("いって", "いく", "forma -te", "v5k-s"),
        Rule("いった", "いく", "passado", "v5k-s"),
        Rule("来ない", "来る", "negativo", "vk"),
        Rule("来て", "来る", "forma -te", "vk"),
        Rule("来た", "来る", "passado", "vk"),
        Rule("来ます", "来る", "polido", "vk"),
        Rule("来ました", "来る", "polido passado", "vk"),
        Rule("来れば", "来る", "condicional -ba", "vk"),
        Rule("来られる", "来る", "potencial/passivo", "vk"),
        Rule("来よう", "来る", "volitivo", "vk"),
        Rule("こない", "くる", "negativo", "vk"),
        Rule("きて", "くる", "forma -te", "vk"),
        Rule("きた", "くる", "passado", "vk"),
        Rule("きます", "くる", "polido", "vk"),
        Rule("すれば", "する", "condicional -ba", "vs"),
        Rule("しよう", "する", "volitivo", "vs"),
        Rule("しない", "する", "negativo", "vs"),
        Rule("しなかった", "する", "passado neg.", "vs"),
        Rule("して", "する", "forma -te", "vs"),
        Rule("した", "する", "passado", "vs"),
        Rule("します", "する", "polido", "vs"),
        Rule("しました", "する", "polido passado", "vs"),
        Rule("しません", "する", "polido neg.", "vs"),
        Rule("される", "する", "passivo", "vs"),
        Rule("させる", "する", "causativo", "vs"),

        // === Compostos de -てくる / -ていく / -ている / -てしまう / -ちゃう ===
        Rule("てきていない", "て", "-てくる (não trouxe/veio)"),
        Rule("てきてない", "て", "-てくる (neg. cont.)"),
        Rule("てきている", "て", "-てくる (contínuo)"),
        Rule("てきた", "て", "-てくる (passado)"),
        Rule("てきて", "て", "-てくる (-te)"),
        Rule("てくる", "て", "-てくる"),
        Rule("てこない", "て", "-てくる (neg.)"),
        Rule("できた", "で", "-てくる (passado)"),
        Rule("できて", "で", "-てくる (-te)"),
        Rule("でくる", "で", "-てくる"),
        Rule("ていった", "て", "-ていく (passado)"),
        Rule("ていく", "て", "-ていく"),
        Rule("ていて", "て", "-ている (-te)"),
        Rule("ている", "て", "-ている (contínuo)"),
        Rule("ていた", "て", "-ている (passado)"),
        Rule("ていない", "て", "-ている (negativo)"),
        Rule("ていなかった", "て", "-ている (pass. neg.)"),
        Rule("てる", "て", "-てる (contínuo)"),
        Rule("てた", "て", "-てる (passado)"),
        Rule("てない", "て", "-てる (negativo)"),
        Rule("でいて", "で", "-ている (-te)"),
        Rule("でいる", "で", "-ている (contínuo)"),
        Rule("でいた", "で", "-ている (passado)"),
        Rule("でいない", "で", "-ている (negativo)"),
        Rule("でる", "で", "-てる (contínuo)"),
        Rule("でた", "で", "-てる (passado)"),
        Rule("でない", "で", "-てる (negativo)"),
        Rule("てしまった", "て", "-てしまう (passado)"),
        Rule("てしまう", "て", "-てしまう"),
        Rule("てしまって", "て", "-てしまう (-te)"),
        Rule("でしまった", "で", "-てしまう (passado)"),
        Rule("でしまう", "で", "-てしまう"),
        Rule("ちゃった", "て", "-ちゃう (passado)"),
        Rule("ちゃって", "て", "-ちゃう (-te)"),
        Rule("ちゃう", "て", "-ちゃう (coloquial)"),
        Rule("ちゃわない", "て", "-ちゃう (neg.)"),
        Rule("じゃった", "で", "-じゃう (passado)"),
        Rule("じゃって", "で", "-じゃう (-te)"),
        Rule("じゃう", "で", "-じゃう (coloquial)"),
        Rule("てくれる", "て", "-てくれる (favor)"),
        Rule("てくれた", "て", "-てくれる (passado)"),
        Rule("てあげる", "て", "-てあげる"),
        Rule("てあげた", "て", "-てあげる (passado)"),
        Rule("てもらう", "て", "-てもらう"),
        Rule("てもらった", "て", "-てもらう (passado)"),
        Rule("てみる", "て", "-てみる (tentar)"),
        Rule("てみた", "て", "-てみる (passado)"),
        Rule("ておく", "て", "-ておく (preparar)"),
        Rule("ておいた", "て", "-ておく (passado)"),
        Rule("とく", "て", "-とく (-ておく)"),
        Rule("といた", "て", "-とく (passado)"),
        Rule("てほしい", "て", "-てほしい (querer que)"),
        Rule("てください", "て", "pedido educado"),
        Rule("でください", "で", "pedido educado"),
        Rule("てある", "て", "-てある"),
        Rule("てあった", "て", "-てある (passado)"),

        // === Verbos auxiliares -てくる em forma composta (ex: 持ってくる, 降ってくる) ===
        Rule("きていない", "くる", "-ている (neg.)", "vk"),
        Rule("きてない", "くる", "-ている (neg.)", "vk"),
        Rule("きている", "くる", "-ている (cont.)", "vk"),
        Rule("きた", "くる", "passado", "vk"),
        Rule("きて", "くる", "forma -te", "vk"),
        Rule("こない", "くる", "negativo", "vk"),

        // === Polidez (-ます) ===
        Rule("ませんでした", "ます", "polido pass. neg."),
        Rule("ました", "ます", "polido passado"),
        Rule("ません", "ます", "polido negativo"),
        Rule("ましょう", "ます", "polido volitivo"),
        Rule("まして", "ます", "polido -te"),
        Rule("ます", "る", "polido", "v1"),
        Rule("います", "う", "polido", "v5u"),
        Rule("きます", "く", "polido", "v5k"),
        Rule("ぎます", "ぐ", "polido", "v5g"),
        Rule("します", "す", "polido", "v5s"),
        Rule("ちます", "つ", "polido", "v5t"),
        Rule("にます", "ぬ", "polido", "v5n"),
        Rule("びます", "ぶ", "polido", "v5b"),
        Rule("みます", "む", "polido", "v5m"),
        Rule("ります", "る", "polido", "v5r"),

        // === Desiderativo (-たい) ===
        Rule("たくなかった", "たい", "passado neg."),
        Rule("たくない", "たい", "negativo"),
        Rule("たかった", "たい", "passado"),
        Rule("たくて", "たい", "forma -te"),
        Rule("たい", "る", "desejo (-たい)", "v1"),
        Rule("いたい", "う", "desejo (-たい)", "v5u"),
        Rule("きたい", "く", "desejo (-たい)", "v5k"),
        Rule("ぎたい", "ぐ", "desejo (-たい)", "v5g"),
        Rule("したい", "す", "desejo (-たい)", "v5s"),
        Rule("ちたい", "つ", "desejo (-たい)", "v5t"),
        Rule("にたい", "ぬ", "desejo (-たい)", "v5n"),
        Rule("びたい", "ぶ", "desejo (-たい)", "v5b"),
        Rule("みたい", "む", "desejo (-たい)", "v5m"),
        Rule("りたい", "る", "desejo (-たい)", "v5r"),

        // === Aparência (-そう) e excesso (-すぎる) ===
        Rule("そうだった", "そう", "passado"),
        Rule("そうだ", "そう", "aparência"),
        Rule("そう", "る", "aparência (-そう)", "v1"),
        Rule("いそう", "う", "aparência (-そう)", "v5u"),
        Rule("きそう", "く", "aparência (-そう)", "v5k"),
        Rule("ぎそう", "ぐ", "aparência (-そう)", "v5g"),
        Rule("しそう", "す", "aparência (-そう)", "v5s"),
        Rule("ちそう", "つ", "aparência (-そう)", "v5t"),
        Rule("みそう", "む", "aparência (-そう)", "v5m"),
        Rule("りそう", "る", "aparência (-そう)", "v5r"),
        Rule("すぎる", "る", "excesso (-すぎる)", "v1"),
        Rule("すぎた", "る", "excesso (passado)", "v1"),
        Rule("すぎる", "い", "excesso (-すぎる)", "adj-i"),

        // === Negativo (-ない) ===
        Rule("なかった", "ない", "passado"),
        Rule("なくて", "ない", "forma -te"),
        Rule("ないで", "ない", "sem fazer / não faça"),
        Rule("なければ", "ない", "se não..."),
        Rule("なきゃ", "ない", "ter que (coloq.)"),
        Rule("ない", "る", "negativo", "v1"),
        Rule("わない", "う", "negativo", "v5u"),
        Rule("かない", "く", "negativo", "v5k"),
        Rule("がない", "ぐ", "negativo", "v5g"),
        Rule("さない", "す", "negativo", "v5s"),
        Rule("たない", "つ", "negativo", "v5t"),
        Rule("なない", "ぬ", "negativo", "v5n"),
        Rule("ばない", "ぶ", "negativo", "v5b"),
        Rule("まない", "む", "negativo", "v5m"),
        Rule("らない", "る", "negativo", "v5r"),

        // === Forma -te ===
        Rule("て", "る", "forma -te", "v1"),
        Rule("って", "う", "forma -te", "v5u"),
        Rule("って", "つ", "forma -te", "v5t"),
        Rule("って", "る", "forma -te", "v5r"),
        Rule("いて", "く", "forma -te", "v5k"),
        Rule("いで", "ぐ", "forma -te", "v5g"),
        Rule("して", "す", "forma -te", "v5s"),
        Rule("んで", "ぬ", "forma -te", "v5n"),
        Rule("んで", "ぶ", "forma -te", "v5b"),
        Rule("んで", "む", "forma -te", "v5m"),

        // === Passado (-た / -だ) e Condicional -たら ===
        Rule("たら", "た", "condicional -tara"),
        Rule("だら", "だ", "condicional -tara"),
        Rule("たり", "た", "exemplificativo -tari"),
        Rule("だり", "だ", "exemplificativo -tari"),
        Rule("た", "る", "passado", "v1"),
        Rule("った", "う", "passado", "v5u"),
        Rule("った", "つ", "passado", "v5t"),
        Rule("った", "る", "passado", "v5r"),
        Rule("いた", "く", "passado", "v5k"),
        Rule("いだ", "ぐ", "passado", "v5g"),
        Rule("した", "す", "passado", "v5s"),
        Rule("んだ", "ぬ", "passado", "v5n"),
        Rule("んだ", "ぶ", "passado", "v5b"),
        Rule("んだ", "む", "passado", "v5m"),

        // === Volitivo (-よう / -おう) ===
        Rule("よう", "る", "volitivo", "v1"),
        Rule("おう", "う", "volitivo", "v5u"),
        Rule("こう", "く", "volitivo", "v5k"),
        Rule("ごう", "ぐ", "volitivo", "v5g"),
        Rule("そう", "す", "volitivo", "v5s"),
        Rule("とう", "つ", "volitivo", "v5t"),
        Rule("のう", "ぬ", "volitivo", "v5n"),
        Rule("ぼう", "ぶ", "volitivo", "v5b"),
        Rule("もう", "む", "volitivo", "v5m"),
        Rule("ろう", "る", "volitivo", "v5r"),

        // === Condicional -ば ===
        Rule("れば", "る", "condicional -ba", "v1"),
        Rule("えば", "う", "condicional -ba", "v5u"),
        Rule("けば", "く", "condicional -ba", "v5k"),
        Rule("げば", "ぐ", "condicional -ba", "v5g"),
        Rule("せば", "す", "condicional -ba", "v5s"),
        Rule("てば", "つ", "condicional -ba", "v5t"),
        Rule("ねば", "ぬ", "condicional -ba", "v5n"),
        Rule("べば", "ぶ", "condicional -ba", "v5b"),
        Rule("めば", "む", "condicional -ba", "v5m"),
        Rule("れば", "る", "condicional -ba", "v5r"),
        Rule("ければ", "い", "condicional -ba", "adj-i"),

        // === Potencial ===
        Rule("られる", "る", "potencial/passivo", "v1"),
        Rule("れる", "る", "potencial (ra-nuki)", "v1"),
        Rule("える", "う", "potencial", "v5u"),
        Rule("ける", "く", "potencial", "v5k"),
        Rule("げる", "ぐ", "potencial", "v5g"),
        Rule("せる", "す", "potencial", "v5s"),
        Rule("てる", "つ", "potencial", "v5t"),
        Rule("ねる", "ぬ", "potencial", "v5n"),
        Rule("べる", "ぶ", "potencial", "v5b"),
        Rule("める", "む", "potencial", "v5m"),
        Rule("れる", "る", "potencial", "v5r"),

        // === Passivo & Causativo ===
        Rule("させる", "る", "causativo", "v1"),
        Rule("させられる", "る", "causativo-passivo", "v1"),
        Rule("われる", "う", "passivo", "v5u"),
        Rule("かれる", "く", "passivo", "v5k"),
        Rule("がれる", "ぐ", "passivo", "v5g"),
        Rule("される", "す", "passivo", "v5s"),
        Rule("たれる", "つ", "passivo", "v5t"),
        Rule("ばれる", "ぶ", "passivo", "v5b"),
        Rule("まれる", "む", "passivo", "v5m"),
        Rule("られる", "る", "passivo", "v5r"),
        Rule("わせる", "う", "causativo", "v5u"),
        Rule("かせる", "く", "causativo", "v5k"),
        Rule("がせる", "ぐ", "causativo", "v5g"),
        Rule("させる", "す", "causativo", "v5s"),
        Rule("たせる", "つ", "causativo", "v5t"),
        Rule("ばせる", "ぶ", "causativo", "v5b"),
        Rule("ませる", "む", "causativo", "v5m"),
        Rule("らせる", "る", "causativo", "v5r"),

        // === Adjetivos -i ===
        Rule("くなかった", "い", "passado neg.", "adj-i"),
        Rule("くない", "い", "negativo", "adj-i"),
        Rule("かった", "い", "passado", "adj-i"),
        Rule("くて", "い", "forma -te", "adj-i"),
        Rule("く", "い", "advérbio (-く)", "adj-i"),
        Rule("さ", "い", "substantivo (-さ)", "adj-i"),
        Rule("そう", "い", "aparência (-そう)", "adj-i"),

        // === Adjetivos -na (mantemos apenas formas compostas para não engolir partículas で/な/に) ===
        Rule("だった", "", "passado", "adj-na"),
        Rule("じゃない", "", "negativo", "adj-na"),
        Rule("ではない", "", "negativo formal", "adj-na"),

        // === Imperativo ===
        Rule("ろ", "る", "imperativo", "v1"),
        Rule("よ", "る", "imperativo", "v1"),
        Rule("え", "う", "imperativo", "v5u"),
        Rule("け", "く", "imperativo", "v5k"),
        Rule("げ", "ぐ", "imperativo", "v5g"),
        Rule("せ", "す", "imperativo", "v5s"),
        Rule("て", "つ", "imperativo", "v5t"),
        Rule("べ", "ぶ", "imperativo", "v5b"),
        Rule("め", "む", "imperativo", "v5m"),
        Rule("れ", "る", "imperativo", "v5r"),

        // === Verbos -する compostos ===
        Rule("する", "", "verbo する", "vs"),
    )

    fun deinflect(source: String, maxDepth: Int = 5): List<DeinflectionCandidate> {
        if (source.isBlank()) return emptyList()
        val results = mutableListOf<DeinflectionCandidate>()
        val seen = HashSet<String>()
        val queue = ArrayDeque<Pair<DeinflectionCandidate, Int>>()

        val initial = DeinflectionCandidate(term = source, reasons = emptyList())
        results.add(initial)
        seen.add(source)
        queue.addLast(initial to 0)

        while (queue.isNotEmpty() && results.size < 80) {
            val (current, depth) = queue.removeFirst()
            if (depth >= maxDepth) continue

            for (rule in rules) {
                if (current.term.length <= rule.kanaIn.length && rule.kanaOut.isEmpty()) continue
                if (!current.term.endsWith(rule.kanaIn)) continue
                if (current.term.length < rule.kanaIn.length) continue

                val stem = current.term.substring(0, current.term.length - rule.kanaIn.length)
                val nextTerm = stem + rule.kanaOut
                if (nextTerm.isEmpty() || nextTerm == current.term) continue
                // Evita gerar formas só com 1 caractere de sufixo quando a raiz sumiu
                if (stem.isEmpty() && rule.ruleTag.isNotEmpty() && rule.kanaIn.length < 2) continue

                val compatChain = current.expectedRules.isEmpty() ||
                    rule.ruleTag.isEmpty() ||
                    rule.ruleTag in current.expectedRules ||
                    ("v1" in current.expectedRules && (rule.ruleTag in V5 || rule.ruleTag == "vk" || rule.ruleTag == "vs"))
                if (!compatChain) continue
                val nextRules = if (rule.ruleTag.isNotEmpty()) setOf(rule.ruleTag) else current.expectedRules
                val dedupKey = "$nextTerm|${nextRules.joinToString(",")}"
                if (seen.add(dedupKey)) {
                    val candidate = DeinflectionCandidate(
                        term = nextTerm,
                        reasons = current.reasons + rule.reason,
                        expectedRules = nextRules
                    )
                    results.add(candidate)
                    queue.addLast(candidate to (depth + 1))
                }
            }
        }
        return results
    }

    /**
     * Verifica se a tag de regra de uma entrada do dicionário é compatível com a desconjugação.
     */
    fun matchesRules(entryRules: String, expected: Set<String>): Boolean {
        if (expected.isEmpty()) return true
        val tags = entryRules.split(' ', ',', ';').filter { it.isNotBlank() }.toSet()
        if (tags.isEmpty()) return false
        return expected.any { exp ->
            exp in tags ||
                (exp == "v5k" && "v5k-s" in tags) ||
                (exp == "vs" && ("vs-i" in tags || "vs-s" in tags)) ||
                (exp in V5 && "v5" in tags)
        }
    }
}
