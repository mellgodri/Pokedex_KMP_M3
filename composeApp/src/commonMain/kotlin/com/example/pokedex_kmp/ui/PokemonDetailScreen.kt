package com.example.pokedex_kmp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import com.example.pokedex_kmp.platform.platformPhotoModel
import com.example.pokedex_kmp.ui.components.TypeChip
import com.example.pokedex_kmp.viewmodel.PokemonDetailUiState

@Composable
fun PokemonDetailScreen(
    state: PokemonDetailUiState,
    onBackClick: () -> Unit,
    onCaptureClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMap: (Double, Double) -> Unit,
    onSaveFavorite: () -> Unit,
    onRemoveFavorite: () -> Unit,
    onDismissLimitError: () -> Unit,
) {
    when {
        state.isLoading -> CenteredProgress()
        state.errorMessage != null -> ErrorContent(state.errorMessage, onBackClick)
        state.limitErrorMessage != null -> PokemonLimitErrorScreen(state.limitErrorMessage, onDismissLimitError)
        state.pokemon != null -> DetailContent(
            state, onBackClick, onCaptureClick, onOpenSettings, onOpenMap, onSaveFavorite, onRemoveFavorite
        )
    }
}

@Composable
private fun CenteredProgress() = Box(Modifier.fillMaxSize().background(Color.White), contentAlignment = Alignment.Center) {
    CircularProgressIndicator(color = Color(0xFFD3222A))
}

@Composable
private fun ErrorContent(message: String, onBackClick: () -> Unit) = Box(
    Modifier.fillMaxSize().background(Color.White).padding(24.dp), contentAlignment = Alignment.Center
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(message, color = Color(0xFFD3222A), textAlign = TextAlign.Center)
        Button(onClick = onBackClick, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD3222A))) { Text("Voltar") }
    }
}

