package org.pyfold.yoloclass

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.LocalDate

/** A mistake whose text is meant for the person. */
class Trouble(text: String, val login: Boolean = false, val code: Int = 0) : IOException(text)

/** Talks only to bilimclass.kz and says honestly who it is. */
object Api {
    const val HOME = "https://www.bilimclass.kz/"
    private const val HOST = "https://api.bilimclass.kz"
    private const val JOURNAL = "https://journal-service.bilimclass.kz"
    private const val PAST = "https://journal-service-past.bilimclass.kz"

    private fun get(address: String, args: List<Pair<String, String>>, headers: Map<String, String>): JSONObject {
        val query = args.filter { it.second.isNotBlank() }.joinToString("&") { it.first + "=" + URLEncoder.encode(it.second, "UTF-8") }
        val c = URL("$address?$query").openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 12_000
            c.readTimeout = 20_000
            c.instanceFollowRedirects = false
            c.setRequestProperty("Accept", "application/json")
            c.setRequestProperty("User-Agent", "YoloClass/${BuildConfig.VERSION_NAME} (Android)")
            c.setRequestProperty("x-localization", if (Prefs.kazakh) "kk" else "ru")
            for ((k, v) in headers) c.setRequestProperty(k, v)
            val code = try { c.responseCode } catch (e: IOException) { throw Trouble("Нет связи с BilimClass") }
            val body = try { (if (code < 400) c.inputStream else c.errorStream)?.use { it.readBytes().decodeToString() }.orEmpty() } catch (e: IOException) { throw Trouble("Связь с BilimClass прервалась") }
            when {
                code == 401 -> throw Trouble("Вход устарел, войди ещё раз", login = true, code = code)
                code == 403 -> throw Trouble("BilimClass сейчас не пускает приложение. Попробуй позже или открой сайт", code = code)
                code == 429 -> throw Trouble("Слишком много запросов, подожди пару минут", code = code)
                code >= 500 -> throw Trouble("BilimClass не отвечает, ошибка $code", code = code)
                code !in 200..299 -> throw Trouble("BilimClass ответил ошибкой $code", code = code)
            }
            return try { if (body.trimStart().startsWith("[")) JSONObject().put("data", JSONArray(body)) else JSONObject(body) } catch (_: JSONException) { throw Trouble("BilimClass прислал что-то непонятное") }
        } finally {
            c.disconnect()
        }
    }

    private fun head(a: Account) = mapOf("Authorization" to "Bearer ${a.token}", "x-school-id" to a.pupil.schoolId)

    /** Parents have the same pages under another address; what is missing there is looked for under the common one. */
    private fun office(a: Account, path: String, vararg more: Pair<String, String>): JSONObject {
        val p = a.pupil
        val args = listOf("schoolId" to p.schoolId, "eduYear" to a.year.toString(), "groupId" to p.groupId) + more
        if (!a.parent) return get("$HOST/api/v4/os/clientoffice/$path", args, head(a))
        val kid = args + listOf("studentUserId" to p.userId, "studentSchoolUuid" to p.schoolUuid).filter { k -> args.none { it.first == k.first } }
        return try { get("$HOST/api/v4/os/clientoffice/parent/$path", kid, head(a)) } catch (e: Trouble) {
            if (e.code == 404 || e.code == 405) get("$HOST/api/v4/os/clientoffice/$path", kid, head(a)) else throw e
        }
    }

    fun diary(a: Account, monday: LocalDate) = office(a, "diary", "date" to monday.dotted())
    fun table(a: Account, monday: LocalDate) = office(a, "schedule", "studentSchoolUuid" to a.pupil.schoolUuid, "date" to monday.dotted())
    fun terms(a: Account) = office(a, "diary/periods")
    fun subjects(a: Account, t: Term) = office(a, "diary/subjects", "period" to t.number.toString(), "periodType" to t.type)
    fun year(a: Account) = office(a, "diary/year")
    fun files(a: Account, homework: String) = office(a, "homeworks/simple-homework/info", "homeworkUuid" to homework)

    /** The site itself asks from the beginning of the half-year, so [from] may be earlier than the term. */
    fun journal(a: Account, group: String, t: Term, from: LocalDate) = get(
        (if (a.year < yearOf(LocalDate.now())) PAST else JOURNAL) + "/diary/quarter",
        listOf("schoolId" to a.pupil.schoolId, "eduYear" to a.year.toString(), "userId" to a.pupil.userId, "studentGroupUuid" to group, "dateFrom" to "${from}T00:00:00.000Z", "dateTo" to "${t.to}T00:00:00.000Z"),
        mapOf("Authorization" to "Bearer ${a.chat.ifBlank { a.token }}", "external" to "1", "x-school-id" to a.pupil.schoolId),
    )

    private fun system(a: Account, path: String) = get("$HOST/api/v2/os/$path", listOf("schoolId" to a.pupil.schoolId, "eduYear" to a.year.toString()), head(a))
    fun visits(a: Account, path: String) = system(a, path)
    fun password(a: Account) = system(a, "profile/need-pass-change")

    /** Asked once, right after a parent has logged in. */
    fun children(login: JSONObject): JSONObject {
        val u = login.optJSONObject("user_info") ?: JSONObject()
        val year = u.optJSONObject("school")?.list("eduYears")?.firstOrNull { it.optBoolean("isCurrent") }?.optInt("eduYear") ?: yearOf(LocalDate.now())
        return get("$HOST/api/v4/os/system/related-children", listOf("schoolId" to u.text("school_id"), "eduYear" to year.toString()), mapOf("Authorization" to "Bearer ${login.text("access_token")}", "x-school-id" to u.text("school_id")))
    }

    fun logout(a: Account) { runCatching { get("$HOST/api/logout", listOf("schoolId" to a.pupil.schoolId, "eduYear" to a.year.toString(), "soft" to "0"), head(a)) } }
}
