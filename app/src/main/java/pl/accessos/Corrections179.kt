package pl.accessos

/** One controller's RAM-only corrections. The caller supplies the current
 * subgoal key and must handle refusal before resuming the task. */
internal class Corrections179 {
    private class Turn(val key:String,val text:String)
    private val turns=ArrayList<Turn>(6)

    /** Local preflight after STT but before a subsequent model request.
     * Keep corrections and raw words on-device, even on refusal. */
    @Synchronized fun safeBeforeOperator(key:String?,text:String):Boolean {
        if(text.isBlank() || text.any(Char::isISOControl) || Guard60.privateText(text))return false
        return Values96.safeControl179(history(key),text)
    }

    @Synchronized fun record(key:String,text:String):Boolean {
        if (turns.size>=6 || key.isBlank() || key.any(Char::isISOControl) ||
            text.isBlank() || text.length>135 || text.any(Char::isISOControl) ||
            !Scope61.publicCorrection169(text)) return false
        // Check split credentials locally. Never use a combined string as a goal.
        if (!Values96.safeGoal(text) || !safeBeforeOperator(key,text)) return false
        turns.add(Turn(key,text))
        return true
    }

    @Synchronized fun current(key:String?):String =
        turns.lastOrNull { it.key==key }?.text.orEmpty()

    @Synchronized fun history(key:String?):List<String> =
        turns.mapNotNull { if(it.key==key) it.text else null }

    @Synchronized fun clear() = turns.clear()
}
