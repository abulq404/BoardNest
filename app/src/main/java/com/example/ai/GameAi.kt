package com.example.ai

import com.example.core.engine.Difficulty
import com.example.core.engine.GameMove
import com.example.core.engine.GameState

interface GameAi<S : GameState, M : GameMove> {
    fun chooseMove(
        state: S,
        seatIndex: Int,
        difficulty: Difficulty,
        seed: Long = System.nanoTime(),
    ): M?
}
