package ua.zt.zturozklad.data.remote

import ua.zt.zturozklad.domain.model.ScheduleSnapshot

/**
 * Абстракція джерела даних розкладу.
 * У v1 реалізована через прямий вхід у cabinet.ztu.edu.ua.
 * У майбутніх версіях дозволяє підключити віддалений сервер моніторингу або rozklad.ztu.edu.ua без зміни UI та кешу.
 */
interface ScheduleDataSource {
    suspend fun loginAndFetch(username: String, password: String): ScheduleSnapshot
    suspend fun fetchLatest(): ScheduleSnapshot
}

class InvalidCredentialsException(message: String) : Exception(message)
class NotAuthenticatedException(message: String = "Потрібен вхід у кабінет") : Exception(message)
class ScheduleParseException(message: String) : Exception(message)
