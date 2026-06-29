package com.example.pokedex_kmp.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import java.io.File
import java.util.Locale

private var androidDatabase: PokedexDatabase? = null

fun initializePokedexDatabase(context: Context) {
    if (androidDatabase == null) androidDatabase = AndroidPokedexDatabase(context.applicationContext)
}

actual fun getPlatformPokedexDatabase(): PokedexDatabase = androidDatabase
    ?: error("Banco da Pokédex não inicializado. Chame initializePokedexDatabase(context) na MainActivity.")

private class AndroidPokedexDatabase(context: Context) : PokedexDatabase {
    private val helper = PokedexOpenHelper(context)

    override suspend fun isPokemonCacheEmpty(): Boolean = helper.readableDatabase
        .rawQuery("SELECT COUNT(*) FROM pokemon_cache", emptyArray()).use { it.moveToFirst() && it.getInt(0) == 0 }

    override suspend fun upsertPokemonCache(items: List<PokemonListItem>) {
        val db = helper.writableDatabase
        db.beginTransaction()
        try {
            items.forEach { item ->
                val values = ContentValues().apply {
                    put("id", item.id); put("name", item.name); put("image_url", item.imageUrl); put("types", item.types.joinToString("|"))
                }
                db.insertWithOnConflict("pokemon_cache", null, values, SQLiteDatabase.CONFLICT_REPLACE)
            }
            db.setTransactionSuccessful()
        } finally { db.endTransaction() }
    }

    override suspend fun getPokemonPage(query: String, type: String?, limit: Int, offset: Int): List<PokemonListItem> {
        val where = mutableListOf<String>(); val args = mutableListOf<String>()
        if (query.isNotBlank()) { where += "LOWER(name) LIKE ?"; args += "%${query.lowercase()}%" }
        if (!type.isNullOrBlank()) { where += "LOWER(types) LIKE ?"; args += "%${type.lowercase()}%" }
        val sql = "SELECT id,name,image_url,types FROM pokemon_cache ${if (where.isEmpty()) "" else "WHERE ${where.joinToString(" AND ")}"} ORDER BY id LIMIT ? OFFSET ?"
        args += limit.toString(); args += offset.toString()
        return helper.readableDatabase.rawQuery(sql, args.toTypedArray()).use { c -> buildList { while (c.moveToNext()) add(c.toPokemonListItem()) } }
    }

    override suspend fun getPokemonByIdFromCache(id: Int): PokemonListItem? = helper.readableDatabase
        .rawQuery("SELECT id,name,image_url,types FROM pokemon_cache WHERE id=?", arrayOf(id.toString()))
        .use { if (it.moveToFirst()) it.toPokemonListItem() else null }

    override suspend fun getFavoriteIds(): Set<Int> = helper.readableDatabase
        .rawQuery("SELECT id FROM favorite_pokemon", emptyArray()).use { c -> buildSet { while (c.moveToNext()) add(c.getInt(0)) } }

    override suspend fun getFavorites(): List<FavoritePokemon> = helper.readableDatabase
        .rawQuery("SELECT id,name,image_url,types,captured_at,saved_at,latitude,longitude,photo_path FROM favorite_pokemon ORDER BY saved_at DESC", emptyArray())
        .use { c -> buildList { while (c.moveToNext()) add(c.toFavoritePokemon()) } }

    override suspend fun getFavoriteById(id: Int): FavoritePokemon? = helper.readableDatabase
        .rawQuery("SELECT id,name,image_url,types,captured_at,saved_at,latitude,longitude,photo_path FROM favorite_pokemon WHERE id=?", arrayOf(id.toString()))
        .use { if (it.moveToFirst()) it.toFavoritePokemon() else null }

