package pl.accessos

internal data class Box60(val left:Int,val top:Int,val right:Int,val bottom:Int)
internal data class Item60(val id:String,val text:String,val role:String,val state:String,val box:Box60,val ops:List<String>,val verifiedTab:Boolean=false,
    val externalTab:Boolean=false,val slider:Slider62?=null,val editable:Boolean=false,val emptyEditor:Boolean=false,
    val searchField:Boolean=false,val editorText:String?=null,
    val editorHint:String?=null,val verifiedWrite:Boolean=false)
internal data class View60(val pkg:String,val window:Int,val revision:Long,val width:Int,val height:Int,val items:List<Item60>, val dialog:Boolean=false)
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
    fun dispatch(before:View60,move:Move60):Dispatch60
    // Raw image gestures never enter the node dispatcher.
    fun performVisual(before:Photo60,latest:Photo60,move:Move60,authorized:()->Boolean):Dispatch60 =
        Dispatch60.UNSUPPORTED
    fun perform(before:View60,move:Move60):Dispatch60 = when {
        move.op !in capabilities -> Dispatch60.UNSUPPORTED
        else -> try { dispatch(before,move) } catch (_:RuntimeException) { Dispatch60.UNKNOWN }
    }
}
