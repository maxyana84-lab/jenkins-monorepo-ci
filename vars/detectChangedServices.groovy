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
        base = previousGreenCommit()
    }
    echo "Change detection base: ${base ?: '(none, first build)'}"
    String out = sh(script: "shared/ci/detect-changes.sh '${base}'", returnStdout: true).trim()
    return out ? out.tokenize('\n') : []
}

// Commit of the last successful build of this branch.
// Multibranch jobs record the exact branch revision they built (SCMRevisionAction).
// We do not use GIT_PREVIOUS_SUCCESSFUL_COMMIT: with the shared library in the same
// repository the build holds two git records, and that variable can point at the
// library checkout instead of the branch.
String previousGreenCommit() {
    def prev = currentBuild.previousSuccessfulBuild
    def action = prev?.rawBuild?.getAction(jenkins.scm.api.SCMRevisionAction)
    def revision = action?.revision
    return (revision instanceof jenkins.plugins.git.AbstractGitSCMSource.SCMRevisionImpl) ? revision.hash : ''
}

// True when this build is a push to main/develop or a PR that targets them.
boolean isEligible(Map cfg = ciConfig()) {
    if (env.CHANGE_ID) {
        return cfg.mainBranches.contains(env.CHANGE_TARGET)
    }
    return cfg.mainBranches.contains(env.BRANCH_NAME)
}
