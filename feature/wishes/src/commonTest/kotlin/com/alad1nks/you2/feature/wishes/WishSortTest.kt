package com.alad1nks.you2.feature.wishes

import com.alad1nks.you2.core.data.repository.DemoDateSource
import com.alad1nks.you2.core.data.repository.DemoSpace
import com.alad1nks.you2.core.data.repository.InMemoryWishesRepository
import com.alad1nks.you2.core.model.Completion
import com.alad1nks.you2.core.model.WishCategory
import com.alad1nks.you2.core.model.WishDates
import com.alad1nks.you2.core.model.WishDraft
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class WishSortTest {
    @Test
    fun sortsDatesWithUndatedLastAndExcludesCompletedWishes() {
        val initial = DemoSpace.create()
        val base = initial.active.first()
        val day = LocalDate(2026, 10, 28)
        val early = LocalDate(2026, 10, 20)
        val late = LocalDate(2026, 11, 1)
        val space =
            initial.copy(
                wishes =
                    listOf(
                        base.copy(
                            id = "undated",
                            createdOn = late,
                            content = base.content.copy(dates = WishDates.NoDate),
                        ),
                        base.copy(
                            id = "deadline",
                            createdOn = day,
                            content = base.content.copy(dates = WishDates.Deadline(day)),
                        ),
                        base.copy(
                            id = "range",
                            createdOn = early,
                            content = base.content.copy(dates = WishDates.Range(early, late)),
                        ),
                        base.copy(
                            id = "tie",
                            createdOn = day,
                            content = base.content.copy(dates = WishDates.Deadline(day)),
                        ),
                        base.copy(id = "completed", completion = Completion(day, base.authorId)),
                    ),
            )
        assertEquals(
            listOf("range", "deadline", "tie", "undated"),
            space.visibleWishes(null, WishSort.SOONEST).map { it.id },
        )
        assertEquals(
            listOf("undated", "deadline", "tie", "range"),
            space.visibleWishes(null, WishSort.NEWEST).map { it.id },
        )
        assertEquals(
            listOf("range", "deadline", "tie", "undated"),
            space.visibleWishes(null, WishSort.OLDEST).map { it.id },
        )
        WishSort.entries.forEach { sort ->
            assertEquals(emptyList(), space.visibleWishes(WishCategory.OTHER, sort))
            assertEquals(space.visibleWishes(null, sort), space.visibleWishes(base.content.category, sort))
        }
    }

    @Test
    fun wishesAreFilteredAndSortedIndependentlyOfRepositoryOrder() {
        val space = DemoSpace.create()
        val shuffled = space.copy(wishes = space.wishes.reversed())
        assertEquals(space.active, shuffled.visibleWishes(null))
        WishCategory.entries.forEach { category ->
            assertEquals(space.active.filter { it.content.category == category }, shuffled.visibleWishes(category))
        }
        assertTrue(space.copy(wishes = space.memories).visibleWishes(null).isEmpty())
        assertTrue(
            space.copy(wishes = space.active.filterNot { it.content.category == WishCategory.MOVIES })
                .visibleWishes(WishCategory.MOVIES).isEmpty(),
        )
        val repository = InMemoryWishesRepository(DemoDateSource)
        repository.create(WishDraft("First today", WishCategory.OTHER))
        val newest = repository.create(WishDraft("Second today", WishCategory.OTHER))
        assertEquals(newest, repository.space.value.visibleWishes(null).first().id)
    }
}
