package com.dishanhai.uge

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class NexusRouterTest {
    private val home = NexusRouter.Visit(NexusRoute.Home, "home focus")
    private val archive = NexusRouter.Visit(
        NexusRoute.Archive(GuideDestination(GuideId.parse("gt_shanhai:star_lifter"), "operations")), "chapter offset"
    )
    private val organization = NexusRouter.Visit(NexusRoute.Organization("stellar_engineering"), "selected department")

    @Test
    fun `back and forward carry the saved context between workspaces`() {
        val router = NexusRouter<String>()
        router.opened(home, archive.route)
        router.opened(archive, organization.route)
        assertEquals(listOf(home.route, archive.route, organization.route), router.explored(organization.route))
        assertEquals(archive, router.traverse(true, organization) { true })
        assertEquals(home, router.traverse(true, archive) { true })
        assertEquals(archive, router.traverse(false, home) { true })
        assertEquals(organization, router.traverse(false, archive) { true })
        assertNull(router.traverse(false, organization) { true })
    }

    @Test
    fun `a projection and its own text anchor have distinct history entries`() {
        val router = NexusRouter<String>()
        val document = archive.route as NexusRoute.Archive
        val projection = NexusRouter.Visit(document.copy(projection = true), "projection")
        router.opened(projection, document)
        router.opened(archive, document)
        assertEquals(projection, router.traverse(true, archive) { true })
        assertEquals(archive, router.traverse(false, projection) { true })
    }

    @Test
    fun `a superseded destination is skipped and a fresh link branches the trail`() {
        val router = NexusRouter<String>()
        router.opened(home, archive.route)
        router.opened(archive, organization.route)
        assertEquals(home, router.traverse(true, organization) { it != archive.route })
        assertTrue(router.canGoForward)
        router.opened(home, home.route)
        assertTrue(router.canGoForward)
        router.opened(home, NexusRoute.Personal)
        assertFalse(router.canGoForward)
        assertEquals(listOf(home.route, NexusRoute.Personal), router.explored(NexusRoute.Personal))
    }

    @Test
    fun `rapid jumps keep a bounded path of stable destinations`() {
        val router = NexusRouter<Int>()
        for (value in 0..255) {
            router.opened(NexusRouter.Visit(NexusRoute.Records(value.toLong()), value),
                NexusRoute.Records(value.toLong() + 1))
        }
        val path = router.explored(NexusRoute.Records(256))
        assertEquals(129, path.size)
        assertEquals(NexusRoute.Records(128), path.first())
        assertEquals(NexusRoute.Records(256), path.last())
    }
}
