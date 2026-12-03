package com.disconnected.launcher.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppClassifierTest {

    private val classifier = AppClassifier(
        mapOf(
            "com.instagram.android" to AppCategory.ENTERTAINMENT,
            "com.whatsapp" to AppCategory.ESSENTIAL,
            "com.king.*" to AppCategory.ENTERTAINMENT,
            "com.king.tools.*" to AppCategory.ESSENTIAL,
        ),
    )

    private fun app(pkg: String, meta: MetadataCategory = MetadataCategory.UNDEFINED, role: Boolean = false) =
        AppSignals(pkg, meta, role)

    @Test
    fun `catalog classifies known apps`() {
        assertEquals(
            Classification(AppCategory.ENTERTAINMENT, ClassificationSource.CATALOG),
            classifier.classify(app("com.instagram.android")),
        )
        assertEquals(AppCategory.ESSENTIAL, classifier.classify(app("com.whatsapp")).category)
    }

    @Test
    fun `prefix rules match vendors and the longest prefix wins`() {
        assertEquals(AppCategory.ENTERTAINMENT, classifier.classify(app("com.king.candycrushsaga")).category)
        assertEquals(AppCategory.ESSENTIAL, classifier.classify(app("com.king.tools.helper")).category)
    }

    @Test
    fun `metadata is used when the catalog has no entry`() {
        val c = classifier.classify(app("org.example.game", MetadataCategory.GAME))
        assertEquals(Classification(AppCategory.ENTERTAINMENT, ClassificationSource.METADATA), c)
        assertEquals(AppCategory.ESSENTIAL, classifier.classify(app("org.example.nav", MetadataCategory.MAPS)).category)
    }

    @Test
    fun `core phone roles are always essential`() {
        val c = classifier.classify(app("com.vendor.dialer", MetadataCategory.SOCIAL, role = true))
        assertEquals(Classification(AppCategory.ESSENTIAL, ClassificationSource.SYSTEM_ROLE), c)
    }

    @Test
    fun `unknown apps are unclassified and restricted by default`() {
        val c = classifier.classify(app("org.example.unknown"))
        assertEquals(AppCategory.UNCLASSIFIED, c.category)
        assertTrue(c.isRestricted)
    }

    @Test
    fun `whitelist makes unclassified apps essential`() {
        val c = classifier.classify(app("org.example.bank"), whitelist = setOf("org.example.bank"))
        assertEquals(Classification(AppCategory.ESSENTIAL, ClassificationSource.USER_WHITELIST), c)
    }

    @Test
    fun `whitelist cannot override an entertainment classification`() {
        val viaCatalog = classifier.classify(app("com.instagram.android"), whitelist = setOf("com.instagram.android"))
        assertEquals(AppCategory.ENTERTAINMENT, viaCatalog.category)
        val viaMetadata = classifier.classify(app("org.x.game", MetadataCategory.GAME), whitelist = setOf("org.x.game"))
        assertEquals(AppCategory.ENTERTAINMENT, viaMetadata.category)
    }

    @Test
    fun `user can always restrict, even essential apps`() {
        val c = classifier.classify(app("com.whatsapp"), userRestricted = setOf("com.whatsapp"))
        assertEquals(ClassificationSource.USER_RESTRICTED, c.source)
        assertTrue(c.isRestricted)
    }
}
