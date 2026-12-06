// Run the same block for every service in parallel, one Jenkins branch per service.
// fail-fast: the first failing branch aborts the others.
//   forEachService(services) { svc -> sh "shared/ci/lint.sh ${svc}" }
def call(List services, Closure body) {
    Map branches = [failFast: true]
    services.each { svc ->
        String name = svc   // local copy for the closure
        branches[name] = { body(name) }
    }
    parallel branches
}
