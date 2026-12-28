package com.chessheroz.offline

/** Identifiers shared by the original board and tournament screens. */
internal object PlayerIds {
    const val YOU = "YOU"
    fun title(id: String): String = if (id == YOU) YOU else id
}
