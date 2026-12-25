# Das Widget erzeugt seine Aktionen über den Klassennamen. Die Regel von Glance behält nur die Klasse, nicht den Konstruktor.
-keepclassmembers class * implements androidx.glance.appwidget.action.ActionCallback {
    <init>();
}
