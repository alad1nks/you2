@file:JsModule("firebase/functions")
@file:JsNonModule

package com.alad1nks.you2.nfc

import kotlin.js.Promise

internal external fun getFunctions(app: dynamic, region: String): dynamic

internal external fun httpsCallable(functions: dynamic, name: String): (dynamic) -> Promise<dynamic>
