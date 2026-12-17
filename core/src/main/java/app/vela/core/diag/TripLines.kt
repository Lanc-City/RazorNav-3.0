package app.vela.core.diag

object TripLines {
    var sink: ((String, String) -> Unit)? = null

    fun add(tag: String, payload: String) {
        sink?.invoke(tag, payload)
    }
}
