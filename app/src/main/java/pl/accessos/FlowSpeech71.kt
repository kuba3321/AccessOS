package pl.accessos

import java.math.BigDecimal
import java.math.RoundingMode

internal fun Plan71.retryable(result:Report71):List<String> =
    nodes.filter { it.op=="read" && it.id in result.failed && it.args.single()!="battery.capacity" }.map { it.id }

internal fun Plan71.describe(result:Report71):List<String> {
    val labels=mutableMapOf<String,String>()
    val sources=mapOf("battery.level" to "Poziom baterii", "battery.capacity" to "Pełne naładowanie",
        "storage.used" to "Zajęte miejsce w obszarze danych", "storage.free" to "Wolne miejsce łącznie z rezerwą systemową",
        "storage.total" to "Pojemność obszaru danych")
    val byId=nodes.associateBy { it.id }
    for (node in nodes) {
        val args=node.args.map { byId[it]?.args?.singleOrNull() }
        labels[node.id]=when(node.op){
            "read","alternate" -> sources.getValue(node.args.single())
            "subtract" -> when(args) {
                listOf("storage.total","storage.free")->sources.getValue("storage.used")
                listOf("battery.capacity","battery.level")->"Do pełnego naładowania brakuje"
                else -> "Różnica"
            }
            "percent" -> when {
                args[0]=="storage.free" && args[1]=="storage.total" -> "Wolna część obszaru danych łącznie z rezerwą systemową"
                labels[node.args[0]]==sources["storage.used"] && args[1]=="storage.total" -> "Zajęta część obszaru danych"
                else -> "Udział procentowy"
            }
            "add" -> "Suma"
            "max" -> "Większa wartość"
            "min" -> "Mniejsza wartość"
            else -> error("operation")
        }
    }
    return buildList {
        when(result.status){
            Status71.PARTIAL -> add("Mogę potwierdzić tylko część wyników.")
            Status71.EXPIRED -> { add("Pomiary straciły ważność. Spróbuj ponownie."); return@buildList }
            Status71.FAILED -> { add("Nie udało mi się potwierdzić wyniku."); return@buildList }
            Status71.CANCELLED -> return@buildList
            Status71.VERIFIED -> Unit
        }
        outputs.forEach { id ->
            val label=labels.getValue(id)
            val value=result.outputs[id]
            val amount=when (value?.unit) {
                null -> "Brak wyniku"
                Unit71.PERCENT -> if(byId.getValue(id).op=="percent")
                    "około ${value.amount} procent" else "${value.amount} procent"
                Unit71.BYTES -> if(value.amount in -999999..999999) "${value.amount} bajtów" else {
                    val mb=BigDecimal.valueOf(value.amount,6).setScale(1,RoundingMode.HALF_UP)
                    "około ${mb.toPlainString().replace('.',',')} megabajtów"
                }
            }
            add(when {
                value==null -> "$label. Brak wyniku."
                label=="Do pełnego naładowania brakuje" -> "$label $amount."
                else -> "$label to $amount."
            })
        }
    }
}
