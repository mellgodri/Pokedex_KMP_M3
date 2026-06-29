@file:OptIn(kotlinx.cinterop.ExperimentalForeignApi::class)

package com.example.pokedex_kmp.data

import app.cash.sqldelight.driver.native.NativeSqliteDriver
import com.example.pokedex_kmp.db.M3Database
import platform.Foundation.NSDate
import platform.Foundation.NSFileManager

private val iosDatabase: PokedexDatabase by lazy { IosPokedexDatabase() }

actual fun getPlatformPokedexDatabase(): PokedexDatabase = iosDatabase

private class IosPokedexDatabase : PokedexDatabase {
    private val driver = NativeSqliteDriver(M3Database.Schema, "pokedex_m3.db")
    private val database = M3Database(driver)
    private val queries = database.pokedexQueries

    override suspend fun isPokemonCacheEmpty(): Boolean = queries.countPokemonCache().executeAsOne() == 0L

    override suspend fun upsertPokemonCache(items: List<PokemonListItem>) {
        queries.transaction {
            items.forEach { item ->
                queries.upsertPokemonCache(item.id.toLong(), item.name, item.imageUrl, item.types.joinToString("|"))
            }
        }
    }

    override suspend fun getPokemonPage(query: String, type: String?, limit: Int, offset: Int): List<PokemonListItem> =
        queries.selectPokemonPage(query, type, limit.toLong(), offset.toLong()) { id, name, imageUrl, types ->
            PokemonListItem(id.toInt(), name, imageUrl, types.split("|").filter(String::isNotBlank))
        }.executeAsList()

    override suspend fun getPokemonByIdFromCache(id: Int): PokemonListItem? =
        queries.selectPokemonById(id.toLong()) { pokemonId, name, imageUrl, types ->
            PokemonListItem(pokemonId.toInt(), name, imageUrl, types.split("|").filter(String::isNotBlank))
        }.executeAsOneOrNull()

    override suspend fun getFavoriteIds(): Set<Int> = queries.selectFavoriteIds().executeAsList().map(Long::toInt).toSet()

    override suspend fun getFavorites(): List<FavoritePokemon> = queries.selectFavorites(::mapFavorite).executeAsList()

    override suspend fun getFavoriteById(id: Int): FavoritePokemon? =
        queries.selectFavoriteById(id.toLong(), ::mapFavorite).executeAsOneOrNull()

    override suspend fun saveFavorite(pokemon: Pokemon, latitude: Double, longitude: Double, photoPath: String) {
        val oldPhotoPath = getFavoriteById(pokemon.id)?.photoPath

        queries.upsertFavorite(
            id = pokemon.id.toLong(),
            name = pokemon.name,
            image_url = pokemon.imageUrl,
            types = pokemon.types.joinToString("|"),
            captured_at = "Lat: ${coordinate(latitude)}, Long: ${coordinate(longitude)}",
            saved_at = (NSDate().timeIntervalSince1970 * 1000.0).toLong(),
            latitude = latitude,
            longitude = longitude,
            photo_path = photoPath,
        )

        if (!oldPhotoPath.isNullOrBlank() && oldPhotoPath != photoPath) {
            NSFileManager.defaultManager.removeItemAtPath(oldPhotoPath, error = null)
        }
    }

    override suspend fun deleteFavorite(id: Int) {
        val photoPath = getFavoriteById(id)?.photoPath
        queries.deleteFavorite(id.toLong())
        if (!photoPath.isNullOrBlank()) {
            NSFileManager.defaultManager.removeItemAtPath(photoPath, error = null)
        }
    }

    private fun mapFavorite(
        id: Long,
        name: String,
        imageUrl: String,
        types: String,
        capturedAt: String,
        savedAt: Long,
        latitude: Double?,
        longitude: Double?,
        photoPath: String?,
    ) = FavoritePokemon(
        id = id.toInt(), name = name, imageUrl = imageUrl,
        types = types.split("|").filter(String::isNotBlank), capturedAt = capturedAt,
        savedAtMillis = savedAt, latitude = latitude, longitude = longitude, photoPath = photoPath,
    )

    private fun coordinate(value: Double): String = ((value * 1_000_000.0).toLong() / 1_000_000.0).toString()
}
