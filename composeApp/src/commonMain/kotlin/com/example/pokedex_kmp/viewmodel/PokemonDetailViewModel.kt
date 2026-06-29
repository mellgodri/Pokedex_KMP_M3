package com.example.pokedex_kmp.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.pokedex_kmp.data.FavoritePokemon
import com.example.pokedex_kmp.data.PokedexRepository
import com.example.pokedex_kmp.data.Pokemon
import com.example.pokedex_kmp.data.PokemonTeamLimitException
import com.example.pokedex_kmp.hardware.NativeCaptureResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PokemonDetailUiState(
    val pokemon: Pokemon? = null,
    val favorite: FavoritePokemon? = null,
    val photoPath: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val isLoading: Boolean = true,
    val isSaving: Boolean = false,
    val isCapturing: Boolean = false,
    val errorMessage: String? = null,
    val validationMessage: String? = null,
    val hardwareMessage: String? = null,
    val canOpenSettings: Boolean = false,
    val limitErrorMessage: String? = null,
)

class PokemonDetailViewModel(
    private val repository: PokedexRepository,
    private val pokemonId: Int,
) : ViewModel() {
    private val _uiState = MutableStateFlow(PokemonDetailUiState())
    val uiState: StateFlow<PokemonDetailUiState> = _uiState.asStateFlow()

    init { load() }

    fun load() {
        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            runCatching {
                val favorite = repository.getFavoriteById(pokemonId)
                repository.getPokemonDetail(pokemonId) to favorite
            }.onSuccess { (pokemon, favorite) ->
                _uiState.update {
                    it.copy(
                        pokemon = pokemon,
                        favorite = favorite,
                        photoPath = favorite?.photoPath,
                        latitude = favorite?.latitude,
                        longitude = favorite?.longitude,
                        isLoading = false,
                    )
                }
            }.onFailure { error ->
                _uiState.update { it.copy(isLoading = false, errorMessage = error.message ?: "Erro ao carregar detalhes pela PokeAPI.") }
            }
        }
    }

    fun startCapture() {
        _uiState.update {
            it.copy(
                isCapturing = true,
                validationMessage = null,
                hardwareMessage = null,
                canOpenSettings = false,
            )
        }
    }

    fun onCaptureResult(result: NativeCaptureResult) {
        when (result) {
            is NativeCaptureResult.Success -> _uiState.update {
                it.copy(
                    photoPath = result.data.photoPath,
                    latitude = result.data.latitude,
                    longitude = result.data.longitude,
                    isCapturing = false,
                    hardwareMessage = "Foto e localização capturadas com sucesso.",
                    canOpenSettings = false,
                )
            }
            is NativeCaptureResult.Failure -> _uiState.update {
                it.copy(
                    isCapturing = false,
                    hardwareMessage = result.message,
                    canOpenSettings = result.canOpenSettings,
                )
            }
        }
    }

    fun dismissLimitError() { _uiState.update { it.copy(limitErrorMessage = null) } }

    fun saveFavorite() {
        val state = _uiState.value
        val pokemon = state.pokemon ?: return
        val photoPath = state.photoPath
        val latitude = state.latitude
        val longitude = state.longitude

        if (photoPath.isNullOrBlank() || latitude == null || longitude == null) {
            _uiState.update { it.copy(validationMessage = "Tire uma foto para registrar automaticamente a localização antes de salvar.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, validationMessage = null, limitErrorMessage = null) }
            runCatching {
                repository.saveFavorite(pokemon, latitude, longitude, photoPath)
                repository.getFavoriteById(pokemon.id)
            }.onSuccess { favorite ->
                _uiState.update { it.copy(favorite = favorite, isSaving = false, hardwareMessage = "Captura salva no time.") }
            }.onFailure { error ->
                if (error is PokemonTeamLimitException) {
                    _uiState.update { it.copy(isSaving = false, limitErrorMessage = error.message) }
                } else {
                    _uiState.update { it.copy(isSaving = false, validationMessage = error.message ?: "Erro ao salvar a captura.") }
                }
            }
        }
    }

    fun removeFavorite() {
        val id = _uiState.value.pokemon?.id ?: return
        viewModelScope.launch {
            repository.deleteFavorite(id)
            _uiState.update {
                it.copy(
                    favorite = null,
                    photoPath = null,
                    latitude = null,
                    longitude = null,
                    hardwareMessage = "Pokémon removido do time.",
                )
            }
        }
    }
}
