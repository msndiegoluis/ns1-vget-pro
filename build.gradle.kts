// Top-level build file where you can add configuration options common to all sub-projects/modules.
plugins {
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.chaquopy) apply false
    alias(libs.plugins.google.gms.google.services) apply false
}

allprojects {
    layout.buildDirectory.set(file("/home/diego/.gradle-builds/VGetPro/${project.name}"))
}

tasks.register<Zip>("zipBackup") {
    group = "backup"
    description = "Gera um arquivo ZIP de backup do projeto sem arquivos temporarios e de build"
    
    val destDir = file("/run/media/diego/SSD240GB/Publicados/VGet_PROLAB")
    destinationDirectory.set(destDir)
    
    val timestamp = java.text.SimpleDateFormat("yyyyMMdd_HHmmss").format(java.util.Date())
    archiveFileName.set("VGet_PROLAB_$timestamp.zip")
    
    from(rootDir) {
        exclude(".gradle/**")
        exclude(".idea/**/caches/**")
        exclude("**/build/**")
        exclude(".7z")
        exclude("*.zip")
        exclude(".kotlin/**")
    }
}
