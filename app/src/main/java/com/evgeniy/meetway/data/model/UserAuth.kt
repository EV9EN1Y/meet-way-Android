package com.evgeniy.meetway.data.model

/**
 * РЕГИСТРАЦИЯ — UserAuth из iOS Model.swift
 */
data class UserAuth(
    val name: String,
    val email: String,
    val password: String,
    val nickName: String,
    val yandexID: String? = null,
    val yandexToken: String? = null
)