@Composable
private fun DetailContent(
    state: PokemonDetailUiState,
    onBackClick: () -> Unit,
    onCaptureClick: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenMap: (Double, Double) -> Unit,
    onSaveFavorite: () -> Unit,
    onRemoveFavorite: () -> Unit,
) {
    val pokemon = state.pokemon ?: return
    val mainColor = pokemonTypeColor(pokemon.types.firstOrNull().orEmpty())
    val isFavorite = state.favorite != null

    Column(Modifier.fillMaxSize().background(Color.White).verticalScroll(rememberScrollState())) {
        Box(
            Modifier.fillMaxWidth().height(390.dp).background(mainColor).padding(top = 44.dp, start = 22.dp, end = 22.dp)
        ) {
            IconButton(onClick = onBackClick, modifier = Modifier.align(Alignment.TopStart)) {
                Icon(Icons.Default.ArrowBack, "Voltar", tint = Color.White)
            }
            if (isFavorite) {
                IconButton(onClick = onRemoveFavorite, modifier = Modifier.align(Alignment.TopEnd)) {
                    Icon(Icons.Default.Favorite, "Remover do time", tint = Color.White)
                }
            }
            AsyncImage(
                model = pokemon.imageUrl,
                contentDescription = pokemon.name,
                contentScale = ContentScale.Fit,
                modifier = Modifier.align(Alignment.Center).padding(bottom = 44.dp).size(230.dp),
            )
        }

        Column(
            Modifier.fillMaxWidth().background(Color.White, RoundedCornerShape(topStart = 48.dp, topEnd = 48.dp))
                .padding(horizontal = 24.dp, vertical = 26.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(18.dp),
        ) {
            Text(pokemon.id.formatPokemonNumber(), fontWeight = FontWeight.ExtraBold, color = Color(0xFF7B8494))
            Text(pokemon.name, style = MaterialTheme.typography.displaySmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFF111827))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { pokemon.types.forEach { TypeChip(it) } }
            Text(pokemon.description, style = MaterialTheme.typography.bodyLarge, lineHeight = 25.sp, color = Color(0xFF5F6673), textAlign = TextAlign.Center)

            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                DetailMiniCard("PESO", "${pokemon.weightKg} kg", Modifier.weight(1f))
                DetailMiniCard("ALTURA", "${pokemon.heightMeters} m", Modifier.weight(1f))
            }

            Text("REGISTRO DA CAPTURA", Modifier.fillMaxWidth(), fontWeight = FontWeight.ExtraBold, color = Color(0xFF111827))

            if (state.photoPath != null) {
                AsyncImage(
                    model = platformPhotoModel(state.photoPath),
                    contentDescription = "Foto da captura",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxWidth().height(220.dp).clip(RoundedCornerShape(24.dp)).border(3.dp, mainColor, RoundedCornerShape(24.dp)),
                )
            } else {
                Box(
                    Modifier.fillMaxWidth().height(170.dp).clip(RoundedCornerShape(24.dp)).background(mainColor.copy(alpha = 0.08f))
                        .border(2.dp, mainColor.copy(alpha = 0.35f), RoundedCornerShape(24.dp)),
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.CameraAlt, null, tint = mainColor, modifier = Modifier.size(42.dp))
                        Text("Nenhuma foto registrada", color = Color(0xFF6B7280))
                    }
                }
            }

            val latitude = state.latitude
            val longitude = state.longitude
            if (latitude != null && longitude != null) {
                LocationCard(latitude, longitude, mainColor) { onOpenMap(latitude, longitude) }
            }

            Button(
                onClick = onCaptureClick,
                enabled = !state.isCapturing,
                modifier = Modifier.fillMaxWidth().height(58.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = mainColor),
            ) {
                if (state.isCapturing) CircularProgressIndicator(Modifier.size(22.dp), color = Color.White, strokeWidth = 2.dp)
                else Icon(Icons.Default.CameraAlt, null)
                Spacer(Modifier.size(10.dp))
                Text(if (state.photoPath == null) "Tirar foto e obter localização" else "Atualizar foto e localização", fontWeight = FontWeight.Bold)
            }

            state.hardwareMessage?.let {
                Card(colors = CardDefaults.cardColors(containerColor = if (state.canOpenSettings) Color(0xFFFFF1F1) else Color(0xFFF1F8F4))) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(it, color = if (state.canOpenSettings) Color(0xFFB42318) else Color(0xFF246B45))
                        if (state.canOpenSettings) {
                            OutlinedButton(onClick = onOpenSettings) { Icon(Icons.Default.Settings, null); Spacer(Modifier.size(8.dp)); Text("Abrir configurações") }
                        }
                    }
                }
            }

            state.validationMessage?.let { Text(it, color = Color(0xFFD3222A), modifier = Modifier.fillMaxWidth()) }

            Button(
                onClick = onSaveFavorite,
                enabled = !state.isSaving && !state.isCapturing,
                modifier = Modifier.fillMaxWidth().height(58.dp),
                shape = RoundedCornerShape(28.dp),
                colors = ButtonDefaults.buttonColors(containerColor = if (isFavorite) Color(0xFF252525) else Color(0xFFD3222A)),
                contentPadding = PaddingValues(horizontal = 20.dp),
            ) {
                Icon(if (isFavorite) Icons.Default.Favorite else Icons.Default.FavoriteBorder, null)
                Spacer(Modifier.size(10.dp))
                Text(if (isFavorite) "Salvar alterações" else "Adicionar ao time", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LocationCard(latitude: Double, longitude: Double, color: Color, onOpenMap: () -> Unit) {
    Card(Modifier.fillMaxWidth(), shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = color.copy(alpha = 0.08f))) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Default.LocationOn, null, tint = color, modifier = Modifier.size(32.dp))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text("Localização da captura", fontWeight = FontWeight.ExtraBold, color = Color(0xFF111827))
                Text("Latitude: ${latitude.coord()}\nLongitude: ${longitude.coord()}", color = Color(0xFF5F6673))
            }
            IconButton(onClick = onOpenMap) { Icon(Icons.Default.Map, "Abrir no mapa", tint = color) }
        }
    }
}

private fun Double.coord(): String = (this * 1_000_000.0).toLong().let { whole ->
    val negative = whole < 0
    val abs = kotlin.math.abs(whole)
    val text = "${abs / 1_000_000}.${(abs % 1_000_000).toString().padStart(6, '0')}"
    if (negative) "-$text" else text
}

@Composable
private fun PokemonLimitErrorScreen(message: String, onDismiss: () -> Unit) = Box(
    Modifier.fillMaxSize().background(Color.White).padding(24.dp), contentAlignment = Alignment.Center
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(18.dp)) {
        Icon(Icons.Default.Favorite, null, tint = Color(0xFFD3222A), modifier = Modifier.size(56.dp))
        Text("Time completo", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
        Text(message, color = Color(0xFF7B8494), textAlign = TextAlign.Center)
        Button(onClick = onDismiss, modifier = Modifier.fillMaxWidth().height(58.dp), shape = RoundedCornerShape(28.dp), colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFD3222A))) {
            Text("Entendi", fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DetailMiniCard(title: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier.height(78.dp), shape = RoundedCornerShape(16.dp), color = Color.White, shadowElevation = 1.dp) {
        Column(Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(title, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.ExtraBold, color = Color(0xFF7B8494))
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.ExtraBold, textAlign = TextAlign.Center)
        }
    }
}
