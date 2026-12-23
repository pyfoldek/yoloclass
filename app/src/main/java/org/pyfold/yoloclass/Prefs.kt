package org.pyfold.yoloclass

import android.content.Context
import android.content.SharedPreferences
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.edit
import kotlin.properties.ReadWriteProperty
import kotlin.reflect.KProperty

/** Settings that redraw what depends on them. */
object Prefs {
    private lateinit var store: SharedPreferences

    fun start(context: Context) {
        store = context.getSharedPreferences("look", Context.MODE_PRIVATE)
    }

    @Suppress("UNCHECKED_CAST")
    private class Pref<T : Any>(val default: T) : ReadWriteProperty<Any?, T> {
        private var loaded = false
        private var state by mutableStateOf(default)
        override fun getValue(thisRef: Any?, property: KProperty<*>): T {
            if (!loaded) {
                loaded = true
                (store.all[property.name] as? T)?.let { if (it != state) state = it }
            }
            return state
        }
        override fun setValue(thisRef: Any?, property: KProperty<*>, value: T) {
            loaded = true
            state = value
            store.edit {
                when (value) {
                    is Boolean -> putBoolean(property.name, value)
                    is Int -> putInt(property.name, value)
                    is Float -> putFloat(property.name, value)
                    is String -> putString(property.name, value)
                    is Set<*> -> putStringSet(property.name, value as Set<String>)
                }
            }
        }
    }

    var seed by Pref(0xFF6750A4.toInt())
    var wallpaper by Pref(false)
    var mode by Pref(0)
    var amoled by Pref(false)
    var corners by Pref(1f)
    var density by Pref(1f)
    var icon by Pref("Violet")
    var size by Pref(1f)

    // subjects and lessons
    var face by Pref(1)
    var mono by Pref(false)
    var bright by Pref(true)
    var percent by Pref(false)
    var second by Pref(0)
    var start by Pref(0)
    var showNow by Pref(true)
    var showNew by Pref(true)
    var showTasks by Pref(true)
    var showWorks by Pref(true)
    var sort by Pref(0)

    // how a term is counted, in per cent
    var own by Pref(false)
    var plain by Pref(25)
    var sor by Pref(25)
    var soch by Pref(50)

    // privacy
    var secure by Pref(false)
    var lock by Pref(false)
    var hide by Pref(false)
    var watch by Pref(0)
    var tell by Pref(false)
    var remind by Pref(true)
    var reminded by Pref("")
    var trackers by Pref(true)
    var kazakh by Pref(false)
}
