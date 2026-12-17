def buildLog = new File(basedir, 'build.log').text
assert buildLog.contains('this message should appear when the test fails') :
    "Expected replayed log message in build output but did not find it.\n" +
    "Build log:\n${buildLog}"
assert buildLog.contains('java.lang.AssertionError: deliberate failure to trigger log replay') :
    "The test failed before it verified the captured MDC.\nBuild log:\n${buildLog}"
