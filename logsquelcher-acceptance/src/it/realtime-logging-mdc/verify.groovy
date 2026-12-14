def buildLog = new File(basedir, 'build.log').text
assert buildLog.contains('requestId=abc-123 - realtime mdc message') :
    "Expected live log line with MDC value in build output but did not find it.\n" +
    "Build log:\n${buildLog}"
