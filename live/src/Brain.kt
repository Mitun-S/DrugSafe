package drugsafe.brain

import drugsafe.page.sealIsRight

internal fun rightSeal(file: ByteArray, seal: ByteArray, key: ByteArray): Boolean = sealIsRight(seal, file, key)
/** Too many brackets inside each other end in a RangeError in a browser. */
internal fun tooDeep(e: Throwable) = e !is BadList
