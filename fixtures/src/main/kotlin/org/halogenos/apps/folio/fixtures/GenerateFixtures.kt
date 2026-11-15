// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.fixtures

import kotlin.io.path.Path

fun main(arguments: Array<String>) {
    InspectionFixtures(MediaTools()).generate(Path(arguments.single()))
}
