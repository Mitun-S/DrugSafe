package drugsafe.brain

import drugsafe.reader.Picture
import drugsafe.reader.Reader
import drugsafe.reader.clockMs
import drugsafe.reader.look
import org.bouncycastle.crypto.params.Ed25519PublicKeyParameters
import org.bouncycastle.crypto.signers.Ed25519Signer

/** What only the phone and the JVM can do. The live page has its own file with the same names. */
internal fun rightSeal(file: ByteArray, seal: ByteArray, key: ByteArray): Boolean = Ed25519Signer().run { init(false, Ed25519PublicKeyParameters(key, 0)); update(file, 0, file.size); verifySignature(seal) }
/** A list file with thousands of brackets inside each other. */
internal fun tooDeep(e: Throwable) = e is StackOverflowError

/** One photo, read by the phone's reader. */
fun Still.check(reader: Reader, p: Picture, rows: List<Row>, codes: List<String> = emptyList(), limitMs: Long = LIMIT, clock: () -> Long = ::clockMs): Step =
    check(rows, look(p), codes, limitMs, clock) { left, lines, side -> reader.read(p, left, Pick::cut, lines, side) }
