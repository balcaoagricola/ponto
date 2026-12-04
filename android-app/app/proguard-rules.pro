# Regras ProGuard para Ponto Balcão Agrícola
-keepclassmembers class pt.balcaoagricola.ponto.MainActivity$AndroidBridge {
    @android.webkit.JavascriptInterface <methods>;
}
