# Les profils de jeu sont chargés par ServiceLoader et le modèle est sérialisé en JSON.
-keep class io.github.rycrem.poketeam.** { *; }
-keepattributes *Annotation*, InnerClasses, Signature
-dontwarn org.jetbrains.annotations.**
