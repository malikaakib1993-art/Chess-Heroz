package com.chessheroz.offline

/**
 * Player identifiers shared by the original board and tournament screens.
 * External UCI engines are no longer bundled; opponents use the in-app ChessEngine.
 * Player-authored JavaScript engines live in the separate Engine Arena.
 */
internal object Engines {
    const val YOU = "YOU"

    fun title(id: String): String = when (id) {
        YOU -> "YOU"
        GothicArt.QUEEN -> "THE CRIMSON QUEEN"
        GothicArt.KING -> "THE SHADOW KING"
        else -> id
    }
}
