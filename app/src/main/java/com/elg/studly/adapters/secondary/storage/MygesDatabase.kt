package com.elg.studly.adapters.secondary.storage

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration

internal val migration13To14 = Migration(13, 14) { database ->
    database.execSQL("ALTER TABLE projects ADD COLUMN minStudents INTEGER")
}

@Database(
    entities = [
        StudentProfileEntity::class,
        AgendaEventEntity::class,
        GradeEntity::class,
        AbsenceEntity::class,
        CourseEntity::class,
        ProjectEntity::class,
        ProjectGroupEntity::class,
        ProjectStepEntity::class,
        PracticalEntity::class,
        AcademicDocumentEntity::class,
        DirectoryPersonEntity::class,
        NewsEntity::class,
        StudentEventEntity::class
    ],
    version = 14,
    exportSchema = false
)
abstract class MygesDatabase : RoomDatabase() {
    abstract fun studentDao(): StudentDao
}
