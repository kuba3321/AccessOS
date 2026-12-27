package pl.accessos

internal enum class Risk93 { R0, R1, R2, R3, R4 }

// The model cannot assign a risk, grant access, or turn a denial into a prompt.
internal object Policy93 {
    fun motion(op:String,decision:Decision60)=when {
        decision==Decision60.DENY -> Risk93.R4
        op in listOf("click","down","up","left","right","progress","long","toggle","set_text")->Risk93.R2
        else -> Risk93.R4
    }
    fun classify(decision:Decision60,op:String):Decision60 {
        if(motion(op,decision)!=Risk93.R2)return Decision60.DENY
        return if(decision==Decision60.AUTO && op !in listOf("up","down","left","right","click"))
            Decision60.ASK else decision
    }
    fun read(privateData:Boolean,allowed:Boolean)=when {
        !allowed -> Risk93.R4
        privateData -> Risk93.R1
        else -> Risk93.R0
    }
    fun fresh(action:Edit80)=risk(action)==Risk93.R3
    fun risk(action:Edit80)=when(action) {
        Edit80.Wipe, Edit80.ClearPaths, Edit80.ClearCases, is Edit80.Remove, is Edit80.Cases -> Risk93.R3
        else -> Risk93.R2
    }
}
