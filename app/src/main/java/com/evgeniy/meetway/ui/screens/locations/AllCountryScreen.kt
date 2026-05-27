package com.evgeniy.meetway.ui.screens.locations

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavController
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.evgeniy.meetway.data.model.LocationInfo
import com.evgeniy.meetway.data.model.LocatesUser
import com.evgeniy.meetway.navigation.Screen
import com.evgeniy.meetway.ui.theme.LocalAppColors
import com.evgeniy.meetway.viewmodel.ProfileViewModel

/**
 * Экран "Страны" — аналог iOS AllCountryScreen.swift.
 * Показывает все страны/места пользователя.
 * При нажатии на страну переходит на PlasesScreen с countryId/countryName.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AllCountryScreen(
    navController: NavController,
    profileViewModel: ProfileViewModel = viewModel()
) {
    val appColors = LocalAppColors.current
    val userLocales by profileViewModel.userLocales.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Мои страны", fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Назад",
                            tint = appColors.btnTopBackScreen)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    profileViewModel.addPlace("Новая страна", "Комментарий", "Город")
                },
                containerColor = appColors.btnBigBackG
            ) {
                Icon(Icons.Default.Add, contentDescription = "Добавить", tint = Color.White)
            }
        }
    ) { padding ->
        if (userLocales.arrayLocateInfo.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("Нет добавленных стран", color = Color.Gray, fontSize = 16.sp)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(userLocales.arrayLocateInfo) { location ->
                    CountryCard(
                        location = location,
                        appColors = appColors,
                        onCountryClick = {
                            navController.navigate(
                                Screen.Plases.createRoute(location.id, location.country)
                            )
                        },
                        onPlaceClick = { placeName ->
                            navController.navigate(
                                Screen.Plases.createRoute(location.id, location.country)
                            )
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun CountryCard(
    location: com.evgeniy.meetway.data.model.LocationInfo,
    appColors: com.evgeniy.meetway.ui.theme.AppColorScheme,
    onCountryClick: () -> Unit,
    onPlaceClick: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onCountryClick),
        shape = RoundedCornerShape(12.dp),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(location.country, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    if (location.comment1.isNotEmpty()) {
                        Text(location.comment1, fontSize = 13.sp, color = Color.Gray)
                    }
                }
                Text("${location.place.size} мест", fontSize = 12.sp, color = appColors.btnBigBackG)
            }
            if (location.place.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                location.place.take(3).forEach { place ->
                    Text("📍 ${place.place}", fontSize = 14.sp,
                        modifier = Modifier.clickable { onPlaceClick(place.place) }
                            .padding(vertical = 2.dp))
                }
                if (location.place.size > 3) {
                    Text("+ еще ${location.place.size - 3}", fontSize = 12.sp, color = Color.Gray)
                }
            }
        }
    }
}
