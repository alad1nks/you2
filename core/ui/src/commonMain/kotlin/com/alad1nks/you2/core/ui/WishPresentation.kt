package com.alad1nks.you2.core.ui

import androidx.compose.runtime.Composable
import com.alad1nks.you2.core.model.DateStatus
import com.alad1nks.you2.core.model.WishCategory
import com.alad1nks.you2.core.model.WishDates
import com.alad1nks.you2.core.model.status
import com.alad1nks.you2.feature.designsystem.components.DateBadge
import com.alad1nks.you2.feature.designsystem.components.StatusTone
import com.alad1nks.you2.resources.generated.Res
import com.alad1nks.you2.resources.generated.adventures
import com.alad1nks.you2.resources.generated.category_adventures
import com.alad1nks.you2.resources.generated.category_movies
import com.alad1nks.you2.resources.generated.category_other
import com.alad1nks.you2.resources.generated.category_plans
import com.alad1nks.you2.resources.generated.category_presents
import com.alad1nks.you2.resources.generated.category_tv_series
import com.alad1nks.you2.resources.generated.date_range
import com.alad1nks.you2.resources.generated.due_today
import com.alad1nks.you2.resources.generated.ended
import com.alad1nks.you2.resources.generated.formatted_date
import com.alad1nks.you2.resources.generated.in_progress
import com.alad1nks.you2.resources.generated.movies
import com.alad1nks.you2.resources.generated.no_date
import com.alad1nks.you2.resources.generated.other
import com.alad1nks.you2.resources.generated.overdue
import com.alad1nks.you2.resources.generated.plans
import com.alad1nks.you2.resources.generated.presents
import com.alad1nks.you2.resources.generated.same_month_range
import com.alad1nks.you2.resources.generated.short_months
import com.alad1nks.you2.resources.generated.tv_series
import com.alad1nks.you2.resources.generated.upcoming_deadline
import com.alad1nks.you2.resources.generated.upcoming_range
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringArrayResource
import org.jetbrains.compose.resources.stringResource

val WishCategory.label: StringResource
    get() =
        when (this) {
            WishCategory.ADVENTURES -> Res.string.adventures
            WishCategory.PRESENTS -> Res.string.presents
            WishCategory.PLANS -> Res.string.plans
            WishCategory.MOVIES -> Res.string.movies
            WishCategory.TV_SERIES -> Res.string.tv_series
            WishCategory.OTHER -> Res.string.other
        }

val WishCategory.image: DrawableResource
    get() =
        when (this) {
            WishCategory.ADVENTURES -> Res.drawable.category_adventures
            WishCategory.PRESENTS -> Res.drawable.category_presents
            WishCategory.PLANS -> Res.drawable.category_plans
            WishCategory.MOVIES -> Res.drawable.category_movies
            WishCategory.TV_SERIES -> Res.drawable.category_tv_series
            WishCategory.OTHER -> Res.drawable.category_other
        }

@Composable
fun WishDateBadge(dates: WishDates, today: LocalDate) {
    val status = dates.status(today)
    if (status == DateStatus.NONE) return
    val date =
        when (dates) {
            WishDates.NoDate -> {
                ""
            }

            is WishDates.Deadline -> {
                wishDateText(dates.date)
            }

            is WishDates.Range -> {
                if (dates.start.year == dates.end.year && dates.start.month == dates.end.month) {
                    stringResource(
                        Res.string.same_month_range,
                        dates.start.day,
                        dates.end.day,
                        stringArrayResource(Res.array.short_months).getOrNull(dates.start.month.ordinal).orEmpty(),
                        dates.start.year,
                    )
                } else {
                    stringResource(Res.string.date_range, wishDateText(dates.start), wishDateText(dates.end))
                }
            }
        }
    val label =
        when (status) {
            DateStatus.NONE -> Res.string.no_date
            DateStatus.UPCOMING_DEADLINE -> Res.string.upcoming_deadline
            DateStatus.TODAY -> Res.string.due_today
            DateStatus.OVERDUE -> Res.string.overdue
            DateStatus.UPCOMING_RANGE -> Res.string.upcoming_range
            DateStatus.IN_PROGRESS -> Res.string.in_progress
            DateStatus.ENDED -> Res.string.ended
        }
    DateBadge(
        stringResource(label, date),
        when (status) {
            DateStatus.OVERDUE, DateStatus.ENDED -> StatusTone.ERROR
            DateStatus.TODAY -> StatusTone.TODAY
            DateStatus.IN_PROGRESS -> StatusTone.ACTIVE
            else -> StatusTone.NEUTRAL
        },
    )
}

@Composable
fun wishDateText(date: LocalDate): String =
    stringResource(
        Res.string.formatted_date,
        date.day,
        stringArrayResource(Res.array.short_months).getOrNull(date.month.ordinal).orEmpty(),
        date.year,
    )
