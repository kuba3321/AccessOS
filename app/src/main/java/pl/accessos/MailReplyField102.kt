package pl.accessos

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.text.InputType
import android.view.ActionMode
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.textclassifier.TextClassifier
import android.widget.EditText

// Unknown actions include external text processors. Never offer them for a draft.
internal fun localReplyAction102(id:Int)=id==android.R.id.selectAll ||
    id==android.R.id.paste || id==android.R.id.pasteAsPlainText

@SuppressLint("ViewConstructor")
internal class MailReplyField102(context:Context):EditText(context) {
    private val localMenu=object:ActionMode.Callback {
        private fun restrict(menu:Menu) {
            for(i in menu.size()-1 downTo 0) {
                val id=menu.getItem(i).itemId
                if(!localReplyAction102(id))menu.removeItem(id)
            }
        }
        override fun onCreateActionMode(mode:ActionMode,menu:Menu):Boolean {restrict(menu);return true}
        override fun onPrepareActionMode(mode:ActionMode,menu:Menu):Boolean {restrict(menu);return true}
        override fun onActionItemClicked(mode:ActionMode,item:MenuItem)=!localReplyAction102(item.itemId)
        override fun onDestroyActionMode(mode:ActionMode){}
    }

    override fun onTextContextMenuItem(id:Int)=localReplyAction102(id) &&
        super.onTextContextMenuItem(if(id==android.R.id.paste)android.R.id.pasteAsPlainText else id)

    init {
        hint="Nowy fragment odpowiedzi"
        setTextColor(Ice.white)
        setHintTextColor(Ice.quiet)
        minHeight=context.ice(56)
        inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS or InputType.TYPE_TEXT_FLAG_MULTI_LINE
        imeOptions=EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING or EditorInfo.IME_FLAG_NO_EXTRACT_UI
        isSaveEnabled=false
        importantForAutofill=View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS
        if(Build.VERSION.SDK_INT>=30)importantForContentCapture=View.IMPORTANT_FOR_CONTENT_CAPTURE_NO
        filterTouchesWhenObscured=true
        setTextClassifier(TextClassifier.NO_OP)
        customSelectionActionModeCallback=localMenu
        customInsertionActionModeCallback=localMenu
    }
}
