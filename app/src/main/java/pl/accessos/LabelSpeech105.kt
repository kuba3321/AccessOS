package pl.accessos

/**
 * Render only standalone measurements for the local Polish voice. Preserve
 * the punctuation of ambiguous numeric strings (1.002 might mean 1002).
 * No changes to the node, its coordinates, the model offer or consent text.
 */
internal object LabelSpeech105 {
    private val measurement=Regex("""([+−-]?)(0|[1-9][0-9]{0,4})(?:([.,])([0-9]{1,5}))?[ \u00a0]([a-zA-Zµμ°%Ω²³/]{1,6})""")
    private val shortCode=Regex("""[A-Z][A-Za-z]?""")
    private val compactSuffix=Regex("""([0-9])(%|°[CF])$""")
    // Avoid interpreting dates ("12 maja"), currencies, versions and prose as physical units.
    private val unitSymbol=Regex("""(?:[fpnumkMGµμ]?(?:g|s|m|l|L|A|K|V|W|Hz|J|F|N|Pa|B|b|Ω|mol|T|C|Wh|Ah|h|cd|rad|eV|Bq|cal|u)|°C|°F|%|m/s|km/h|[cmk]?m[²³])""")
    private val digits="zero jeden dwa trzy cztery pięć sześć siedem osiem dziewięć".split(' ')
    private val letters="a be ce de e ef gie ha i jot ka el em en o pe ku er es te u fał wu iks igrek zet".split(' ')

    // A native state description can be the sole source of a measurement.
    // Never combine neighbouring labels, infer units, or pronounce free prose.
    fun measuredStatus(item:Item60):String? {
        if(item.role !in listOf("View","TextView","ProgressBar") || item.state.isBlank() ||
            item.ops.isNotEmpty() || item.slider!=null || item.editable || item.pager105 ||
            item.display104!=null || item.browse106!=null || item.verifiedTab || item.externalTab)return null
        val state=if(item.state.startsWith("parent="))item.state.substringAfter(' ',"") else item.state
        val value=measurement.matchEntire(state.replace(compactSuffix,"$1 $2")) ?: return null
        val unit=value.groupValues[5]
        if(!unitSymbol.matches(unit) || !Ground60.safeLabel(state) || !LocalFrame106.publicText(item.text) ||
            PublicLearning94.title106(item.text)!=item.text)return null
        return item.text+". "+quantity(value,unit=="%")
    }

    private fun quantity(match:MatchResult,percent:Boolean=false):String {
        val (sign,n,point,fraction,unit)=match.destructured
        val prefix=when(sign) { "+" -> "plus "; "" -> ""; else -> "minus " }
        val suffix=if(point.isEmpty()) "" else (if(point==".") " kropka " else " przecinek ") +
            fraction.map { digits[it-'0'] }.joinToString(" ")
        return prefix+n+suffix+if(percent)" procent" else ", jednostka "+unit
    }

    fun render(label:String):String {
        if(label.length>512 || Guard60.privateText(label))return label
        val rows=label.split('\n')
        if(rows.size>12 || rows.any{it.isBlank() || it.length>100})return label
        val measures=rows.map{measurement.matchEntire(it)?.takeIf{match->unitSymbol.matches(match.groupValues[5])}}
        if(measures.none{it!=null} || rows.size==1 && measures.single()?.groupValues?.get(3).isNullOrEmpty())return label
        return rows.mapIndexed { index,row ->
            val match=measures[index]
            when {
                match!=null -> quantity(match)
                shortCode.matches(row) -> row.map { letter ->
                    (if(letter.isUpperCase())"Duże " else "małe ")+letters[letter.lowercaseChar()-'a']
                }.joinToString(", ")
                else -> row
            }
        }.joinToString(". ")
    }
}
