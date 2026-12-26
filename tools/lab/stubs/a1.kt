package android.content
open class Context { val applicationContext get() = this; fun getSharedPreferences(n: String, m: Int): SharedPreferences? = null; companion object { const val MODE_PRIVATE = 0 } }
interface SharedPreferences { fun getString(k: String, d: String?): String?; fun getLong(k: String, d: Long): Long; fun edit(): Editor; interface Editor { fun remove(k: String): Editor; fun putString(k: String, v: String?): Editor; fun putLong(k: String, v: Long): Editor; fun apply() } }
