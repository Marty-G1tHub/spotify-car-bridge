plugins {
    id("com.android.application") version "8.7.3" apply false
}

// Optional per-release output isolation; no dependency/source/signing changes.
allprojects {
    System.getenv("SCB_BUILD_ROOT")?.takeIf { it.isNotBlank() }?.let { output ->
        layout.buildDirectory.set(file("$output/${if (path == ":") "root" else path.drop(1).replace(':', '/')}"))
    }
}
