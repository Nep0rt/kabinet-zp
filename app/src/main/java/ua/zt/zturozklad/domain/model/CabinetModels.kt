package ua.zt.zturozklad.domain.model

import kotlinx.serialization.Serializable

// === 1. СЕСІЯ ===

@Serializable
data class SessionPartScore(
    val name: String,
    val value: Double?,
    val min: Double?,
    val max: Double,
    val excluded: Boolean = false
)

@Serializable
data class SessionAgreement(
    val id: Long,
    val choiceType: Int // 1 = погоджено, 2 = йду на залік/екзамен
)

@Serializable
data class SessionDiscipline(
    val examSheetId: Long,
    val pointId: Long?,
    val name: String,
    val teachers: List<String>,
    val controlForm: String,
    val controlAbbr: String,
    val controlDate: String,
    val controlTime: String?,
    val pointsFinal: Double?,
    val maxPoints: Double = 100.0,
    val minPoints: Double = 60.0,
    val ectsGrade: String? = null,
    val nationalGrade: String? = null,
    val isFail: Boolean = false,
    val admitted: Boolean? = null,
    val admissionTitle: String? = null,
    val admissionTarget: String = "заліку",
    val twoPart: List<SessionPartScore> = emptyList(),
    val canAgree: Boolean = false,
    val isOpened: Boolean = false,
    val isExpired: Boolean = false,
    val agreement: SessionAgreement? = null,
    val hasOnlineTesting: Boolean = false
)

@Serializable
data class SessionSemester(
    val label: String,
    val disciplines: List<SessionDiscipline>
)

@Serializable
data class SessionSnapshot(
    val semesters: List<SessionSemester>,
    val syncedAtMillis: Long
)

@Serializable
data class GradeChange(
    val semesterLabel: String,
    val disciplineName: String,
    val oldPoints: Double?,
    val newPoints: Double?,
    val ectsGrade: String?,
    val nationalGrade: String?
)

// === 2. РОЗКЛАД СЕСІЇ ===

@Serializable
data class SessionScheduleEvent(
    val date: String,
    val time: String,
    val title: String,
    val controlType: String = "",
    val teacher: String = "",
    val location: String = ""
)

@Serializable
data class SessionScheduleSnapshot(
    val groupHeader: String,
    val eventsCount: Int,
    val emptyMessage: String?,
    val events: List<SessionScheduleEvent>,
    val syncedAtMillis: Long
)

// === 3. ОПЛАТА ===

@Serializable
data class FeeFact(
    val label: String,
    val value: String,
    val copyValue: String? = null
)

@Serializable
data class FeeRequisiteTile(
    val label: String,
    val value: String,
    val note: String? = null,
    val copyValue: String? = null,
    val isMonospace: Boolean = false
)

@Serializable
data class FeeHistoryItem(
    val title: String,
    val date: String,
    val amount: String,
    val isAccrued: Boolean
)

@Serializable
data class FeeTabData(
    val key: String, // "tuition" | "hostel"
    val title: String,
    val badgeText: String,
    val isOverpayment: Boolean,
    val isDebt: Boolean,
    val amountLabel: String,
    val amountValue: String,
    val updatedNote: String,
    val facts: List<FeeFact>,
    val copyAllText: String?,
    val requisites: List<FeeRequisiteTile>,
    val history: List<FeeHistoryItem>
)

@Serializable
data class FeeSnapshot(
    val tabs: List<FeeTabData>,
    val syncedAtMillis: Long
)

// === 4. ІНДИВІДУАЛЬНИЙ ПЛАН ===

@Serializable
data class PlanMetaItem(
    val label: String,
    val value: String
)

@Serializable
data class PlanDisciplineRow(
    val number: String,
    val name: String,
    val groupSection: String,
    val credits: String,
    val totalHours: String,
    val lectures: String,
    val practices: String,
    val labs: String,
    val selfStudy: String,
    val controlForm: String,
    val gradeText: String
)

@Serializable
data class PlanSemester(
    val title: String,
    val rows: List<PlanDisciplineRow>,
    val totalCredits: String = "",
    val totalHours: String = ""
)

@Serializable
data class IndividualPlanSnapshot(
    val title: String,
    val subtitle: String,
    val meta: List<PlanMetaItem>,
    val semesters: List<PlanSemester>,
    val pdfUrl: String?,
    val docxUrl: String?,
    val syncedAtMillis: Long
)

// === 5. МІЙ ДОГОВІР ===

@Serializable
data class ContractDocItem(
    val name: String,
    val pdfUrl: String?
)

@Serializable
data class ContractCard(
    val id: String,
    val title: String,
    val metadata: String,
    val status: String,
    val documents: List<ContractDocItem>
)

@Serializable
data class ContractSnapshot(
    val contracts: List<ContractCard>,
    val syncedAtMillis: Long
)

// === 6. РЕЗЕРВ+ ===

@Serializable
data class ReserveFieldRow(
    val label: String,
    val value: String
)

@Serializable
data class ReserveVersionRow(
    val number: String,
    val uploadedAt: String,
    val formedAt: String,
    val status: String,
    val comment: String,
    val downloadUrl: String?
)

@Serializable
data class ReservePlusSnapshot(
    val bannerTitle: String,
    val bannerDescription: String,
    val currentVersionTitle: String,
    val currentStatusBadge: String,
    val currentPdfUrl: String?,
    val fields: List<ReserveFieldRow>,
    val versions: List<ReserveVersionRow>,
    val canUpload: Boolean,
    val syncedAtMillis: Long
)
