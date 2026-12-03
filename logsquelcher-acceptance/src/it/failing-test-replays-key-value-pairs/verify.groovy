def buildLog = new File(basedir, 'build.log').text
assert buildLog.contains('this message should replay with its key-value pairs') :
    "Expected replayed log message in build output but did not find it.\n" +
    "Build log:\n${buildLog}"
assert buildLog.contains('requestId=abc-123') :
    "Expected replayed key-value pair in build output but did not find it.\n" +
    "Build log:\n${buildLog}"
