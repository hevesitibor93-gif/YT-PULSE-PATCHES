allprojects {
    configurations.configureEach {
        resolutionStrategy.dependencySubstitution {
            substitute(module("app.revanced:revanced-patcher"))
                .using(module("app.revanced:patcher:22.0.1"))
                .because("The official ReVanced Patcher publication uses the artifact name 'patcher'.")
        }
    }
}
