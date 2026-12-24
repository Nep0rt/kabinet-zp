package ua.zt.zturozklad.domain.diff

import ua.zt.zturozklad.domain.model.GradeChange
import ua.zt.zturozklad.domain.model.SessionSnapshot

/**
 * Порівнює попередній і новий снапшот сесії, щоб виявляти нові або оновлені оцінки.
 */
object SessionDiffEngine {

    fun computeGradeChanges(
        oldSnapshot: SessionSnapshot,
        newSnapshot: SessionSnapshot
    ): List<GradeChange> {
        val oldMap = buildMap {
            oldSnapshot.semesters.forEach { sem ->
                sem.disciplines.forEach { d ->
                    put("${sem.label}|${d.examSheetId}|${d.name}", d)
                }
            }
        }

        val changes = mutableListOf<GradeChange>()
        newSnapshot.semesters.forEach { sem ->
            sem.disciplines.forEach { newItem ->
                val key = "${sem.label}|${newItem.examSheetId}|${newItem.name}"
                val oldItem = oldMap[key]
                val oldPts = oldItem?.pointsFinal
                val newPts = newItem.pointsFinal
                if (newPts != null && newPts != oldPts) {
                    changes.add(
                        GradeChange(
                            semesterLabel = sem.label,
                            disciplineName = newItem.name,
                            oldPoints = oldPts,
                            newPoints = newPts,
                            ectsGrade = newItem.ectsGrade,
                            nationalGrade = newItem.nationalGrade
                        )
                    )
                }
            }
        }
        return changes
    }
}
