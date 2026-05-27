package com.evgeniy.meetway.data.model

/**
 * ВСЯ ОБЩАЯ ИНФА ЮЗЕРА — UserDataProfile из iOS Model.swift
 */
data class UserDataProfile(
    var name: String = "Имя",
    var email: String = "email",
    var avatar: String = "ссылка на фото",
    var profession: String = "Профессия",
    var country: String = "Страна проживания",
    var achievements: String = "1",
    var rating: String = "0",
    var registrationDate: String = "",
    var spamCount: String = "0",
    var language: String = "Ваш основной язык",
    var themeColor: String = "cyan",
    var themeOpacity: String = "1",
    var locatesNumb: String = "1",
    var statusUser: String = "Укажите статус",
    var nickName: String = "",
    var placeOfResidence: String = "Место / город проживания",
    var secondLanguage: String = "",
    var ratingAllInfo: Map<String, String> = emptyMap(),
    var countActions: Int = 0,
    var countComplaint: Int = 0,
    var allidComplaintUsers: List<String> = emptyList(),
    var accountStatus: AccountStatus = AccountStatus.ACTIVE,
    var dateChangeAccountStatus: String = "дата",
    var dateOfBirth: String = ""
)

enum class AccountStatus(val value: String) {
    ACTIVE("active"),
    DELETED("deleted"),
    BLOCK("block");

    companion object {
        fun fromString(value: String): AccountStatus {
            return entries.find { it.value == value } ?: ACTIVE
        }
    }
}
