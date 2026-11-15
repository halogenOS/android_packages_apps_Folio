// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.photoeditor

import androidx.annotation.StringRes

enum class OpenFailure(@param:StringRes val message: Int) {
    NOT_AN_EDIT_REQUEST(R.string.editor_open_not_a_request),
    SOURCE_NOT_CONTENT(R.string.editor_open_source_not_content),
    INVALID_OUTPUT(R.string.editor_open_invalid_output),
    NO_ACCESS(R.string.editor_open_no_access),
    MISSING(R.string.editor_open_missing),
    NOT_A_PHOTO(R.string.editor_open_not_a_photo),
    UNREADABLE(R.string.editor_open_unreadable),
}
