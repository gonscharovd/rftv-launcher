package com.rftv.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class TvManagerReferenceIndexTest {
    @Test
    fun profilesAreIndexedByPackageInSourceOrder() {
        val first = profile(
            id = "first",
            title = "Model A",
            packages = listOf(reference("com.example.shared", "First description"))
        )
        val second = profile(
            id = "second",
            title = "Model B",
            packages = listOf(
                reference("com.example.shared", "Second description"),
                reference("com.example.onlyb", "Only B")
            )
        )

        val index = TvManagerReferenceIndex.profilesByPackage(listOf(first, second))

        assertEquals(
            listOf("Model A", "Model B"),
            index["com.example.shared"]?.map { it.title }
        )
        assertEquals("First description", index["com.example.shared"]?.first()?.packages?.first()?.description)
        assertEquals(listOf("Model B"), index["com.example.onlyb"]?.map { it.title })
    }

    @Test
    fun packageNamesAreCollectedOnlyFromProvidedProfiles() {
        val first = profile(
            id = "first",
            title = "Model A",
            packages = listOf(reference("com.example.one", "One"))
        )
        val second = profile(
            id = "second",
            title = "Model B",
            packages = listOf(reference("com.example.two", "Two"))
        )

        assertEquals(
            setOf("com.example.one"),
            TvManagerReferenceIndex.profilesByPackage(listOf(first)).keys
        )
        assertEquals(
            setOf("com.example.one", "com.example.two", "com.example.keep"),
            TvManagerReferenceIndex.profilesByPackage(listOf(first, second.copy(keepPackages = setOf("com.example.keep")))).keys
        )
    }

    @Test
    fun mergeKeepsCuratedSberProfilesAndDeduplicatesById() {
        val generated = profile(
            id = "generated-model",
            title = "Generated model",
            packages = listOf(reference("com.example.generated", "Generated"))
        )
        val sberAt30a6 = profile(
            id = "sber-at30a6",
            title = "Sber Salute TV 43",
            packages = listOf(reference("ru.sberdevices.music", "Sber music"))
        )
        val sberPb766 = profile(
            id = "sber-pb766",
            title = "Sber Salute TV 32",
            packages = listOf(reference("ru.sberdevices.rcfupdater", "Remote updater"))
        )

        val merged = CleanYourTvReferenceDatabase.mergeProfiles(
            listOf(
                listOf(generated),
                listOf(sberAt30a6, sberPb766, generated)
            )
        )

        assertEquals(
            listOf("generated-model", "sber-at30a6", "sber-pb766"),
            merged.map { it.id }
        )
    }

    private fun profile(
        id: String,
        title: String,
        packages: List<CleanYourTvReferenceDatabase.PackageReference>
    ) = CleanYourTvReferenceDatabase.ProfileReference(
        id = id,
        title = title,
        manufacturer = "Acme",
        model = title,
        board = null,
        firmware = null,
        android = "Android TV",
        source = "test",
        packages = packages
    )

    private fun reference(
        packageName: String,
        description: String
    ) = CleanYourTvReferenceDatabase.PackageReference(
        packageName = packageName,
        label = packageName,
        group = "Test",
        description = description,
        observedRisk = "Unknown"
    )
}
