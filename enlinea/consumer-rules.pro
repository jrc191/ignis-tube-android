# Ktor: su detector opcional del depurador de IntelliJ usa APIs de JMX que no hay en Android.
-dontwarn java.lang.management.ManagementFactory
-dontwarn java.lang.management.RuntimeMXBean
# Ktor 3.6: cargador de módulos y receive(KClass) que no se usan. Lista estrecha a propósito (como en Metrolist).
-dontwarn kotlin.reflect.full.KCallables
-dontwarn kotlin.reflect.full.KClasses
-dontwarn kotlin.reflect.full.KClassifiers
-dontwarn kotlin.reflect.jvm.ReflectJvmMapping
