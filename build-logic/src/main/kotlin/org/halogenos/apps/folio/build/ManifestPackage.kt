// SPDX-FileCopyrightText: The halogenOS Project
// SPDX-License-Identifier: Apache-2.0

package org.halogenos.apps.folio.build

import javax.xml.XMLConstants
import javax.xml.parsers.DocumentBuilderFactory
import org.gradle.api.GradleException
import org.gradle.api.Project

private const val PACKAGE_MANIFEST = "AndroidManifest.xml"
private const val PACKAGE_ATTRIBUTE = "package"

internal val Project.manifestPackage: String
    get() {
        val manifest = layout.projectDirectory.file(PACKAGE_MANIFEST)
        val contents = providers.fileContents(manifest).asBytes.orNull
            ?: throw GradleException("$path needs $PACKAGE_MANIFEST naming its package, shared with the Soong build")
        val parser = DocumentBuilderFactory.newInstance()
            .apply { setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true) }
            .newDocumentBuilder()
        return parser.parse(contents.inputStream()).documentElement.getAttribute(PACKAGE_ATTRIBUTE)
            .ifEmpty { throw GradleException("$PACKAGE_MANIFEST of $path does not name a package") }
    }
