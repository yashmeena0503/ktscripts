// state machine system

open class State(val name: String) {
    var tick = 0
    var wait = 0
    open fun onEnter() {}
    open fun onUpdate() {}
    open fun onExit() {}
}

class StateMachine(initial_state: State) {
    private val states = mutableMapOf<String, State>()
    var current: State = initial_state
        private set
    private var pending: State? = null
    var tick = 0

    init {
        states[initial_state.name] = initial_state
        current.tick = 0
        current.onEnter()
    }

    fun add(s: State): State { states[s.name] = s; return s }

    fun switch(s: State) { pending = s }

    fun switch(name: String) { pending = states[name] }

    private fun performSwitch() {
        current.onExit()
        current = pending!!
        pending = null
        current.tick = 0
        current.onEnter()
    }

    fun update() {
        tick++
        if (pending != null) performSwitch()
        current.tick++
        if (current.wait > 0) current.wait--
        else current.onUpdate()
    }
}
