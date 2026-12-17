def buildLog = new File(basedir, 'build.log').text
assert buildLog.contains('requestId=abc-123 - this message should appear with its mdc when the test fails') :
    "Expected replayed log line with MDC value in build output but did not find it.\n" +
    "Build log:\n${buildLog}"
assert !buildLog.contains('cannot reach the log output') :
    "Unexpected drop warning for the replayed event.\nBuild log:\n${buildLog}"
