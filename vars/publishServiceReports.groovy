// Publish JUnit results and the coverage HTML of one service.
def call(String svc) {
    junit testResults: "reports/${svc}/junit.xml", allowEmptyResults: true
    publishHTML(target: [
        reportName           : "Coverage ${svc}",
        reportDir            : "reports/${svc}/coverage-html",
        reportFiles          : 'index.html',
        keepAll              : true,
        alwaysLinkToLastBuild: true,
        allowMissing         : true,
    ])
}
