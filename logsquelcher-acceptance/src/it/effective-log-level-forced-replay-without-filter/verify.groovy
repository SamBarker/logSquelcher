def buildLog = new File(basedir, 'build.log').text

// The test fails on purpose. Without a marker filter the DEBUG event cannot be replayed,
// so logsquelcher must say so — including the configuration that would fix it.

assert buildLog.contains('LOGSQUELCHER_EFFECTIVE_LOG_LEVEL') :
    "Expected the caveat naming the LOGSQUELCHER_EFFECTIVE_LOG_LEVEL marker " +
    "when the backend rejects a forced event.\nBuild log:\n${buildLog}"

assert buildLog.contains('MarkerFilter') :
    "Expected the caveat to include the marker filter configuration snippet.\n" +
    "Build log:\n${buildLog}"

assert !buildLog.contains('debug-that-cannot-be-replayed') :
    "The DEBUG event must not appear: without the marker filter the backend cannot accept it.\n" +
    "Build log:\n${buildLog}"
