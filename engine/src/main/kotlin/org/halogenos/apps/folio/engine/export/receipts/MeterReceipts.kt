// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.engine.export.receipts

import java.util.UUID
import org.halogenos.apps.folio.engine.export.progress.measurements
import org.halogenos.apps.folio.engine.export.run.MeasuredExport
import org.halogenos.apps.folio.engine.export.staged.TrackCodecs

fun MeasuredExport.toReceipt(id: UUID): TimingReceipt? = TimingReceipt.of(
    id = id,
    elapsed = elapsed,
    measurements = snapshot.measurements,
    restarts = snapshot.restarts,
    retries = snapshot.retries,
    codecs = codecs.map(TrackCodecs::toRecord),
)
