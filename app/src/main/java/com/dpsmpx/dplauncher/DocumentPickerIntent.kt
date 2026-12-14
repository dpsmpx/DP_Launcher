// SPDX-License-Identifier: GPL-3.0-only
package com.dpsmpx.dplauncher

import android.content.Intent

/** Intent construction only; HOME owns request codes, grants, results and persistence. */
internal object DocumentPickerIntent{
    fun document(create:Boolean,mime:String,name:String)=
        Intent(if(create)Intent.ACTION_CREATE_DOCUMENT else Intent.ACTION_OPEN_DOCUMENT).apply{
            addCategory(Intent.CATEGORY_OPENABLE);type=mime
            if(create)putExtra(Intent.EXTRA_TITLE,name)
        }
    fun tree()=Intent(Intent.ACTION_OPEN_DOCUMENT_TREE).addFlags(
        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
}
