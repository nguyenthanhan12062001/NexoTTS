plugins {
  alias(libs.plugins.android.library)
  alias(libs.plugins.kotlin.serialization)
}

val sdkRootPath: String? = System.getenv("ANDROID_SDK_ROOT") ?: System.getenv("ANDROID_HOME")
val hasNdkToolchain: Boolean =
  !System.getenv("ANDROID_NDK_HOME").isNullOrBlank() ||
    (sdkRootPath != null && file("$sdkRootPath/ndk").listFiles()?.any { it.isDirectory } == true) ||
    project.hasProperty("forceNativeBuild")

android {
  namespace = "com.nexo.tts.core.nativetts"
  compileSdk = 36

  defaultConfig {
    minSdk = 24
    consumerProguardFiles("consumer-rules.pro")

    if (hasNdkToolchain) {
      ndk {
        abiFilters += listOf("arm64-v8a", "x86_64")
      }
      externalNativeBuild {
        cmake {
          cppFlags += listOf("-std=c++17", "-fexceptions", "-frtti", "-O3")
          arguments += listOf(
            "-DANDROID_STL=c++_shared",
            "-DNEXO_BUILD_FULL_ENGINES=ON",
          )
        }
      }
    }
  }

  if (hasNdkToolchain) {
    externalNativeBuild {
      cmake {
        path = file("src/main/cpp/CMakeLists.txt")
        version = "3.22.1"
      }
    }
  }

  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
}

dependencies {
  api(project(":core:model"))
  implementation(libs.androidx.core.ktx)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.serialization.json)
  testImplementation(libs.junit)
}
