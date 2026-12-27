package pl.accessos

internal data class Box60(val left:Int,val top:Int,val right:Int,val bottom:Int)
// Captured locally from a coherent tab collection. Never accepted from the model.
internal data class WebTab165(val group:Int,val index:Int,val size:Int,val selected:Boolean)
internal data class Item60(val id:String,val text:String,val role:String,val state:String,val box:Box60,val ops:List<String>,val verifiedTab:Boolean=false,
    val externalTab:Boolean=false,val slider:Slider62?=null,val editable:Boolean=false,val emptyEditor:Boolean=false,
    val searchField:Boolean=false,val editorText:String?=null,
    val editorHint:String?=null,val verifiedWrite:Boolean=false,
    val display104:Display104?=null,val parent104:Int?=null,val pager105:Boolean=false,
    val browse106:BrowseNode106?=null,val linkedLabel138:Box60?=null,
    // Local traversal evidence only. searchField alone is also set for generic filter inputs.
    val nativeSearch152:Boolean=false,val webTab165:WebTab165?=null,
    // Local list identity only. Never grants an editor action.
    val vacant166:Boolean=false)

// Local presentation semantics only. Never sent to a provider or used to authorise an action.
internal enum class Display104 { TIME, HUNDREDTHS, DURATION_INPUT }
internal data class View60(val pkg:String,val window:Int,val revision:Long,val width:Int,val height:Int,val items:List<Item60>, val dialog:Boolean=false,
    // Traversal veto, including native leaves omitted from the wire tree.
    val localOcrVeto:Boolean=false,
    // Local no-action areas from a read-only observation. Never paint the JPEG.
    val omitted161:List<Box60> = emptyList(),
    // For a smaller window every node and mask is window-local. The display
    // envelope stays on the phone and participates in equality and consent.
    val window162:Box60? = null,
    val proof173:Partial161.Proof? = null)
internal data class Move60(val op:String,val id:String="",val value:String="",val box:Box60?=null,
    val percent:Int?=null,val track:Track63?=null,val chart:String?=null)
internal data class Photo60(val view:View60,val jpeg:ByteArray,val stamp:String,
    val capturedAt:Long=0, val rawStamp:String="",val blocked63:List<Box60> = emptyList())

// Android adaptation of ARTEMIS mcp/actuators/base.py and mcp/action_types.py.
// Copyright 2026 Google LLC, Apache-2.0. Modifications in ARTEMIS060-NOTICE.
internal fun interface Observation60 {
    fun observe(pkg:String):View60?
}

// ACCEPTED means Android accepted dispatch. Only a later observation can verify its effect.
internal enum class Dispatch60 { ACCEPTED, STALE, UNSUPPORTED, UNKNOWN }
internal interface Actuator60 {
    val capabilities:Set<String>
    // A snapshot is available only for a mismatch before dispatch. Never
    // reconstruct it later, as the foreground could already have changed back.
    fun dispatch(before:View60,move:Move60,onChanged:((View60)->Unit)?=null):Dispatch60
    // Raw image gestures never enter the node dispatcher.
    // On main, Android reports completion (true) or cancellation (false) at most once.
    // A missing callback or a completed gesture cannot establish the screen effect.
    fun performVisual(before:Photo60,latest:Photo60,move:Move60,observed:((Boolean)->Unit)?=null,
                      authorized:()->Boolean):Dispatch60 =
        Dispatch60.UNSUPPORTED
    fun perform(before:View60,move:Move60,onChanged:((View60)->Unit)?=null):Dispatch60 = when {
        move.op !in capabilities -> Dispatch60.UNSUPPORTED
        else -> try { dispatch(before,move,onChanged) } catch (_:RuntimeException) { Dispatch60.UNKNOWN }
    }
}
