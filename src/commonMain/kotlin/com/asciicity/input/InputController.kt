package com.asciicity.input

/**
 * Held movement actions and one-shot commands. The browser layer translates key events into
 * these calls; the pure simulation only reads the resulting state.
 */
class InputController {
    private val held = BooleanArray(GameAction.entries.size)
    private val pending = BooleanArray(GameCommand.entries.size)

    var modalActive: Boolean = false
        set(value) {
            if (field == value) return
            field = value
            clear()
        }

    var gameplayEnabled: Boolean = true
        set(value) {
            field = value
            if (!value) clear()
        }

    fun isHeld(action: GameAction): Boolean = gameplayEnabled && !modalActive && held[action.ordinal]

    fun setHeld(action: GameAction, down: Boolean) {
        held[action.ordinal] = down && gameplayEnabled && !modalActive
    }

    fun request(command: GameCommand) {
        if (!gameplayEnabled) return
        if (modalActive && command != GameCommand.INTERACT && command != GameCommand.CANCEL &&
            command != GameCommand.TOGGLE_MUSIC
        ) {
            return
        }
        pending[command.ordinal] = true
    }

    fun consume(command: GameCommand): Boolean {
        val wasPending = pending[command.ordinal]
        pending[command.ordinal] = false
        return wasPending
    }

    fun clear() {
        held.fill(false)
        pending.fill(false)
    }
}
