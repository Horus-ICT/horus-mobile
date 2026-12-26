package androidx.compose.runtime
import kotlin.reflect.KProperty
class MutableState<T>(var value: T)
fun <T> mutableStateOf(v: T) = MutableState(v)
operator fun <T> MutableState<T>.getValue(a: Any?, p: KProperty<*>): T = value
operator fun <T> MutableState<T>.setValue(a: Any?, p: KProperty<*>, v: T) { value = v }
