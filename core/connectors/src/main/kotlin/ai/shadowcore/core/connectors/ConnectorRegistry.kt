package ai.shadowcore.core.connectors

/** A connection to one external service (calendar, notes, web, ...). */
interface Connector {
    val id: String
    val displayName: String
    suspend fun send(payload: String): String
}

/** Keeps track of the connectors available to the assistant. */
class ConnectorRegistry {
    private val connectors = linkedMapOf<String, Connector>()

    fun register(connector: Connector) {
        connectors[connector.id] = connector
    }

    fun unregister(id: String) {
        connectors.remove(id)
    }

    fun byId(id: String): Connector? = connectors[id]

    fun all(): List<Connector> = connectors.values.toList()
}