    override suspend fun saveFavorite(pokemon: Pokemon, latitude: Double, longitude: Double, photoPath: String) {
        val oldPhotoPath = getFavoriteById(pokemon.id)?.photoPath
        val values = ContentValues().apply {
            put("id", pokemon.id)
            put("name", pokemon.name)
            put("image_url", pokemon.imageUrl)
            put("types", pokemon.types.joinToString("|"))
            put("captured_at", String.format(Locale.US, "Lat: %.6f, Long: %.6f", latitude, longitude))
            put("saved_at", System.currentTimeMillis())
            put("latitude", latitude)
            put("longitude", longitude)
            put("photo_path", photoPath)
        }

        helper.writableDatabase.insertWithOnConflict(
            "favorite_pokemon",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE,
        )

        if (!oldPhotoPath.isNullOrBlank() && oldPhotoPath != photoPath) {
            File(oldPhotoPath).delete()
        }
    }

    override suspend fun deleteFavorite(id: Int) {
        val photoPath = getFavoriteById(id)?.photoPath
        helper.writableDatabase.delete("favorite_pokemon", "id=?", arrayOf(id.toString()))
        if (!photoPath.isNullOrBlank()) File(photoPath).delete()
    }
}

private class PokedexOpenHelper(context: Context) : SQLiteOpenHelper(context, "pokedex_m2.db", null, 2) {
    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("CREATE TABLE IF NOT EXISTS pokemon_cache (id INTEGER PRIMARY KEY,name TEXT NOT NULL,image_url TEXT NOT NULL,types TEXT NOT NULL)")
        db.execSQL("CREATE TABLE IF NOT EXISTS favorite_pokemon (id INTEGER PRIMARY KEY,name TEXT NOT NULL,image_url TEXT NOT NULL,types TEXT NOT NULL,captured_at TEXT NOT NULL,saved_at INTEGER NOT NULL,latitude REAL,longitude REAL,photo_path TEXT)")
    }
    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            if (!db.hasColumn("favorite_pokemon", "latitude")) {
                db.execSQL("ALTER TABLE favorite_pokemon ADD COLUMN latitude REAL")
            }
            if (!db.hasColumn("favorite_pokemon", "longitude")) {
                db.execSQL("ALTER TABLE favorite_pokemon ADD COLUMN longitude REAL")
            }
            if (!db.hasColumn("favorite_pokemon", "photo_path")) {
                db.execSQL("ALTER TABLE favorite_pokemon ADD COLUMN photo_path TEXT")
            }
        }
    }
}

private fun SQLiteDatabase.hasColumn(tableName: String, columnName: String): Boolean {
    return rawQuery("PRAGMA table_info($tableName)", emptyArray()).use { cursor ->
        val nameIndex = cursor.getColumnIndex("name")
        while (cursor.moveToNext()) {
            if (nameIndex >= 0 && cursor.getString(nameIndex) == columnName) return@use true
        }
        false
    }
}

private fun android.database.Cursor.toPokemonListItem() = PokemonListItem(
    id = getInt(getColumnIndexOrThrow("id")), name = getString(getColumnIndexOrThrow("name")),
    imageUrl = getString(getColumnIndexOrThrow("image_url")), types = getString(getColumnIndexOrThrow("types")).split("|").filter(String::isNotBlank)
)

private fun android.database.Cursor.toFavoritePokemon(): FavoritePokemon {
    fun nullableDouble(name: String): Double? { val i=getColumnIndexOrThrow(name); return if (isNull(i)) null else getDouble(i) }
    fun nullableString(name: String): String? { val i=getColumnIndexOrThrow(name); return if (isNull(i)) null else getString(i) }
    return FavoritePokemon(
        id=getInt(getColumnIndexOrThrow("id")), name=getString(getColumnIndexOrThrow("name")), imageUrl=getString(getColumnIndexOrThrow("image_url")),
        types=getString(getColumnIndexOrThrow("types")).split("|").filter(String::isNotBlank), capturedAt=getString(getColumnIndexOrThrow("captured_at")),
        savedAtMillis=getLong(getColumnIndexOrThrow("saved_at")), latitude=nullableDouble("latitude"), longitude=nullableDouble("longitude"), photoPath=nullableString("photo_path")
    )
}
