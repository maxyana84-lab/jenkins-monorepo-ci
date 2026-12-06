// Decide which services this build must check.
// Returns a List<String> of service folder names (may be empty).
def call(Map cfg = ciConfig()) {
    if (params.FORCE_ALL_SERVICES) {
        echo 'FORCE_ALL_SERVICES is set: checking every service'
        return sh(script: 'shared/ci/detect-changes.sh ""', returnStdout: true).trim().tokenize('\n')
    }

    String base = ''
    if (env.CHANGE_ID) {
        // Pull request: compare with the branch the PR wants to merge into.
        sh "git fetch --no-tags origin +refs/heads/${env.CHANGE_TARGET}:refs/remotes/origin/${env.CHANGE_TARGET}"
        base = "origin/${env.CHANGE_TARGET}"
    } else {
        // Push: everything since the last green build of this branch.
        base = env.GIT_PREVIOUS_SUCCESSFUL_COMMIT ?: previousGreenCommit()
    }
    echo "Change detection base: ${base ?: '(none, first build)'}"
    String out = sh(script: "shared/ci/detect-changes.sh '${base}'", returnStdout: true).trim()
    return out ? out.tokenize('\n') : []
}

// Commit of the last successful build of this branch, read from Jenkins' git build data.
// Needed because GIT_PREVIOUS_SUCCESSFUL_COMMIT stays empty when the shared library
// lives in the same repository (the build then holds two git records).
String previousGreenCommit() {
    def prev = currentBuild.previousSuccessfulBuild
    if (prev == null) {
        return ''
    }
    def records = prev.rawBuild.getActions(hudson.plugins.git.util.BuildData).findAll { data ->
        data.lastBuiltRevision?.branches?.any { b -> b.name == env.BRANCH_NAME || b.name.endsWith("/${env.BRANCH_NAME}") }
    }
    // The project checkout happens after the library checkout, so the last record wins.
    return records ? records.last().lastBuiltRevision.sha1String : ''
}

// True when this build is a push to main/develop or a PR that targets them.
boolean isEligible(Map cfg = ciConfig()) {
    if (env.CHANGE_ID) {
        return cfg.mainBranches.contains(env.CHANGE_TARGET)
    }
    return cfg.mainBranches.contains(env.BRANCH_NAME)
}
