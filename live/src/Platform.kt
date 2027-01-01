@file:JsModule("#platform")
@file:JsNonModule
package drugsafe.page

/** What the page brings along: files that came with it, and the check of a seal. */
external fun textFile(name: String): String
external fun sealIsRight(seal: ByteArray, file: ByteArray, key: ByteArray): Boolean
