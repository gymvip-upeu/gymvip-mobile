package com.gymvip.mobile.features.training

import com.gymvip.mobile.data.remote.api.GymVipHttpClient

/** Legacy snapshots have no verified origin and must be refreshed before reuse. */
internal fun trainingSnapshotKey(resource: String, origin: String = GymVipHttpClient.baseUrl): String =
    "training_${resource}_snapshot_v2:$origin"
