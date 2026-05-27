package com.evgeniy.meetway.data.model

import java.util.UUID

/**
 * ВСЕ МЕСТА — LocatesUser, LocationInfo, Place из iOS Model.swift
 */

data class LocatesUser(
    val arrayLocateInfo: List<LocationInfo> = defaultLocations()
) {
    companion object {
        fun defaultLocations(): List<LocationInfo> {
            return listOf(
                LocationInfo(
                    country = "Россия",
                    comment1 = "Моя родина ❤️",
                    place = listOf(
                        Place(
                            place = "Санкт-Петербург",
                            comment2 = "Удивительный город 😇",
                            url1 = "https://storage.yandexcloud.net/baket-ivaaro/users/placeholder/photo.jpg",
                            url2 = "",
                            idPlace = UUID.randomUUID().toString()
                        )
                    ),
                    id = UUID.randomUUID().toString()
                )
            )
        }
    }
}

data class LocationInfo(
    val country: String,
    val comment1: String,
    val place: List<Place>,
    val id: String
)

data class Place(
    val place: String,
    val comment2: String,
    val url1: String,
    val url2: String,
    val idPlace: String
)
