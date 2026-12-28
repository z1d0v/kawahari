import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.io.File
import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
}

fun loadKawahariSigningProps(): Map<String, String> {
    val envPath = System.getenv("KAWAHARI_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
    val envPass = System.getenv("KAWAHARI_KEYSTORE_PASSWORD")?.takeIf { it.isNotBlank() }
    val envAlias = System.getenv("KAWAHARI_KEY_ALIAS")?.takeIf { it.isNotBlank() }
    val envKeyPass = System.getenv("KAWAHARI_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
    if (envPath != null && envPass != null && envAlias != null && envKeyPass != null && File(envPath).isFile) {
        return mapOf(
            "path" to envPath,
            "storePassword" to envPass,
            "keyAlias" to envAlias,
            "keyPassword" to envKeyPass,
        )
    }
    val localEnvFile = File(System.getProperty("user.home"), ".config/kawahari/keystore.env")
    if (localEnvFile.isFile) {
        val props = Properties().apply { localEnvFile.inputStream().use(::load) }
        val p = props.getProperty("KAWAHARI_KEYSTORE_PATH")
        val sp = props.getProperty("KAWAHARI_KEYSTORE_PASSWORD")
        val al = props.getProperty("KAWAHARI_KEY_ALIAS")
        val kp = props.getProperty("KAWAHARI_KEY_PASSWORD")
        if (!p.isNullOrBlank() && !sp.isNullOrBlank() && !al.isNullOrBlank() && !kp.isNullOrBlank() && File(p).isFile) {
            return mapOf("path" to p, "storePassword" to sp, "keyAlias" to al, "keyPassword" to kp)
        }
    }
    return emptyMap()
}

val kawahariSigning = loadKawahariSigningProps()

fun resolveEndpointProp(name: String, default: String = ""): String {
    val prop = (project.findProperty(name) as? String)?.trim()
    val env = System.getenv(name)?.trim()
    return (prop?.takeIf { it.isNotEmpty() } ?: env?.takeIf { it.isNotEmpty() } ?: default)
        .replace("\"", "\\\"")
}

val photonEndpoint = resolveEndpointProp("KAWAHARI_PHOTON_URL", "")
val packCatalogEndpoint = resolveEndpointProp("KAWAHARI_PACK_CATALOG_URL", "")
val routingCdnEndpoint = resolveEndpointProp("KAWAHARI_ROUTING_CDN_URL", "https://brouter.de/brouter/segments4")
val tilesEndpoint = resolveEndpointProp("KAWAHARI_TILES_URL", "https://tiles.openfreemap.org/planet")
val glyphsEndpoint = resolveEndpointProp("KAWAHARI_GLYPHS_URL", "https://tiles.openfreemap.org/fonts/{fontstack}/{range}.pbf")

android {
    namespace = "io.github.z1d0v.kawahari"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.z1d0v.kawahari"
        minSdk = 29
        targetSdk = 35
        versionCode = 10101
        versionName = "1.1.1"

        buildConfigField("String", "KAWAHARI_PHOTON_URL", "\"$photonEndpoint\"")
        buildConfigField("String", "KAWAHARI_PACK_CATALOG_URL", "\"$packCatalogEndpoint\"")
        buildConfigField("String", "KAWAHARI_ROUTING_CDN_URL", "\"$routingCdnEndpoint\"")
        buildConfigField("String", "KAWAHARI_TILES_URL", "\"$tilesEndpoint\"")
        buildConfigField("String", "KAWAHARI_GLYPHS_URL", "\"$glyphsEndpoint\"")

        ndk {
            // Android 10+ (minSdk 29) real devices are arm64-v8a; dropping x86/x86_64/32-bit saves ~30 MB
            abiFilters += listOf("arm64-v8a")
        }
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("foss") {
            dimension = "distribution"
            buildConfigField("boolean", "IS_COMMERCIAL_STORE", "false")
            buildConfigField("boolean", "ALLOW_PUBLIC_FALLBACK", "true")
        }
        create("play") {
            dimension = "distribution"
            buildConfigField("boolean", "IS_COMMERCIAL_STORE", "true")
            // Commercial Play builds never hit public OSM Nominatim once a dedicated Photon URL is supplied
            val allowFallback = photonEndpoint.isBlank()
            buildConfigField("boolean", "ALLOW_PUBLIC_FALLBACK", allowFallback.toString())
        }
    }

    signingConfigs {
        if (kawahariSigning.isNotEmpty()) {
            create("kawahari") {
                storeFile = File(kawahariSigning.getValue("path"))
                storePassword = kawahariSigning.getValue("storePassword")
                keyAlias = kawahariSigning.getValue("keyAlias")
                keyPassword = kawahariSigning.getValue("keyPassword")
                enableV1Signing = true
                enableV2Signing = true
            }
        }
    }

    applicationVariants.all {
        val version = defaultConfig.versionName
        val buildTypeName = buildType.name
        val flavor = flavorName
        val flavorTag = if (flavor == "foss" || flavor.isEmpty()) "" else "-$flavor"
        outputs.all {
            val apkOutput = this as com.android.build.gradle.internal.api.BaseVariantOutputImpl
            apkOutput.outputFileName = when (buildTypeName) {
                "release" -> if (kawahariSigning.isNotEmpty()) {
                    "kawahari-$version$flavorTag.apk"
                } else {
                    "kawahari-$version$flavorTag-unsigned.apk"
                }
                "debug" -> "kawahari-$version$flavorTag-debug.apk"
                else -> "kawahari-$version$flavorTag-$buildTypeName.apk"
            }
        }
    }

    buildTypes {
        debug {
            if (kawahariSigning.isNotEmpty()) {
                signingConfig = signingConfigs.getByName("kawahari")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            if (kawahariSigning.isNotEmpty()) {
                signingConfig = signingConfigs.getByName("kawahari")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "/META-INF/*.kotlin_module",
                "/META-INF/INDEX.LIST",
                "/META-INF/DEPENDENCIES",
                "DebugProbesKt.bin",
            )
        }
    }
}

dependencies {
    implementation(project(":core:model"))
    implementation(project(":nav:engine"))
    implementation(project(":nav:data"))
    implementation(project(":dash:link"))
    implementation(project(":dash:render"))

    val composeBom = platform(libs.androidx.compose.bom)
    implementation(composeBom)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.maplibre.android)

    testImplementation(libs.junit)
    testImplementation(libs.org.json)
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}
