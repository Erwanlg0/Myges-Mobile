package com.elg.studly.adapters.secondary.storage

internal data class EntitySyncPlan<T>(
    val upserts: List<T>,
    val deletes: List<T>
)

internal fun <T, K> entitySyncPlan(
    current: List<T>,
    incoming: List<T>,
    key: (T) -> K
): EntitySyncPlan<T> {
    if (current.isEmpty()) return EntitySyncPlan(incoming, emptyList())
    if (incoming.isEmpty()) return EntitySyncPlan(emptyList(), current)
    return entitySyncPlan(current, incoming, key, current.associateBy(key))
}

internal fun <T, K> entitySyncPlan(
    current: List<T>,
    incoming: List<T>,
    key: (T) -> K,
    currentByKey: Map<K, T>
): EntitySyncPlan<T> {
    val incomingKeys = incoming.mapTo(HashSet(incoming.size), key)
    return EntitySyncPlan(
        upserts = incoming.filter { entity -> currentByKey[key(entity)] != entity },
        deletes = current.filter { entity -> key(entity) !in incomingKeys }
    )
}
