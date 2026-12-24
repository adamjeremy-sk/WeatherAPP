// Workspace only: Maven Central through Google's mirror, because Central answers 404 or 429 here at times.
val mirror = uri("https://maven-central.storage-download.googleapis.com/maven2/")
fun RepositoryHandler.useMirror() = all {
    if (this is MavenArtifactRepository && url.toString().contains("repo.maven.apache.org")) setUrl(mirror)
}
settingsEvaluated {
    pluginManagement.repositories.useMirror()
    dependencyResolutionManagement.repositories.useMirror()
}
