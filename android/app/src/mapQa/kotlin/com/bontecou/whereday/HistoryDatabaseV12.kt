package com.bontecou.whereday

/** Generated from data/schemas/com.bontecou.whereday.data.HistoryDatabase/12.json (Room's version 12 createSql, indices and views). QA-only. */
internal object HistoryDatabaseV12 {
    const val IDENTITY_HASH="5b11ec49f4b1f99889bf6ea30128e98e"
    val statements=listOf(
        """CREATE TABLE IF NOT EXISTS `points` (`sessionId` TEXT, `value_id` TEXT NOT NULL, `value_coordinate` TEXT NOT NULL, `value_time` INTEGER NOT NULL, `value_accuracy` REAL NOT NULL, `value_altitude` REAL, `value_speed` REAL, `value_outlier` INTEGER NOT NULL, `value_countryCode` TEXT, `value_timeZone` TEXT, `value_countryResolutionAttemptedAt` INTEGER, PRIMARY KEY(`value_id`))""",
        """CREATE INDEX IF NOT EXISTS `index_points_value_time` ON `points` (`value_time`)""",
        """CREATE INDEX IF NOT EXISTS `index_points_sessionId` ON `points` (`sessionId`)""",
        """CREATE INDEX IF NOT EXISTS `index_points_value_time_value_id` ON `points` (`value_time`, `value_id`)""",
        """CREATE INDEX IF NOT EXISTS `index_points_sessionId_value_time_value_id` ON `points` (`sessionId`, `value_time`, `value_id`)""",
        """CREATE TABLE IF NOT EXISTS `visits` (`value_id` TEXT NOT NULL, `value_coordinate` TEXT NOT NULL, `value_arrivedAt` INTEGER NOT NULL, `value_departedAt` INTEGER, `value_name` TEXT, `value_address` TEXT, `value_notes` TEXT, `value_source` TEXT NOT NULL, `value_confirmation` TEXT NOT NULL, `value_originalCoordinate` TEXT, `value_originalName` TEXT, `value_originalAddress` TEXT, `value_detectedCoordinate` TEXT, `value_detectedName` TEXT, `value_detectedAddress` TEXT, `value_confirmedAt` INTEGER, `value_updatedAt` INTEGER, `value_placeSource` TEXT, `value_placeDistanceMeters` REAL, `value_countryCode` TEXT, `value_timeZone` TEXT, `value_departureInferred` INTEGER NOT NULL, `value_countryResolutionAttemptedAt` INTEGER, PRIMARY KEY(`value_id`))""",
        """CREATE INDEX IF NOT EXISTS `index_visits_value_arrivedAt` ON `visits` (`value_arrivedAt`)""",
        """CREATE INDEX IF NOT EXISTS `index_visits_value_departedAt` ON `visits` (`value_departedAt`)""",
        """CREATE TABLE IF NOT EXISTS `sessions` (`value_id` TEXT NOT NULL, `value_startedAt` INTEGER NOT NULL, `value_endedAt` INTEGER, `value_name` TEXT, `value_notes` TEXT, PRIMARY KEY(`value_id`))""",
        """CREATE INDEX IF NOT EXISTS `index_sessions_value_startedAt` ON `sessions` (`value_startedAt`)""",
        """CREATE TABLE IF NOT EXISTS `places` (`value_id` TEXT NOT NULL, `value_name` TEXT NOT NULL, `value_coordinate` TEXT NOT NULL, `value_address` TEXT, `value_radius` REAL NOT NULL, PRIMARY KEY(`value_id`))""",
        """CREATE TABLE IF NOT EXISTS `country_stays` (`value_id` TEXT NOT NULL, `value_countryCode` TEXT NOT NULL, `value_firstDay` TEXT NOT NULL, `value_lastDay` TEXT NOT NULL, PRIMARY KEY(`value_id`))""",
        """CREATE TABLE IF NOT EXISTS `recording` (`id` INTEGER NOT NULL, `requested` INTEGER NOT NULL, `sessionId` TEXT, `deadline` INTEGER, `lastFix` INTEGER, `interruption` TEXT, `startedBootCount` INTEGER, PRIMARY KEY(`id`))""",
        """CREATE TABLE IF NOT EXISTS `visit_monitoring` (`id` INTEGER NOT NULL, `requested` INTEGER NOT NULL, `generation` TEXT, `startedAt` INTEGER, `lastFix` INTEGER, `interruption` TEXT, `startedBootCount` INTEGER, `recent_coordinate` TEXT, `recent_time` INTEGER, `recent_accuracy` REAL, `previous_coordinate` TEXT, `previous_time` INTEGER, `previous_accuracy` REAL, PRIMARY KEY(`id`))""",
        """CREATE TABLE IF NOT EXISTS `dwell` (`id` INTEGER NOT NULL, `state_anchor` TEXT, `state_candidateSince` INTEGER, `state_lastTime` INTEGER, `state_visitId` TEXT, `state_departureSince` INTEGER, `state_nextAnchor` TEXT, `state_nextCandidateSince` INTEGER, PRIMARY KEY(`id`))""",
        """CREATE TABLE IF NOT EXISTS `photo_moments` (`uri` TEXT NOT NULL, `capturedAt` INTEGER NOT NULL, `coordinate` TEXT NOT NULL, `coordinateSource` TEXT NOT NULL, `lastSyncedAt` INTEGER NOT NULL, PRIMARY KEY(`uri`))""",
        """CREATE INDEX IF NOT EXISTS `index_photo_moments_capturedAt` ON `photo_moments` (`capturedAt`)""",
        """CREATE INDEX IF NOT EXISTS `index_photo_moments_capturedAt_uri` ON `photo_moments` (`capturedAt`, `uri`)""",
        """CREATE TABLE IF NOT EXISTS `photo_assets` (`uri` TEXT NOT NULL, `capturedAt` INTEGER, `gps` TEXT, `selected` INTEGER NOT NULL, `available` INTEGER NOT NULL, `lastCheckedAt` INTEGER NOT NULL, `identity` TEXT, PRIMARY KEY(`uri`))""",
        """CREATE INDEX IF NOT EXISTS `index_photo_assets_capturedAt_uri` ON `photo_assets` (`capturedAt`, `uri`)""",
        """CREATE INDEX IF NOT EXISTS `index_photo_assets_identity_available_selected_uri` ON `photo_assets` (`identity`, `available`, `selected`, `uri`)""",
        """CREATE TABLE IF NOT EXISTS `export_runs` (`occurrence` TEXT NOT NULL, `destination` TEXT NOT NULL, `fireAt` INTEGER NOT NULL, `state` TEXT NOT NULL, `completedAt` INTEGER, `cursor` INTEGER, `error` TEXT, PRIMARY KEY(`occurrence`))""",
        """CREATE TABLE IF NOT EXISTS `webhook_outbox` (`id` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `payload` TEXT NOT NULL, `attempts` INTEGER NOT NULL, `nextAttempt` INTEGER, PRIMARY KEY(`id`))""",
        """CREATE INDEX IF NOT EXISTS `index_webhook_outbox_createdAt` ON `webhook_outbox` (`createdAt`)""",
        """CREATE TABLE IF NOT EXISTS `country_lookup_cache` (`coordinate` TEXT NOT NULL, `countryCode` TEXT NOT NULL, `timeZone` TEXT NOT NULL, `version` TEXT NOT NULL, PRIMARY KEY(`coordinate`))""",
        """CREATE TABLE IF NOT EXISTS `country_analysis` (`id` INTEGER NOT NULL, `runId` TEXT NOT NULL, `nextLookupAt` INTEGER NOT NULL, PRIMARY KEY(`id`))""",
        """CREATE TABLE IF NOT EXISTS `webhook_policy` (`id` INTEGER NOT NULL, `revision` TEXT NOT NULL, `enabled` INTEGER NOT NULL, `capture` INTEGER NOT NULL, `includeOutliers` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, `lastSuccess` INTEGER, `lastStatus` INTEGER, PRIMARY KEY(`id`))""",
        """CREATE TABLE IF NOT EXISTS `webhook_batches` (`id` TEXT NOT NULL, `revision` TEXT NOT NULL, `createdAt` INTEGER NOT NULL, `pointCount` INTEGER NOT NULL, `kind` TEXT NOT NULL, `visitCount` INTEGER NOT NULL, `bodyId` TEXT, `bodyFormat` TEXT, `bodyBytes` INTEGER, `bodySha256` TEXT, `attempts` INTEGER NOT NULL, `nextAttempt` INTEGER, `stopped` INTEGER NOT NULL, `attemptToken` TEXT, `leaseUntil` INTEGER, `lastStatus` INTEGER, PRIMARY KEY(`id`))""",
        """CREATE INDEX IF NOT EXISTS `index_webhook_batches_revision_createdAt_id` ON `webhook_batches` (`revision`, `createdAt`, `id`)""",
        """CREATE INDEX IF NOT EXISTS `index_webhook_batches_bodyId` ON `webhook_batches` (`bodyId`)""",
        """CREATE TABLE IF NOT EXISTS `webhook_points` (`revision` TEXT NOT NULL, `queuedAt` INTEGER NOT NULL, `batchId` TEXT, `value_id` TEXT NOT NULL, `value_coordinate` TEXT NOT NULL, `value_time` INTEGER NOT NULL, `value_accuracy` REAL NOT NULL, `value_altitude` REAL, `value_speed` REAL, `value_outlier` INTEGER NOT NULL, `value_countryCode` TEXT, `value_timeZone` TEXT, `value_countryResolutionAttemptedAt` INTEGER, PRIMARY KEY(`revision`, `value_id`), FOREIGN KEY(`batchId`) REFERENCES `webhook_batches`(`id`) ON UPDATE NO ACTION ON DELETE CASCADE )""",
        """CREATE INDEX IF NOT EXISTS `index_webhook_points_revision_batchId_value_time_value_id` ON `webhook_points` (`revision`, `batchId`, `value_time`, `value_id`)""",
        """CREATE INDEX IF NOT EXISTS `index_webhook_points_batchId_value_time_value_id` ON `webhook_points` (`batchId`, `value_time`, `value_id`)""",
        """CREATE VIEW `visible_photo_assets` AS SELECT a.* FROM photo_assets a WHERE a.identity IS NULL OR NOT EXISTS (SELECT 1 FROM photo_assets b WHERE b.identity=a.identity AND ((b.available*8+(b.capturedAt IS NOT NULL)*4+(b.gps IS NOT NULL)*2+b.selected)>(a.available*8+(a.capturedAt IS NOT NULL)*4+(a.gps IS NOT NULL)*2+a.selected) OR ((b.available*8+(b.capturedAt IS NOT NULL)*4+(b.gps IS NOT NULL)*2+b.selected)=(a.available*8+(a.capturedAt IS NOT NULL)*4+(a.gps IS NOT NULL)*2+a.selected) AND b.uri<a.uri)))"""
    )
}
