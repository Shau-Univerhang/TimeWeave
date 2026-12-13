package com.team.learning

import com.team.learning.core.contract.*
import android.content.Context
import androidx.room.Room
import com.team.learning.core.data.*
import com.team.learning.feature.assessment.LocalAssessment
import com.team.learning.feature.bucket.SampleBucket
import com.team.learning.feature.coach.LocalCoach
import com.team.learning.feature.planner.LocalPlanner
import com.team.learning.feature.session.LocalSessions
import com.team.learning.testing.D01
import com.team.learning.testing.FixtureAi
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import java.time.Instant
import java.time.ZoneId

@Module
@InstallIn(SingletonComponent::class)
object Wiring {
    @Provides @Singleton fun store(@ApplicationContext context: Context): StudyStore =
        RoomStudyStore(Room.databaseBuilder(context, StudyDatabase::class.java, "d01.db").build())
    @Provides fun lesson(): Lesson = D01.lesson
    @Provides @Singleton fun ai() = FixtureAi(D01.lesson)
    @Provides fun bucket(store: StudyStore, lesson: Lesson, ai: FixtureAi): Bucket = SampleBucket(store, lesson, ai)
    @Provides fun planner(store: StudyStore, lesson: Lesson) = LocalPlanner(store, lesson)
    @Provides fun plans(local: LocalPlanner): Planner = local
    @Provides fun coach(store: StudyStore, lesson: Lesson): Coach = LocalCoach(store, lesson)
    @Provides fun assessment(store: StudyStore): Assessment = LocalAssessment(store, D01)
    @Provides @Singleton fun clock() = DemoClock()
    @Provides fun sessions(store: StudyStore, planner: LocalPlanner, clock: DemoClock): Sessions =
        LocalSessions(store, clock, planner::afterSession)
}

class DemoClock : StudyClock {
    var at = D01.lesson.start
    override fun now() = at
    fun evening(planned: Long) {
        val time = Instant.ofEpochMilli(planned).atZone(ZoneId.of(D01.lesson.zone))
        at = maxOf(planned, time.withHour(20).withMinute(10).toInstant().toEpochMilli())
    }
}
