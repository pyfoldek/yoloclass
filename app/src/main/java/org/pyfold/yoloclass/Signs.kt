package org.pyfold.yoloclass

import androidx.annotation.DrawableRes

/** An icon and a colour that belong to a subject, whatever language and wording the school uses. */
class Sign(@DrawableRes val icon: Int, val paint: Int, vararg val words: String)

/** The first that fits wins, so the narrower names come before the wider ones. */
private val signs = listOf(
    Sign(R.drawable.ic_stylus_note, 1, "казахский язык", "қазақ тіл", "русский язык", "орыс тіл", "грамот", "сауат"),
    Sign(R.drawable.ic_language, 5, "иностран", "английск", "ағылшын", "шетел", "немецк", "неміс", "французск", "english", "китайск", "турецк"),
    Sign(R.drawable.ic_auto_stories, 6, "литератур", "әдебиет", "чтени", "оқу", "сөз"),
    Sign(R.drawable.ic_square_foot, 4, "геометр", "черчени", "сызу"),
    Sign(R.drawable.ic_calculate, 5, "алгебр", "математ"),
    Sign(R.drawable.ic_terminal, 7, "информат", "программ", "робот", "цифров", "цифрлық"),
    Sign(R.drawable.ic_sports_soccer, 1, "физическая культ", "физкульт", "дене шын", "дене тәрбие", "спорт"),
    Sign(R.drawable.ic_electric_bolt, 1, "физик"),
    Sign(R.drawable.ic_science, 2, "хими"),
    Sign(R.drawable.ic_eco, 3, "биолог", "естеств", "жаратылыс", "познание мира", "дүниетану"),
    Sign(R.drawable.ic_public, 4, "географ"),
    Sign(R.drawable.ic_account_balance, 0, "всемирн", "дүниежүзі"),
    Sign(R.drawable.ic_history_edu, 0, "истори", "тарих"),
    Sign(R.drawable.ic_gavel, 7, "основы прав", "правоведен", "құқық"),
    Sign(R.drawable.ic_music_note, 6, "музык"),
    Sign(R.drawable.ic_palette, 6, "изобраз", "художеств", "көркем", "бейнелеу", "искусств", "рисован"),
    Sign(R.drawable.ic_handyman, 1, "трудов", "технолог", "еңбек"),
    Sign(R.drawable.ic_groups, 2, "классный час", "сынып сағат", "тәрбие сағат", "куратор"),
    Sign(R.drawable.ic_trending_up, 3, "эконом", "финанс", "қаржы", "бизнес", "кәсіпкер", "предприним"),
    Sign(R.drawable.ic_favorite, 0, "самопозн", "өзін-өзі", "ценност", "құндылық"),
    Sign(R.drawable.ic_psychology, 2, "психолог", "глобальн", "жаһандық"),
    Sign(R.drawable.ic_flag, 7, "военн", "әскери"),
    Sign(R.drawable.ic_theater_comedy, 6, "театр", "драма"),
)

fun signOf(subject: String): Sign? = subject.lowercase().let { s -> signs.firstOrNull { g -> g.words.any { it in s } } }
