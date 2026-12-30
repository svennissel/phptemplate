import groovy.json.JsonSlurper
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.baselineprofile)
}

fun properties(file: File) = Properties().apply { if (file.exists()) file.inputStream().use(::load) }

val version = properties(rootProject.file("version.properties"))

// Server und Signaturschlüssel stehen nie im Repository.
val server: String = providers.gradleProperty("einkauf.server").orNull
    ?: properties(rootProject.file("../.deploy.conf")).getProperty("DEPLOY_URL")
    ?: "https://einkauf.invalid"
val debugServer: String = providers.gradleProperty("einkauf.debugServer").getOrElse("https://localhost:8473")
val signing = properties(
    File(System.getenv("EINKAUF_SIGNATUR") ?: "${System.getProperty("user.home")}/.config/einkauf/signatur.properties"),
)

// Aus der Firebase-Konsole. Ohne die Datei läuft die App ohne Push.
val firebase = File(System.getenv("EINKAUF_FIREBASE") ?: "${System.getProperty("user.home")}/.config/einkauf/google-services.json")

android {
    namespace = "it.nissel.einkauf"
    compileSdk { version = release(37) }

    defaultConfig {
        applicationId = "it.nissel.einkauf"
        minSdk = 31
        targetSdk = 37
        versionCode = version.getProperty("code").toInt()
        versionName = version.getProperty("name")
        serverUrl(server)
        firebase("it.nissel.einkauf")
    }

    signingConfigs {
        if (signing.containsKey("datei")) {
            create("release") {
                storeFile = File(signing.getProperty("datei"))
                storePassword = signing.getProperty("passwort")
                keyAlias = signing.getProperty("alias")
                keyPassword = signing.getProperty("passwort")
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            serverUrl(debugServer)
            firebase("it.nissel.einkauf.debug")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    // Produktfotos aus ./dev katalog-fotos, damit sie ohne Netz da sind. Fehlen sie, lädt die App sie vom Server.
    sourceSets.getByName("main").assets.directories += rootProject.file("../public/uploads/katalog").path

    // Dem Zertifikat des lokalen Servers (./dev start) vertrauen nur Fassungen, die auch mit ihm sprechen.
    val localCa = rootProject.file("../.lokal/android")
    if (localCa.exists()) {
        listOf("debug" to debugServer, "release" to server).filter { uri(it.second).host == "localhost" }.forEach { (type, _) ->
            sourceSets.getByName(type).res.directories += listOf("src/lokal/res", localCa.path)
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions.unitTests {
        isIncludeAndroidResources = true
        all {
            // Der Server liegt außerhalb von Gradle, sein Verhalten ist nicht zwischenspeicherbar.
            if (System.getenv("EINKAUF_TESTSERVER") != null) it.outputs.upToDateWhen { false }
            it.testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
            it.maxParallelForks = 4
        }
    }
    lint {
        warningsAsErrors = true
        // Neue Fassungen von Bibliotheken sollen die Prüfung nicht von allein scheitern lassen.
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi")
    }
}

fun com.android.build.api.dsl.VariantDimension.serverUrl(url: String) {
    val uri = uri(url)
    buildConfigField("String", "SERVER", "\"${url.trimEnd('/')}/\"")
    manifestPlaceholders["serverHost"] = uri.host
    manifestPlaceholders["serverScheme"] = uri.scheme
}

/** Zugang der App zu Firebase für diesen Paketnamen, leer, wenn er dort nicht angelegt ist. */
fun com.android.build.api.dsl.VariantDimension.firebase(packageName: String) {
    val config = if (firebase.exists()) JsonSlurper().parseText(firebase.readText()) as Map<*, *> else emptyMap<Any, Any>()
    fun Any?.at(key: String): Any? = (this as? Map<*, *>)?.get(key)
    val client = (config["client"] as? List<*>).orEmpty().firstOrNull {
        it.at("client_info").at("android_client_info").at("package_name") == packageName
    }
    val project = config["project_info"].takeIf { client != null }
    buildConfigField("String", "FIREBASE_PROJECT", "\"${project.at("project_id") ?: ""}\"")
    buildConfigField("String", "FIREBASE_SENDER", "\"${project.at("project_number") ?: ""}\"")
    buildConfigField("String", "FIREBASE_APP", "\"${client.at("client_info").at("mobilesdk_app_id") ?: ""}\"")
    buildConfigField("String", "FIREBASE_KEY", "\"${(client.at("api_key") as? List<*>)?.firstOrNull().at("current_key") ?: ""}\"")
}

ksp { arg("room.schemaLocation", "$projectDir/schemas") }

dependencies {
    implementation(libs.androidx.core)
    implementation(libs.androidx.splashscreen)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.lifecycle.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.work)
    implementation(libs.androidx.profileinstaller)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.room.runtime)
    implementation(libs.room.ktx)
    ksp(libs.room.compiler)
    implementation(libs.glance.appwidget)
    implementation(libs.glance.material3)
    implementation(libs.firebase.messaging)
    implementation(libs.okhttp)
    implementation(libs.serialization.json)
    implementation(libs.coil.compose)
    implementation(libs.coil.okhttp)
    baselineProfile(project(":baselineprofile"))

    debugImplementation(libs.compose.ui.test.manifest)
    testImplementation(platform(libs.compose.bom))
    testImplementation(libs.compose.ui.test)
    testImplementation(libs.junit)
    testImplementation(libs.test.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.glance.appwidget.testing)
    testImplementation(libs.coroutines.test)
    testImplementation(libs.okhttp.mockwebserver)
    testImplementation(libs.androidx.work.testing)
}
