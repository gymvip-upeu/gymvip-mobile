package com.gymvip.mobile.data.local

import app.cash.sqldelight.db.QueryResult
import app.cash.sqldelight.db.SqlDriver

/** JDBC previously omitted user_version. Upgrade those official databases without recreating them. */
fun prepareJdbcDatabase(driver: SqlDriver, isNew: Boolean) {
    if (isNew) {
        GymVipDatabase.Schema.create(driver)
    } else {
        val recorded = driver.executeQuery(null, "PRAGMA user_version", { cursor ->
            QueryResult.Value(if (cursor.next().value) cursor.getLong(0) ?: 0L else 0L)
        }, 0).value
        val version = if (recorded > 0L) recorded else driver.executeQuery(null,
            "SELECT count(*) FROM sqlite_master WHERE type = 'table' AND name = 'local_preference'", { cursor ->
                QueryResult.Value(if (cursor.next().value && cursor.getLong(0) == 1L) 2L else 1L)
            }, 0).value
        require(version <= GymVipDatabase.Schema.version) { "La base local requiere una versión más reciente de la app." }
        if (version < GymVipDatabase.Schema.version) GymVipDatabase.Schema.migrate(driver, version, GymVipDatabase.Schema.version)
    }
    driver.execute(null, "PRAGMA user_version = ${GymVipDatabase.Schema.version}", 0)
}
