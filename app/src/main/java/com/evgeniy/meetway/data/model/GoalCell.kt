package com.evgeniy.meetway.data.model

/**
 * ВСЕ ЦЕЛИ И ДОСТИЖЕНИЯ — GoalCell, UserDataCellsInfo из iOS Model.swift
 */

data class GoalCell(
    val title: String,
    val description: String,
    val progress: String,
    val color: String,
    val opacity: String,
    val url: String,
    val url2: String,
    val imd: String,
    val numbWin: Int = 0,
    val numbGoal: Int = 0,
    val identType: String = ""
)

/**
 * Item для RoadMap — аналог struct Item из iOS Model.swift
 */
data class Item(
    val title: String,
    var collor: String,
    val progress: String,
    val description: String,
    val opacity: String,
    val url: String,
    val url2: String,
    val id: String
)

data class UserDataCellsInfo(
    val arrayAllCellsInfo: List<List<List<GoalCell>>> = defaultCellsInfo()
) {
    companion object {
        fun defaultCellsInfo(): List<List<List<GoalCell>>> {
            return listOf(
                // Категория 0: Работа
                listOf(
                    listOf(
                        GoalCell(
                            title = "Архитектор",
                            description = "Мой путь к профессии",
                            progress = "85", color = "cyan",
                            opacity = "0.9", url = "1", url2 = "2",
                            imd = java.util.UUID.randomUUID().toString(),
                            numbWin = 0, numbGoal = 0, identType = "job"
                        ),
                        GoalCell(
                            title = "МГУ", description = "Красный диплом",
                            progress = "100", color = "cyan",
                            opacity = "0.9", url = "", url2 = "",
                            imd = "5", numbWin = 0, numbGoal = 1, identType = ""
                        ),
                        GoalCell(
                            title = "6 лет", description = "опыт работы более 6 лет",
                            progress = "98", color = "cyan",
                            opacity = "0.8", url = "", url2 = "",
                            imd = "6", numbWin = 0, numbGoal = 1, identType = ""
                        ),
                        GoalCell(
                            title = "курсы", description = "Прохожу регулярно профессиональные курсы",
                            progress = "71", color = "cyan",
                            opacity = "0.9", url = "", url2 = "",
                            imd = "7", numbWin = 0, numbGoal = 1, identType = ""
                        )
                    )
                ),
                // Категория 1: Навыки
                listOf(
                    listOf(
                        GoalCell(
                            title = "Ваш навык..",
                            description = "Названия таких карточек позволяют найти Вас через поиск",
                            progress = "43", color = "cyan",
                            opacity = "0.9", url = "1", url2 = "2",
                            imd = java.util.UUID.randomUUID().toString(),
                            numbWin = 0, numbGoal = 1, identType = "job"
                        ),
                        GoalCell(
                            title = "шаг 1", description = "Расскажите о пути к цели",
                            progress = "22", color = "cyan",
                            opacity = "0.9", url = "", url2 = "",
                            imd = "5", numbWin = 0, numbGoal = 1, identType = ""
                        ),
                        GoalCell(
                            title = "Все иконки можно изменять", description = "",
                            progress = "25", color = "cyan",
                            opacity = "0.8", url = "", url2 = "",
                            imd = "6", numbWin = 0, numbGoal = 1, identType = ""
                        ),
                        GoalCell(
                            title = "Шаг на пути к цели", description = "",
                            progress = "29", color = "cyan",
                            opacity = "0.9", url = "", url2 = "",
                            imd = "7", numbWin = 0, numbGoal = 1, identType = ""
                        )
                    )
                ),
                // Категория 2: Хобби
                listOf(
                    listOf(
                        GoalCell(
                            title = "Бег 👟", description = "Люблю бегать в свободное время",
                            progress = "43", color = "cyan",
                            opacity = "0.9", url = "1", url2 = "2",
                            imd = java.util.UUID.randomUUID().toString(),
                            numbWin = 0, numbGoal = 1, identType = "hobbi"
                        ),
                        GoalCell(
                            title = "25 км", description = "максимальная пройденная дистанция",
                            progress = "100", color = "cyan",
                            opacity = "0.9", url = "", url2 = "",
                            imd = "5", numbWin = 0, numbGoal = 1, identType = ""
                        ),
                        GoalCell(
                            title = "01.01.25", description = "пробежал 10км",
                            progress = "100", color = "cyan",
                            opacity = "0.8", url = "", url2 = "",
                            imd = "6", numbWin = 0, numbGoal = 1, identType = ""
                        ),
                        GoalCell(
                            title = "Цель", description = "Пробежать сверхмарафон 100км",
                            progress = "25", color = "cyan",
                            opacity = "0.9", url = "", url2 = "",
                            imd = "7", numbWin = 0, numbGoal = 1, identType = ""
                        )
                    )
                )
            )
        }
    }
}
