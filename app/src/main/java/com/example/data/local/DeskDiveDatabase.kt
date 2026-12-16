package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.data.model.ActionLogEntity
import com.example.data.model.ModelProfileEntity
import com.example.data.model.ProviderType
import com.example.data.model.ThinkingMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [ModelProfileEntity::class, ActionLogEntity::class],
    version = 1,
    exportSchema = false
)
abstract class DeskDiveDatabase : RoomDatabase() {
    abstract fun deskDiveDao(): DeskDiveDao

    companion object {
        @Volatile
        private var INSTANCE: DeskDiveDatabase? = null

        fun getInstance(context: Context): DeskDiveDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: buildDatabase(context.applicationContext).also { INSTANCE = it }
            }
        }

        private fun buildDatabase(context: Context): DeskDiveDatabase {
            return Room.databaseBuilder(
                context,
                DeskDiveDatabase::class.java,
                "deskdive_local.db"
            )
                .addCallback(object : Callback() {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        super.onCreate(db)
                        CoroutineScope(Dispatchers.IO).launch {
                            seedDefaultProfiles(getInstance(context).deskDiveDao())
                        }
                    }
                })
                .build()
        }

        suspend fun seedDefaultProfiles(dao: DeskDiveDao) {
            if (dao.getAllModelProfilesOnce().isNotEmpty()) return
            dao.insertProfile(
                ModelProfileEntity(
                    name = "Gemini 4 Hydrogen (Built-in)",
                    providerType = ProviderType.FIREBASE_GEMINI.name,
                    endpointUrl = ProviderType.FIREBASE_GEMINI.defaultEndpoint,
                    modelName = "gemini-4-hydrogen",
                    thinkingMode = ThinkingMode.LOW.tomlValue,
                    maxTokens = 4096,
                    isActive = true
                )
            )
            dao.insertProfile(
                ModelProfileEntity(
                    name = "DeepSeek Fast (BYOM)",
                    providerType = ProviderType.DEEPSEEK.name,
                    endpointUrl = ProviderType.DEEPSEEK.defaultEndpoint,
                    modelName = "deepseek-chat",
                    thinkingMode = ThinkingMode.FAST.tomlValue,
                    maxTokens = 4096,
                    isActive = false
                )
            )
            dao.insertProfile(
                ModelProfileEntity(
                    name = "Ollama Local Vision",
                    providerType = ProviderType.OLLAMA.name,
                    endpointUrl = ProviderType.OLLAMA.defaultEndpoint,
                    modelName = "qwen2.5-vl:7b",
                    thinkingMode = ThinkingMode.LOW.tomlValue,
                    maxTokens = 2048,
                    isActive = false
                )
            )
        }
    }
}
