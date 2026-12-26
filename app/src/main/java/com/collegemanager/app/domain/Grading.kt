package com.collegemanager.app.domain

import com.collegemanager.app.data.Marks
import com.collegemanager.app.data.Subject
import kotlin.math.ceil

/**
 * Grade-point scale (10-point system):
 *   >=90 -> 10 (A+), >=80 -> 9 (A), >=70 -> 8 (B+), >=60 -> 7 (B),
 *   >=50 -> 6 (C), >=40 -> 5 (D), else 4 (E)
 */
object Grading {

    fun gradePoint(percentage: Double): Double = when {
        percentage >= 90 -> 10.0
        percentage >= 80 -> 9.0
        percentage >= 70 -> 8.0
        percentage >= 60 -> 7.0
        percentage >= 50 -> 6.0
        percentage >= 40 -> 5.0
        else -> 4.0
    }

    fun gradeLabel(percentage: Double): String = when {
        percentage >= 90 -> "A+"
        percentage >= 80 -> "A"
        percentage >= 70 -> "B+"
        percentage >= 60 -> "B"
        percentage >= 50 -> "C"
        percentage >= 40 -> "D"
        else -> "E"
    }

    fun gradeLabelForGp(gp: Double): String = when {
        gp >= 10 -> "A+"
        gp >= 9 -> "A"
        gp >= 8 -> "B+"
        gp >= 7 -> "B"
        gp >= 6 -> "C"
        gp >= 5 -> "D"
        else -> "E"
    }

    /** Minimum percentage needed to reach a target grade point. */
    private fun minPercentageForGradePoint(gp: Double): Double = when {
        gp >= 10 -> 90.0
        gp >= 9 -> 80.0
        gp >= 8 -> 70.0
        gp >= 7 -> 60.0
        gp >= 6 -> 50.0
        gp >= 5 -> 40.0
        else -> 0.0
    }

    /** Sum of entered non-final components (max 40: CT1+CT2+IA or combined internals). */
    fun nonFinalTotal(m: Marks): Int {
        if (m.internalsCombined >= 0) return m.internalsCombined
        var t = 0
        if (m.ct1 >= 0) t += m.ct1
        if (m.ct2 >= 0) t += m.ct2
        if (m.internalAssessment >= 0) t += m.internalAssessment
        return t
    }

    fun hasAnyMarks(m: Marks): Boolean =
        m.ct1 >= 0 || m.ct2 >= 0 || m.internalAssessment >= 0 ||
            m.internalsCombined >= 0 || m.finalExam >= 0 || m.directTotal >= 0

    /**
     * Direct (Out of 100) mode: the stored total is already a percentage.
     * Returns the percentage, or null when the subject isn't in direct mode.
     */
    fun directPercentage(m: Marks): Double? =
        if (m.directTotal >= 0) m.directTotal.toDouble() else null

    /** Max possible non-final marks (CT1+CT2+IA or combined internals). */
    const val NON_FINAL_MAX = 40

    /** Total possible marks given a configurable final-exam maximum. */
    fun totalMax(finalMax: Int = Marks.MAX_FINAL): Int = NON_FINAL_MAX + finalMax

    /** Marks needed in the final to reach [targetPercentage] overall. */
    fun finalMarksNeeded(
        m: Marks,
        targetPercentage: Double,
        finalMax: Int = Marks.MAX_FINAL
    ): Int? {
        if (m.finalExam >= 0) return null // final already scored
        val tm = totalMax(finalMax)
        val earned = nonFinalTotal(m)
        val neededTotal = targetPercentage / 100.0 * tm
        val finalNeeded = neededTotal - earned
        return when {
            finalNeeded <= 0 -> 0
            finalNeeded > finalMax -> null // impossible
            else -> ceil(finalNeeded).toInt()
        }
    }

    @androidx.compose.runtime.Immutable
    data class SubjectPrediction(
        val subject: Subject,
        val marks: Marks,
        val currentPercentage: Double?,
        val currentGradePoint: Double?,
        val neededForA: Int?,      // marks in final for >=80%
        val neededForAPlus: Int?,  // marks in final for >=90%
        val neededForTargetCgpa: Int?,
        val achievable: Boolean,
        val isDirect: Boolean = false
    )

    @androidx.compose.runtime.Immutable
    data class CgpaResult(
        val cgpa: Double,
        val totalCredits: Int,
        val predictions: List<SubjectPrediction>
    )

    /**
     * Computes the marks needed in the final exam of each subject so that the
     * credit-weighted CGPA reaches [targetCgpa].
     *
     * Strategy: pick a per-subject percentage threshold P such that gradePoint(P)
     * is the smallest grade point >= targetCgpa mapped to the scale. Then each
     * subject needs enough final marks to reach P. If a subject already exceeds
     * P it needs 0.
     */
    fun predict(
        targetCgpa: Double,
        subjects: List<Subject>,
        marksList: List<Marks>,
        finalMax: Int = Marks.MAX_FINAL
    ): CgpaResult {
        val tm = totalMax(finalMax)
        val marksBySubject = marksList.associateBy { it.subjectId }
        val tracked = subjects.filter { marksBySubject[it.id]?.let { m -> hasAnyMarks(m) } == true }

        // Determine the grade point required: smallest gp >= targetCgpa
        val requiredGp = (kotlin.math.ceil(targetCgpa * 2) / 2.0).coerceIn(4.0, 10.0)
        val thresholdPct = minPercentageForGradePoint(requiredGp)

        val predictions = tracked.map { subject ->
            val m = marksBySubject.getValue(subject.id)
            val direct = directPercentage(m)
            val finalScored = m.finalExam >= 0
            val currentPct = direct ?: if (hasAnyMarks(m) && (nonFinalTotal(m) > 0 || finalScored)) {
                (nonFinalTotal(m) + if (finalScored) m.finalExam else 0) * 100.0 / tm
            } else null
            SubjectPrediction(
                subject = subject,
                marks = m,
                currentPercentage = currentPct,
                currentGradePoint = currentPct?.let { gradePoint(it) },
                neededForA = if (direct != null) null else finalMarksNeeded(m, 80.0, finalMax),
                neededForAPlus = if (direct != null) null else finalMarksNeeded(m, 90.0, finalMax),
                neededForTargetCgpa = if (direct != null) null else finalMarksNeeded(m, thresholdPct, finalMax),
                achievable = true,
                isDirect = direct != null
            )
        }

        // Projected CGPA if every subject reaches its needed-for-target marks
        // (subjects with final already scored use the actual score).
        var weightedSum = 0.0
        var totalCredits = 0
        subjects.forEach { subject ->
            val m = marksBySubject[subject.id] ?: return@forEach
            if (!hasAnyMarks(m)) return@forEach
            val direct = directPercentage(m)
            if (direct != null) {
                weightedSum += gradePoint(direct) * subject.credits
                totalCredits += subject.credits
                return@forEach
            }
            val earned = nonFinalTotal(m)
            val finalScore = when {
                m.finalExam >= 0 -> m.finalExam
                else -> {
                    val need = finalMarksNeeded(m, thresholdPct, finalMax)
                    if (need == null) finalMax else need
                }
            }
            val pct = (earned + finalScore) * 100.0 / tm
            weightedSum += gradePoint(pct) * subject.credits
            totalCredits += subject.credits
        }
        val cgpa = if (totalCredits > 0) weightedSum / totalCredits else 0.0
        return CgpaResult(cgpa, totalCredits, predictions)
    }
}
