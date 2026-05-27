package com.evgeniy.meetway.data.model

/**
 * Структуры для ленты (достижений и целей) и событий
 * — postAchivementsData из iOS Model.swift
 */
data class PostAchievement(
    val nameAutor: String,
    val idAutor: String,
    val urlImageAutor: String,
    val professionAutor: String,
    val townAutor: String,
    val counrtyAutor: String,
    val ratingAutor: String,
    val typePost: String,
    val titlePost: String,
    val descriptionPost: String,
    val urlImagePost: String,
    val isPhoto: String,
    val reactionsInfo: Map<String, String> = emptyMap(),
    val countReactions: String = "0",
    val idPost: String,
    val dataCreated: String
)
