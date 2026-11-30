package io.github.dh4618.hatchery.core

// Stable pseudo-random numbers from an id: the same id gives the same numbers on every
// render, on every device, for ever. This is how a pet keeps its own blink rhythm, its own
// gait and its own spot in a crowd without any of that being stored.
//
// Bit for bit the iOS app's and the prototype's, and the parity fixtures hold them to each
// other — so a change here shows up as a failing test rather than as every pet quietly
// moving to a new spot on one platform.

object Seeds {
    /** Avalanche mix (murmur3's finalizer). */
    fun mix(n: UInt): UInt {
        var h = n
        h = (h xor (h shr 16)) * 2_246_822_507u
        h = (h xor (h shr 13)) * 3_266_489_909u
        return h xor (h shr 16)
    }

    /** Each quantity a caller needs comes from its own re-mix of the seed, so they vary
     *  independently instead of moving together. `index` names which quantity. */
    fun at(seed: UInt, index: Int): UInt = mix(seed + index.toUInt() * 0x9E3779B9u)

    /** One creature, one number, wherever it is drawn. FNV-1a over the characters, then the
     *  mix above — one step per code point, hashing that code point's first UTF-16 unit, as
     *  JavaScript iterates a string. */
    fun fromId(id: String): UInt {
        var h = 2_166_136_261u
        var i = 0
        while (i < id.length) {
            val cp = id.codePointAt(i)
            val unit = if (cp > 0xFFFF) 0xD800 + ((cp - 0x10000) shr 10) else cp
            h = (h xor unit.toUInt()) * 16_777_619u
            i += Character.charCount(cp)
        }
        return mix(h)
    }
}
